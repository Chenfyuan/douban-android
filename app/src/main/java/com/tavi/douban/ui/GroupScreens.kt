package com.tavi.douban.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.tavi.douban.data.*

@Composable
fun GroupScreen(nav: Navigator, entry: Entry, r: Route.GroupR) {
    val info = entry.state("g") { Loadable<Group>() }
    // 0 默认 / 1 热门 / 2 最新（sortby=hot|new）
    var sort by remember { mutableIntStateOf(entry.state("sort") { intArrayOf(0) }[0]) }
    val sorts = listOf("默认", "热门", "最新")
    val p = entry.state("topics$sort") { Paged { start -> nav.api.topics(r.id, start, sort = listOf("", "hot", "new")[sort]) } }
    val st = rememberLazyListState()
    LaunchedEffect(Unit) { if (info.data == null) entry.scope.load(info) { nav.api.group(r.id) } }
    AutoLoad(st, p, entry.scope)
    val g = info.data
    val name = g?.name ?: r.name
    val saved = nav.prefs.isGroupSaved(r.id)
    DetailScaffold(nav, name, actions = {
        IconButton(onClick = { nav.prefs.toggleGroup(Group(r.id, name, g?.avatar, 0, "")) }) {
            Icon(if (saved) Icons.Filled.Star else Icons.Outlined.StarOutline, if (saved) "取消收藏" else "收藏小组")
        }
    }) { pad ->

        LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = pad) {
            item { OfflineBadge(nav, "group/${r.id}") { entry.scope.load(info) { nav.api.group(r.id, force = true) } } }
            if (g == null && info.error != null) item { InlineError(info.error!!) { entry.scope.load(info) { nav.api.group(r.id, force = true) } } }
            if (g != null) item {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(g.avatar, 52.dp); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("${fmtCount(g.memberCount)} 个${g.memberName.ifBlank { "成员" }}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                    }
                }
                if (g.desc.isNotBlank()) { Expandable(g.desc, 3); Spacer(Modifier.height(8.dp)) }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sorts.forEachIndexed { i, label ->
                        FilterChip(sort == i, { if (sort != i) { sort = i; entry.state("sort") { intArrayOf(0) }[0] = i } }, label = { Text(label) })
                    }
                }
            }
            items(p.items, key = { it.id }) { t -> TopicRow(t) { nav.push(Route.TopicR(t.id, t)) } }
            pagedFooter(p, entry.scope, "小组里还没有话题")
        }
    }
}

