package com.tavi.douban.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.tavi.douban.data.Subject
import kotlinx.coroutines.launch

private class ListTab(val title: String, val collection: String)

/** 电影页可选榜单：热门榜 / 正在热映 / 即将上映 / 实时热门 */
private val movieCollections = listOf(
    ListTab("热门榜", "movie_hot_gaia"),
    ListTab("正在热映", "movie_showing"),
    ListTab("即将上映", "movie_soon"),
    ListTab("Top250", "movie_top250"),
    ListTab("实时热门", "movie_real_time_hotest"),
)

private val bookCollections = listOf(
    ListTab("畅销", "book_bestseller"),
    ListTab("热门", "book_hot"),
    ListTab("Top250", "book_top250"),
    ListTab("高分", "book_score"),
    ListTab("虚构", "book_fiction"),
    ListTab("非虚构", "book_nonfiction"),
)

private val musicCollections = listOf(
    ListTab("热门新唱片", "music_hot"),
    ListTab("华语新碟", "music_chinese"),
)

private val listTabs = listOf(
    ListTab("热门电影", "movie_hot_gaia"),
    ListTab("热门剧集", "tv_hot"),
    ListTab("图书畅销榜", "book_bestseller"),
)

private val barTabs = listOf(
    BarTab("电影", Icons.Filled.Movie, Icons.Outlined.Movie),
    BarTab("剧集", Icons.Filled.LiveTv, Icons.Outlined.LiveTv),
    BarTab("图书", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    BarTab("音乐", Icons.Filled.MusicNote, Icons.Outlined.MusicNote),
    BarTab("小组", Icons.Filled.Groups, Icons.Outlined.Groups),
)

private class HomeState(nav: Navigator) {
    val lists = listTabs.map { t -> Paged<Subject> { start -> nav.api.collection(t.collection, start) } }
    // 电影页子榜
    val movieLists = movieCollections.map { t -> Paged<Subject> { start -> nav.api.collection(t.collection, start) } }
    var movieSub by mutableIntStateOf(0)
    // 图书 / 音乐子榜
    val bookLists = bookCollections.map { t -> Paged<Subject> { start -> nav.api.collection(t.collection, start) } }
    var bookSub by mutableIntStateOf(0)
    val musicLists = musicCollections.map { t -> Paged<Subject> { start -> nav.api.collection(t.collection, start) } }
    var musicSub by mutableIntStateOf(0)
    val movieListStates = List(movieCollections.size) { LazyListState() }
    val tvListState = LazyListState()
    val bookListStates = List(bookCollections.size) { LazyListState() }
    val musicListStates = List(musicCollections.size) { LazyListState() }
    val groupListState = LazyListState()
    var refreshing by mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: Navigator, entry: Entry) {
    val s = entry.state("home") { HomeState(nav) }
    val pager = rememberPagerState { barTabs.size }
    val scope = rememberCoroutineScope()
    val backdrop = rememberLayerBackdrop()
    val title = when (pager.currentPage) {
        0 -> movieCollections[s.movieSub].title
        1 -> listTabs[1].title
        2 -> bookCollections[s.bookSub].title
        3 -> musicCollections[s.musicSub].title
        else -> "我的小组"
    }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.layerBackdrop(backdrop),
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = { Text(title, fontWeight = FontWeight.SemiBold) },
                    actions = {
                        IconButton(onClick = { nav.push(Route.TagR("")) }) { Icon(Icons.AutoMirrored.Outlined.Label, "标签发现") }
                        IconButton(onClick = { nav.push(Route.History) }) { Icon(Icons.Outlined.History, "浏览历史") }
                        IconButton(onClick = { nav.push(Route.WantList) }) { Icon(Icons.Outlined.FavoriteBorder, "想看") }
                        IconButton(onClick = { nav.push(Route.Favorites) }) { Icon(Icons.Outlined.BookmarkBorder, "收藏") }
                        IconButton(onClick = { nav.push(Route.Search) }) { Icon(Icons.Outlined.Search, "搜索") }
                        IconButton(onClick = { nav.push(Route.Settings) }) { Icon(Icons.Outlined.Settings, "设置") }
                    },
                    windowInsets = WindowInsets.statusBars,
                )
            },
        ) { pad ->
            HorizontalPager(pager, Modifier.padding(pad).fillMaxSize(), beyondViewportPageCount = 1) { page ->
                when (page) {
                    0 -> MoviePane(nav, entry, s)
                    1 -> {
                        val p = s.lists[1]
                        val st = s.tvListState
                        AutoLoad(st, p, entry.scope)
                        PullToRefreshBox(
                            isRefreshing = p.loading && p.items.isNotEmpty() && s.refreshing,
                            onRefresh = { s.refreshing = true; nav.api.clearCache(); p.reset(entry.scope) },
                        ) {
                            LaunchedEffect(p.loading) { if (!p.loading) s.refreshing = false }
                            if (p.items.isEmpty() && !p.loadedOnce && p.error == null) CenterLoading()
                            else LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = PaddingValues(bottom = FloatingBarReserve)) {
                                itemsIndexed(p.items, key = { i, it -> "${it.id}-$i" }) { i, it ->
                                    RankRow(i, it) { nav.openSubject(it) }
                                }
                                pagedFooter(p, entry.scope)
                            }
                        }
                    }
                    2 -> CollectionPane(nav, entry, s, s.bookLists, bookCollections, s.bookSub, { s.bookSub = it }, s.bookListStates)
                    3 -> CollectionPane(nav, entry, s, s.musicLists, musicCollections, s.musicSub, { s.musicSub = it }, s.musicListStates)
                    else -> GroupsPane(nav, s.groupListState)
                }
            }
        }
        FloatingBottomBar(
            tabs = barTabs,
            selected = pager.currentPage,
            pageOffset = { pager.currentPage + pager.currentPageOffsetFraction },
            backdrop = backdrop,
            onSelect = { i -> scope.launch { pager.animateScrollToPage(i) } },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoviePane(nav: Navigator, entry: Entry, s: HomeState) {
    val p = s.movieLists[s.movieSub]
    val st = s.movieListStates[s.movieSub]
    AutoLoad(st, p, entry.scope)
    PullToRefreshBox(
        isRefreshing = p.loading && p.items.isNotEmpty() && s.refreshing,
        onRefresh = { s.refreshing = true; nav.api.clearCache(); p.reset(entry.scope) },
    ) {
        LaunchedEffect(p.loading) { if (!p.loading) s.refreshing = false }
        Column(Modifier.fillMaxSize()) {
            ScrollableTabRow(
                selectedTabIndex = s.movieSub,
                edgePadding = 12.dp,
                divider = {},
            ) {
                movieCollections.forEachIndexed { i, t ->
                    Tab(
                        selected = s.movieSub == i,
                        onClick = {
                            if (s.movieSub != i) {
                                s.movieSub = i
                                if (!s.movieLists[i].loadedOnce) s.movieLists[i].loadMore(entry.scope)
                            }
                        },
                        text = { Text(t.title) },
                    )
                }
            }
            key(s.movieSub) {
                if (p.items.isEmpty() && !p.loadedOnce && p.error == null) CenterLoading()
                else LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = PaddingValues(bottom = FloatingBarReserve)) {
                // 即将上映 / 正在热映 顶部也给一个横向预览（当前子榜不是热门榜时跳过，避免重复）
                if (s.movieSub == 0) {
                    item(key = "__daily") { DailyCard(nav, p.items) }
                    item(key = "__soon_strip") {
                        SoonStrip(nav, entry, s)
                    }
                }
                itemsIndexed(p.items, key = { i, it -> "${it.id}-$i" }) { i, it ->
                    RankRow(i, it) { nav.openSubject(it) }
                }
                pagedFooter(p, entry.scope)
                }
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollectionPane(
    nav: Navigator,
    entry: Entry,
    s: HomeState,
    lists: List<Paged<Subject>>,
    tabs: List<ListTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    listStates: List<LazyListState>,
) {
    val p = lists[selected]
    val st = listStates[selected]
    AutoLoad(st, p, entry.scope)
    PullToRefreshBox(
        isRefreshing = p.loading && p.items.isNotEmpty() && s.refreshing,
        onRefresh = { s.refreshing = true; nav.api.clearCache(); p.reset(entry.scope) },
    ) {
        LaunchedEffect(p.loading) { if (!p.loading) s.refreshing = false }
        Column(Modifier.fillMaxSize()) {
            ScrollableTabRow(selectedTabIndex = selected, edgePadding = 12.dp, divider = {}) {
                tabs.forEachIndexed { i, t ->
                    Tab(
                        selected = selected == i,
                        onClick = {
                            if (selected != i) {
                                onSelect(i)
                                if (!lists[i].loadedOnce) lists[i].loadMore(entry.scope)
                            }
                        },
                        text = { Text(t.title) },
                    )
                }
            }
            key(selected) {
                if (p.items.isEmpty() && !p.loadedOnce && p.error == null) CenterLoading()
                else LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = PaddingValues(bottom = FloatingBarReserve)) {
                    itemsIndexed(p.items, key = { i, it -> "${it.id}-$i" }) { i, it ->
                        RankRow(i, it) { nav.openSubject(it) }
                    }
                    pagedFooter(p, entry.scope)
                }
            }
        }
    }
}

@Composable
private fun SoonStrip(nav: Navigator, entry: Entry, s: HomeState) {
    val soon = s.movieLists[2] // movie_soon
    val showing = s.movieLists[1] // movie_showing
    LaunchedEffect(Unit) {
        if (!showing.loadedOnce && !showing.loading) showing.loadMore(entry.scope)
        if (!soon.loadedOnce && !soon.loading) soon.loadMore(entry.scope)
    }
    Column {
        if (showing.items.isNotEmpty()) {
            SectionTitle("正在热映", "全部") { s.movieSub = 1 }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(showing.items.take(10), key = { "sh" + it.id }) { PosterCard(it) { nav.openSubject(it) } }
            }
        }
        if (soon.items.isNotEmpty()) {
            SectionTitle("即将上映", "全部") { s.movieSub = 2 }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(soon.items.take(10), key = { "so" + it.id }) { PosterCard(it) { nav.openSubject(it) } }
            }
            Spacer(Modifier.height(8.dp))
            Text("热门榜", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp))
        }
    }
}

@Composable
private fun PosterCard(s: Subject, onClick: () -> Unit) {
    Column(Modifier.width(96.dp).clickable(onClick = onClick)) {
        Cover(s.cover, 96.dp)
        Text(s.title, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        if (s.rating != null) Text("%.1f".format(s.rating), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun RankRow(i: Int, it: Subject, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            "${i + 1}", style = MaterialTheme.typography.labelLarge,
            color = if (i < 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp).width(22.dp),
        )
        Box(Modifier.weight(1f)) { SubjectRow(it, onClick) }
    }
}

@Composable
private fun GroupsPane(nav: Navigator, state: LazyListState) {
    val groups = nav.prefs.groups
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = FloatingBarReserve)) {
        item {
            Text("收藏的小组会出现在这里。在搜索里切到「小组」找到想看的组，点进去右上角收藏。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        items(groups, key = { it.id }) { g ->
            ListItem(
                headlineContent = { Text(g.name) },
                leadingContent = { Avatar(g.avatar, 40.dp) },
                modifier = Modifier.clickable { nav.push(Route.GroupR(g.id, g.name)) },
            )
        }
        item {
            TextButton(onClick = { nav.push(Route.SearchGroups) }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("搜索小组") }
        }
    }
}
