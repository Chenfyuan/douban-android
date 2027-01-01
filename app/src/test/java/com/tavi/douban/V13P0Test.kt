package com.tavi.douban

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.tavi.douban.data.*
import com.tavi.douban.ui.Navigator
import com.tavi.douban.ui.Paged
import com.tavi.douban.ui.Route
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V13P0Test {
    private fun ctx(): Context = ApplicationProvider.getApplicationContext()
    private fun freshPrefs(): Prefs {
        ctx().getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().clear().commit()
        return Prefs(ctx())
    }
    private fun tmp(): File = Files.createTempDirectory("qb13").toFile()

    @Test fun prefsBackupRestoreAndFavoritesRating() {
        val p1 = freshPrefs()
        val album = Subject("1403307", "music", "范特西", "https://img/a.jpg", 9.4, 123456, "周杰伦 / 2001", "2001")
        val movie = Subject("1292052", "movie", "肖申克的救赎", null, 9.7, 3000000, "1994 / 美国", "1994")
        val tv = Subject("26942674", "tv", "漫长的季节", null, 9.4, 900000, "2023 / 中国大陆", "2023")

        p1.toggleSubject(album)
        p1.toggleWant(movie)
        p1.markWatched(tv, "往前看，别回头")
        p1.setEpisode("tv", "26942674", 12)
        p1.addHistory(HistoryItem("subject", album.id, album.type, album.title, album.cover, album.subtitle, 1000L))
        p1.setTheme(2)

        assertEquals(9.4, p1.savedSubjects.first().rating!!, 0.001)
        assertEquals(123456, p1.savedSubjects.first().ratingCount)
        assertEquals("music", p1.savedSubjects.first().type)
        assertEquals("音乐", album.typeName)

        val json = p1.exportJson()

        // 模拟新设备导入
        val p2 = freshPrefs()
        val res = p2.importJson(json)
        assertEquals(1, res.want)
        assertEquals(1, res.watched)
        assertEquals(1, res.savedSubjects)
        assertEquals(1, res.history)
        assertEquals(1, res.episodes)

        assertEquals("肖申克的救赎", p2.wantList.first().title)
        assertEquals("往前看，别回头", p2.watchedOf("tv", "26942674")?.note)
        assertEquals(12, p2.episodeOf("tv", "26942674"))
        assertEquals(9.4, p2.savedSubjects.first().rating!!, 0.001)
        assertEquals("music", p2.savedSubjects.first().type)
        assertEquals(2, p2.themeMode)

        // 非法 JSON 抛异常且不破坏已有数据
        try {
            p2.importJson("{not-valid")
            fail("expected exception")
        } catch (_: Exception) { }
        assertEquals(1, p2.wantList.size)
        assertEquals(1, p2.watched.size)
    }

    @Test fun prefsCorruptedDataProtectedNotClobbered() {
        val sp = ctx().getSharedPreferences("prefs", Context.MODE_PRIVATE)
        sp.edit().clear().putString("watched", "{corrupted_json").commit()

        val p = Prefs(ctx())
        assertTrue(p.hasCorruptedData)
        assertTrue("watched" in p.corruptedKeys)
        assertEquals("{corrupted_json", p.getCorruptedBackup("watched"))
        assertTrue(p.watched.isEmpty())
        // 原始坏数据未被静默覆盖为空数组
        assertEquals("{corrupted_json", sp.getString("watched", null))
    }

    @Test fun toggleWantFromWatchedReturnsPreviousForUndo() {
        val p = freshPrefs()
        val movie = Subject("1292052", "movie", "肖申克的救赎", null, 9.7, 3000000, "1994", "1994")
        p.markWatched(movie, "非常震撼")
        val prev = p.toggleWant(movie)
        assertNotNull(prev)
        assertEquals("非常震撼", prev!!.note)
        assertTrue(p.isWanted("movie", "1292052"))
        assertFalse(p.isWatched("movie", "1292052"))

        // 撤销后恢复看过与短评
        p.restoreWatched(prev)
        assertFalse(p.isWanted("movie", "1292052"))
        assertEquals("非常震撼", p.watchedOf("movie", "1292052")?.note)
    }

    @Test fun musicDeepLinksSupported() {
        assertEquals(Route.SubjectR("music", "1403307"), Navigator.routeFor("https://music.douban.com/subject/1403307/"))
        assertEquals(Route.SubjectR("music", "1403307"), Navigator.routeFor("https://m.douban.com/music/subject/1403307/?from=share"))
        assertEquals(Route.SubjectR("music", "1403307"), Navigator.routeFor("https://www.douban.com/music/1403307"))
    }

    @Test fun offlineCacheAtomicWriteAndHomeFeedFallback() = runBlocking {
        val dir = tmp()
        val cache = OfflineCache(File(dir, "atomic"))
        cache.put("movie/1", """{"id":"1"}""")
        assertEquals("""{"id":"1"}""", cache.get("movie/1")?.body)
        // 无残留 .tmp 文件
        assertTrue(File(dir, "atomic").listFiles()!!.none { it.name.endsWith(".tmp") })

        // 首页榜单：在线写入 feedCache，断网时退回磁盘缓存
        val validCollection = """{"total":1,"subject_collection_items":[{"id":"1292052","type":"movie","title":"肖申克的救赎","rating":{"value":9.7,"count":100}}]}"""
        val api1 = DoubanApi(dir) { 200 to validCollection }
        val page1 = api1.collection("movie_hot_gaia", 0)
        assertEquals(1, page1.items.size)
        assertEquals("肖申克的救赎", page1.items.first().title)

        val api2 = DoubanApi(dir) { throw IOException("offline") }
        val pageOffline = api2.collection("movie_hot_gaia", 0)
        assertEquals(1, pageOffline.items.size)
        assertEquals("肖申克的救赎", pageOffline.items.first().title)

        // 损坏响应不写入磁盘缓存
        val dirBad = tmp()
        val apiBad = DoubanApi(dirBad) { 200 to "<html>blocked</html>" }
        try {
            apiBad.collection("movie_hot_gaia", 0)
            fail("expected parse error")
        } catch (_: DoubanException) { }
        assertEquals(0, apiBad.feedCache.count())
    }

    @Test fun pagedResetDoesNotLetStaleRequestClearLoading() = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val releaseSecond = CompletableDeferred<Unit>()
        var attempt = 0
        val paged = Paged<String> {
            val n = ++attempt
            if (n == 1) {
                firstStarted.complete(Unit)
                releaseFirst.await()
                Page(listOf("stale"), 0, 1)
            } else {
                secondStarted.complete(Unit)
                releaseSecond.await()
                Page(listOf("fresh"), 0, 1)
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            paged.loadMore(scope)
            firstStarted.await()
            paged.reset(scope)
            secondStarted.await()
            releaseFirst.complete(Unit)
            // 第二次请求仍在运行，loading 必须保持 true
            assertTrue(paged.loading)
            releaseSecond.complete(Unit)
            assertFalse(paged.loading)
            assertEquals(listOf("fresh"), paged.items.toList())
        } finally {
            scope.cancel()
        }
    }
}
