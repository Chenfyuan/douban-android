package com.tavi.douban

import com.tavi.douban.data.DoubanApi
import com.tavi.douban.data.OfflineCache
import com.tavi.douban.data.Parser
import com.tavi.douban.data.Work
import com.tavi.douban.data.WorksSort
import com.tavi.douban.data.Subject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class V12Test {
    private fun s(name: String) = javaClass.getResource("/samples/$name.json")!!.readText()

    @Test fun tagSubjectsParseAndSorts() {
        val page = Parser.tagSubjects(s("tag"))
        assertTrue(page.total > 1000)
        assertTrue(page.items.isNotEmpty())
        assertTrue(page.items.all { it.id.isNotBlank() && it.title.isNotBlank() })
        assertEquals("movie", page.items.first().type)
    }

    @Test fun forumTopicsParse() {
        val page = Parser.forumTopics(s("forum_topics"))
        assertTrue(page.total > 0)
        assertTrue(page.items.isNotEmpty())
        assertTrue(page.items.first().id.isNotBlank())
        assertTrue(page.items.first().title.isNotBlank())
    }

    @Test fun tvEpisodesCountParsed() {
        val d = Parser.subjectDetail(s("tv"))
        assertEquals("tv", d.base.type)
        assertTrue("episodes_count should be > 0", d.episodesCount > 0)
    }

    @Test fun tvDetailFixtureHasEpisodes() {
        val d = Parser.subjectDetail(s("tv_detail"))
        assertEquals(30, d.episodesCount)
        assertTrue(d.episodesInfo.isNotBlank())
    }

    @Test fun worksSortByRatingAndYear() {
        val items = listOf(
            Work(Subject("1", "movie", "A", null, 8.0, year = "2010"), listOf("主演")),
            Work(Subject("2", "movie", "B", null, 9.5, year = "2005"), listOf("主演")),
            Work(Subject("3", "movie", "C", null, null, year = "2020"), listOf("导演")),
            Work(Subject("4", "movie", "D", null, 9.5, year = "2015"), listOf("主演")),
        )
        val byRating = WorksSort.sorted(items, WorksSort.Mode.RATING)
        assertEquals(listOf("4", "2", "1", "3"), byRating.map { it.subject.id })
        val byYear = WorksSort.sorted(items, WorksSort.Mode.YEAR)
        assertEquals(listOf("3", "4", "1", "2"), byYear.map { it.subject.id })
        assertEquals(items, WorksSort.sorted(items, WorksSort.Mode.DEFAULT))
    }

    @Test fun musicCollectionParses() {
        val page = Parser.collection(s("music_chinese"))
        assertTrue(page.items.isNotEmpty())
        assertEquals("music", page.items.first().type)
        assertTrue(page.items.first().title.isNotBlank())
    }

    @Test fun musicDetailParses() {
        val d = Parser.subjectDetail(s("music"))
        assertEquals("music", d.base.type)
        assertTrue(d.base.title.isNotBlank())
        assertEquals(listOf("肖战"), d.singer)
        assertEquals(listOf("流行"), d.genres)
        assertEquals(listOf("数字(Digital)"), d.media)
        assertEquals(listOf("肖战工作室"), d.publisher)
        assertEquals(listOf("2026-09-29"), d.pubdate)
        assertEquals(listOf("EP"), d.version)
        assertTrue("songs=${d.songs.size}", d.songs.size >= 2)
        assertEquals(1, d.songs.first().trackNumber)
        assertTrue(d.songs.first().title.isNotBlank())
    }

    @Test fun recommendationsStillWork() {
        val recs = Parser.recommendations(s("recommendations"))
        assertTrue("recs=${recs.size}", recs.isNotEmpty())
    }

    @Test fun forumAndTagNotOfflineCached() {
        assertFalse(OfflineCache.cacheable("movie/tag?q=喜剧&start=0&count=20&sort=T"))
        assertFalse(OfflineCache.cacheable("movie/1/forum_topics?start=0&count=20"))
        assertFalse(OfflineCache.cacheable("movie/1/recommendations"))
        assertTrue(OfflineCache.cacheable("movie/1"))
        assertTrue(OfflineCache.cacheable("tv/2"))
    }

    @Test fun apiTagAndForumPaths() = runBlocking {
        val seen = mutableListOf<String>()
        val api = DoubanApi(Files.createTempDirectory("qb12").toFile()) { url ->
            seen += url
            when {
                url.contains("/tag?") -> 200 to s("tag")
                url.contains("/forum_topics") -> 200 to s("forum_topics")
                else -> 404 to """{"msg":"no"}"""
            }
        }
        val tags = api.tag("movie", "喜剧", 0, "T")
        assertTrue(tags.items.isNotEmpty())
        val forum = api.forumTopics("movie", "1292052", 0)
        assertTrue(forum.items.isNotEmpty())
        assertTrue(seen.any { it.contains("movie/tag?") && it.contains("sort=T") })
        assertTrue(seen.any { it.contains("forum_topics") })
        assertEquals(2, api.networkCalls)
    }
}
