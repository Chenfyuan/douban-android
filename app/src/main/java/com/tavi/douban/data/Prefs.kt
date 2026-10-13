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
    fun toggleWant(s: Subject) {
        persistWant(if (isWanted(s.type, s.id)) wantList.filterNot { it.type == s.type && it.id == s.id } else listOf(s) + wantList)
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
}
