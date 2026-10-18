package com.tavi.douban.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    var themeMode by mutableIntStateOf(sp.getInt("theme", 0)); private set
    var dynamicColor by mutableStateOf(sp.getBoolean("dynamic", true)); private set
    /** 长评字号：0 小 / 1 中 / 2 大 */
    var reviewFontSize by mutableIntStateOf(sp.getInt("review_font", 1)); private set
    var groups by mutableStateOf(loadGroups()); private set
    var history by mutableStateOf(loadHistory()); private set
    var wantList by mutableStateOf(loadWant()); private set
    var savedSubjects by mutableStateOf(loadSaved("saved_subjects")); private set
    var savedReviews by mutableStateOf(loadSaved("saved_reviews")); private set
    var watched by mutableStateOf(loadWatched()); private set
    val stats = Stats(sp.getString("stats", null))
    /** 统计变化时自增，让统计页重组 */
    var statsVersion by mutableIntStateOf(0); private set

    fun setTheme(m: Int) { themeMode = m; sp.edit().putInt("theme", m).apply() }
    fun setDynamic(b: Boolean) { dynamicColor = b; sp.edit().putBoolean("dynamic", b).apply() }
    fun setReviewFont(v: Int) { reviewFontSize = v.coerceIn(0, 2); sp.edit().putInt("review_font", reviewFontSize).apply() }

    // —— 小组收藏 ——
    private fun loadGroups(): List<Group> {
        val raw = sp.getString("groups", null) ?: return listOf(Group("blabla", "豆瓣π组", null, 0, ""))
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Group(o.getString("id"), o.getString("name"), o.optString("avatar").ifBlank { null }, 0, "") } }
        }.getOrDefault(emptyList())
    }
    private fun saveGroups(l: List<Group>) {
        groups = l
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatar ?: "")) }
        sp.edit().putString("groups", a.toString()).apply()
    }
    fun isGroupSaved(id: String) = groups.any { it.id == id }
    fun toggleGroup(g: Group) = saveGroups(if (isGroupSaved(g.id)) groups.filterNot { it.id == g.id } else listOf(g) + groups)
    @Deprecated("use isGroupSaved", ReplaceWith("isGroupSaved(id)"))
    fun isSaved(id: String) = isGroupSaved(id)

    // —— 浏览历史 ——
    private fun loadHistory(): List<HistoryItem> {
        val raw = sp.getString("history", null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                HistoryItem(o.getString("kind"), o.getString("id"), o.optString("type"), o.getString("title"),
                    o.optString("cover").ifBlank { null }, o.optString("subtitle"), o.optLong("at", 0L))
            }
        }.getOrDefault(emptyList())
    }
    private fun persistHistory(l: List<HistoryItem>) {
        history = l
        val a = JSONArray()
        l.forEach {
            a.put(JSONObject().put("kind", it.kind).put("id", it.id).put("type", it.type).put("title", it.title)
                .put("cover", it.cover ?: "").put("subtitle", it.subtitle).put("at", it.at))
        }
        sp.edit().putString("history", a.toString()).apply()
    }
    fun addHistory(item: HistoryItem) {
        val rest = history.filterNot { it.kind == item.kind && it.id == item.id && it.type == item.type }
        persistHistory((listOf(item.copy(at = System.currentTimeMillis())) + rest).take(100))
    }
    fun clearHistory() = persistHistory(emptyList())

    // —— 搜索历史（1.1，纯本地）——
    var searchHistory by mutableStateOf(SearchHistory.decode(sp.getString("search_history", null))); private set
    private fun persistSearch(l: List<String>) { searchHistory = l; sp.edit().putString("search_history", SearchHistory.encode(l)).apply() }
    fun addSearch(q: String) = persistSearch(SearchHistory.add(searchHistory, q))
    fun removeSearch(q: String) = persistSearch(SearchHistory.remove(searchHistory, q))
    fun clearSearch() = persistSearch(emptyList())

    // —— 想看 ——
    private fun loadWant(): List<Subject> {
        val raw = sp.getString("want", null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Subject(o.getString("id"), o.getString("type"), o.getString("title"),
                    o.optString("cover").ifBlank { null },
                    o.optDouble("rating", 0.0).takeIf { !o.isNull("rating") && it > 0 },
                    o.optInt("ratingCount", 0), o.optString("subtitle"), o.optString("year"))
            }
        }.getOrDefault(emptyList())
    }
    private fun persistWant(l: List<Subject>) {
        wantList = l
        val a = JSONArray()
        l.forEach {
            a.put(JSONObject().put("id", it.id).put("type", it.type).put("title", it.title)
                .put("cover", it.cover ?: "").put("rating", it.rating ?: JSONObject.NULL)
                .put("ratingCount", it.ratingCount).put("subtitle", it.subtitle).put("year", it.year))
        }
        sp.edit().putString("want", a.toString()).apply()
    }
    fun isWanted(type: String, id: String) = wantList.any { it.type == type && it.id == id }
    /** 想看与看过互斥：加入想看会移出看过 */
    fun toggleWant(s: Subject) {
        if (isWanted(s.type, s.id)) persistWant(wantList.filterNot { it.type == s.type && it.id == s.id })
        else {
            if (isWatched(s.type, s.id)) persistWatched(watched.filterNot { it.subject.type == s.type && it.subject.id == s.id })
            persistWant(listOf(s) + wantList); record(Stats.WANT_ADD)
        }
    }
    fun clearWant() = persistWant(emptyList())

    // —— 收藏条目 / 长评 ——
    private fun loadSaved(key: String): List<SavedItem> {
        val raw = sp.getString(key, null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                SavedItem(o.getString("kind"), o.getString("id"), o.optString("type"), o.getString("title"),
                    o.optString("cover").ifBlank { null }, o.optString("subtitle"))
            }
        }.getOrDefault(emptyList())
    }
    private fun persistSaved(key: String, l: List<SavedItem>, setter: (List<SavedItem>) -> Unit) {
        setter(l)
        val a = JSONArray()
        l.forEach {
            a.put(JSONObject().put("kind", it.kind).put("id", it.id).put("type", it.type)
                .put("title", it.title).put("cover", it.cover ?: "").put("subtitle", it.subtitle))
        }
        sp.edit().putString(key, a.toString()).apply()
    }
    fun isSubjectSaved(type: String, id: String) = savedSubjects.any { it.type == type && it.id == id }
    fun toggleSubject(s: Subject) {
        val item = SavedItem("subject", s.id, s.type, s.title, s.cover, s.subtitle)
        persistSaved("saved_subjects",
            if (isSubjectSaved(s.type, s.id)) savedSubjects.filterNot { it.type == s.type && it.id == s.id }
            else listOf(item) + savedSubjects) { savedSubjects = it }
    }
    fun isReviewSaved(id: String) = savedReviews.any { it.id == id }
    fun toggleReview(r: ReviewBrief, cover: String? = null) {
        val item = SavedItem("review", r.id, "", r.title, cover, r.subjectTitle.ifBlank { r.user?.name ?: "" })
        persistSaved("saved_reviews",
            if (isReviewSaved(r.id)) savedReviews.filterNot { it.id == r.id }
            else listOf(item) + savedReviews) { savedReviews = it }
    }

    // —— 看过（本地） ——
    private fun loadWatched(): List<Watched> {
        val raw = sp.getString("watched", null) ?: return emptyList()
        return runCatching {
            val a = JSONArray(raw)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Watched(Subject(o.getString("id"), o.getString("type"), o.getString("title"),
                    o.optString("cover").ifBlank { null },
                    o.optDouble("rating", 0.0).takeIf { !o.isNull("rating") && it > 0 },
                    o.optInt("ratingCount", 0), o.optString("subtitle"), o.optString("year")),
                    o.optString("note"), o.optLong("at"))
            }
        }.getOrDefault(emptyList())
    }
    private fun persistWatched(l: List<Watched>) {
        watched = l
        val a = JSONArray()
        l.forEach { w -> val it = w.subject
            a.put(JSONObject().put("id", it.id).put("type", it.type).put("title", it.title)
                .put("cover", it.cover ?: "").put("rating", it.rating ?: JSONObject.NULL)
                .put("ratingCount", it.ratingCount).put("subtitle", it.subtitle).put("year", it.year)
                .put("note", w.note).put("at", w.at))
        }
        sp.edit().putString("watched", a.toString()).apply()
    }
    fun watchedOf(type: String, id: String) = watched.firstOrNull { it.subject.type == type && it.subject.id == id }
    fun isWatched(type: String, id: String) = watchedOf(type, id) != null
    /** 标记看过（或更新一句话短评）；会从想看里移出 */
    fun markWatched(s: Subject, note: String) {
        val old = watchedOf(s.type, s.id)
        if (isWanted(s.type, s.id)) persistWant(wantList.filterNot { it.type == s.type && it.id == s.id })
        val w = Watched(s, note.trim().take(140), old?.at ?: System.currentTimeMillis())
        persistWatched(listOf(w) + watched.filterNot { it.subject.type == s.type && it.subject.id == s.id })
        if (old == null) record(Stats.WATCHED_ADD)
    }
    fun unmarkWatched(type: String, id: String) = persistWatched(watched.filterNot { it.subject.type == type && it.subject.id == id })

    // —— 使用统计（纯本地） ——
    fun record(event: String) { runCatching { stats.record(event); sp.edit().putString("stats", stats.serialize()).apply(); statsVersion++ } }
    /** 一天只记一次的事件（打开、每日卡片展示） */
    fun recordOncePerDay(event: String) { runCatching { if (stats.countToday(event) == 0) record(event) } }
    fun clearStats() { stats.clear(); sp.edit().remove("stats").apply(); statsVersion++ }

    // —— 类型缓存（年度回顾用；打开过详情页的条目才有） ——
    private fun loadGenres(): Map<String, List<String>> = runCatching {
        val o = JSONObject(sp.getString("genres_cache", null) ?: "{}")
        o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } }
    }.getOrDefault(emptyMap())
    var genres by mutableStateOf(loadGenres()); private set
    fun cacheGenres(type: String, id: String, g: List<String>) {
        if (g.isEmpty()) return
        val k = "$type/$id"
        if (genres[k] == g) return
        genres = genres + (k to g)
        val o = JSONObject(); genres.forEach { (key, v) -> o.put(key, JSONArray(v)) }
        sp.edit().putString("genres_cache", o.toString()).apply()
    }


    // —— 剧集本地进度（只记看到第几集；无分集目录） ——
    private fun loadEpisodes(): Map<String, Int> = runCatching {
        val o = JSONObject(sp.getString("episode_progress", null) ?: "{}")
        o.keys().asSequence().associateWith { k -> o.getInt(k) }
    }.getOrDefault(emptyMap())
    var episodeProgress by mutableStateOf(loadEpisodes()); private set
    fun episodeOf(type: String, id: String): Int = episodeProgress["$type/$id"] ?: 0
    /** ep=0 表示清除进度 */
    fun setEpisode(type: String, id: String, ep: Int) {
        val k = "$type/$id"
        episodeProgress = if (ep <= 0) episodeProgress - k else episodeProgress + (k to ep)
        val o = JSONObject(); episodeProgress.forEach { (key, v) -> o.put(key, v) }
        sp.edit().putString("episode_progress", o.toString()).apply()
    }

    // —— 上映提醒 ——
    /** 默认关：用户在想看页或设置里主动开启（开启时才申请通知权限） */
    var releaseRemind by mutableStateOf(sp.getBoolean("release_remind", false)); private set
    fun updateReleaseRemind(b: Boolean) { releaseRemind = b; sp.edit().putBoolean("release_remind", b).apply() }
}
