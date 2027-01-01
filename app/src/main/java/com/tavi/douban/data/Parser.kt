package com.tavi.douban.data

import org.json.JSONArray
import org.json.JSONObject

/** 把 m.douban.com/rexxar 的 JSON 解析成模型。纯 org.json，便于 JVM 单测。 */
object Parser {
    private fun JSONObject.s(k: String): String = if (isNull(k)) "" else optString(k, "")
    private fun JSONObject.sOrNull(k: String): String? = s(k).ifBlank { null }
    private fun JSONObject.i(k: String): Int = when (val v = opt(k)) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: 0
        else -> 0
    }
    private fun JSONObject.obj(k: String): JSONObject? = optJSONObject(k)
    private fun JSONObject.arr(k: String): JSONArray = optJSONArray(k) ?: JSONArray()
    private inline fun <T> JSONArray.map(f: (JSONObject) -> T?): List<T> =
        (0 until length()).mapNotNull { optJSONObject(it)?.let(f) }
    private fun JSONArray.strings(): List<String> = (0 until length()).mapNotNull { opt(it)?.toString()?.takeIf { s -> s.isNotBlank() && s != "null" } }

    private fun rating(o: JSONObject): Double? =
        o.obj("rating")?.let { r -> r.optDouble("value", 0.0).takeIf { it > 0 } }

    private fun cover(o: JSONObject): String? =
        o.obj("pic")?.sOrNull("normal") ?: o.obj("pic")?.sOrNull("large")
            ?: o.obj("cover")?.sOrNull("url") ?: o.sOrNull("cover_url")

    fun subject(o: JSONObject, fallbackType: String = "movie"): Subject = Subject(
        id = o.s("id"),
        type = o.s("type").ifBlank { o.s("target_type") }.ifBlank { fallbackType },
        title = o.s("title"),
        cover = cover(o),
        rating = rating(o),
        ratingCount = o.obj("rating")?.i("count") ?: 0,
        subtitle = o.s("card_subtitle").ifBlank { o.s("info") },
        year = o.opt("year")?.let { if (it is String) it else "" } ?: "",
    )

    fun collection(json: String): Page<Subject> {
        val o = JSONObject(json)
        val items = o.arr("subject_collection_items").map { if (it.s("id").isBlank()) null else subject(it) }
            .filter { it.type in setOf("movie", "tv", "book", "music") }
        return Page(items, o.i("start"), o.i("total"), o.arr("subject_collection_items").length())
    }

    /** search/movie、search/book：只保留书影音条目 */
    fun searchSubjects(json: String): Page<Subject> {
        val o = JSONObject(json)
        val items = o.arr("items").map { it ->
            val t = it.s("target_type")
            if (t !in setOf("movie", "tv", "book", "music")) null
            else it.obj("target")?.let { tg -> subject(tg, t).copy(type = t) }
        }
        return Page(items, o.i("start"), o.i("total"), o.arr("items").length())
    }

    fun searchGroups(json: String): Page<Group> {
        val o = JSONObject(json)
        val items = o.arr("items").map { if (it.s("layout") == "group" || it.s("target_type") == "group") it.obj("target")?.let(::group) else null }
        return Page(items, o.i("start"), o.i("total"), o.arr("items").length())
    }

    fun subjectDetail(json: String): SubjectDetail {
        val o = JSONObject(json)
        val base = subject(o).copy(cover = o.obj("pic")?.sOrNull("large") ?: cover(o))
        return SubjectDetail(
            base = base,
            originalTitle = o.s("original_title"),
            intro = o.s("intro").trim(),
            authorIntro = o.s("author_intro").trim(),
            catalog = o.s("catalog").trim(),
            tags = o.arr("tags").map { it.sOrNull("name") },
            starCount = o.obj("rating")?.optDouble("star_count"),
            reviewCount = o.i("review_count"),
            commentCount = o.i("comment_count"),
            url = o.s("url"),
            genres = o.arr("genres").let { a -> (0 until a.length()).mapNotNull { a.optString(it).ifBlank { null } } },
            releaseDate = ReleaseDates.fullDate(o.s("release_date")) ?: o.arr("pubdate").let { a ->
                (0 until a.length()).firstNotNullOfOrNull { ReleaseDates.fullDate(a.optString(it)) } } ?: "",
            isReleased = if (o.has("is_released") && !o.isNull("is_released")) o.optBoolean("is_released") else null,
            episodesCount = o.i("episodes_count"),
            episodesInfo = o.s("episodes_info").trim(),
            singer = o.arr("singer").map { it.sOrNull("name") },
            media = o.arr("media").strings(),
            publisher = o.arr("publisher").strings(),
            pubdate = o.arr("pubdate").strings(),
            version = o.arr("version").strings(),
            songs = o.arr("songs").map { s ->
                s.sOrNull("title")?.let { title ->
                    Song(title, s.i("track_number"), s.i("duration"), s.arr("artist_names").strings())
                }
            },
        )
    }

    fun credits(json: String): List<Credit> = JSONObject(json).arr("items").map {
        Credit(
            id = it.s("id"), name = it.s("name"), latinName = it.s("latin_name"),
            avatar = it.obj("avatar")?.sOrNull("normal") ?: it.obj("avatar")?.sOrNull("large"),
            category = it.s("category").ifBlank { it.s("simple_character") },
            character = it.s("character"),
        )
    }

    fun celebrity(json: String, legacyId: String): Celebrity {
        val o = JSONObject(json)
        val cover = o.obj("cover")
        val extra = o.obj("extra")
        val info = extra?.arr("info")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                a.optJSONArray(i)?.let { p -> if (p.length() >= 2) p.optString(0) to p.optString(1) else null }
            }
        } ?: emptyList()
        return Celebrity(
            id = legacyId, name = o.s("title"), latinName = o.s("latin_title"),
            avatar = cover?.obj("normal")?.sOrNull("url"),
            avatarLarge = cover?.obj("large")?.sOrNull("url"),
            shortInfo = extra?.s("short_info") ?: "", info = info, url = o.s("url"),
        )
    }

    fun works(json: String): Page<Work> {
        val o = JSONObject(json)
        val items = o.arr("works").map { w -> w.obj("work")?.let { Work(subject(it), w.arr("roles").strings()) } }
        return Page(items, o.i("start"), o.i("total"))
    }

    private fun image(o: JSONObject?): Triple<String, Int, Int>? {
        o ?: return null
        val u = o.sOrNull("url") ?: return null
        return Triple(u, o.i("width"), o.i("height"))
    }

    private fun photoOf(id: String, img: JSONObject?, desc: String = ""): Photo? {
        img ?: return null
        val large = image(img.obj("raw")) ?: image(img.obj("large")) ?: image(img.obj("normal")) ?: return null
        val thumb = image(img.obj("normal")) ?: image(img.obj("small")) ?: large
        return Photo(id, thumb.first, large.first, large.second, large.third, desc)
    }

    fun photos(json: String): Page<Photo> {
        val o = JSONObject(json)
        val items = o.arr("photos").map { photoOf(it.s("id"), it.obj("image"), it.s("description")) }
        return Page(items, o.i("start"), o.i("total"))
    }

    private fun user(o: JSONObject?): User? = o?.let { User(it.s("id"), it.s("name"), it.sOrNull("avatar")) }

    private fun reviewBrief(o: JSONObject) = ReviewBrief(
        id = o.s("id"), title = o.s("title"), abstract = o.s("abstract").trim(),
        user = user(o.obj("user")),
        rating = o.obj("rating")?.let { r -> r.i("value").takeIf { it > 0 } },
        usefulCount = o.i("useful_count"), commentsCount = o.i("comments_count"),
        createTime = o.s("create_time"), subjectTitle = o.obj("subject")?.s("title") ?: "",
    )

    fun reviews(json: String): Page<ReviewBrief> {
        val o = JSONObject(json)
        return Page(o.arr("reviews").map(::reviewBrief), o.i("start"), o.i("total"))
    }

    fun review(json: String): Review {
        val o = JSONObject(json)
        val photos = o.arr("photos").map { p ->
            photoOf(p.s("id"), p.obj("image"), p.s("description"))?.let { (p.s("tag_name").ifBlank { "img_" + p.s("id") }) to it }
        }.toMap()
        return Review(
            brief = reviewBrief(o), html = o.s("content"), photos = photos,
            spoiler = o.optBoolean("spoiler"), ipLocation = o.s("ip_location"),
            readCount = o.i("read_count"), url = o.s("url"),
        )
    }

    fun group(o: JSONObject) = Group(
        id = o.s("id"), name = o.s("name"),
        avatar = o.sOrNull("avatar") ?: o.sOrNull("large_avatar"),
        memberCount = o.i("member_count"), desc = o.s("desc_abstract").ifBlank { o.s("desc") },
        memberName = o.s("member_name"),
    )

    fun groupInfo(json: String) = group(JSONObject(json))

    private fun topic(o: JSONObject) = Topic(
        id = o.s("id"), title = o.s("title"), author = user(o.obj("author")),
        commentsCount = o.i("comments_count"), createTime = o.s("create_time"),
        updateTime = o.s("update_time").substringBefore('.'),
        cover = o.sOrNull("cover_url"), isElite = o.optBoolean("is_elite"),
    )

    fun topics(json: String): Page<Topic> {
        val o = JSONObject(json)
        val items = o.arr("topics").map { if (it.optBoolean("is_ad")) null else topic(it) }
        // 话题列表接口不返回 total，用 count 推断是否还有下一页
        // 置顶帖会占用名额，实际条数可能少于 count；下一页按 count 前进
        val raw = maxOf(o.arr("topics").length(), o.i("count"))
        val total = if (o.has("total")) o.i("total") else o.i("start") + raw + if (raw >= o.i("count").coerceAtLeast(1)) 1 else 0
        return Page(items, o.i("start"), total, raw)
    }

    fun topicDetail(json: String): TopicDetail {
        val o = JSONObject(json)
        return TopicDetail(
            topic = topic(o), html = o.s("content"),
            photos = o.arr("photos").map { photoOf(it.s("id"), it.obj("image"), it.s("title")) },
            group = o.obj("group")?.let(::group), ipLocation = o.s("ip_location"),
            likeCount = o.i("like_count"), url = o.s("url").substringBefore('?'),
        )
    }

    private fun comment(o: JSONObject): Comment {
        val ref = o.obj("ref_comment")
        return Comment(
            id = o.s("id"), author = user(o.obj("author")), text = o.s("text"),
            createTime = o.s("create_time"), voteCount = o.i("vote_count"),
            ipLocation = o.s("ip_location"),
            photos = o.arr("photos").map { photoOf(it.s("id"), it.obj("image") ?: it) },
            refAuthor = ref?.obj("author")?.s("name"), refText = ref?.s("text"),
        )
    }

    fun comments(json: String): Comments {
        val o = JSONObject(json)
        val list = o.arr("comments").map { if (it.optBoolean("is_deleted")) null else comment(it) }
        return Comments(Page(list, o.i("start"), o.i("total"), o.arr("comments").length()), o.arr("popular_comments").map(::comment))
    }


    private fun interest(o: JSONObject) = Interest(
        id = o.s("id"), comment = o.s("comment").trim(),
        user = user(o.obj("user")),
        rating = o.obj("rating")?.let { r -> r.i("value").takeIf { it > 0 } },
        voteCount = o.i("vote_count"), createTime = o.s("create_time"),
        status = o.s("status"), ipLocation = o.s("ip_location"),
    )

    /** 短评：/{type}/{id}/interests ；热门加 order_by=hot */
    fun interests(json: String): Page<Interest> {
        val o = JSONObject(json)
        val items = o.arr("interests").map { if (it.s("comment").isBlank() && it.obj("rating") == null) null else interest(it) }
        return Page(items, o.i("start"), o.i("total"), o.arr("interests").length())
    }

    /** 相关推荐：/{type}/{id}/recommendations ，根是 Subject 数组 */
    fun recommendations(json: String): List<Subject> {
        val trimmed = json.trim()
        if (trimmed.startsWith("[")) {
            return JSONArray(trimmed).map { if (it.s("id").isBlank()) null else subject(it) }
                .filter { it.type in setOf("movie", "tv", "book", "music") }
        }
        val o = JSONObject(trimmed)
        return o.arr("subjects").map { if (it.s("id").isBlank()) null else subject(it) }
            .ifEmpty { o.arr("items").map { if (it.s("id").isBlank()) null else subject(it) } }
            .filter { it.type in setOf("movie", "tv", "book", "music") }
    }

    private fun doulist(o: JSONObject) = Doulist(
        id = o.s("id"), title = o.s("title"), cover = o.sOrNull("cover_url"),
        owner = o.obj("owner")?.s("name") ?: "", itemsCount = o.i("items_count"),
        followersCount = o.i("followers_count"), category = o.s("category"),
    )

    /** /{type}/{id}/related_doulists */
    fun doulists(json: String): Page<Doulist> {
        val o = JSONObject(json)
        val items = o.arr("doulists").map { if (it.s("id").isBlank()) null else doulist(it) }
        return Page(items, o.i("start"), o.i("total"), o.arr("doulists").length())
    }

    /** /doulist/{id}/items ：条目 id 在 target_id（id 是豆列内的条目序号） */
    fun doulistItems(json: String): Page<DoulistItem> {
        val o = JSONObject(json)
        val items = o.arr("items").map { it ->
            val t = it.s("type")
            val sid = it.s("target_id")
            if (t !in setOf("movie", "tv", "book", "music") || sid.isBlank()) null
            else DoulistItem(
                Subject(sid, t, it.s("title"), it.sOrNull("cover_url"),
                    it.obj("rating")?.optDouble("value")?.takeIf { v -> !v.isNaN() && v > 0 },
                    it.obj("rating")?.i("count") ?: 0, it.s("subtitle")),
                it.s("comment").trim(),
            )
        }
        return Page(items, o.i("start"), o.i("total"), o.arr("items").length())
    }


    /** /movie/tag?q=&sort=U|T|S|R ：条目在 data 数组；sort 名与官方一致（默认/热度/评分/时间） */
    fun tagSubjects(json: String): Page<Subject> {
        val o = JSONObject(json)
        val items = o.arr("data").map { if (it.s("id").isBlank()) null else subject(it) }
            .filter { it.type in setOf("movie", "tv", "book", "music") }
        return Page(items, o.i("start"), o.i("total"), o.arr("data").length())
    }

    /** /{movie|tv}/{id}/forum_topics ：条目讨论，只读；可复用 Topic 打开正文 */
    fun forumTopics(json: String): Page<Topic> {
        val o = JSONObject(json)
        val items = o.arr("forum_topics").map { if (it.optBoolean("is_ad")) null else topic(it) }
        return Page(items, o.i("start"), o.i("total"), o.arr("forum_topics").length())
    }

    /** 豆瓣错误体：{"msg":"need_login","code":103,"localized_message":...} */
    fun errorOf(body: String?): Pair<Int, String>? = runCatching {
        val o = JSONObject(body ?: return null)
        o.i("code") to (o.s("localized_message").ifBlank { o.s("msg") })
    }.getOrNull()
}