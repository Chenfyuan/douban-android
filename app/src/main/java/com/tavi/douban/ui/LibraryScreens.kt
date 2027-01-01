package com.tavi.douban.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tavi.douban.data.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(nav: Navigator) {
    val items = nav.prefs.history
    var confirm by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    DetailScaffold(nav, "浏览历史", actions = {
        if (items.isNotEmpty()) IconButton(onClick = { confirm = true }) { Icon(Icons.Outlined.Delete, "清空") }
    }, snackbarHostState = snackbar) { pad ->
        if (items.isEmpty()) CenterMessage("还没有浏览记录", Modifier.padding(pad))
        else LazyColumn(contentPadding = pad) {
            items(items, key = { "${it.kind}-${it.type}-${it.id}-${it.at}" }) { h ->
                HistoryRow(
                    h = h,
                    onClick = {
                        when (h.kind) {
                            "subject" -> nav.openSubject(Subject(h.id, h.type.ifBlank { "movie" }, h.title, h.cover, null, 0, h.subtitle))
                            "review" -> nav.push(Route.ReviewR(h.id))
                            "topic" -> nav.push(Route.TopicR(h.id))
                        }
                    },
                    onRemove = {
                        val snapshot = nav.prefs.history
                        if (nav.prefs.removeHistory(h) != null) {
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                if (snackbar.showSnackbar("已移除「${h.title}」", actionLabel = "撤销", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                                    nav.prefs.restoreHistory(snapshot)
                                }
                            }
                        }
                    },
                )
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("清空浏览历史？") },
        text = { Text("只清本地记录，不影响豆瓣账号。") },
        confirmButton = {
            TextButton(onClick = {
                val prev = nav.prefs.clearHistory()
                confirm = false
                if (prev.isNotEmpty()) {
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        if (snackbar.showSnackbar("已清空浏览历史", actionLabel = "撤销", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                            nav.prefs.restoreHistory(prev)
                        }
                    }
                }
            }) { Text("清空") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
    )
}

@Composable
private fun HistoryRow(h: HistoryItem, onClick: () -> Unit, onRemove: () -> Unit) {
    val kindLabel = when (h.kind) {
        "subject" -> when (h.type) { "tv" -> "剧集"; "book" -> "图书"; "music" -> "音乐"; else -> "电影" }
        "review" -> "长评"; "topic" -> "帖子"; else -> h.kind
    }
    val time = remember(h.at) {
        if (h.at <= 0) "" else SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(h.at))
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (h.cover != null) { Cover(h.cover, 52.dp); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(h.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(kindLabel, h.subtitle.takeIf { it.isNotBlank() }, time).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1)
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Outlined.Close, "移除", tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
fun WantListScreen(nav: Navigator) {
    val items = nav.prefs.wantList
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    DetailScaffold(nav, "想看", snackbarHostState = snackbar) { pad ->
        if (items.isEmpty()) CenterMessage("详情页点「想看」就会出现在这里", Modifier.padding(pad))
        else LazyColumn(contentPadding = pad) {
            item { ReleaseRemindItem(nav) }
            items(items, key = { it.type + it.id }) { s ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SubjectRow(s, { nav.openSubject(s) }, trailingNote = s.typeName)
                    }
                    IconButton(onClick = {
                        val removed = nav.prefs.removeWant(s.type, s.id)
                        if (removed != null) {
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                if (snackbar.showSnackbar("已从想看移除「${removed.title}」", actionLabel = "撤销", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                                    nav.prefs.restoreWant(removed)
                                }
                            }
                        }
                    }) {
                        Icon(Icons.Outlined.Close, "移除", tint = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}

@Composable
fun FavoritesScreen(nav: Navigator) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("条目", "长评", "小组")
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    DetailScaffold(nav, "我的收藏", snackbarHostState = snackbar) { pad ->
        Column(Modifier.padding(pad)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
            }
            when (tab) {
                0 -> {
                    val list = nav.prefs.savedSubjects
                    if (list.isEmpty()) CenterMessage("详情页点书签收藏条目", Modifier.fillMaxSize())
                    else LazyColumn {
                        items(list, key = { it.type + it.id }) { item ->
                            val sub = Subject(
                                id = item.id,
                                type = item.type.ifBlank { "movie" },
                                title = item.title,
                                cover = item.cover,
                                rating = item.rating,
                                ratingCount = item.ratingCount,
                                subtitle = item.subtitle,
                            )
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    SubjectRow(sub, { nav.openSubject(sub) }, trailingNote = sub.typeName)
                                }
                                IconButton(onClick = {
                                    val removed = nav.prefs.removeSavedSubject(item.type, item.id)
                                    if (removed != null) {
                                        scope.launch {
                                            snackbar.currentSnackbarData?.dismiss()
                                            if (snackbar.showSnackbar("已取消收藏「${removed.title}」", actionLabel = "撤销", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                                                nav.prefs.restoreSavedSubject(removed)
                                            }
                                        }
                                    }
                                }) {
                                    Icon(Icons.Outlined.Close, "取消收藏", tint = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val list = nav.prefs.savedReviews
                    if (list.isEmpty()) CenterMessage("长评页点书签收藏", Modifier.fillMaxSize())
                    else LazyColumn {
                        items(list, key = { it.id }) { r ->
                            ListItem(
                                headlineContent = { Text(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { if (r.subtitle.isNotBlank()) Text(r.subtitle) },
                                trailingContent = {
                                    IconButton(onClick = {
                                        val removed = nav.prefs.removeSavedReview(r.id)
                                        if (removed != null) {
                                            scope.launch {
                                                snackbar.currentSnackbarData?.dismiss()
                                                if (snackbar.showSnackbar("已取消收藏长评", actionLabel = "撤销", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                                                    nav.prefs.restoreSavedReview(removed)
                                                }
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Close, "取消收藏", tint = MaterialTheme.colorScheme.outline)
                                    }
                                },
                                modifier = Modifier.clickable { nav.push(Route.ReviewR(r.id)) },
                            )
                        }
                    }
                }
                else -> {
                    val list = nav.prefs.groups
                    if (list.isEmpty()) CenterMessage("还没有收藏小组", Modifier.fillMaxSize())
                    else LazyColumn {
                        items(list, key = { it.id }) { g ->
                            ListItem(
                                headlineContent = { Text(g.name) },
                                leadingContent = { Avatar(g.avatar, 40.dp) },
                                trailingContent = {
                                    IconButton(onClick = {
                                        val removed = nav.prefs.removeGroup(g.id)
                                        if (removed != null) {
                                            scope.launch {
                                                snackbar.currentSnackbarData?.dismiss()
                                                if (snackbar.showSnackbar("已取消收藏「${removed.name}」", actionLabel = "撤销", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                                                    nav.prefs.restoreGroup(removed)
                                                }
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Outlined.Close, "取消收藏", tint = MaterialTheme.colorScheme.outline)
                                    }
                                },
                                modifier = Modifier.clickable { nav.push(Route.GroupR(g.id, g.name)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InterestsScreen(nav: Navigator, entry: Entry, r: Route.InterestsR) {
    var order by remember { mutableStateOf("hot") }
    val p = entry.state("int-$order") {
        Paged { start -> nav.api.interests(r.type, r.id, start, order) }
    }
    val st = androidx.compose.foundation.lazy.rememberLazyListState()
    AutoLoad(st, p, entry.scope)
    DetailScaffold(nav, "${r.title} · 短评") { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val opts = listOf("hot" to "热门", "" to "最新")
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    opts.forEachIndexed { i, (v, label) ->
                        SegmentedButton(order == v, { order = v }, SegmentedButtonDefaults.itemShape(i, opts.size)) { Text(label) }
                    }
                }
            }
            if (p.items.isEmpty() && p.error != null) ErrorView(p.error!!) { p.retry(entry.scope) }
            else LazyColumn(Modifier.fillMaxSize(), state = st) {
                items(p.items, key = { it.id }) { InterestCard(it) }
                pagedFooter(p, entry.scope, "还没有短评")
            }
        }
    }
}

@Composable
fun InterestCard(i: Interest) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(i.user?.avatar, 22.dp)
            Spacer(Modifier.width(8.dp))
            Text(i.user?.name ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (i.rating != null) { Spacer(Modifier.width(8.dp)); Stars(i.rating * 2.0, 11.dp) }
            Spacer(Modifier.weight(1f))
            Text(i.createTime.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
        if (i.comment.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(i.comment, style = MaterialTheme.typography.bodyMedium)
        }
        if (i.voteCount > 0) {
            Spacer(Modifier.height(4.dp))
            Text("${fmtCount(i.voteCount)} 有用", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}
