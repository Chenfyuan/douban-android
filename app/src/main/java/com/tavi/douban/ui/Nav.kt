package com.tavi.douban.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import com.tavi.douban.data.*
import kotlinx.coroutines.*

sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object SearchGroups : Route
    data object Settings : Route
    data object History : Route
    data object WantList : Route
    data object Favorites : Route
    data object WatchedList : Route
    data object StatsR : Route
    data object RecapR : Route
    data object CrashLogR : Route
    data class DoulistsR(val type: String, val id: String, val title: String) : Route
    data class DoulistR(val id: String, val title: String = "") : Route
    data class SubjectR(val type: String, val id: String, val preview: Subject? = null) : Route
    data class CreditsR(val type: String, val id: String, val title: String) : Route
    data class CelebrityR(val id: String, val name: String = "") : Route
    data class ReviewsR(val type: String, val id: String, val title: String) : Route
    data class ReviewR(val id: String, val preview: ReviewBrief? = null) : Route
    data class InterestsR(val type: String, val id: String, val title: String) : Route
    data class PhotosR(val kind: String, val type: String, val id: String, val title: String) : Route
    data class GroupR(val id: String, val name: String = "") : Route
    data class TopicR(val id: String, val preview: Topic? = null) : Route
    data class Images(val photos: List<Photo>, val index: Int = 0) : Route
    /** 标签发现：q 为标签名；sort 为 U/T/S/R；type 为 movie / book / music（剧集沿用 movie） */
    data class TagR(val q: String, val sort: String = "T", val type: String = "movie") : Route
    data class ForumTopicsR(val type: String, val id: String, val title: String) : Route
}

class Entry(val route: Route, val id: String = java.util.UUID.randomUUID().toString()) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val states = HashMap<String, Any>()
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> state(key: String, init: () -> T): T = states.getOrPut(key, init) as T
}

