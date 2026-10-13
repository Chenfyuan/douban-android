package com.tavi.douban.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 上映日期相关的纯逻辑（便于单测） */
object ReleaseDates {
    /** 「即将上映」列表里的日期只有「月.日」（如 10.16）。补上年份：离今天最近的那一年。 */
    fun inferDate(monthDay: String, today: LocalDate): LocalDate? {
        val m = Regex("""^\s*(\d{1,2})\.(\d{1,2})\s*$""").find(monthDay) ?: return null
        val month = m.groupValues[1].toInt(); val day = m.groupValues[2].toInt()
        val cands = listOf(today.year - 1, today.year, today.year + 1).mapNotNull { y ->
            runCatching { LocalDate.of(y, month, day) }.getOrNull()
        }
        return cands.minByOrNull { Math.abs(ChronoUnit.DAYS.between(today, it)) }
    }

    /** 从「2026-10-16」「2026-10-16(中国大陆)」等文本里取完整日期；只有年或年月时返回 null */
    fun fullDate(text: String?): String? {
        val m = Regex("""(\d{4})-(\d{2})-(\d{2})""").find(text ?: return null) ?: return null
        return runCatching { LocalDate.parse(m.value).toString() }.getOrNull()
    }

    /** 是否该提醒：上映日在 [今天, 今天 + daysAhead] 之内；已过的不提醒 */
    fun shouldRemind(release: LocalDate, today: LocalDate, daysAhead: Long = 3): Boolean =
        !release.isBefore(today) && !release.isAfter(today.plusDays(daysAhead))

    fun remindKey(id: String, release: LocalDate) = "$id@$release"

    /** 解析 movie_soon 列表：id -> 「月.日」 */
    fun parseSoon(json: String): Map<String, String> = runCatching {
        val a = JSONObject(json).optJSONArray("subject_collection_items") ?: return emptyMap()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id"); val d = o.optString("release_date")
            if (id.isBlank() || d.isBlank()) null else id to d
        }.toMap()
    }.getOrDefault(emptyMap())
}
