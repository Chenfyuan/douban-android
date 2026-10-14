package com.tavi.douban.data

import java.io.File
import java.security.MessageDigest

/**
 * 离线缓存：只存详情和短评（不存搜索结果、榜单）。
 * 命中即直接用（cache-first），只有未命中或手动刷新才走网络。
 * 体积上限：最多 maxEntries 条且总计不超过 maxBytes，超出按最久未用淘汰。
 */
class OfflineCache(private val dir: File, private val maxEntries: Int = 300, private val maxBytes: Long = 8L * 1024 * 1024) {
    data class Hit(val body: String, val savedAt: Long)

    init { dir.mkdirs() }

    companion object {
        private val patterns = listOf(
            Regex("^(movie|tv|book|music|game|drama)/\\d+$"),
            Regex("^(movie|tv|book|music|game|drama)/\\d+/interests\\?.*"),
            Regex("^celebrity/\\d+$"),
            Regex("^group/\\d+$"),
            Regex("^group/topic/\\d+$"),
            Regex("^group/topic/\\d+/comments\\?.*"),
            Regex("^doulist/\\d+/items\\?.*"),
            Regex("^review/\\d+$"),
        )
        fun cacheable(path: String) = patterns.any { it.matches(path) }
        fun key(path: String) = MessageDigest.getInstance("MD5").digest(path.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun file(path: String) = File(dir, key(path))

    @Synchronized fun get(path: String): Hit? {
        val f = file(path)
        if (!f.isFile) return null
        val text = runCatching { f.readText() }.getOrNull() ?: return null
        val nl = text.indexOf('\n'); if (nl <= 0) return null
        val at = text.substring(0, nl).toLongOrNull() ?: return null
        f.setLastModified(System.currentTimeMillis()) // LRU：最近用过
        return Hit(text.substring(nl + 1), at)
    }

    @Synchronized fun put(path: String, body: String, now: Long = System.currentTimeMillis()) {
        runCatching { file(path).writeText("$now\n$body") }
        trim()
    }

    @Synchronized fun trim() {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        var total = 0L
        files.forEachIndexed { i, f ->
            total += f.length()
            if (i >= maxEntries || total > maxBytes) f.delete()
        }
    }

    @Synchronized fun clear() { dir.listFiles()?.forEach { it.delete() } }
    @Synchronized fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L
    @Synchronized fun count(): Int = dir.listFiles()?.size ?: 0
}

/** 搜索历史：去重、最新在前、最多 limit 条；纯本地 */
object SearchHistory {
    const val LIMIT = 20
    fun add(list: List<String>, q: String, limit: Int = LIMIT): List<String> {
        val t = q.trim(); if (t.isEmpty()) return list
        return (listOf(t) + list.filterNot { it == t }).take(limit)
    }
    fun remove(list: List<String>, q: String) = list.filterNot { it == q }
    fun encode(list: List<String>): String = org.json.JSONArray(list).toString()
    fun decode(raw: String?): List<String> = runCatching {
        val a = org.json.JSONArray(raw ?: return emptyList()); (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())
}
