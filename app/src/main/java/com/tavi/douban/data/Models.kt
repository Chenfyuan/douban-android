package com.tavi.douban.data

/** raw = 服务端这一页实际返回的条数（过滤广告等之前），用来算下一页偏移，避免重复 */
data class Page<T>(val items: List<T>, val start: Int, val total: Int, val raw: Int = items.size) {
    val next get() = start + raw
    val hasMore get() = next < total && raw > 0
}

/** 书影音条目（列表卡片 / 搜索结果 / 演员作品通用） */
data class Subject(
    val id: String,
    val type: String,          // movie / tv / book
    val title: String,
    val cover: String?,
    val rating: Double?,       // 10 分制，null = 暂无评分
    val ratingCount: Int = 0,
    val subtitle: String = "",
    val year: String = "",
) {
    val typeName get() = when (type) { "tv" -> "剧集"; "book" -> "图书"; "music" -> "音乐"; else -> "电影" }
}

data class SubjectDetail(
    val base: Subject,
    val originalTitle: String,
    val intro: String,
    val authorIntro: String,
    val catalog: String,
    val tags: List<String>,
    val starCount: Double?,
    val reviewCount: Int,
    val commentCount: Int,
    val url: String,
    val genres: List<String> = emptyList(),
    /** 完整上映日期（yyyy-MM-dd），可能为空 */
    val releaseDate: String = "",
    val isReleased: Boolean? = null,
    /** 剧集总集数；电影/图书为 0 */
    val episodesCount: Int = 0,
    /** 如「更新至8集」，可能为空 */
    val episodesInfo: String = "",
    // —— 音乐条目 ——
    val singer: List<String> = emptyList(),
    val media: List<String> = emptyList(),
    val publisher: List<String> = emptyList(),
    val pubdate: List<String> = emptyList(),
    val version: List<String> = emptyList(),
    val songs: List<Song> = emptyList(),
)

/** 音乐条目里的一首曲目 */
data class Song(
    val title: String,
    val trackNumber: Int = 0,
    /** 秒；接口没给时为 0 */
    val durationSec: Int = 0,
    val artists: List<String> = emptyList(),
)

data class Credit(
    val id: String, val name: String, val latinName: String,
    val avatar: String?, val category: String, val character: String,
)

data class Celebrity(
    val id: String, val name: String, val latinName: String,
    val avatar: String?, val avatarLarge: String?,
    val shortInfo: String, val info: List<Pair<String, String>>, val url: String,
)

data class Work(val subject: Subject, val roles: List<String>)

data class Photo(val id: String, val thumb: String, val large: String, val width: Int, val height: Int, val desc: String = "")

data class User(val id: String, val name: String, val avatar: String?)

data class ReviewBrief(
    val id: String, val title: String, val abstract: String,
    val user: User?, val rating: Int?, val usefulCount: Int, val commentsCount: Int,
    val createTime: String, val subjectTitle: String,
)

data class Review(
    val brief: ReviewBrief,
    val html: String,
    val photos: Map<String, Photo>, // tag_name(img_xxx) -> 图
    val spoiler: Boolean,
    val ipLocation: String,
    val readCount: Int,
    val url: String,
)

data class Group(val id: String, val name: String, val avatar: String?, val memberCount: Int, val desc: String, val memberName: String = "")

data class Topic(
    val id: String, val title: String, val author: User?, val commentsCount: Int,
    val createTime: String, val updateTime: String, val cover: String?, val isElite: Boolean,
)

data class TopicDetail(
    val topic: Topic,
    val html: String,
    val photos: List<Photo>,
    val group: Group?,
    val ipLocation: String,
    val likeCount: Int,
    val url: String,
)

data class Comment(
    val id: String, val author: User?, val text: String, val createTime: String,
    val voteCount: Int, val ipLocation: String, val photos: List<Photo>,
    val refAuthor: String?, val refText: String?,
)

data class Comments(val page: Page<Comment>, val popular: List<Comment>)

/** 短评（interests） */
data class Interest(
    val id: String,
    val comment: String,
    val user: User?,
    val rating: Int?,       // 1–5 星
    val voteCount: Int,
    val createTime: String,
    val status: String,     // mark / doing / done
    val ipLocation: String = "",
)

/** 本地浏览历史 */
data class HistoryItem(
    val kind: String,       // subject / review / topic
    val id: String,
    val type: String = "",  // movie / tv / book（subject 用）
    val title: String,
    val cover: String? = null,
    val subtitle: String = "",
    val at: Long = System.currentTimeMillis(),
)

/** 本地收藏的条目或长评 */
data class SavedItem(
    val kind: String,       // subject / review
    val id: String,
    val type: String = "",
    val title: String,
    val cover: String? = null,
    val subtitle: String = "",
    val rating: Double? = null,
    val ratingCount: Int = 0,
)

/** 豆列 */
data class Doulist(
    val id: String, val title: String, val cover: String?, val owner: String,
    val itemsCount: Int, val followersCount: Int, val category: String = "",
)

/** 豆列条目：书影音条目 + 豆列作者的点评 */
data class DoulistItem(val subject: Subject, val comment: String)

/** 本地「看过」 */
data class Watched(val subject: Subject, val note: String, val at: Long)