@Composable
private fun TopicRow(t: Topic, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(t.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(listOfNotNull(t.author?.name, "${t.commentsCount} 回应", t.updateTime.takeIf { it.isNotBlank() }?.drop(5)?.take(11), if (t.isElite) "精华" else null).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1)
        }
        if (t.cover != null) {
            Spacer(Modifier.width(12.dp))
            AsyncImage(t.cover, null, Modifier.size(64.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun TopicScreen(nav: Navigator, entry: Entry, r: Route.TopicR) {
    val l = entry.state("topic") { Loadable<TopicDetail>() }
    val popular = entry.state("pop") { mutableStateOf<List<Comment>>(emptyList()) }
    val forceComments = entry.state("force_comments") { booleanArrayOf(false) }
    val p = entry.state("comments") {
        Paged { start ->
            val force = start == 0 && forceComments[0]
            if (force) forceComments[0] = false
            nav.api.comments(r.id, start, force = force).also { if (start == 0) popular.value = it.popular }.page
        }
    }
    val st = rememberLazyListState()
    LaunchedEffect(Unit) { if (l.data == null) entry.scope.load(l) { nav.api.topic(r.id) } }
    LaunchedEffect(l.data) {
        l.data?.let { d ->
            nav.prefs.addHistory(HistoryItem("topic", d.topic.id, "", d.topic.title, d.topic.cover, d.group?.name ?: ""))
        }
    }
    // 正文加载完再拉回复，避免同时排队两个请求让首屏变慢
    if (l.data != null) AutoLoad(st, p, entry.scope)
    val d = l.data
    val t = d?.topic ?: r.preview
    val link = MaterialTheme.colorScheme.primary
    val blocks = remember(d) {
        d ?: return@remember emptyList()
        val byId = d.photos.associateBy { "img_" + it.id }
        val parsed = parseDoubanHtml(d.html, byId, link)
        val shown = parsed.filterIsInstance<Block.Img>().map { it.photo.id }.toSet()
        parsed + d.photos.filter { it.id !in shown }.map { Block.Img(it, it.desc) }
    }
    DetailScaffold(nav, d?.group?.name ?: "帖子", actions = {
        if (d != null) {
            IconButton(onClick = { nav.share(d.topic.title, d.url) }) { Icon(Icons.Outlined.Share, "分享") }
            IconButton(onClick = { nav.openExternal(d.url) }) { Icon(Icons.Outlined.OpenInBrowser, "在浏览器打开") }
        }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 24.dp)) {
            item {
                OfflineBadge(nav, "group/topic/${r.id}") {
                    entry.scope.load(l) { nav.api.topic(r.id, force = true) }
                    forceComments[0] = true
                    p.reset(entry.scope)
                }
            }
            if (d == null && l.error != null) item { InlineError(l.error!!) { entry.scope.load(l) { nav.api.topic(r.id, force = true) } } }
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(t?.title ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(t?.author?.avatar, 28.dp); Spacer(Modifier.width(8.dp))
                        Column {
                            Text(t?.author?.name ?: "", style = MaterialTheme.typography.labelLarge)
                            Text(listOfNotNull(t?.createTime?.take(16), d?.ipLocation?.takeIf { it.isNotBlank() }).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Spacer(Modifier.weight(1f))
                        d?.group?.let { g -> AssistChip(onClick = { nav.push(Route.GroupR(g.id, g.name)) }, label = { Text(g.name, maxLines = 1) }) }
                    }
                    Spacer(Modifier.height(18.dp))
                    if (d == null) InlineLoading()
                    else ArticleBody(blocks, onImage = { ph -> val all = blocks.filterIsInstance<Block.Img>().map { it.photo }; nav.push(Route.Images(all, all.indexOf(ph).coerceAtLeast(0))) })
                }
            }
            if (d != null) {
                if (popular.value.isNotEmpty()) {
                    item { SectionTitle("最赞回应") }
                    items(popular.value, key = { "p" + it.id }) { CommentRow(nav, it, null) }
                }
                item { SectionTitle(if (t != null) "全部回应 · ${t.commentsCount}" else "全部回应") }
                items(p.items, key = { "c" + it.id }) { CommentRow(nav, it, d.topic.author?.id) }
                pagedFooter(p, entry.scope, "还没有回应")
            }
        }
    }
}

@Composable
private fun CommentRow(nav: Navigator, c: Comment, opId: String?) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Avatar(c.author?.avatar, 30.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.author?.name ?: "", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                if (opId != null && c.author?.id == opId) {
                    Spacer(Modifier.width(6.dp))
                    Text("楼主", style = MaterialTheme.typography.labelSmall, color = cs.primary,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(cs.primaryContainer.copy(alpha = 0.5f)).padding(horizontal = 4.dp, vertical = 1.dp))
                }
                Spacer(Modifier.weight(1f))
                if (c.voteCount > 0) Text("${c.voteCount} 赞", style = MaterialTheme.typography.labelSmall, color = cs.outline)
            }
            if (c.refText != null) {
                Text("${c.refAuthor ?: ""}：${c.refText}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(cs.surfaceContainer).padding(8.dp))
            }
            if (c.text.isNotBlank()) SelectionContainer {
                Text(c.text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 26.sp), modifier = Modifier.padding(top = 4.dp))
            }
            if (c.photos.isNotEmpty()) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                c.photos.forEachIndexed { i, ph ->
                    AsyncImage(ph.thumb, null, Modifier.size(96.dp).clip(RoundedCornerShape(6.dp)).clickable { nav.push(Route.Images(c.photos, i)) }, contentScale = ContentScale.Crop)
                }
            }
            Text(listOfNotNull(c.createTime.take(16), c.ipLocation.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = cs.outline, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
