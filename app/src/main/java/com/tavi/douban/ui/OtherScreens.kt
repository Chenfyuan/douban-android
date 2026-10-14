package com.tavi.douban.ui

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tavi.douban.data.*

private class SearchState(nav: Navigator) {
    var input by mutableStateOf("")
    var query by mutableStateOf("")
    var tab by mutableIntStateOf(0)
    var movies = Paged<Subject> { nav.api.searchMovie(query, it) }
    var books = Paged<Subject> { nav.api.searchBook(query, it) }
    var groups = Paged<Group> { nav.api.searchGroup(query, it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(nav: Navigator, entry: Entry, initialTab: Int = 0) {
    val s = entry.state("search") { SearchState(nav).also { it.tab = initialTab } }
    val focus = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(Unit) { if (s.query.isEmpty()) focus.requestFocus() }
    /** 列表一开始滚动就收起键盘、清掉焦点（不再留光标水滴手柄） */
    @Composable fun ClearFocusOnScroll(ls: androidx.compose.foundation.lazy.LazyListState) {
        LaunchedEffect(ls.isScrollInProgress) { if (ls.isScrollInProgress) { kb?.hide(); fm.clearFocus() } }
    }
    val tabs = listOf("影视", "图书", "小组")
    fun submit() {
        val q = s.input.trim(); if (q.isEmpty()) return
        kb?.hide(); fm.clearFocus(); s.query = q
        nav.prefs.addSearch(q)
        s.movies = Paged { nav.api.searchMovie(s.query, it) }; s.books = Paged { nav.api.searchBook(s.query, it) }; s.groups = Paged { nav.api.searchGroup(s.query, it) }
        if (s.tab == 0) s.movies.loadMore(entry.scope)
        if (s.tab == 1) s.books.loadMore(entry.scope)
        if (s.tab == 2) s.groups.loadMore(entry.scope)
    }
    Scaffold(topBar = {
        // 不透明背景：列表不会从搜索框和标签底下透出来
        Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.statusBarsPadding()) {
            Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = nav::pop) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
                OutlinedTextField(
                    s.input, { s.input = it }, Modifier.weight(1f).focusRequester(focus),
                    placeholder = { Text(if (s.tab == 2) "搜小组" else "书名、片名、小组…") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    trailingIcon = { if (s.input.isNotEmpty()) IconButton(onClick = { s.input = "" }) { Icon(Icons.Filled.Close, "清空") } },
                    shape = MaterialTheme.shapes.extraLarge,
                )
            }
            PrimaryTabRow(selectedTabIndex = s.tab) {
                tabs.forEachIndexed { i, t -> Tab(s.tab == i, { s.tab = i }, text = { Text(t) }) }
            }
        }
        }
    }) { pad ->
        // 列表从搜索栏和标签下方开始排、并裁剪在这块区域里，不再钻到顶栏底下
        val listMod = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).clipToBounds()
        val listPad = PaddingValues(bottom = pad.calculateBottomPadding())
        if (s.query.isEmpty() || s.input.isEmpty()) {
            val hist = nav.prefs.searchHistory
            if (hist.isEmpty()) { CenterMessage("输入关键词后按回车搜索", Modifier.padding(pad)); return@Scaffold }
            LazyColumn(listMod, contentPadding = listPad) {
                item {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("搜索历史", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { nav.prefs.clearSearch() }) { Text("清空") }
                    }
                }
                items(hist, key = { "h_$it" }) { q ->
                    ListItem(
                        headlineContent = { Text(q) },
                        leadingContent = { Icon(Icons.Outlined.History, null) },
                        trailingContent = { IconButton(onClick = { nav.prefs.removeSearch(q) }) { Icon(Icons.Filled.Close, "删除这条") } },
                        modifier = Modifier.clickable { s.input = q; submit() },
                    )
                }
            }
            return@Scaffold
        }
        when (s.tab) {
            0, 1 -> {
                val p = if (s.tab == 0) s.movies else s.books
                key(s.tab, s.query, p) {
                    val ls = rememberLazyListState()
                    AutoLoad(ls, p, entry.scope)
                    ClearFocusOnScroll(ls)
                    LazyColumn(listMod, state = ls, contentPadding = listPad) {
                        items(p.items, key = { it.type + it.id }) { SubjectRow(it, { nav.openSubject(it) }, trailingNote = if (s.tab == 0) it.typeName else null) }
                        pagedFooter(p, entry.scope, "没有找到相关结果")
                    }
                }
            }
            else -> key(s.query, s.groups) {
                val p = s.groups
                val ls = rememberLazyListState()
                AutoLoad(ls, p, entry.scope)
                ClearFocusOnScroll(ls)
                LazyColumn(listMod, state = ls, contentPadding = listPad) {
                    items(p.items, key = { it.id }) { g ->
                        ListItem(
                            headlineContent = { Text(g.name) },
                            supportingContent = { Text("${fmtCount(g.memberCount)} 个${g.memberName.ifBlank { "成员" }}") },
                            leadingContent = { Avatar(g.avatar, 40.dp) },
                            modifier = Modifier.clickable { nav.push(Route.GroupR(g.id, g.name)) },
                        )
                    }
                    pagedFooter(p, entry.scope, "没有找到相关小组")
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(nav: Navigator) {
    val prefs = nav.prefs
    var cleared by remember { mutableStateOf(false) }
    DetailScaffold(nav, "设置") { pad ->
        LazyColumn(contentPadding = pad) {
            item { SectionTitle("外观") }
            item {
                val opts = listOf("跟随系统", "浅色", "深色")
                Row(Modifier.padding(horizontal = 16.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        opts.forEachIndexed { i, o ->
                            SegmentedButton(prefs.themeMode == i, { prefs.setTheme(i) }, SegmentedButtonDefaults.itemShape(i, opts.size)) { Text(o) }
                        }
                    }
                }
            }
            item {
                ListItem(
                    headlineContent = { Text("动态取色") },
                    supportingContent = { Text("跟随壁纸配色（Android 12 及以上）") },
                    trailingContent = { Switch(prefs.dynamicColor, { prefs.setDynamic(it) }) },
                    modifier = Modifier.clickable { prefs.setDynamic(!prefs.dynamicColor) },
                )
            }
            item { SectionTitle("长评阅读") }
            item {
                val opts = listOf("小", "中", "大")
                Row(Modifier.padding(horizontal = 16.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        opts.forEachIndexed { i, o ->
                            SegmentedButton(prefs.reviewFontSize == i, { prefs.setReviewFont(i) }, SegmentedButtonDefaults.itemShape(i, opts.size)) { Text(o) }
                        }
                    }
                }
            }
            item { SectionTitle("本地库") }
            item {
                ListItem(headlineContent = { Text("浏览历史") }, supportingContent = { Text("${prefs.history.size} 条") },
                    modifier = Modifier.clickable { nav.push(Route.History) })
            }
            item {
                ListItem(headlineContent = { Text("想看") }, supportingContent = { Text("${prefs.wantList.size} 部") },
                    modifier = Modifier.clickable { nav.push(Route.WantList) })
            }
            item {
                ListItem(headlineContent = { Text("我的收藏") },
                    supportingContent = { Text("条目 ${prefs.savedSubjects.size} · 长评 ${prefs.savedReviews.size} · 小组 ${prefs.groups.size}") },
                    modifier = Modifier.clickable { nav.push(Route.Favorites) })
            }
            item {
                ListItem(headlineContent = { Text("看过") }, supportingContent = { Text("${prefs.watched.size} 部") },
                    modifier = Modifier.clickable { nav.push(Route.WatchedList) })
            }
            item {
                ListItem(headlineContent = { Text("年度观影回顾") }, supportingContent = { Text("按「看过」记录统计，可生成分享卡片") },
                    modifier = Modifier.clickable { nav.push(Route.RecapR) })
            }
            item { SectionTitle("提醒") }
            item { ReleaseRemindItem(nav) }
            item {
                ListItem(headlineContent = { Text("使用统计") }, supportingContent = { Text("纯本地，不上传") },
                    modifier = Modifier.clickable { nav.push(Route.StatsR) })
            }
            item { SectionTitle("数据") }
            item {
                ListItem(headlineContent = { Text("崩溃日志") }, supportingContent = { Text("只存在手机里，可复制、可清空") },
                    modifier = Modifier.clickable { nav.push(Route.CrashLogR) })
            }
            item {
                ListItem(
                    headlineContent = { Text("清空离线缓存") },
                    supportingContent = { Text(if (cleared) "已清空" else "打开过的详情和短评存在本机（最多 300 条 / 8 MB），没网也能看；当前约 ${"%.1f".format(nav.api.offline.sizeBytes() / 1048576.0)} MB") },
                    modifier = Modifier.clickable { nav.api.clearCache(); nav.api.clearOffline(); cleared = true },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text("清空浏览历史") },
                    supportingContent = { Text("只清本地记录") },
                    modifier = Modifier.clickable { prefs.clearHistory() },
                )
            }
            item {
                Text("清瓣 0.3.0 · 仅供个人使用\n数据来自豆瓣手机网页（m.douban.com）的公开只读接口，匿名访问，不登录。为避免打扰豆瓣服务器，应用内每秒最多发出 1 个请求。\n私有仓库，不公开发布。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

/** 看图：左右翻页；双指缩放、放大后拖动、双击放大/还原、单击关闭。 */
@Composable
fun ImageScreen(nav: Navigator, r: Route.Images) {
    val pager = rememberPagerState(initialPage = r.index.coerceIn(0, (r.photos.size - 1).coerceAtLeast(0))) { r.photos.size }
    var zoomed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, key = { r.photos[it].id + it }) { i ->
            ZoomableImage(r.photos[i].large, onTap = nav::pop, onZoomChange = { if (pager.currentPage == i) zoomed = it })
        }
        Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (r.photos.size > 1) Text("${pager.currentPage + 1} / ${r.photos.size}", color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
            IconButton(onClick = { nav.openExternal(r.photos[pager.currentPage].large) }) { Icon(Icons.Outlined.OpenInBrowser, "在浏览器打开", tint = Color.White) }
            IconButton(onClick = nav::pop) { Icon(Icons.Filled.Close, "关闭", tint = Color.White) }
        }
    }
}

@Composable
private fun ZoomableImage(url: String, onTap: () -> Unit, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val anim by animateFloatAsState(scale, label = "zoom")
    fun clamp(o: Offset, s: Float): Offset {
        val mx = size.width * (s - 1) / 2; val my = size.height * (s - 1) / 2
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    LaunchedEffect(scale) { onZoomChange(scale > 1.01f) }
    AsyncImage(
        url, "图片", contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent()
                        val multi = ev.changes.count { it.pressed } >= 2
                        if (multi || scale > 1.01f) {
                            val z = ev.calculateZoom(); val pan = ev.calculatePan()
                            scale = (scale * z).coerceIn(1f, 5f)
                            offset = if (scale <= 1.01f) Offset.Zero else clamp(offset + pan, scale)
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { p ->
                        if (scale > 1.01f) { scale = 1f; offset = Offset.Zero }
                        else { scale = 2.5f; offset = clamp(Offset(size.width / 2f - p.x, size.height / 2f - p.y) * 1.5f, 2.5f) }
                    },
                    onTap = { onTap() },
                )
            }
            .graphicsLayer { scaleX = anim; scaleY = anim; translationX = offset.x; translationY = offset.y },
    )
}
