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
    var groups by mutableStateOf(loadGroups()); private set

    fun setTheme(m: Int) { themeMode = m; sp.edit().putInt("theme", m).apply() }
    fun setDynamic(b: Boolean) { dynamicColor = b; sp.edit().putBoolean("dynamic", b).apply() }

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

    fun isSaved(id: String) = groups.any { it.id == id }
    fun toggleGroup(g: Group) = saveGroups(if (isSaved(g.id)) groups.filterNot { it.id == g.id } else listOf(g) + groups)
}
