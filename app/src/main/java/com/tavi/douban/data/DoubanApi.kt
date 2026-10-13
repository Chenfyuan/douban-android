package com.tavi.douban.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class DoubanException(message: String) : Exception(message)

/** 全局限速：任意两次接口请求的发起间隔 ≥ 1 秒 */
class RateLimiter(private val intervalMs: Long = 1000, private val now: () -> Long = System::currentTimeMillis) {
    private val mutex = Mutex()
    private var last = 0L
    suspend fun acquire() = mutex.withLock {
        val wait = last + intervalMs - now()
        if (wait > 0) delay(wait)
        last = now()
    }
}

/**
 * 豆瓣手机网页（m.douban.com）自己用的 rexxar JSON 接口，匿名只读。
 * 只带普通浏览器 UA 和 Referer，不用 apiKey / 签名，不冒充官方客户端。
 */
class DoubanApi(cacheDir: File) {
    companion object {
        const val BASE = "https://m.douban.com/rexxar/api/v2/"
        const val REFERER = "https://m.douban.com/"
        const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0 Mobile Safari/537.36"
        private const val TTL = 10 * 60 * 1000L

        fun messageFor(code: Int, body: String?): String {
            val (dc, dm) = Parser.errorOf(body) ?: (0 to "")
            return when {
                dc == 103 || dm == "need_login" -> "这部分内容豆瓣要求登录才能看，清瓣只做匿名浏览，暂时看不了"
                code == 400 -> "豆瓣拒绝了这次请求（400）。可能是接口调整了，稍后再试试"
                code == 403 -> "豆瓣暂时拒绝访问（403），可能触发了访问频率限制，过几分钟再刷新"
                code == 429 -> "请求太频繁（429），豆瓣让我们歇一会儿，请稍后再刷新"
                code == 404 -> dm.ifBlank { "内容不存在或已被删除" }.let { if (it == "traversal_error") "内容不存在或已被删除" else it }
                code >= 500 -> "豆瓣服务器出错了（$code），稍后再试"
                else -> "加载失败（$code）"
            }
        }
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val limiter = RateLimiter()
    private val diskDir = File(cacheDir, "api").apply { mkdirs() }
    private val memory = object : LinkedHashMap<String, Pair<Long, String>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, String>>?) = size > 120
    }

    private fun key(url: String) = MessageDigest.getInstance("MD5").digest(url.toByteArray())
        .joinToString("") { "%02x".format(it) }

    /** 先内存、再磁盘（10 分钟内有效）、最后才走网络；网络失败时退回过期的磁盘缓存 */
    suspend fun get(path: String, force: Boolean = false, retries: Int = 0): String = withContext(Dispatchers.IO) {
        val url = BASE + path
        val k = key(url)
        val file = File(diskDir, k)
        if (!force) {
            synchronized(memory) { memory[k] }?.let { (t, b) -> if (System.currentTimeMillis() - t < TTL) return@withContext b }
            if (file.isFile && System.currentTimeMillis() - file.lastModified() < TTL) {
                val b = file.readText()
                synchronized(memory) { memory[k] = file.lastModified() to b }
                return@withContext b
            }
        }
        try {
            limiter.acquire()
            val req = Request.Builder().url(url)
                .header("Referer", REFERER)
                .header("User-Agent", UA)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { r ->
                val body = r.body?.string()
                if (!r.isSuccessful || body == null) throw DoubanException(messageFor(r.code, body))
                synchronized(memory) { memory[k] = System.currentTimeMillis() to body }
                runCatching { file.writeText(body) }
                body
            }
        } catch (e: IOException) {
            // 有限重试（仍走全局限速）：小组热门排序偶尔超时
            if (retries > 0 && e is SocketTimeoutException) return@withContext get(path, force, retries - 1)
            if (file.isFile) return@withContext file.readText()
            throw DoubanException(
                when (e) {
                    is SocketTimeoutException -> "连接豆瓣超时了，网络不太好，点重试再来一次"
                    is UnknownHostException -> "没有网络连接"
                    else -> "网络出错：${e.message ?: "未知原因"}"
                }
            )
        }
    }

    fun clearCache() { synchronized(memory) { memory.clear() }; diskDir.listFiles()?.forEach { it.delete() } }

    // —— 首页榜单 ——
    suspend fun collection(name: String, start: Int, force: Boolean = false) =
        Parser.collection(get("subject_collection/$name/items?start=$start&count=20", force))

    // —— 搜索 ——
    suspend fun searchMovie(q: String, start: Int) = Parser.searchSubjects(get("search/movie?q=${enc(q)}&start=$start&count=20"))
    suspend fun searchBook(q: String, start: Int) = Parser.searchSubjects(get("search/book?q=${enc(q)}&start=$start&count=20"))
    suspend fun searchGroup(q: String, start: Int) = Parser.searchGroups(get("search/group?q=${enc(q)}&start=$start&count=20"))

    // —— 书影音 ——
    suspend fun subject(type: String, id: String, force: Boolean = false) = Parser.subjectDetail(get("$type/$id", force))
    suspend fun photos(type: String, id: String, start: Int) = Parser.photos(get("$type/$id/photos?start=$start&count=20"))
    suspend fun reviews(type: String, id: String, start: Int) = Parser.reviews(get("$type/$id/reviews?start=$start&count=20"))
    suspend fun credits(type: String, id: String) = Parser.credits(get("$type/$id/credits"))
    suspend fun review(id: String) = Parser.review(get("review/$id"))

    // —— 影人 ——
    suspend fun celebrity(id: String) = Parser.celebrity(get("celebrity/$id"), id)
    suspend fun works(id: String, start: Int) = Parser.works(get("celebrity/$id/works?start=$start&count=20"))
    suspend fun celebrityPhotos(id: String, start: Int) = Parser.photos(get("celebrity/$id/photos?start=$start&count=20"))

    // —— 短评 / 相关推荐 ——
    /** order: "" 默认最新；"hot" 热门短评 */
    suspend fun interests(type: String, id: String, start: Int, order: String = "") =
        Parser.interests(get("$type/$id/interests?start=$start&count=20" + if (order.isBlank()) "" else "&order_by=$order"))
    suspend fun recommendations(type: String, id: String) =
        Parser.recommendations(get("$type/$id/recommendations"))

    // —— 小组 ——
    suspend fun group(id: String) = Parser.groupInfo(get("group/$id"))
    /** sort: "" 默认；"hot" 热门；"new" 最新 */
    suspend fun topics(gid: String, start: Int, force: Boolean = false, sort: String = "") =
        Parser.topics(get("group/$gid/topics?start=$start&count=20" + (if (sort.isBlank()) "" else "&sortby=$sort"), force, retries = if (sort == "hot") 2 else 0))

    // —— 豆列 ——
    suspend fun relatedDoulists(type: String, id: String, start: Int) = Parser.doulists(get("$type/$id/related_doulists?start=$start&count=20"))
    suspend fun doulistItems(id: String, start: Int) = Parser.doulistItems(get("doulist/$id/items?start=$start&count=20"))
    suspend fun topic(tid: String, force: Boolean = false) = Parser.topicDetail(get("group/topic/$tid", force))
    suspend fun comments(tid: String, start: Int) = Parser.comments(get("group/topic/$tid/comments?start=$start&count=30"))
}