class Loadable<T> {
    var data by mutableStateOf<T?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

fun <T> CoroutineScope.load(l: Loadable<T>, block: suspend () -> T) {
    if (l.loading) return
    l.loading = true; l.error = null
    launch {
        try { l.data = block() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { l.error = e.message ?: "加载失败" }
        finally { l.loading = false }
    }
}

/** 按 start 偏移分页的列表 */
class Paged<T>(private val fetch: suspend (start: Int) -> Page<T>) {
    val items = mutableStateListOf<T>()
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var hasMore by mutableStateOf(true); private set
    var total by mutableIntStateOf(0); private set
    var loadedOnce by mutableStateOf(false); private set
    private var next = 0
    private var job: Job? = null
    private var reqId = 0L

    fun loadMore(scope: CoroutineScope) {
        if (loading || !hasMore) return
        val myId = ++reqId
        loading = true; error = null
        job = scope.launch {
            try {
                val p = fetch(next)
                if (myId != reqId) return@launch
                items.addAll(p.items)
                next = p.next; total = p.total
                hasMore = p.hasMore
                loadedOnce = true
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (myId == reqId) error = e.message ?: "加载失败"
            } finally {
                if (myId == reqId) loading = false
            }
        }
    }

    fun retry(scope: CoroutineScope) { error = null; loadMore(scope) }

    fun reset(scope: CoroutineScope) {
        reqId++
        job?.cancel(); loading = false
        items.clear(); next = 0; hasMore = true; error = null; loadedOnce = false
        loadMore(scope)
    }
}

class Navigator(
    val api: DoubanApi,
    val prefs: Prefs,
    private val context: Context,
    initial: List<Route> = listOf(Route.Home),
) {
    val stack = mutableStateListOf<Entry>().apply { initial.forEach { add(Entry(it)) } }
    var forward by mutableStateOf(true); private set
    val appContext: Context get() = context

    fun push(r: Route) { forward = true; stack.add(Entry(r)) }
    fun pop() { if (stack.size > 1) { forward = false; stack.removeAt(stack.lastIndex).scope.cancel() } }

    /** 页面栈丢弃时取消还没跑完的请求（配置变更 / 进程退出） */
    fun dispose() { stack.forEach { it.scope.cancel() } }

    fun openSubject(s: Subject) = push(Route.SubjectR(s.type, s.id, s))

    /** 外部进入：深链 / 分享文本 / 上映提醒通知。返回是否识别 */
    fun handleIncoming(text: String?, source: String): Boolean {
        val url = text?.let { if (it.contains("douban.com")) extractDoubanUrl(it) else null } ?: return false
        val r = routeFor(url) ?: return false
        if (source == "release_notify") prefs.record(Stats.RELEASE_NOTIFY) else prefs.record(Stats.DEEPLINK)
        push(r); return true
    }
    /** 本次进程是否已记过每日卡片展示 */
    var dailyShownRecorded = false

    fun openExternal(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) { }
    }

    fun share(title: String, url: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "$title\n$url")
        context.startActivity(Intent.createChooser(i, "分享").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openUrl(url: String) {
        routeFor(url)?.let { push(it); return }
        openExternal(url)
    }

    companion object {
        /** 从一段分享文本里找出第一个豆瓣链接 */
        fun extractDoubanUrl(text: String): String? =
            Regex("""(?:https?://)?(?:[\w-]+\.)*douban\.com/[^\s"'<>，。）)】]*""").find(text)?.value

        fun routeFor(url: String): Route? {
            val u = url.substringBefore('#')
            val path = u.substringBefore('?')
            Regex("""douban\.com/(?:subject_collection|doulist)/(\d+)""").find(path)?.let {
                if (path.contains("/doulist/")) return Route.DoulistR(it.groupValues[1])
            }
            // m.douban.com/movie|tv|book|music/subject/1
            Regex("""douban\.com/(movie|tv|book|music)/subject/(\d+)""").find(path)?.let {
                return Route.SubjectR(it.groupValues[1], it.groupValues[2])
            }
            // movie|book|music.douban.com/subject/1、douban.com/movie/1
            Regex("""douban\.com/(?:subject|movie)/(\d+)""").find(path)?.let {
                val type = when {
                    path.contains("book.douban") -> "book"
                    path.contains("music.douban") -> "music"
                    else -> "movie"
                }
                return Route.SubjectR(type, it.groupValues[1])
            }
            Regex("""douban\.com/book/(\d+)""").find(path)?.let { return Route.SubjectR("book", it.groupValues[1]) }
            Regex("""douban\.com/music/(\d+)""").find(path)?.let { return Route.SubjectR("music", it.groupValues[1]) }
            Regex("""douban\.com/group/topic/(\d+)""").find(path)?.let { return Route.TopicR(it.groupValues[1]) }
            Regex("""douban\.com/group/([\w-]+)/?$""").find(path)?.let {
                if (it.groupValues[1] != "topic") return Route.GroupR(it.groupValues[1])
            }
            Regex("""douban\.com/(?:\w+/)?review/(\d+)""").find(path)?.let { return Route.ReviewR(it.groupValues[1]) }
            Regex("""douban\.com/(?:movie/)?celebrity/(\d+)""").find(path)?.let { return Route.CelebrityR(it.groupValues[1]) }
            return null
        }
    }
}

@Composable
fun RouteContent(nav: Navigator, e: Entry) {
    when (val r = e.route) {
        Route.Home -> HomeScreen(nav, e)
        Route.Search -> SearchScreen(nav, e)
        Route.SearchGroups -> SearchScreen(nav, e, 3)
        Route.Settings -> SettingsScreen(nav)
        Route.History -> HistoryScreen(nav)
        Route.WantList -> WantListScreen(nav)
        Route.Favorites -> FavoritesScreen(nav)
        Route.WatchedList -> WatchedListScreen(nav)
        Route.StatsR -> StatsScreen(nav)
        Route.RecapR -> RecapScreen(nav)
        Route.CrashLogR -> CrashLogScreen(nav)
        is Route.DoulistsR -> DoulistsScreen(nav, e, r)
        is Route.DoulistR -> DoulistScreen(nav, e, r)
        is Route.SubjectR -> SubjectScreen(nav, e, r)
        is Route.CreditsR -> CreditsScreen(nav, e, r)
        is Route.CelebrityR -> CelebrityScreen(nav, e, r)
        is Route.ReviewsR -> ReviewsScreen(nav, e, r)
        is Route.ReviewR -> ReviewScreen(nav, e, r)
        is Route.InterestsR -> InterestsScreen(nav, e, r)
        is Route.PhotosR -> PhotosScreen(nav, e, r)
        is Route.GroupR -> GroupScreen(nav, e, r)
        is Route.TopicR -> TopicScreen(nav, e, r)
        is Route.Images -> ImageScreen(nav, r)
        is Route.TagR -> TagScreen(nav, e, r)
        is Route.ForumTopicsR -> ForumTopicsScreen(nav, e, r)
    }
}
