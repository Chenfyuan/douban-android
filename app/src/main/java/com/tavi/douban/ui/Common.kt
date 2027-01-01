package com.tavi.douban.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tavi.douban.data.Subject
import kotlinx.coroutines.CoroutineScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScaffold(
    nav: Navigator, title: String,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val sb = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        snackbarHost = { if (snackbarHostState != null) SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = nav::pop) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                actions = actions, scrollBehavior = sb,
                // 明确用不透明 surface 色，列表滚到顶栏下方时不透底
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        modifier = Modifier.fillMaxSize(),
        content = content,
    )
}

@Composable
fun CenterLoading(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

@Composable
fun ErrorView(msg: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    // 1.1：局部错误块，只占出错的那一块，不再铺满整页
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onRetry != null) { Spacer(Modifier.height(12.dp)); FilledTonalButton(onClick = onRetry) { Text("重试") } }
    }
}

/** 当前内容来自离线缓存时显示：「离线 · 上次加载于 …」+ 刷新 */
@Composable
fun OfflineBadge(nav: Navigator, path: String, onRefresh: () -> Unit) {
    val m by nav.api.fromCache.collectAsState()
    val at = m[path] ?: return
    val fmt = remember { java.text.SimpleDateFormat("M月d日 HH:mm", java.util.Locale.CHINA) }
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("离线缓存 · 上次加载于 ${fmt.format(java.util.Date(at))}", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.weight(1f))
            TextButton(onClick = onRefresh) { Text("刷新") }
        }
    }
}

@Composable
fun CenterMessage(msg: String, modifier: Modifier = Modifier) = ErrorView(msg, modifier)

/** 列表底部：加载中 / 出错重试 / 到底了 */
fun <T> LazyListScope.pagedFooter(p: Paged<T>, scope: CoroutineScope, empty: String = "这里还没有内容") {
    item(key = "__footer") {
        Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), Alignment.Center) {
            val err = p.error
            when {
                err != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 24.dp))
                    TextButton(onClick = { p.retry(scope) }) { Text("重试") }
                }
                p.loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                p.loadedOnce && p.items.isEmpty() -> Text(empty, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                !p.hasMore -> Text("没有更多了", color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** 滚动接近底部时自动加载下一页 */
@Composable
fun <T> AutoLoad(state: LazyListState, p: Paged<T>, scope: CoroutineScope) {
    val near by remember { derivedStateOf {
        val info = state.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
        info.totalItemsCount == 0 || last >= info.totalItemsCount - 4
    } }
    LaunchedEffect(near, p.hasMore, p.loading, p.error) { if (near && p.error == null) p.loadMore(scope) }
}

@Composable
fun <T> AutoLoad(state: LazyGridState, p: Paged<T>, scope: CoroutineScope) {
    val near by remember { derivedStateOf {
        val info = state.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
        info.totalItemsCount == 0 || last >= info.totalItemsCount - 6
    } }
    LaunchedEffect(near, p.hasMore, p.loading, p.error) { if (near && p.error == null) p.loadMore(scope) }
}

@Composable
fun Cover(url: String?, width: Dp, modifier: Modifier = Modifier, ratio: Float = 0.7f) {
    val shape = RoundedCornerShape(6.dp)
    Box(modifier.width(width).aspectRatio(ratio).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun Avatar(url: String?, size: Dp = 32.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

val StarColor = Color(0xFFF2A93B)

/** 星级：value 为 10 分制 */
@Composable
fun Stars(value10: Double, size: Dp = 12.dp) {
    val v = value10 / 2
    Row {
        for (i in 1..5) {
            val icon = when { v >= i - 0.25 -> Icons.Filled.Star; v >= i - 0.75 -> Icons.AutoMirrored.Filled.StarHalf; else -> Icons.Outlined.StarOutline }
            Icon(icon, null, tint = StarColor, modifier = Modifier.size(size))
        }
    }
}

@Composable
fun RatingLine(rating: Double?, count: Int = 0) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (rating == null) {
            Text("暂无评分", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
        } else {
            Stars(rating)
            Spacer(Modifier.width(4.dp))
            Text("%.1f".format(rating), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            if (count > 0) Text("  ${fmtCount(count)}人评价", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

fun fmtCount(n: Int): String = if (n >= 10000) "%.1f万".format(n / 10000.0) else n.toString()

@Composable
fun SubjectRow(s: Subject, onClick: () -> Unit, trailingNote: String? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Cover(s.cover, 64.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            RatingLine(s.rating)
            if (s.subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(s.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (trailingNote != null) {
                Spacer(Modifier.height(4.dp))
                Text(trailingNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 20.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}
