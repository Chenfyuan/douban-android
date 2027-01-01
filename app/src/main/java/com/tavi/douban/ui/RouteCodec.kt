package com.tavi.douban.ui

import com.tavi.douban.data.Photo
import org.json.JSONArray
import org.json.JSONObject

/**
 * 把页面栈编码成可放进 Bundle 的 JSON。配置变更 / 进程被回收后恢复页面栈。
 * 列表里的 preview（Subject / ReviewBrief / Topic）不保存，恢复后由页面重新拉取。
 */
object RouteCodec {
    private const val FORMAT = 1
    /** 看图页最多保存多少张图片信息，避免 Bundle 过大 */
    private const val MAX_PHOTOS = 200

    fun encode(routes: List<Route>): String {
        val stack = JSONArray()
        routes.forEach { r -> encodeRoute(r)?.let { stack.put(it) } }
        return JSONObject().put("v", FORMAT).put("stack", stack).toString()
    }

    fun decode(raw: String?): List<Route> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val stack = JSONObject(raw).optJSONArray("stack") ?: return emptyList()
            (0 until stack.length()).mapNotNull { i -> stack.optJSONObject(i)?.let(::decodeRoute) }
        }.getOrDefault(emptyList())
    }

    private fun obj(kind: String) = JSONObject().put("k", kind)

    private fun encodeRoute(r: Route): JSONObject? = when (r) {
        Route.Home -> obj("home")
        Route.Search -> obj("search")
        Route.SearchGroups -> obj("search_groups")
        Route.Settings -> obj("settings")
        Route.History -> obj("history")
        Route.WantList -> obj("want")
        Route.Favorites -> obj("favorites")
        Route.WatchedList -> obj("watched")
        Route.StatsR -> obj("stats")
        Route.RecapR -> obj("recap")
        Route.CrashLogR -> obj("crash")
        is Route.DoulistsR -> obj("doulists").put("type", r.type).put("id", r.id).put("title", r.title)
        is Route.DoulistR -> obj("doulist").put("id", r.id).put("title", r.title)
        is Route.SubjectR -> obj("subject").put("type", r.type).put("id", r.id)
        is Route.CreditsR -> obj("credits").put("type", r.type).put("id", r.id).put("title", r.title)
        is Route.CelebrityR -> obj("celebrity").put("id", r.id).put("name", r.name)
        is Route.ReviewsR -> obj("reviews").put("type", r.type).put("id", r.id).put("title", r.title)
        is Route.ReviewR -> obj("review").put("id", r.id)
        is Route.InterestsR -> obj("interests").put("type", r.type).put("id", r.id).put("title", r.title)
        is Route.PhotosR -> obj("photos").put("kind", r.kind).put("type", r.type).put("id", r.id).put("title", r.title)
        is Route.GroupR -> obj("group").put("id", r.id).put("name", r.name)
        is Route.TopicR -> obj("topic").put("id", r.id)
        is Route.Images -> {
            if (r.photos.isEmpty()) null else {
                // 只保存当前图片附近的一段，既能控制 Bundle 体积，又不会把正在看的那张丢掉
                val first = (r.index - MAX_PHOTOS / 2)
                    .coerceIn(0, (r.photos.size - MAX_PHOTOS).coerceAtLeast(0))
                val photos = r.photos.drop(first).take(MAX_PHOTOS)
                obj("images")
                    .put("index", (r.index - first).coerceIn(0, photos.lastIndex))
                    .put("photos", JSONArray().apply { photos.forEach { put(encodePhoto(it)) } })
            }
        }
        is Route.TagR -> obj("tag").put("q", r.q).put("sort", r.sort).put("type", r.type)
        is Route.ForumTopicsR -> obj("forum").put("type", r.type).put("id", r.id).put("title", r.title)
    }

    private fun encodePhoto(p: Photo) = JSONObject()
        .put("id", p.id).put("thumb", p.thumb).put("large", p.large)
        .put("w", p.width).put("h", p.height).put("desc", p.desc)

    private fun decodeRoute(o: JSONObject): Route? = when (o.optString("k")) {
        "home" -> Route.Home
        "search" -> Route.Search
        "search_groups" -> Route.SearchGroups
        "settings" -> Route.Settings
        "history" -> Route.History
        "want" -> Route.WantList
        "favorites" -> Route.Favorites
        "watched" -> Route.WatchedList
        "stats" -> Route.StatsR
        "recap" -> Route.RecapR
        "crash" -> Route.CrashLogR
        "doulists" -> Route.DoulistsR(o.optString("type"), o.optString("id"), o.optString("title"))
        "doulist" -> Route.DoulistR(o.optString("id"), o.optString("title"))
        "subject" -> o.optString("id").takeIf { it.isNotBlank() }
            ?.let { Route.SubjectR(o.optString("type").ifBlank { "movie" }, it) }
        "credits" -> Route.CreditsR(o.optString("type"), o.optString("id"), o.optString("title"))
        "celebrity" -> o.optString("id").takeIf { it.isNotBlank() }
            ?.let { Route.CelebrityR(it, o.optString("name")) }
        "reviews" -> Route.ReviewsR(o.optString("type"), o.optString("id"), o.optString("title"))
        "review" -> o.optString("id").takeIf { it.isNotBlank() }?.let { Route.ReviewR(it) }
        "interests" -> Route.InterestsR(o.optString("type"), o.optString("id"), o.optString("title"))
        "photos" -> Route.PhotosR(o.optString("kind"), o.optString("type"), o.optString("id"), o.optString("title"))
        "group" -> o.optString("id").takeIf { it.isNotBlank() }
            ?.let { Route.GroupR(it, o.optString("name")) }
        "topic" -> o.optString("id").takeIf { it.isNotBlank() }?.let { Route.TopicR(it) }
        "images" -> {
            val arr = o.optJSONArray("photos")
            val photos = arr?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::decodePhoto) } }.orEmpty()
            if (photos.isEmpty()) null
            else Route.Images(photos, o.optInt("index").coerceIn(0, photos.lastIndex))
        }
        "tag" -> Route.TagR(o.optString("q"), o.optString("sort").ifBlank { "T" }, o.optString("type").ifBlank { "movie" })
        "forum" -> Route.ForumTopicsR(o.optString("type"), o.optString("id"), o.optString("title"))
        else -> null
    }

    private fun decodePhoto(o: JSONObject): Photo? {
        val large = o.optString("large")
        val thumb = o.optString("thumb")
        if (large.isBlank() || thumb.isBlank()) return null
        return Photo(o.optString("id"), thumb, large, o.optInt("w"), o.optInt("h"), o.optString("desc"))
    }
}
