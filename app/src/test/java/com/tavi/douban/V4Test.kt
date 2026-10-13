package com.tavi.douban

import com.tavi.douban.data.RecapCalc
import com.tavi.douban.data.ReleaseDates
import com.tavi.douban.data.Subject
import com.tavi.douban.data.Watched
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class V4Test {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun inferSameYearUpcoming() = assertEquals(d("2026-10-16"), ReleaseDates.inferDate("10.16", d("2026-10-13")))
    @Test fun inferPastThisYear() {
        val r = ReleaseDates.inferDate("07.10", d("2026-10-13"))!!
        assertEquals(d("2026-07-10"), r)
        assertFalse(ReleaseDates.shouldRemind(r, d("2026-10-13")))
    }
    @Test fun inferCrossYearDecemberSeesJanuary() {
        val r = ReleaseDates.inferDate("01.05", d("2026-12-20"))!!
        assertEquals(d("2027-01-05"), r)
        assertFalse(ReleaseDates.shouldRemind(r, d("2026-12-20")))
        assertTrue(ReleaseDates.shouldRemind(r, d("2027-01-03")))
        assertEquals(d("2027-01-05"), ReleaseDates.inferDate("01.05", d("2026-12-31")))
    }
    @Test fun inferCrossYearJanuarySeesDecember() = assertEquals(d("2026-12-28"), ReleaseDates.inferDate("12.28", d("2027-01-02")))
    @Test fun inferLeapDayAndGarbage() {
        assertEquals(d("2028-02-29"), ReleaseDates.inferDate("02.29", d("2027-12-01")))
        assertNull(ReleaseDates.inferDate("待定", d("2026-10-13")))
        assertNull(ReleaseDates.inferDate("13.40", d("2026-10-13")))
    }
    @Test fun remindWindow() {
        val t = d("2026-10-13")
        assertTrue(ReleaseDates.shouldRemind(t, t))
        assertTrue(ReleaseDates.shouldRemind(d("2026-10-16"), t))
        assertFalse(ReleaseDates.shouldRemind(d("2026-10-17"), t))
        assertFalse(ReleaseDates.shouldRemind(d("2026-10-12"), t))
        assertEquals("1@2026-10-16", ReleaseDates.remindKey("1", d("2026-10-16")))
    }
    @Test fun fullDateAndSoonParse() {
        assertEquals("2026-10-16", ReleaseDates.fullDate("2026-10-16(中国大陆)"))
        assertNull(ReleaseDates.fullDate("2026"))
        val m = ReleaseDates.parseSoon("""{"subject_collection_items":[{"id":"1","release_date":"10.16"},{"id":"2","release_date":""}]}""")
        assertEquals(mapOf("1" to "10.16"), m)
        assertTrue(ReleaseDates.parseSoon("not json").isEmpty())
    }
    @Test fun recap() {
        val z = ZoneId.of("Asia/Singapore")
        fun at(s: String) = LocalDate.parse(s).atStartOfDay(z).toInstant().toEpochMilli() + 3600_000
        val w = listOf(
            Watched(Subject("1", "movie", "A", null, 9.2, 0, "2026 / 美国 / 剧情 惊悚 / x / y"), "好", at("2026-01-10")),
            Watched(Subject("2", "movie", "B", null, 7.5), "", at("2026-01-20")),
            Watched(Subject("3", "movie", "C", null, null), "", at("2026-03-01")),
            Watched(Subject("4", "movie", "D", null, 8.0), "", at("2025-12-31")),
        )
        assertEquals(listOf(2026, 2025), RecapCalc.years(w, z))
        val r = RecapCalc.compute(w, 2026, mapOf("movie/2" to listOf("剧情")), z)
        assertEquals(3, r.total); assertEquals(2, r.byMonth[0]); assertEquals(1, r.byMonth[2])
        assertEquals("剧情" to 2, r.genres.first()); assertEquals(2, r.genreKnown)
        assertEquals(1, r.ratings[0].second); assertEquals(1, r.ratings[2].second)
        assertEquals("A", r.topRated?.title); assertEquals(1, r.notes)
        val empty = RecapCalc.compute(emptyList(), 2026, emptyMap(), z)
        assertEquals(0, empty.total); assertTrue(empty.ratings.isEmpty()); assertNull(empty.avgRating)
    }
}
