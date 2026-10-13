package com.tavi.douban.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.tavi.douban.data.Subject
import kotlinx.coroutines.launch

private class ListTab(val title: String, val collection: String)

private val listTabs = listOf(
    ListTab("实时热门电影", "movie_real_time_hotest"),
    ListTab("热门剧集", "tv_hot"),
    ListTab("图书畅销榜", "book_bestseller"),
)

private val barTabs = listOf(
    BarTab("电影", Icons.Filled.Movie, Icons.Outlined.Movie),
    BarTab("剧集", Icons.Filled.LiveTv, Icons.Outlined.LiveTv),
    BarTab("图书", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    BarTab("小组", Icons.Filled.Groups, Icons.Outlined.Groups),
)

private class HomeState(nav: Navigator) {
    val lists = listTabs.map { t -> Paged<Subject> { start -> nav.api.collection(t.collection, start) } }
    val listStates = List(4) { LazyListState() }
    var refreshing by mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: Navigator, entry: Entry) {
    val s = entry.state("home") { HomeState(nav) }
    val pager = rememberPagerState { barTabs.size }
    val scope = rememberCoroutineScope()
    val backdrop = rememberLayerBackdrop()
    val title = listTabs.getOrNull(pager.currentPage)?.title ?: "我的小组"
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.layerBackdrop(backdrop),
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = { Text(title, fontWeight = FontWeight.SemiBold) },
                    actions = {
                        IconButton(onClick = { nav.push(Route.Search) }) { Icon(Icons.Outlined.Search, "搜索") }
                        IconButton(onClick = { nav.push(Route.Settings) }) { Icon(Icons.Outlined.Settings, "设置") }
                    },
                    windowInsets = WindowInsets.statusBars,
                )
            },
        ) { pad ->
            HorizontalPager(pager, Modifier.padding(pad).fillMaxSize(), beyondViewportPageCount = 1) { page ->
                if (page < listTabs.size) {
                    val p = s.lists[page]
                    val st = s.listStates[page]
                    AutoLoad(st, p, entry.scope)
                    PullToRefreshBox(
                        isRefreshing = p.loading && p.items.isNotEmpty() && s.refreshing,
                        onRefresh = { s.refreshing = true; nav.api.clearCache(); p.reset(entry.scope) },
                    ) {
                        LaunchedEffect(p.loading) { if (!p.loading) s.refreshing = false }
                        if (p.items.isEmpty() && p.error != null) ErrorView(p.error!!, onRetry = { p.retry(entry.scope) })
                        else if (p.items.isEmpty() && !p.loadedOnce) CenterLoading()
                        else LazyColumn(Modifier.fillMaxSize(), state = st, contentPadding = PaddingValues(bottom = FloatingBarReserve)) {
                            itemsIndexed(p.items, key = { i, it -> "${it.id}-$i" }) { i, it ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Text("${i + 1}", style = MaterialTheme.typography.labelLarge,
                                        color = if (i < 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.padding(start = 16.dp, top = 12.dp).width(22.dp))
                                    Box(Modifier.weight(1f)) { SubjectRow(it, { nav.openSubject(it) }) }
                                }
                            }
                            pagedFooter(p, entry.scope)
                        }
                    }
                } else GroupsPane(nav, s.listStates[3])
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
            TextButton(onClick = { nav.push(Route.Search) }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("搜索小组") }
        }
    }
}
