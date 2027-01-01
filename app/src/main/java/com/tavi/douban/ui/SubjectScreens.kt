package com.tavi.douban.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.tavi.douban.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private class SubjectState(nav: Navigator, val r: Route.SubjectR) {
    val detail = Loadable<SubjectDetail>()
    val credits = Loadable<List<Credit>>()
    val photos = Loadable<Page<Photo>>()
    val reviews = Loadable<Page<ReviewBrief>>()
    val interests = Loadable<Page<Interest>>()
    val recs = Loadable<List<Subject>>()
    val doulists = Loadable<Page<Doulist>>()
    val isBook = r.type == "book"
    val isMusic = r.type == "music"
    /** 图书/音乐不拉演职员与剧照 */
    val skipCredits = isBook || isMusic
    val forum = Loadable<Page<Topic>>()
}

/** 标签页按条目类型走对应接口；剧集的标签沿用 movie（豆瓣的影视标签是同一个） */
private fun tagType(type: String) = when (type) {
    "book" -> "book"
    "music" -> "music"
    else -> "movie"
}

@Composable
fun SubjectScreen(nav: Navigator, entry: Entry, r: Route.SubjectR) {
    val s = entry.state("subject") { SubjectState(nav, r) }
    val api = nav.api
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    fun loadSecondary() {
        if (!s.skipCredits && s.credits.data == null) entry.scope.load(s.credits) { api.credits(r.type, r.id) }
        if (!s.skipCredits && s.photos.data == null) entry.scope.load(s.photos) { api.photos(r.type, r.id, 0) }
        if (s.interests.data == null) entry.scope.load(s.interests) { api.interests(r.type, r.id, 0, "hot") }
        if (s.reviews.data == null) entry.scope.load(s.reviews) { api.reviews(r.type, r.id, 0) }
        if (s.recs.data == null) entry.scope.load(s.recs) { api.recommendations(r.type, r.id) }
        if (s.doulists.data == null) entry.scope.load(s.doulists) { api.relatedDoulists(r.type, r.id, 0) }
        if (!s.skipCredits && s.forum.data == null) entry.scope.load(s.forum) { api.forumTopics(r.type, r.id, 0) }
    }

    fun handleToggleWant(target: Subject) {
        val prevWatched = nav.prefs.toggleWant(target)
        if (prevWatched != null) {
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val msg = if (prevWatched.note.isNotBlank()) "已移至想看（原看过与短评已移除）" else "已移至想看（原看过记录已移除）"
                if (snackbar.showSnackbar(msg, actionLabel = "撤销", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                    nav.prefs.restoreWatched(prevWatched)
                }
            }
        }
    }

    // 先拉详情，成功后再排队拉其余块；详情失败时不继续发 7 个附属请求以免拖慢限速恢复
    LaunchedEffect(Unit) {
        if (s.detail.data == null && !s.detail.loading) {
            s.detail.loading = true; s.detail.error = null
            try {
                s.detail.data = api.subject(r.type, r.id).also { d -> nav.prefs.cacheGenres(r.type, r.id, d.genres) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                s.detail.error = e.message ?: "加载失败"
            } finally {
                s.detail.loading = false
            }
        }
        val d = s.detail.data
        if (d != null) {
            nav.prefs.addHistory(HistoryItem("subject", d.base.id, d.base.type, d.base.title, d.base.cover, d.base.subtitle))
            loadSecondary()
        }
    }
    val d = s.detail.data
    val base = d?.base ?: r.preview
    val wanted = base != null && nav.prefs.isWanted(base.type, base.id)
    val saved = base != null && nav.prefs.isSubjectSaved(base.type, base.id)
    var shareMenu by remember { mutableStateOf(false) }
    var watchDialog by remember { mutableStateOf(false) }
    val watchedItem = base?.let { nav.prefs.watchedOf(it.type, it.id) }
    DetailScaffold(nav, base?.title ?: "", actions = {
        if (base != null) {
            IconButton(onClick = { handleToggleWant(base) }) {
                Icon(if (wanted) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (wanted) "取消想看" else "想看")
            }
            IconButton(onClick = { nav.prefs.toggleSubject(base) }) {
                Icon(if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, if (saved) "取消收藏" else "收藏")
            }
        }
        if (d != null || base != null) {
            IconButton(onClick = { shareMenu = true }) { Icon(Icons.Outlined.Share, "分享") }
        }
        if (d != null) {
            IconButton(onClick = { nav.openExternal(d.url) }) { Icon(Icons.Outlined.OpenInBrowser, "在浏览器打开") }
        }
    }, snackbarHostState = snackbar) { pad ->
        fun reloadDetail(force: Boolean) {
            if (s.detail.loading) return
            val hadData = s.detail.data != null
            entry.scope.launch {
                s.detail.loading = true; s.detail.error = null
                try {
                    val loaded = api.subject(r.type, r.id, force).also { det -> nav.prefs.cacheGenres(r.type, r.id, det.genres) }
                    s.detail.data = loaded
                    nav.prefs.addHistory(HistoryItem("subject", loaded.base.id, loaded.base.type, loaded.base.title, loaded.base.cover, loaded.base.subtitle))
                    loadSecondary()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val msg = e.message ?: "加载失败"
                    s.detail.error = msg
                    if (hadData) {
                        scope.launch { snackbar.showSnackbar("刷新失败：$msg", duration = SnackbarDuration.Short) }
                    }
                } finally {
                    s.detail.loading = false
                }
            }
            if (force && hadData) entry.scope.load(s.interests) { api.interests(r.type, r.id, 0, "hot", force = true) }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 32.dp + pad.calculateBottomPadding())) {
            item { OfflineBadge(nav, "${r.type}/${r.id}") { reloadDetail(true) } }
            item { Header(nav, base, d) }
            if (base != null) item {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(wanted, { handleToggleWant(base) }, label = { Text(if (wanted) "已想看" else "想看") })
                    FilterChip(watchedItem != null, { watchDialog = true }, label = { Text(if (watchedItem != null) "已看过" else "看过") })
                    FilterChip(saved, { nav.prefs.toggleSubject(base) }, label = { Text(if (saved) "已收藏" else "收藏") })
                }
            }
            if (watchedItem != null && watchedItem.note.isNotBlank()) item {
                Text("我说：${watchedItem.note}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clickable { watchDialog = true })
            }
            if (d == null && s.detail.error != null) {
                item { InlineError(s.detail.error!!) { reloadDetail(true) } }
                return@LazyColumn
            }
            if (d == null) {
                item { Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator() } }
                return@LazyColumn
            }
            if (d.tags.isNotEmpty()) item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(d.tags) { tag ->
                        SuggestionChip(
                            onClick = { nav.push(Route.TagR(tag, type = tagType(r.type))) },
                            label = { Text(tag) },
                        )
                    }
                }
            }
            if (s.isMusic) item { MusicInfo(d) }
            if (s.isMusic && d.songs.isNotEmpty()) item { SectionTitle("曲目 · ${d.songs.size} 首") }
            if (s.isMusic) items(d.songs) { SongRow(it) }
            // 剧集本地进度：只有总集数，没有分集目录
            if (r.type == "tv" && d.episodesCount > 0) item {
                EpisodeProgressCard(nav, r.type, r.id, d.episodesCount, d.episodesInfo)
            }
            if (d.intro.isNotBlank()) item { SectionTitle("简介"); Expandable(d.intro, 5) }
            if (s.isBook && d.authorIntro.isNotBlank()) item { SectionTitle("作者简介"); Expandable(d.authorIntro, 4) }
            if (s.isBook && d.catalog.isNotBlank()) item { SectionTitle("目录"); Expandable(d.catalog, 6) }
            if (!s.skipCredits) item {
                val cr = s.credits.data
                SectionTitle("演职员", if (!cr.isNullOrEmpty()) "全部 ${cr.size}" else null) {
                    nav.push(Route.CreditsR(r.type, r.id, d.base.title))
                }
                when {
                    cr != null -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(cr.take(20)) { c ->
                            Column(Modifier.width(76.dp).clickable { nav.push(Route.CelebrityR(c.id, c.name)) }) {
                                Cover(c.avatar, 76.dp)
                                Text(c.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                Text(c.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1)
                            }
                        }
                    }
                    s.credits.error != null -> InlineError(s.credits.error!!) { entry.scope.load(s.credits) { api.credits(r.type, r.id) } }
                    else -> InlineLoading()
                }
            }
            if (!s.skipCredits) item {
                val ph = s.photos.data
                SectionTitle("剧照", if (ph != null && ph.items.isNotEmpty()) "全部 ${ph.total}" else null) {
                    nav.push(Route.PhotosR("subject", r.type, r.id, d.base.title))
                }
                when {
                    ph != null -> PhotoStrip(nav, ph.items)
                    s.photos.error != null -> InlineError(s.photos.error!!) { entry.scope.load(s.photos) { api.photos(r.type, r.id, 0) } }
                    else -> InlineLoading()
                }
            }
            item {
                val ints = s.interests.data
                SectionTitle("短评", if (ints != null && ints.total > 0) "全部 ${fmtCount(ints.total)}" else null) {
                    nav.push(Route.InterestsR(r.type, r.id, d.base.title))
                }
                when {
                    ints != null -> if (ints.items.isEmpty()) Text("还没有短评", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outline)
                    s.interests.error != null -> InlineError(s.interests.error!!) { entry.scope.load(s.interests) { api.interests(r.type, r.id, 0, "hot", force = true) } }
                    else -> InlineLoading()
                }
            }
            s.interests.data?.items?.filter { it.comment.isNotBlank() }?.take(5)?.let { list ->
                items(list, key = { "i" + it.id }) { InterestCard(it); HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) }
            }
            item {
                val rv = s.reviews.data
                SectionTitle(if (s.isBook) "书评" else "影评", if (rv != null && rv.total > 0) "全部 ${fmtCount(rv.total)}" else null) {
                    nav.push(Route.ReviewsR(r.type, r.id, d.base.title))
                }
                when {
                    rv != null -> if (rv.items.isEmpty()) Text("还没有长评", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outline)
                    s.reviews.error != null -> InlineError(s.reviews.error!!) { entry.scope.load(s.reviews) { api.reviews(r.type, r.id, 0) } }
                    else -> InlineLoading()
                }
            }
            s.reviews.data?.items?.take(5)?.let { list -> items(list, key = { "rv" + it.id }) { ReviewCard(it) { nav.push(Route.ReviewR(it.id, it)) } } }
            item {
                val dl = s.doulists.data
                SectionTitle("收录它的豆列", if (dl != null && dl.total > 0) "全部 ${fmtCount(dl.total)}" else null) {
                    nav.push(Route.DoulistsR(r.type, r.id, base?.title ?: ""))
                }
                when {
                    dl != null -> if (dl.items.isEmpty()) Text("暂无豆列", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outline)
                    else Column { dl.items.take(3).forEach { d -> DoulistRow(d) { nav.push(Route.DoulistR(d.id, d.title)) } } }
                    s.doulists.error != null -> InlineError(s.doulists.error!!) { entry.scope.load(s.doulists) { api.relatedDoulists(r.type, r.id, 0) } }
                    else -> InlineLoading()
                }
            }
            if (!s.skipCredits) item {
                val ft = s.forum.data
                SectionTitle("讨论", if (ft != null && ft.total > 0) "全部 ${fmtCount(ft.total)}" else null) {
                    nav.push(Route.ForumTopicsR(r.type, r.id, d.base.title))
                }
                when {
                    ft != null -> if (ft.items.isEmpty()) Text("还没有讨论", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outline)
                    else Column { ft.items.take(5).forEach { topic ->
                        ListItem(
                            headlineContent = { Text(topic.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(listOfNotNull(topic.author?.name, "${topic.commentsCount} 回应", topic.createTime.take(10).takeIf { it.isNotBlank() }).joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                            },
                            modifier = Modifier.clickable { nav.push(Route.TopicR(topic.id, topic)) },
                        )
                    } }
                    s.forum.error != null -> InlineError(s.forum.error!!) { entry.scope.load(s.forum) { api.forumTopics(r.type, r.id, 0) } }
                    else -> InlineLoading()
                }
            }
            item {
                val rec = s.recs.data
                SectionTitle("喜欢这部的人也喜欢")
                when {
                    rec != null -> if (rec.isEmpty()) Text("暂无推荐", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outline)
                    else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(rec.take(12), key = { it.id }) { sub ->
                            Column(Modifier.width(96.dp).clickable { nav.openSubject(sub) }) {
                                Cover(sub.cover, 96.dp)
                                Text(sub.title, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                if (sub.rating != null) Text("%.1f".format(sub.rating), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    s.recs.error != null -> InlineError(s.recs.error!!) { entry.scope.load(s.recs) { api.recommendations(r.type, r.id) } }
                    else -> InlineLoading()
                }
            }
        }
    }
    if (watchDialog && base != null) WatchedDialog(nav, base) { watchDialog = false }
    if (shareMenu && base != null) {
        val oneLiner = s.interests.data?.items?.firstOrNull { it.comment.isNotBlank() }?.comment
            ?: d?.intro?.take(60)?.let { if ((d.intro.length) > 60) it + "…" else it }
            ?: base.subtitle
        AlertDialog(
            onDismissRequest = { shareMenu = false },
            title = { Text("分享卡片") },
            text = { Text("海报 + ${base.rating?.let { "%.1f".format(it) } ?: "—"} + ${ratingSlogan(base.rating)}") },
            confirmButton = {
                TextButton(onClick = {
                    shareMenu = false
                    scope.launch { shareOrSaveCard(ctx, base, oneLiner, saveOnly = false) }
                }) { Text("分享") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        shareMenu = false
                        scope.launch { shareOrSaveCard(ctx, base, oneLiner, saveOnly = true) }
                    }) { Text("保存图片") }
                    TextButton(onClick = {
                        shareMenu = false
                        d?.let { nav.share("《${it.base.title}》", it.url) }
                    }) { Text("分享链接") }
                }
            },
        )
    }
}

@Composable
private fun Header(nav: Navigator, base: Subject?, d: SubjectDetail?) {
    Row(Modifier.padding(16.dp)) {
        Box(Modifier.clickable(enabled = base?.cover != null) {
            base?.cover?.let { nav.push(Route.Images(listOf(Photo("cover", it, it, 0, 0)))) }
        }) { Cover(base?.cover, 112.dp) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(base?.title ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            if (d != null && d.originalTitle.isNotBlank() && d.originalTitle != d.base.title)
                Text(d.originalTitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            val rating = d?.base?.rating ?: base?.rating
            Row(verticalAlignment = Alignment.Bottom) {
                Text(rating?.let { "%.1f".format(it) } ?: "—", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.padding(bottom = 5.dp)) {
                    if (rating != null) Stars(rating, 14.dp)
                    val c = d?.base?.ratingCount ?: 0
                    Text(if (rating == null) "暂无评分" else "${fmtCount(c)}人评价", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(d?.base?.subtitle ?: base?.subtitle ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


@Composable
private fun MusicInfo(d: SubjectDetail) {
    val rows = buildList {
        if (d.singer.isNotEmpty()) add("表演者" to d.singer.joinToString(" / "))
        if (d.genres.isNotEmpty()) add("流派" to d.genres.joinToString(" / "))
        if (d.pubdate.isNotEmpty()) add("发行时间" to d.pubdate.joinToString(" / "))
        if (d.publisher.isNotEmpty()) add("出版者" to d.publisher.joinToString(" / "))
        if (d.media.isNotEmpty()) add("介质" to d.media.joinToString(" / "))
        if (d.version.isNotEmpty()) add("版本" to d.version.joinToString(" / "))
    }
    if (rows.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (k, v) ->
            Row {
                Text(k, Modifier.width(72.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                Text(v, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SongRow(song: Song) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (song.trackNumber > 0) "%02d".format(song.trackNumber) else "·",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.width(32.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyMedium)
            if (song.artists.isNotEmpty()) Text(
                song.artists.joinToString(" / "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        if (song.durationSec > 0) Text(
            "%d:%02d".format(song.durationSec / 60, song.durationSec % 60),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun EpisodeProgressCard(nav: Navigator, type: String, id: String, total: Int, info: String) {
    val current = nav.prefs.episodeOf(type, id)
    Column {
        SectionTitle("追更")
        Text(
            buildString {
                append("共 $total 集")
                if (info.isNotBlank()) append(" · $info")
                if (current > 0) append(" · 看到第 $current 集")
                else append(" · 还没开始看")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (current > 0) nav.prefs.setEpisode(type, id, current - 1) }, enabled = current > 0) { Text("−") }
            Text("第 ${current.coerceAtLeast(0)} / $total 集", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            OutlinedButton(onClick = { if (current < total) nav.prefs.setEpisode(type, id, (current + 1).coerceAtMost(total)) }, enabled = current < total) { Text("+") }
            if (current > 0) TextButton(onClick = { nav.prefs.setEpisode(type, id, 0) }) { Text("清除") }
        }
        Slider(
            value = current.toFloat().coerceIn(0f, total.toFloat()),
            onValueChange = { nav.prefs.setEpisode(type, id, it.toInt().coerceIn(0, total)) },
            valueRange = 0f..total.toFloat(),
            steps = (total - 1).coerceAtLeast(0),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp),
        )
    }
}

@Composable
fun Expandable(text: String, lines: Int) {
    var open by remember { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp).animateContentSize().clickable(enabled = overflow || open) { open = !open }) {
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp),
            maxLines = if (open) Int.MAX_VALUE else lines, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) overflow = it.hasVisualOverflow })
        if (overflow || open) Text(if (open) "收起" else "展开", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun InlineError(msg: String, onRetry: () -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
        TextButton(onClick = onRetry) { Text("重试") }
    }
}

@Composable
fun InlineLoading() = Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) }

@Composable
fun PhotoStrip(nav: Navigator, photos: List<Photo>) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(photos) { i, p ->
            AsyncImage(p.thumb, null, Modifier.height(110.dp).aspectRatio(if (p.width > 0 && p.height > 0) (p.width.toFloat() / p.height).coerceIn(0.6f, 1.8f) else 1.5f)
                .clip(RoundedCornerShape(6.dp)).clickable { nav.push(Route.Images(photos, i)) }, contentScale = ContentScale.Crop)
        }
    }
}

/** 列表里的长评卡片：摘要默认折叠 4 行，可就地展开；点卡片读全文 */
@Composable
fun ReviewCard(r: ReviewBrief, showSubject: Boolean = false, onClick: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp).animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(r.user?.avatar, 22.dp)
            Spacer(Modifier.width(8.dp))
            Text(r.user?.name ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.rating != null) { Spacer(Modifier.width(8.dp)); Stars(r.rating * 2.0, 11.dp) }
        }
        Spacer(Modifier.height(6.dp))
        Text(r.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (showSubject && r.subjectTitle.isNotBlank()) Text("《${r.subjectTitle}》", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(4.dp))
        Text(r.abstract, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) overflow = it.hasVisualOverflow })
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${fmtCount(r.usefulCount)} 有用 · ${r.commentsCount} 回应 · ${r.createTime.take(10)}",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.weight(1f))
            if (overflow || open) Text(if (open) "收起" else "展开", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { open = !open }.padding(4.dp))
        }
    }
}

@Composable
fun CreditsScreen(nav: Navigator, entry: Entry, r: Route.CreditsR) {
    val l = entry.state("credits") { Loadable<List<Credit>>() }
    LaunchedEffect(Unit) { if (l.data == null) entry.scope.load(l) { nav.api.credits(r.type, r.id) } }
    DetailScaffold(nav, "${r.title} · 演职员") { pad ->
        val data = l.data
        when {
            data != null -> LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
                data.groupBy { it.category.ifBlank { "其他" } }.forEach { (cat, list) ->
                    item(key = "h$cat") { SectionTitle("$cat · ${list.size}") }
                    items(list, key = { "$cat-${it.id}-${it.character}" }) { c ->
                        ListItem(
                            headlineContent = { Text(c.name) },
                            supportingContent = {
                                val sub = listOf(c.latinName, c.character.takeIf { it != c.category && !it.startsWith(c.category) } ?: "").filter { it.isNotBlank() }.joinToString(" · ")
                                if (sub.isNotBlank()) Text(sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            leadingContent = { Cover(c.avatar, 44.dp) },
                            modifier = Modifier.clickable { nav.push(Route.CelebrityR(c.id, c.name)) },
                        )
                    }
                }
            }
            l.error != null -> ErrorView(l.error!!, Modifier.padding(pad)) { entry.scope.load(l) { nav.api.credits(r.type, r.id) } }
            else -> CenterLoading(Modifier.padding(pad))
        }
    }
}

@Composable
fun CelebrityScreen(nav: Navigator, entry: Entry, r: Route.CelebrityR) {
    val info = entry.state("cel") { Loadable<Celebrity>() }
    val photos = entry.state("celp") { Loadable<Page<Photo>>() }
    val works = entry.state("works") { Paged { start -> nav.api.works(r.id, start) } }
    var sort by remember { mutableStateOf(WorksSort.Mode.DEFAULT) }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) {
        if (info.data == null) entry.scope.load(info) { nav.api.celebrity(r.id) }
        if (photos.data == null) entry.scope.load(photos) { nav.api.celebrityPhotos(r.id, 0) }
    }
    AutoLoad(list, works, entry.scope)
    // 评分/年份排序需要尽量多的条目：有下一页就继续拉（限速器仍每秒 1 次）
    LaunchedEffect(sort, works.items.size, works.hasMore, works.loading) {
        if (sort != WorksSort.Mode.DEFAULT && works.hasMore && !works.loading && works.error == null) {
            works.loadMore(entry.scope)
        }
    }
    val shown = remember(works.items.toList(), sort) { WorksSort.sorted(works.items.toList(), sort) }
    val c = info.data
    DetailScaffold(nav, c?.name ?: r.name) { pad ->
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 24.dp)) {
            item { OfflineBadge(nav, "celebrity/${r.id}") { entry.scope.load(info) { nav.api.celebrity(r.id, force = true) } } }
            if (c == null && info.error != null) item { InlineError(info.error!!) { entry.scope.load(info) { nav.api.celebrity(r.id, force = true) } } }
            item {
                Row(Modifier.padding(16.dp)) {
                    Box(Modifier.clickable(enabled = c?.avatarLarge != null) {
                        c?.avatarLarge?.let { nav.push(Route.Images(listOf(Photo("a", it, it, 0, 0)))) }
                    }) { Cover(c?.avatar, 100.dp) }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c?.name ?: r.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        if (!c?.latinName.isNullOrBlank()) Text(c!!.latinName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!c?.shortInfo.isNullOrBlank()) Text(c!!.shortInfo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            if (c != null && c.info.isNotEmpty()) item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    c.info.forEach { (k, v) ->
                        Row { Text(k, Modifier.width(88.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline); Text(v, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            item {
                val ph = photos.data
                SectionTitle("照片", if (ph != null && ph.items.isNotEmpty()) "全部 ${ph.total}" else null) {
                    nav.push(Route.PhotosR("celebrity", "", r.id, c?.name ?: r.name))
                }
                when {
                    ph != null -> if (ph.items.isEmpty()) Text("暂无照片", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outline) else PhotoStrip(nav, ph.items)
                    photos.error != null -> InlineError(photos.error!!) { entry.scope.load(photos) { nav.api.celebrityPhotos(r.id, 0) } }
                    else -> InlineLoading()
                }
            }
            item {
                SectionTitle(if (works.total > 0) "作品 · ${works.total}" else "作品")
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorksSort.Mode.entries.forEach { m ->
                        FilterChip(selected = sort == m, onClick = { sort = m }, label = { Text(m.label) })
                    }
                }
                if (sort != WorksSort.Mode.DEFAULT && works.hasMore) {
                    Text("正在加载更多以便排序…", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }
            items(shown, key = { "w" + it.subject.id + it.roles.joinToString() + sort.name }) { w ->
                SubjectRow(w.subject, { nav.openSubject(w.subject) }, trailingNote = listOfNotNull(
                    w.roles.joinToString("、").takeIf { it.isNotBlank() },
                    w.subject.year.takeIf { it.isNotBlank() },
                    w.subject.rating?.let { "%.1f".format(it) },
                ).joinToString(" · "))
            }
            pagedFooter(works, entry.scope, "暂无作品")
        }
    }
}

@Composable
fun ReviewsScreen(nav: Navigator, entry: Entry, r: Route.ReviewsR) {
    val p = entry.state("reviews") { Paged { start -> nav.api.reviews(r.type, r.id, start) } }
    val st = rememberLazyListState()
    AutoLoad(st, p, entry.scope)
    DetailScaffold(nav, "${r.title} · ${if (r.type == "book") "书评" else "影评"}") { pad ->
        if (p.items.isEmpty() && p.error != null) ErrorView(p.error!!, Modifier.padding(pad)) { p.retry(entry.scope) }
        else LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = pad) {
            items(p.items, key = { it.id }) { ReviewCard(it) { nav.push(Route.ReviewR(it.id, it)) }; HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) }
            pagedFooter(p, entry.scope, "还没有长评")
        }
    }
}

@Composable
fun ReviewScreen(nav: Navigator, entry: Entry, r: Route.ReviewR) {
    val l = entry.state("review") { Loadable<Review>() }
    LaunchedEffect(Unit) { if (l.data == null) entry.scope.load(l) { nav.api.review(r.id) } }
    val rv = l.data
    LaunchedEffect(rv) {
        rv?.let {
            nav.prefs.addHistory(HistoryItem("review", it.brief.id, "", it.brief.title, null, it.brief.subjectTitle))
        }
    }
    val link = MaterialTheme.colorScheme.primary
    val fontLevel = nav.prefs.reviewFontSize
    val bodySp = when (fontLevel) { 0 -> 16.sp; 2 -> 21.sp; else -> 18.sp }
    val bodyLh = when (fontLevel) { 0 -> 26.sp; 2 -> 34.sp; else -> 30.sp }
    val blocks = remember(rv, link) { rv?.let { parseDoubanHtml(it.html, it.photos, link) } ?: emptyList() }
    val b = rv?.brief ?: r.preview
    val listState = rememberLazyListState()
    val progress by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total <= 1) 0f
            else {
                val last = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf 0f
                ((last.index + 1).toFloat() / total).coerceIn(0f, 1f)
            }
        }
    }
    var fontSheet by remember { mutableStateOf(false) }
    val saved = rv != null && nav.prefs.isReviewSaved(rv.brief.id)
    DetailScaffold(nav, b?.subjectTitle?.let { "评《$it》" } ?: "长评", actions = {
        IconButton(onClick = { fontSheet = true }) { Icon(Icons.Outlined.TextFields, "字号") }
        if (rv != null) {
            IconButton(onClick = { nav.prefs.toggleReview(rv.brief) }) {
                Icon(if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder, if (saved) "取消收藏" else "收藏")
            }
            IconButton(onClick = { nav.share(rv.brief.title, rv.url) }) { Icon(Icons.Outlined.Share, "分享") }
            IconButton(onClick = { nav.openExternal(rv.url) }) { Icon(Icons.Outlined.OpenInBrowser, "在浏览器打开") }
        }
    }) { pad ->
        if (rv == null && l.error != null) { ErrorView(l.error!!, Modifier.padding(pad)) { entry.scope.load(l) { nav.api.review(r.id) } }; return@DetailScaffold }
        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(2.dp))
            LazyColumn(
                Modifier.fillMaxSize(), state = listState,
                contentPadding = PaddingValues(top = 8.dp, bottom = pad.calculateBottomPadding() + 40.dp, start = 20.dp, end = 20.dp),
            ) {
                item {
                    Text(b?.title ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(b?.user?.avatar, 28.dp); Spacer(Modifier.width(8.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(b?.user?.name ?: "", style = MaterialTheme.typography.labelLarge)
                                if (b?.rating != null) { Spacer(Modifier.width(8.dp)); Stars(b.rating * 2.0, 12.dp) }
                            }
                            Text(listOfNotNull(b?.createTime?.take(16), rv?.ipLocation?.takeIf { it.isNotBlank() }).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    if (rv?.spoiler == true) Text("这篇长评可能有剧透", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 10.dp))
                    Spacer(Modifier.height(20.dp))
                }
                if (rv == null) item { InlineLoading() }
                else {
                    item {
                        ArticleBody(
                            blocks,
                            onImage = { ph ->
                                val all = blocks.filterIsInstance<Block.Img>().map { it.photo }
                                nav.push(Route.Images(all, all.indexOf(ph).coerceAtLeast(0)))
                            },
                            fontSp = bodySp,
                            lineSp = bodyLh,
                        )
                    }
                    item {
                        Text("${fmtCount(rv.brief.usefulCount)} 有用 · ${rv.brief.commentsCount} 回应 · ${fmtCount(rv.readCount)} 阅读",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 24.dp))
                    }
                }
            }
        }
    }
    if (fontSheet) {
        AlertDialog(
            onDismissRequest = { fontSheet = false },
            title = { Text("长评字号") },
            text = {
                val opts = listOf("小", "中", "大")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    opts.forEachIndexed { i, o ->
                        SegmentedButton(fontLevel == i, { nav.prefs.setReviewFont(i) }, SegmentedButtonDefaults.itemShape(i, opts.size)) { Text(o) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { fontSheet = false }) { Text("完成") } },
        )
    }
}

@Composable
fun PhotosScreen(nav: Navigator, entry: Entry, r: Route.PhotosR) {
    val p = entry.state("photos") {
        Paged { start -> if (r.kind == "celebrity") nav.api.celebrityPhotos(r.id, start) else nav.api.photos(r.type, r.id, start) }
    }
    val st = rememberLazyGridState()
    AutoLoad(st, p, entry.scope)
    DetailScaffold(nav, "${r.title} · ${if (r.kind == "celebrity") "照片" else "剧照"}") { pad ->
        if (p.items.isEmpty() && p.error != null) ErrorView(p.error!!, Modifier.padding(pad)) { p.retry(entry.scope) }
        else LazyVerticalGrid(GridCells.Adaptive(110.dp), Modifier.fillMaxSize(), state = st, contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(p.items, key = { _, it -> it.id }) { i, ph ->
                AsyncImage(ph.thumb, null, Modifier.aspectRatio(1f).clickable { nav.push(Route.Images(p.items.toList(), i)) }, contentScale = ContentScale.Crop)
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                    when {
                        p.error != null -> TextButton(onClick = { p.retry(entry.scope) }) { Text("${p.error} · 重试") }
                        p.loading -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        !p.hasMore -> Text("没有更多了", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}
