package com.tavi.douban.data

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * 离线缓存：详情/短评 cache-first；首页榜单另存于 feedCache 作为离线兜底。
 * 写入采用「临时文件 + 原子替换」，避免进程中断留下半截文件。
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
        private val feedPattern = Regex("^subject_collection/[\\w-]+/items\\?.*")
        fun cacheable(path: String) = patterns.any { it.matches(path) }
        fun isFeedCacheable(path: String) = feedPattern.matches(path)
        fun key(path: String) = MessageDigest.getInstance("MD5").digest(path.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun file(path: String) = File(dir, key(path))
    private fun dataFiles(): List<File> = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: emptyList()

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
        runCatching {
            dir.mkdirs()
            val target = file(path)
            val tmp = File(dir, "${target.name}.${System.nanoTime()}.tmp")
            tmp.writeText("$now\n$body")
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                try {
                    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                } catch (_: Exception) {
                    if (!tmp.renameTo(target)) {
                        target.writeText("$now\n$body")
                        tmp.delete()
                    }
                }
            }
        }
        trim()
    }

    @Synchronized fun trim() {
        // 顺手清理异常中断留下的临时文件
        dir.listFiles()?.filter { it.name.endsWith(".tmp") }?.forEach { it.delete() }
        val files = dataFiles().sortedByDescending { it.lastModified() }
        var total = 0L
        files.forEachIndexed { i, f ->
            total += f.length()
            if (i >= maxEntries || total > maxBytes) f.delete()
        }
    }

    @Synchronized fun clear() { dir.listFiles()?.forEach { it.delete() } }
    @Synchronized fun sizeBytes(): Long = dataFiles().sumOf { it.length() }
    @Synchronized fun count(): Int = dataFiles().size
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
