package com.tavi.douban.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class ImportResult(
    val want: Int,
    val watched: Int,
    val savedSubjects: Int,
    val savedReviews: Int,
    val groups: Int,
    val history: Int,
    val episodes: Int,
)

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    /** 检测到损坏并已保留原始备份的键名集合，避免静默覆盖用户数据 */
    var corruptedKeys by mutableStateOf<Set<String>>(emptySet()); private set
    val hasCorruptedData: Boolean get() = corruptedKeys.isNotEmpty()

    private fun <T> safeLoad(key: String, default: T, parse: (String) -> T): T {
        val raw = sp.getString(key, null) ?: return default
        return try {
            parse(raw)
        } catch (_: Exception) {
            val backupKey = "${key}_corrupted_backup"
            if (sp.getString(backupKey, null) != raw) {
                sp.edit().putString(backupKey, raw).apply()
            }
            corruptedKeys = corruptedKeys + key
            default
        }
    }

    fun getCorruptedBackup(key: String): String? = sp.getString("${key}_corrupted_backup", null)

    private fun safeWrite(key: String, json: String, isEmpty: Boolean, explicitClear: Boolean = false) {
        if (key in corruptedKeys && isEmpty && !explicitClear) return
        if (key in corruptedKeys && (!isEmpty || explicitClear)) {
            corruptedKeys = corruptedKeys - key
        }
        sp.edit().putString(key, json).apply()
    }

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
    private fun loadGroups(): List<Group> = safeLoad("groups", listOf(Group("blabla", "豆瓣π组", null, 0, ""))) { raw ->
        val a = JSONArray(raw)
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Group(o.getString("id"), o.getString("name"), o.optString("avatar").ifBlank { null }, 0, "") } }
    }
    private fun saveGroups(l: List<Group>, explicitClear: Boolean = false) {
        groups = l
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatar ?: "")) }
        safeWrite("groups", a.toString(), l.isEmpty(), explicitClear)
    }
    fun isGroupSaved(id: String) = groups.any { it.id == id }
    fun toggleGroup(g: Group) = saveGroups(if (isGroupSaved(g.id)) groups.filterNot { it.id == g.id } else listOf(g) + groups)
    fun removeGroup(id: String): Group? {
        val old = groups.firstOrNull { it.id == id } ?: return null
        saveGroups(groups.filterNot { it.id == id }, explicitClear = true)
        return old
    }
    fun restoreGroup(g: Group) {
        if (!isGroupSaved(g.id)) saveGroups(listOf(g) + groups)
    }
    @Deprecated("use isGroupSaved", ReplaceWith("isGroupSaved(id)"))
    fun isSaved(id: String) = isGroupSaved(id)

    // —— 浏览历史 ——
    private fun loadHistory(): List<HistoryItem> = safeLoad("history", emptyList()) { raw ->
        val a = JSONArray(raw)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            HistoryItem(o.getString("kind"), o.getString("id"), o.optString("type"), o.getString("title"),
                o.optString("cover").ifBlank { null }, o.optString("subtitle"), o.optLong("at", 0L))
        }
    }
    private fun persistHistory(l: List<HistoryItem>, explicitClear: Boolean = false) {
        history = l
        val a = JSONArray()
        l.forEach {
            a.put(JSONObject().put("kind", it.kind).put("id", it.id).put("type", it.type).put("title", it.title)
                .put("cover", it.cover ?: "").put("subtitle", it.subtitle).put("at", it.at))
        }
        safeWrite("history", a.toString(), l.isEmpty(), explicitClear)
    }
    fun addHistory(item: HistoryItem) {
        val rest = history.filterNot { it.kind == item.kind && it.id == item.id && it.type == item.type }
        persistHistory((listOf(item.copy(at = System.currentTimeMillis())) + rest).take(100))
    }
    fun removeHistory(item: HistoryItem): HistoryItem? {
        if (history.none { it == item }) return null
        persistHistory(history.filterNot { it == item }, explicitClear = true)
        return item
    }
    fun restoreHistory(items: List<HistoryItem>) = persistHistory(items)
    fun clearHistory(): List<HistoryItem> {
        val prev = history
        persistHistory(emptyList(), explicitClear = true)
        return prev
    }

    // —— 搜索历史（1.1，纯本地）——
    var searchHistory by mutableStateOf(safeLoad("search_history", emptyList()) { raw ->
        val a = JSONArray(raw); (0 until a.length()).map { a.getString(it) }
    }); private set
    private fun persistSearch(l: List<String>, explicitClear: Boolean = false) {
        searchHistory = l
        safeWrite("search_history", SearchHistory.encode(l), l.isEmpty(), explicitClear)
    }
    fun addSearch(q: String) = persistSearch(SearchHistory.add(searchHistory, q))
    fun removeSearch(q: String) = persistSearch(SearchHistory.remove(searchHistory, q), explicitClear = true)
    fun clearSearch() = persistSearch(emptyList(), explicitClear = true)

    // —— 想看 ——
    private fun loadWant(): List<Subject> = safeLoad("want", emptyList()) { raw ->
        val a = JSONArray(raw)
        (0 until a.length()).map { i -> parseSubject(a.getJSONObject(i)) }
    }
    private fun parseSubject(o: JSONObject) = Subject(
        o.getString("id"), o.getString("type"), o.getString("title"),
        o.optString("cover").ifBlank { null },
        o.optDouble("rating", 0.0).takeIf { !o.isNull("rating") && it > 0 },
        o.optInt("ratingCount", 0), o.optString("subtitle"), o.optString("year")
    )
    private fun subjectToJson(it: Subject) = JSONObject()
        .put("id", it.id).put("type", it.type).put("title", it.title)
        .put("cover", it.cover ?: "").put("rating", it.rating ?: JSONObject.NULL)
        .put("ratingCount", it.ratingCount).put("subtitle", it.subtitle).put("year", it.year)

    private fun persistWant(l: List<Subject>, explicitClear: Boolean = false) {
        wantList = l
        val a = JSONArray()
        l.forEach { a.put(subjectToJson(it)) }
        safeWrite("want", a.toString(), l.isEmpty(), explicitClear)
    }
    fun isWanted(type: String, id: String) = wantList.any { it.type == type && it.id == id }
    /** 想看与看过互斥：加入想看会移出看过，并返回被移除的看过记录以便撤销 */
    fun toggleWant(s: Subject): Watched? {
        return if (isWanted(s.type, s.id)) {
            persistWant(wantList.filterNot { it.type == s.type && it.id == s.id }, explicitClear = true)
            null
        } else {
            val prevWatched = watchedOf(s.type, s.id)
            if (prevWatched != null) persistWatched(watched.filterNot { it.subject.type == s.type && it.subject.id == s.id }, explicitClear = true)
            persistWant(listOf(s) + wantList)
            record(Stats.WANT_ADD)
            prevWatched
        }
    }
    fun removeWant(type: String, id: String): Subject? {
        val old = wantList.firstOrNull { it.type == type && it.id == id } ?: return null
        persistWant(wantList.filterNot { it.type == type && it.id == id }, explicitClear = true)
        return old
    }
    fun restoreWant(s: Subject) {
        if (!isWanted(s.type, s.id)) persistWant(listOf(s) + wantList)
    }
    fun clearWant() = persistWant(emptyList(), explicitClear = true)

    // —— 收藏条目 / 长评 ——
    private fun loadSaved(key: String): List<SavedItem> = safeLoad(key, emptyList()) { raw ->
        val a = JSONArray(raw)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            SavedItem(
                o.getString("kind"), o.getString("id"), o.optString("type"), o.getString("title"),
                o.optString("cover").ifBlank { null }, o.optString("subtitle"),
                o.optDouble("rating", 0.0).takeIf { !o.isNull("rating") && it > 0 },
                o.optInt("ratingCount", 0),
            )
        }
    }
    private fun persistSaved(key: String, l: List<SavedItem>, explicitClear: Boolean = false, setter: (List<SavedItem>) -> Unit) {
        setter(l)
        val a = JSONArray()
        l.forEach {
            a.put(JSONObject().put("kind", it.kind).put("id", it.id).put("type", it.type)
                .put("title", it.title).put("cover", it.cover ?: "").put("subtitle", it.subtitle)
                .put("rating", it.rating ?: JSONObject.NULL).put("ratingCount", it.ratingCount))
        }
        safeWrite(key, a.toString(), l.isEmpty(), explicitClear)
    }
    fun isSubjectSaved(type: String, id: String) = savedSubjects.any { it.type == type && it.id == id }
    fun toggleSubject(s: Subject) {
        val item = SavedItem("subject", s.id, s.type, s.title, s.cover, s.subtitle, s.rating, s.ratingCount)
        persistSaved(
            "saved_subjects",
            if (isSubjectSaved(s.type, s.id)) savedSubjects.filterNot { it.type == s.type && it.id == s.id }
            else listOf(item) + savedSubjects,
            explicitClear = true,
        ) { savedSubjects = it }
    }
    fun removeSavedSubject(type: String, id: String): SavedItem? {
        val old = savedSubjects.firstOrNull { it.type == type && it.id == id } ?: return null
        persistSaved("saved_subjects", savedSubjects.filterNot { it.type == type && it.id == id }, explicitClear = true) { savedSubjects = it }
        return old
    }
    fun restoreSavedSubject(item: SavedItem) {
        if (!isSubjectSaved(item.type, item.id)) {
            persistSaved("saved_subjects", listOf(item) + savedSubjects) { savedSubjects = it }
        }
    }
    fun isReviewSaved(id: String) = savedReviews.any { it.id == id }
    fun toggleReview(r: ReviewBrief, cover: String? = null) {
        val item = SavedItem("review", r.id, "", r.title, cover, r.subjectTitle.ifBlank { r.user?.name ?: "" })
        persistSaved(
            "saved_reviews",
            if (isReviewSaved(r.id)) savedReviews.filterNot { it.id == r.id }
            else listOf(item) + savedReviews,
            explicitClear = true,
        ) { savedReviews = it }
    }
    fun removeSavedReview(id: String): SavedItem? {
        val old = savedReviews.firstOrNull { it.id == id } ?: return null
        persistSaved("saved_reviews", savedReviews.filterNot { it.id == id }, explicitClear = true) { savedReviews = it }
        return old
    }
    fun restoreSavedReview(item: SavedItem) {
        if (!isReviewSaved(item.id)) {
            persistSaved("saved_reviews", listOf(item) + savedReviews) { savedReviews = it }
        }
    }

    // —— 看过（本地） ——
    private fun loadWatched(): List<Watched> = safeLoad("watched", emptyList()) { raw ->
        val a = JSONArray(raw)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Watched(parseSubject(o), o.optString("note"), o.optLong("at"))
        }
    }
    private fun persistWatched(l: List<Watched>, explicitClear: Boolean = false) {
        watched = l
        val a = JSONArray()
        l.forEach { w ->
            a.put(subjectToJson(w.subject).put("note", w.note).put("at", w.at))
        }
        safeWrite("watched", a.toString(), l.isEmpty(), explicitClear)
    }
    fun watchedOf(type: String, id: String) = watched.firstOrNull { it.subject.type == type && it.subject.id == id }
    fun isWatched(type: String, id: String) = watchedOf(type, id) != null
    /** 标记看过（或更新一句话短评）；会从想看里移出 */
    fun markWatched(s: Subject, note: String) {
        val old = watchedOf(s.type, s.id)
        if (isWanted(s.type, s.id)) persistWant(wantList.filterNot { it.type == s.type && it.id == s.id }, explicitClear = true)
        val w = Watched(s, note.trim().take(140), old?.at ?: System.currentTimeMillis())
        persistWatched(listOf(w) + watched.filterNot { it.subject.type == s.type && it.subject.id == s.id })
        if (old == null) record(Stats.WATCHED_ADD)
    }
    fun unmarkWatched(type: String, id: String): Watched? {
        val old = watchedOf(type, id) ?: return null
        persistWatched(watched.filterNot { it.subject.type == type && it.subject.id == id }, explicitClear = true)
        return old
    }
    fun restoreWatched(w: Watched) {
        if (isWanted(w.subject.type, w.subject.id)) {
            persistWant(wantList.filterNot { it.type == w.subject.type && it.id == w.subject.id }, explicitClear = true)
        }
        persistWatched(listOf(w) + watched.filterNot { it.subject.type == w.subject.type && it.subject.id == w.subject.id })
    }

    // —— 使用统计（纯本地） ——
    fun record(event: String) { runCatching { stats.record(event); sp.edit().putString("stats", stats.serialize()).apply(); statsVersion++ } }
    /** 一天只记一次的事件（打开、每日卡片展示） */
    fun recordOncePerDay(event: String) { runCatching { if (stats.countToday(event) == 0) record(event) } }
    fun clearStats() { stats.clear(); sp.edit().remove("stats").apply(); statsVersion++ }

    // —— 类型缓存（年度回顾用；打开过详情页的条目才有） ——
    private fun loadGenres(): Map<String, List<String>> = safeLoad("genres_cache", emptyMap()) { raw ->
        val o = JSONObject(raw)
        o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } }
    }
    var genres by mutableStateOf(loadGenres()); private set
    fun cacheGenres(type: String, id: String, g: List<String>) {
        if (g.isEmpty()) return
        val k = "$type/$id"
        if (genres[k] == g) return
        genres = genres + (k to g)
        val o = JSONObject(); genres.forEach { (key, v) -> o.put(key, JSONArray(v)) }
        safeWrite("genres_cache", o.toString(), genres.isEmpty())
    }

    // —— 剧集本地进度（只记看到第几集；无分集目录） ——
    private fun loadEpisodes(): Map<String, Int> = safeLoad("episode_progress", emptyMap()) { raw ->
        val o = JSONObject(raw)
        o.keys().asSequence().associateWith { k -> o.getInt(k) }
    }
    var episodeProgress by mutableStateOf(loadEpisodes()); private set
    fun episodeOf(type: String, id: String): Int = episodeProgress["$type/$id"] ?: 0
    /** ep=0 表示清除进度 */
    fun setEpisode(type: String, id: String, ep: Int) {
        val k = "$type/$id"
        episodeProgress = if (ep <= 0) episodeProgress - k else episodeProgress + (k to ep)
        val o = JSONObject(); episodeProgress.forEach { (key, v) -> o.put(key, v) }
        safeWrite("episode_progress", o.toString(), episodeProgress.isEmpty(), explicitClear = true)
    }

    // —— 上映提醒 ——
    /** 默认关：用户在想看页或设置里主动开启（开启时才申请通知权限） */
    var releaseRemind by mutableStateOf(sp.getBoolean("release_remind", false)); private set
    fun updateReleaseRemind(b: Boolean) { releaseRemind = b; sp.edit().putBoolean("release_remind", b).apply() }

    // —— 本地数据 JSON 导出 / 导入 ——
    fun exportJson(): String {
        val data = JSONObject()
        data.put("want", JSONArray().apply { wantList.forEach { put(subjectToJson(it)) } })
        data.put("watched", JSONArray().apply { watched.forEach { put(subjectToJson(it.subject).put("note", it.note).put("at", it.at)) } })
        data.put("saved_subjects", JSONArray().apply {
            savedSubjects.forEach {
                put(JSONObject().put("kind", it.kind).put("id", it.id).put("type", it.type)
                    .put("title", it.title).put("cover", it.cover ?: "").put("subtitle", it.subtitle)
                    .put("rating", it.rating ?: JSONObject.NULL).put("ratingCount", it.ratingCount))
            }
        })
        data.put("saved_reviews", JSONArray().apply {
            savedReviews.forEach {
                put(JSONObject().put("kind", it.kind).put("id", it.id).put("type", it.type)
                    .put("title", it.title).put("cover", it.cover ?: "").put("subtitle", it.subtitle))
            }
        })
        data.put("groups", JSONArray().apply {
            groups.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatar ?: "")) }
        })
        data.put("history", JSONArray().apply {
            history.forEach {
                put(JSONObject().put("kind", it.kind).put("id", it.id).put("type", it.type).put("title", it.title)
                    .put("cover", it.cover ?: "").put("subtitle", it.subtitle).put("at", it.at))
            }
        })
        data.put("search_history", JSONArray(searchHistory))
        data.put("episode_progress", JSONObject().apply { episodeProgress.forEach { (k, v) -> put(k, v) } })
        data.put("genres_cache", JSONObject().apply { genres.forEach { (k, v) -> put(k, JSONArray(v)) } })
        data.put("settings", JSONObject()
            .put("theme", themeMode)
            .put("dynamic", dynamicColor)
            .put("review_font", reviewFontSize)
            .put("release_remind", releaseRemind))
        return JSONObject()
            .put("app", "qingban")
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("data", data)
            .toString(2)
    }

    /** 导入 JSON 备份（校验通过后合并写入，避免误覆盖） */
    fun importJson(raw: String): ImportResult {
        val root = JSONObject(raw)
        val data = root.optJSONObject("data") ?: throw IllegalArgumentException("备份文件格式不正确：缺少 data 字段")

        val impWant = data.optJSONArray("want")?.let { a ->
            (0 until a.length()).map { parseSubject(a.getJSONObject(it)) }
        } ?: emptyList()
        val impWatched = data.optJSONArray("watched")?.let { a ->
            (0 until a.length()).map { i -> val o = a.getJSONObject(i); Watched(parseSubject(o), o.optString("note"), o.optLong("at")) }
        } ?: emptyList()
        val impSavedSub = data.optJSONArray("saved_subjects")?.let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                SavedItem(
                    o.optString("kind", "subject"), o.getString("id"), o.optString("type"), o.getString("title"),
                    o.optString("cover").ifBlank { null }, o.optString("subtitle"),
                    o.optDouble("rating", 0.0).takeIf { !o.isNull("rating") && it > 0 }, o.optInt("ratingCount", 0),
                )
            }
        } ?: emptyList()
        val impSavedRev = data.optJSONArray("saved_reviews")?.let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                SavedItem(o.optString("kind", "review"), o.getString("id"), o.optString("type"), o.getString("title"),
                    o.optString("cover").ifBlank { null }, o.optString("subtitle"))
            }
        } ?: emptyList()
        val impGroups = data.optJSONArray("groups")?.let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Group(o.getString("id"), o.getString("name"), o.optString("avatar").ifBlank { null }, 0, "")
            }
        } ?: emptyList()
        val impHistory = data.optJSONArray("history")?.let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                HistoryItem(o.getString("kind"), o.getString("id"), o.optString("type"), o.getString("title"),
                    o.optString("cover").ifBlank { null }, o.optString("subtitle"), o.optLong("at", 0L))
            }
        } ?: emptyList()
        val impSearch = data.optJSONArray("search_history")?.let { a ->
            (0 until a.length()).map { a.getString(it) }
        } ?: emptyList()
        val impEpisodes = data.optJSONObject("episode_progress")?.let { o ->
            o.keys().asSequence().associateWith { k -> o.getInt(k) }
        } ?: emptyMap()
        val impGenres = data.optJSONObject("genres_cache")?.let { o ->
            o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } }
        } ?: emptyMap()

        // 合并去重：导入项优先，同时保留本地已有但不冲突的记录
        if (impWatched.isNotEmpty()) {
            val keys = impWatched.map { "${it.subject.type}/${it.subject.id}" }.toSet()
            persistWatched(impWatched + watched.filterNot { "${it.subject.type}/${it.subject.id}" in keys })
        }
        val watchedKeys = watched.map { "${it.subject.type}/${it.subject.id}" }.toSet()
        if (impWant.isNotEmpty()) {
            val keys = impWant.map { "${it.type}/${it.id}" }.toSet()
            val mergedWant = (impWant + wantList.filterNot { "${it.type}/${it.id}" in keys })
                .filterNot { "${it.type}/${it.id}" in watchedKeys }
            persistWant(mergedWant)
        }
        if (impSavedSub.isNotEmpty()) {
            val keys = impSavedSub.map { "${it.type}/${it.id}" }.toSet()
            persistSaved("saved_subjects", impSavedSub + savedSubjects.filterNot { "${it.type}/${it.id}" in keys }) { savedSubjects = it }
        }
        if (impSavedRev.isNotEmpty()) {
            val keys = impSavedRev.map { it.id }.toSet()
            persistSaved("saved_reviews", impSavedRev + savedReviews.filterNot { it.id in keys }) { savedReviews = it }
        }
        if (impGroups.isNotEmpty()) {
            val keys = impGroups.map { it.id }.toSet()
            saveGroups(impGroups + groups.filterNot { it.id in keys })
        }
        if (impHistory.isNotEmpty()) {
            val keys = impHistory.map { "${it.kind}/${it.type}/${it.id}" }.toSet()
            persistHistory((impHistory + history.filterNot { "${it.kind}/${it.type}/${it.id}" in keys }).take(100))
        }
        if (impSearch.isNotEmpty()) {
            persistSearch((impSearch + searchHistory).distinct().take(SearchHistory.LIMIT))
        }
        if (impEpisodes.isNotEmpty()) {
            episodeProgress = episodeProgress + impEpisodes
            val o = JSONObject(); episodeProgress.forEach { (k, v) -> o.put(k, v) }
            safeWrite("episode_progress", o.toString(), episodeProgress.isEmpty())
        }
        if (impGenres.isNotEmpty()) {
            genres = genres + impGenres
            val o = JSONObject(); genres.forEach { (k, v) -> o.put(k, JSONArray(v)) }
            safeWrite("genres_cache", o.toString(), genres.isEmpty())
        }
        data.optJSONObject("settings")?.let { s ->
            if (s.has("theme")) setTheme(s.optInt("theme", themeMode))
            if (s.has("dynamic")) setDynamic(s.optBoolean("dynamic", dynamicColor))
            if (s.has("review_font")) setReviewFont(s.optInt("review_font", reviewFontSize))
            if (s.has("release_remind")) updateReleaseRemind(s.optBoolean("release_remind", releaseRemind))
        }
        return ImportResult(
            want = impWant.size,
            watched = impWatched.size,
            savedSubjects = impSavedSub.size,
            savedReviews = impSavedRev.size,
            groups = impGroups.size,
            history = impHistory.size,
            episodes = impEpisodes.size,
        )
    }
}
