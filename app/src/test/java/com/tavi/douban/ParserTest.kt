package com.tavi.douban

import com.tavi.douban.data.DoubanApi
import com.tavi.douban.data.Parser
import com.tavi.douban.data.RateLimiter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** 用实测保存的 m.douban.com/rexxar JSON 样例验证解析 */
class ParserTest {
    private fun s(name: String) = javaClass.getResource("/samples/$name.json")!!.readText()

    @Test fun hotCollections() {
        val m = Parser.collection(s("movie_hot"))
        assertTrue(m.items.isNotEmpty()); assertTrue(m.items.all { it.id.isNotBlank() && it.title.isNotBlank() })
        val tv = Parser.collection(s("tv_hot")); assertEquals("tv", tv.items.first().type); assertTrue(tv.hasMore)
        val b = Parser.collection(s("book_hot")); assertEquals("活着", b.items.first().title); assertEquals("book", b.items.first().type)
    }

    @Test fun movieDetail() {
        val d = Parser.subjectDetail(s("movie"))
        assertEquals("肖申克的救赎", d.base.title); assertEquals(9.7, d.base.rating!!, 0.01)
        assertEquals("The Shawshank Redemption", d.originalTitle); assertTrue(d.intro.length > 50)
        assertTrue(d.base.ratingCount > 1_000_000)
    }

    @Test fun bookAndTvDetail() {
        val b = Parser.subjectDetail(s("book")); assertEquals("小王子", b.base.title); assertTrue(b.authorIntro.isNotBlank())
        val t = Parser.subjectDetail(s("tv")); assertEquals("tv", t.base.type)
    }

    @Test fun credits() {
        val c = Parser.credits(s("credits"))
        assertTrue(c.size >= 8)
        assertEquals("导演", c.first().category); assertEquals("1047973", c.first().id)
        assertTrue(c.any { it.category == "演员" && it.avatar != null })
    }

    @Test fun celebrityWorksPhotos() {
        val c = Parser.celebrity(s("cel"), "1054521")
        assertEquals("蒂姆·罗宾斯", c.name); assertEquals("1054521", c.id); assertTrue(c.info.any { it.first == "出生日期" })
        val w = Parser.works(s("celworks")); assertTrue(w.total > 100); assertEquals("肖申克的救赎", w.items.first().subject.title)
        assertTrue(w.items.first().roles.first().contains("安迪"))
        val p = Parser.photos(s("celphotos")); assertTrue(p.items.isNotEmpty()); assertTrue(p.items.all { it.large.startsWith("https://") })
    }

    @Test fun subjectPhotos() {
        val p = Parser.photos(s("bphotos")); assertEquals(942, p.total)
        assertEquals(1168, p.items.first().width); assertEquals(1600, p.items.first().height)
    }

    @Test fun search() {
        val m = Parser.searchSubjects(s("search3")); assertEquals("1292052", m.items.first().id); assertEquals("movie", m.items.first().type)
        val b = Parser.searchSubjects(s("search_book")); assertTrue(b.items.all { it.type == "book" }); assertTrue(b.items.isNotEmpty())
        val g = Parser.searchGroups(s("search_group")); assertTrue(g.items.isNotEmpty()); assertTrue(g.items.first().name.isNotBlank())
    }

    @Test fun reviews() {
        val l = Parser.reviews(s("mreviews")); assertEquals(14990, l.total); assertEquals("1000369", l.items.first().id)
        assertTrue(Parser.reviews(s("tvreviews")).items.isNotEmpty())
        assertTrue(Parser.reviews(s("breviews")).items.isNotEmpty())
        val r = Parser.review(s("review"))
        assertEquals("十年·肖申克的救赎", r.brief.title)
        assertTrue(r.html.length > r.brief.abstract.length)
        assertNotNull(r.photos["img_682261"])
    }

    @Test fun groupTopicComments() {
        val g = Parser.groupInfo(s("group")); assertEquals("豆瓣π组", g.name); assertTrue(g.memberCount > 0)
        val t = Parser.topics(s("gtopics")); assertTrue(t.items.isNotEmpty()); assertTrue(t.hasMore); assertEquals(10, t.next)
        val d = Parser.topicDetail(s("topic")); assertEquals("502375641", d.topic.id); assertTrue(d.photos.isNotEmpty())
        assertFalse(d.url.contains("?"))
        val c = Parser.comments(s("tcomments")); assertEquals(53, c.page.total); assertEquals("看好他拉个大的", c.page.items.first().text)
    }

    @Test fun errorMessages() {
        assertTrue(DoubanApi.messageFor(403, s("search")).contains("登录"))
        assertTrue(DoubanApi.messageFor(400, null).contains("400"))
        assertTrue(DoubanApi.messageFor(403, null).contains("403"))
        assertTrue(DoubanApi.messageFor(429, null).contains("429"))
        assertEquals("内容不存在或已被删除", DoubanApi.messageFor(404, """{"msg":"traversal_error","code":404}"""))
    }

    @Test fun rateLimiterSpacesRequests() = runBlocking {
        val l = RateLimiter(200)
        val t0 = System.currentTimeMillis()
        repeat(4) { l.acquire() }
        assertTrue(System.currentTimeMillis() - t0 >= 600)
    }

    @Test fun interestsAndRecs() {
        val page = Parser.interests(s("interests"))
        assertTrue(page.total > 1000)
        assertTrue(page.items.first().comment.isNotBlank())
        assertEquals(4, page.items.first().rating)
        assertEquals("文泽尔", page.items.first().user!!.name)
        val recs = Parser.recommendations(s("recommendations"))
        assertTrue(recs.isNotEmpty())
        assertEquals("阿甘正传", recs.first().title)
        assertEquals("movie", recs.first().type)
    }

}
