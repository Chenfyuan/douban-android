package com.tavi.douban

import com.tavi.douban.data.DoubanApi
import com.tavi.douban.data.OfflineCache
import com.tavi.douban.data.SearchHistory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class V11Test {
    private fun tmp(): File = Files.createTempDirectory("qb").toFile()

    @Test fun cacheHitIssuesZeroNetworkRequests() = runBlocking {
        var calls = 0
        val api = DoubanApi(tmp()) { calls++; 200 to """{"id":"1"}""" }
        assertEquals("""{"id":"1"}""", api.get("movie/1292052"))   // 未命中 → 联网一次
        assertEquals(1, calls)
        repeat(5) { assertEquals("""{"id":"1"}""", api.get("movie/1292052")) } // 命中 → 不联网
        assertEquals(1, calls); assertEquals(1, api.networkCalls)
        assertTrue(api.fromCache.value.containsKey("movie/1292052"))
        api.get("movie/1292052", force = true)                      // 手动刷新才联网
        assertEquals(2, calls)
        assertFalse(api.fromCache.value.containsKey("movie/1292052"))
    }

    @Test fun cacheHitSurvivesNewProcess() = runBlocking {
        val dir = tmp(); var calls = 0
        DoubanApi(dir) { calls++; 200 to "A" }.get("tv/2/interests?start=0&count=20&order_by=hot")
        val api2 = DoubanApi(dir) { calls++; throw IOException("offline") }
        assertEquals("A", api2.get("tv/2/interests?start=0&count=20&order_by=hot"))
        assertEquals(1, calls); assertEquals(0, api2.networkCalls)
    }

    @Test fun cacheMissOfflineThrows() = runBlocking {
        val api = DoubanApi(tmp()) { throw IOException("offline") }
        try { api.get("movie/9"); fail() } catch (e: Exception) { assertTrue(e.message!!.contains("网络")) }
    }

    @Test fun forceRefreshFailureFallsBackToCache() = runBlocking {
        var online = true
        val api = DoubanApi(tmp()) { if (online) 200 to "B" else throw IOException("x") }
        api.get("group/topic/5"); online = false
        assertEquals("B", api.get("group/topic/5", force = true))
        assertTrue(api.fromCache.value.containsKey("group/topic/5"))
    }

    @Test fun searchAndCollectionsNotOfflineCached() = runBlocking {
        assertFalse(OfflineCache.cacheable("search/movie?q=a&start=0&count=20"))
        assertFalse(OfflineCache.cacheable("subject_collection/movie_showing/items?start=0&count=20"))
        assertTrue(OfflineCache.cacheable("movie/1"))
        assertTrue(OfflineCache.cacheable("celebrity/1"))
        val dir = tmp(); var calls = 0
        DoubanApi(dir) { calls++; 200 to "S" }.get("search/movie?q=a&start=0&count=20")
        assertEquals(0, File(dir, "offline").listFiles()!!.size)
    }

    @Test fun cacheSizeLimit() {
        val c = OfflineCache(tmp(), maxEntries = 3, maxBytes = 1_000_000)
        (1..5).forEach { c.put("movie/$it", "x"); Thread.sleep(15) }
        assertEquals(3, c.count())
        assertNull(c.get("movie/1")); assertNotNull(c.get("movie/5"))
        val b = OfflineCache(tmp(), maxEntries = 100, maxBytes = 2500)
        (1..5).forEach { b.put("movie/$it", "y".repeat(1000)); Thread.sleep(15) }
        assertTrue(b.sizeBytes() <= 2500)
        b.clear(); assertEquals(0, b.count())
    }

    @Test fun searchHistoryDedupNewestFirstAndLimit() {
        var l = emptyList<String>()
        l = SearchHistory.add(l, "省钱"); l = SearchHistory.add(l, "沙丘"); l = SearchHistory.add(l, " 省钱 ")
        assertEquals(listOf("省钱", "沙丘"), l)
        l = SearchHistory.add(l, "  ")
        assertEquals(2, l.size)
        (1..30).forEach { l = SearchHistory.add(l, "q$it") }
        assertEquals(20, l.size); assertEquals("q30", l.first())
        assertEquals(listOf("q30"), SearchHistory.remove(l, "q29").take(1))
        assertFalse(SearchHistory.remove(l, "q29").contains("q29"))
    }
}
