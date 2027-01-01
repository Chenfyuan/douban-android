package com.tavi.douban.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tavi.douban.data.*

// —— 豆列 ——

@Composable
fun DoulistsScreen(nav: Navigator, entry: Entry, r: Route.DoulistsR) {
    val p = entry.state("dl") { Paged { start -> nav.api.relatedDoulists(r.type, r.id, start) } }
    val st = rememberLazyListState()
    AutoLoad(st, p, entry.scope)
    DetailScaffold(nav, "收录「${r.title}」的豆列") { pad ->
        if (p.items.isEmpty() && p.error != null) { ErrorView(p.error!!, Modifier.padding(pad)) { p.retry(entry.scope) }; return@DetailScaffold }
        LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = pad) {
            items(p.items, key = { it.id }) { d -> DoulistRow(d) { nav.push(Route.DoulistR(d.id, d.title)) } }
            pagedFooter(p, entry.scope, "还没有豆列收录它")
        }
    }
}

@Composable
fun DoulistRow(d: Doulist, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Cover(d.cover, 56.dp, ratio = 1f)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(d.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(d.owner.ifBlank { null }, "${d.itemsCount} 个条目", "${fmtCount(d.followersCount)} 关注").joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1)
        }
    }
}

@Composable
fun DoulistScreen(nav: Navigator, entry: Entry, r: Route.DoulistR) {
    val p = entry.state("items") { Paged { start -> nav.api.doulistItems(r.id, start) } }
    val st = rememberLazyListState()
    AutoLoad(st, p, entry.scope)
    DetailScaffold(nav, r.title.ifBlank { "豆列" }) { pad ->
        if (p.items.isEmpty() && p.error != null) { ErrorView(p.error!!, Modifier.padding(pad)) { p.retry(entry.scope) }; return@DetailScaffold }
        LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = pad) {
            if (p.total > 0) item {
                Text("共 ${p.total} 个条目（只显示书影音）", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            items(p.items, key = { it.subject.type + it.subject.id }) { it ->
                Column {
                    SubjectRow(it.subject, { nav.openSubject(it.subject) }, trailingNote = it.subject.typeName)
                    if (it.comment.isNotBlank()) Text("“${it.comment}”", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
                }
            }
            pagedFooter(p, entry.scope, "豆列是空的")
        }
    }
}

// —— 看过 ——

/** 标记看过 / 修改一句话短评 */
@Composable
fun WatchedDialog(nav: Navigator, s: Subject, onDismiss: () -> Unit) {
    val old = nav.prefs.watchedOf(s.type, s.id)
    var note by remember { mutableStateOf(old?.note ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (old == null) "标记看过" else "我的一句话") },
        text = {
            Column {
                Text(s.title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(note, { note = it.take(140) }, placeholder = { Text("写一句话短评（可不填，只存在手机里）") },
                    modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4)
            }
        },
        confirmButton = { TextButton({ nav.prefs.markWatched(s, note); onDismiss() }) { Text("保存") } },
        dismissButton = {
            if (old != null) TextButton({ nav.prefs.unmarkWatched(s.type, s.id); onDismiss() }) { Text("取消看过") }
            else TextButton(onDismiss) { Text("取消") }
        },
    )
}

@Composable
fun WatchedListScreen(nav: Navigator) {
    val items = nav.prefs.watched
    var editing by remember { mutableStateOf<Subject?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    DetailScaffold(nav, "看过", snackbarHostState = snackbar) { pad ->
        if (items.isEmpty()) CenterMessage("详情页点「看过」就会出现在这里", Modifier.padding(pad))
        else LazyColumn(contentPadding = pad) {
            items(items, key = { it.subject.type + it.subject.id }) { w ->
                Column(Modifier.clickable { nav.openSubject(w.subject) }) {
                    SubjectRow(w.subject, { nav.openSubject(w.subject) }, trailingNote = w.subject.typeName)
                    Row(Modifier.padding(start = 16.dp, end = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(w.note.ifBlank { "还没写一句话" }, style = MaterialTheme.typography.bodySmall,
                            color = if (w.note.isBlank()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f))
                        TextButton({ editing = w.subject }) { Text("编辑") }
                        TextButton({
                            val removed = nav.prefs.unmarkWatched(w.subject.type, w.subject.id)
                            if (removed != null) {
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    if (snackbar.showSnackbar("已从看过移除「${removed.subject.title}」", actionLabel = "撤销", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                                        nav.prefs.restoreWatched(removed)
                                    }
                                }
                            }
                        }) { Text("移除") }
                    }
                }
            }
        }
    }
    editing?.let { WatchedDialog(nav, it) { editing = null } }
}

// —— 每日一张卡片 ——

@Composable
fun DailyCard(nav: Navigator, hot: List<Subject>) {
    val picked = remember(nav.prefs.wantList, hot.isNotEmpty()) { runCatching { DailyPick.pick(nav.prefs.wantList, hot) }.getOrNull() } ?: return
    val (s, fromWant) = picked
    LaunchedEffect(Unit) {
        if (!nav.dailyShownRecorded) { nav.dailyShownRecorded = true; nav.prefs.record(Stats.DAILY_SHOWN) }
    }
    ElevatedCard(
        onClick = { nav.prefs.record(Stats.DAILY_CLICK); nav.openSubject(s) },
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(s.cover, 64.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (fromWant) "今日一部 · 来自你的想看" else "今日一部 · 热门推荐", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
                Text(s.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                RatingLine(s.rating, s.ratingCount)
                if (s.subtitle.isNotBlank()) Text(s.subtitle, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// —— 使用统计（纯本地） ——

@Composable
fun StatsScreen(nav: Navigator) {
    val prefs = nav.prefs
    @Suppress("UNUSED_VARIABLE") val v = prefs.statsVersion // 订阅变化
    val st = prefs.stats
    var cleared by remember { mutableStateOf(false) }
    val rows = listOf(
        "最近 7 天打开天数" to "${st.days7(Stats.OPEN)} 天",
        "每日卡片展示次数" to "${st.count7(Stats.DAILY_SHOWN)} 次",
        "每日卡片点击次数" to "${st.count7(Stats.DAILY_CLICK)} 次",
        "从上映提醒通知打开" to "${st.count7(Stats.RELEASE_NOTIFY)} 次",
        "从深链打开" to "${st.count7(Stats.DEEPLINK)} 次",
        "新增「看过」" to "${st.count7(Stats.WATCHED_ADD)} 条",
        "新增「想看」" to "${st.count7(Stats.WANT_ADD)} 条",
    )
    DetailScaffold(nav, "使用统计") { pad ->
        LazyColumn(contentPadding = pad) {
            item { SectionTitle("最近 7 天") }
            items(rows) { (k, value) ->
                ListItem(headlineContent = { Text(k) }, trailingContent = { Text(value, style = MaterialTheme.typography.titleMedium) })
            }
            item {
                ListItem(
                    headlineContent = { Text("清空统计") },
                    supportingContent = { Text(if (cleared) "已清空" else "只清这些计数，不影响想看、看过和历史") },
                    modifier = Modifier.clickable { prefs.clearStats(); cleared = true },
                )
            }
            item {
                Text("统计只保存在这台手机上，不上传，也不会因此发出任何网络请求。展示次数按每次启动应用记一次。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(16.dp))
            }
        }
    }
}
