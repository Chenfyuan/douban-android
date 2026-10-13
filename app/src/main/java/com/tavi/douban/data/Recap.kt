package com.tavi.douban.data

import java.time.Instant
import java.time.ZoneId

/** 年度观影回顾：只用本地「看过」记录，缺的维度直接省略 */
data class Recap(
    val year: Int,
    val total: Int,
    val byMonth: IntArray,                 // 12 个月
    val genres: List<Pair<String, Int>>,   // 降序；没有类型数据时为空
    val genreKnown: Int,                   // 有类型数据的条目数
    val ratings: List<Pair<String, Int>>,  // 豆瓣评分分段；没有评分时为空
    val avgRating: Double?,
    val notes: Int,                        // 写了一句话的条数
    val topRated: Subject?,
)

object RecapCalc {
    val RATING_BUCKETS = listOf("9 分以上", "8–9 分", "7–8 分", "6–7 分", "6 分以下")
    private fun bucket(r: Double) = when { r >= 9 -> 0; r >= 8 -> 1; r >= 7 -> 2; r >= 6 -> 3; else -> 4 }

    fun yearOf(at: Long, zone: ZoneId = ZoneId.systemDefault()) = Instant.ofEpochMilli(at).atZone(zone).year

    fun years(watched: List<Watched>, zone: ZoneId = ZoneId.systemDefault()) =
        watched.filter { it.at > 0 }.map { yearOf(it.at, zone) }.distinct().sortedDescending()

    /** 卡片副标题「2026 / 美国 / 剧情 惊悚 / 导演 / 演员」里的类型段，作为没打开过详情时的兜底 */
    fun genresFromSubtitle(sub: String): List<String> {
        val parts = sub.split(" / ").map { it.trim() }
        if (parts.size < 4 || !parts[0].matches(Regex("""\d{4}"""))) return emptyList()
        return parts[2].split(' ').filter { it.isNotBlank() }
    }

    fun compute(watched: List<Watched>, year: Int, genreCache: Map<String, List<String>>, zone: ZoneId = ZoneId.systemDefault()): Recap {
        val list = watched.filter { it.at > 0 && yearOf(it.at, zone) == year }
        val months = IntArray(12)
        list.forEach { months[Instant.ofEpochMilli(it.at).atZone(zone).monthValue - 1]++ }
        val g = HashMap<String, Int>(); var known = 0
        list.forEach { w ->
            val gs = genreCache["${w.subject.type}/${w.subject.id}"]?.takeIf { it.isNotEmpty() } ?: genresFromSubtitle(w.subject.subtitle)
            if (gs.isNotEmpty()) known++
            gs.forEach { g[it] = (g[it] ?: 0) + 1 }
        }
        val rated = list.mapNotNull { it.subject.rating }
        val rb = IntArray(5); rated.forEach { rb[bucket(it)]++ }
        return Recap(
            year, list.size, months,
            g.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value },
            known,
            if (rated.isEmpty()) emptyList() else RATING_BUCKETS.mapIndexed { i, n -> n to rb[i] },
            rated.takeIf { it.isNotEmpty() }?.average(),
            list.count { it.note.isNotBlank() },
            list.filter { it.subject.rating != null }.maxByOrNull { it.subject.rating!! }?.subject,
        )
    }
}
