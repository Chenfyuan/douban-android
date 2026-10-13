package com.tavi.douban

import com.tavi.douban.data.*
import com.tavi.douban.ui.Navigator
import com.tavi.douban.ui.Route
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class V3Test {
    private fun s(name: String) = javaClass.getResource("/samples/$name.json")!!.readText()

    @Test fun doulists() {
        val p = Parser.doulists(s("doulists"))
        assertTrue(p.items.isNotEmpty()); assertTrue(p.total > 0)
        assertEquals("240962", p.items.first().id); assertTrue(p.items.first().itemsCount > 0)
    }

    @Test fun doulistItems() {
        val p = Parser.doulistItems(s("doulist_items"))
        assertTrue(p.items.isNotEmpty())
        assertEquals("1292052", p.items.first().subject.id) // target_id 而不是豆列条目 id
        assertEquals("肖申克的救赎", p.items.first().subject.title)
    }

    @Test fun top250() {
        val p = Parser.collection(s("top250")); assertEquals(250, p.total); assertEquals("1292052", p.items.first().id)
    }

    @Test fun deepLinks() {
        fun r(u: String) = Navigator.routeFor(u)
        assertEquals(Route.SubjectR("movie", "1292052"), r("https://movie.douban.com/subject/1292052/"))
        assertEquals(Route.SubjectR("book", "1084336"), r("https://book.douban.com/subject/1084336/?from=x"))
        assertEquals(Route.SubjectR("tv", "26794435"), r("https://m.douban.com/tv/subject/26794435/"))
        assertEquals(Route.SubjectR("movie", "1292052"), r("https://m.douban.com/movie/subject/1292052/"))
        assertEquals(Route.SubjectR("book", "1084336"), r("https://m.douban.com/book/subject/1084336/"))
        assertEquals(Route.TopicR("502276506"), r("https://www.douban.com/group/topic/502276506/?_i=1"))
        assertEquals(Route.TopicR("502276506"), r("https://m.douban.com/group/topic/502276506/"))
        assertEquals(Route.GroupR("blabla"), r("https://www.douban.com/group/blabla/"))
        assertEquals(Route.DoulistR("240962"), r("https://www.douban.com/doulist/240962/"))
        assertEquals(Route.DoulistR("240962"), r("https://m.douban.com/doulist/240962/"))
        assertEquals(Route.ReviewR("123"), r("https://movie.douban.com/review/123/"))
        assertNull(r("https://www.douban.com/"))
        val shared = "【肖申克的救赎】豆瓣评分9.7 https://m.douban.com/movie/subject/1292052/?dt_dapp=1 快来看"
        assertEquals("https://m.douban.com/movie/subject/1292052/?dt_dapp=1", Navigator.extractDoubanUrl(shared))
        assertNull(Navigator.extractDoubanUrl("没有链接"))
    }

    @Test fun stats() {
        var day = LocalDate.of(2026, 10, 1)
        val st = Stats(null) { day }
        st.record(Stats.OPEN); st.record(Stats.DAILY_CLICK); st.record(Stats.DAILY_CLICK)
        day = day.plusDays(3); st.record(Stats.OPEN)
        assertEquals(2, st.days7(Stats.OPEN)); assertEquals(2, st.count7(Stats.DAILY_CLICK))
        day = day.plusDays(5) // 10-09：10-01 已出 7 天窗口
        assertEquals(1, st.days7(Stats.OPEN)); assertEquals(0, st.count7(Stats.DAILY_CLICK))
        val back = Stats(st.serialize()) { day }
        assertEquals(1, back.days7(Stats.OPEN))
        back.clear(); assertEquals(0, back.days7(Stats.OPEN))
    }

    @Test fun dailyPick() {
        val a = Subject("1", "movie", "A", null, null); val b = Subject("2", "movie", "B", null, null)
        val d = LocalDate.of(2026, 10, 13)
        assertEquals(DailyPick.pick(listOf(a, b), emptyList(), d), DailyPick.pick(listOf(a, b), emptyList(), d))
        assertNotEquals(DailyPick.pick(listOf(a, b), emptyList(), d)!!.first, DailyPick.pick(listOf(a, b), emptyList(), d.plusDays(1))!!.first)
        assertEquals(false, DailyPick.pick(emptyList(), listOf(a), d)!!.second)
        assertNull(DailyPick.pick(emptyList(), emptyList(), d))
    }
}
