package com.tavi.douban.data

import org.json.JSONObject
import java.time.LocalDate

/**
 * 纯本地使用统计：事件 -> (日期 -> 次数)。只存在 SharedPreferences，不上传、不发任何网络请求。
 * 只保留最近 30 天，界面展示最近 7 天。
 */
class Stats(raw: String?, private val today: () -> LocalDate = LocalDate::now) {
    companion object {
        const val OPEN = "open"
        const val DAILY_SHOWN = "daily_shown"
        const val DAILY_CLICK = "daily_click"
        const val RELEASE_NOTIFY = "release_notify"
        const val DEEPLINK = "deeplink"
        const val WANT_ADD = "want_add"
        const val WATCHED_ADD = "watched_add"
    }
    private val data = HashMap<String, HashMap<String, Int>>()

    init {
        runCatching {
            val o = JSONObject(raw ?: "{}")
            o.keys().forEach { ev ->
                val m = HashMap<String, Int>()
                val d = o.getJSONObject(ev); d.keys().forEach { m[it] = d.getInt(it) }
                data[ev] = m
            }
        }
    }

    fun record(event: String) {
        val m = data.getOrPut(event) { HashMap() }
        val k = today().toString()
        m[k] = (m[k] ?: 0) + 1
        val cutoff = today().minusDays(30).toString()
        m.keys.removeAll { it < cutoff }
    }

    private fun last7() = (0L until 7L).map { today().minusDays(it).toString() }.toSet()
    /** 最近 7 天（含今天）该事件总次数 */
    fun count7(event: String) = data[event]?.filterKeys { it in last7() }?.values?.sum() ?: 0
    /** 最近 7 天有该事件的天数 */
    fun days7(event: String) = data[event]?.keys?.count { it in last7() } ?: 0
    fun countToday(event: String) = data[event]?.get(today().toString()) ?: 0
    fun clear() = data.clear()

    fun serialize(): String {
        val o = JSONObject()
        data.forEach { (ev, m) -> o.put(ev, JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }) }
        return o.toString()
    }
}

/** 每日一部：按日期在候选里稳定地选一部（同一天不变，第二天换一部） */
object DailyPick {
    fun pick(want: List<Subject>, hot: List<Subject>, day: LocalDate = LocalDate.now()): Pair<Subject, Boolean>? {
        val n = day.toEpochDay()
        if (want.isNotEmpty()) return want[Math.floorMod(n, want.size.toLong()).toInt()] to true
        if (hot.isNotEmpty()) return hot[Math.floorMod(n, minOf(hot.size, 20).toLong()).toInt()] to false
        return null
    }
}
