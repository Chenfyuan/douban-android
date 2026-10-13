package com.tavi.douban.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.tavi.douban.ui.glass.DampedDragAnimation
import com.tavi.douban.ui.glass.InteractiveHighlight
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
/** 底栏的一个标签 */
data class BarTab(val label: String, val selected: ImageVector, val unselected: ImageVector)

/** 悬浮底栏占位高度，列表底部留白用 */
val FloatingBarReserve = 96.dp

/**
 * iOS 26 风格液态玻璃底栏，基于 Kyant0/AndroidLiquidGlass（backdrop）的 LiquidBottomTabs 示例改编。
 * - 整条胶囊：vibrancy + blur + lens 折射背后内容
 * - 选中胶囊：包住整个「图标+文字」，可按住拖动，松手吸附；与 Pager 滑动同步
 * - API 31 以下无 RenderEffect：自动退化为半透明实色底 + 普通选中胶囊
 */
@Composable
fun FloatingBottomBar(
    tabs: List<BarTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pageOffset: () -> Float = { selected.toFloat() },
    backdrop: Backdrop? = null,
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bd = backdrop ?: rememberLayerBackdrop()
    Box(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp + bottomInset)) {
        LiquidTabs(
            selectedTabIndex = { selected },
            pageOffset = pageOffset,
            onTabSelected = onSelect,
            backdrop = bd,
            tabsCount = tabs.size.coerceAtLeast(1),
        ) {
            val cs = MaterialTheme.colorScheme
            tabs.forEachIndexed { i, tab ->
                LiquidTab(onClick = { onSelect(i) }) {
                    Icon(if (selected == i) tab.selected else tab.unselected, tab.label, tint = cs.onSurface, modifier = Modifier.size(24.dp))
                    Text(tab.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = cs.onSurface, maxLines = 1)
                }
            }
        }
    }
}

/** 截图测试（Robolectric 不支持 AGSL）时关闭玻璃着色器，走降级外观 */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { true }

private val LocalTabScale = staticCompositionLocalOf { { 1f } }

@Composable
private fun RowScope.LiquidTab(onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val scale = LocalTabScale.current
    Column(
        Modifier
            .clip(Capsule())
            .clickable(interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer { val s = scale(); scaleX = s; scaleY = s },
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun LiquidTabs(
    selectedTabIndex: () -> Int,
    pageOffset: () -> Float,
    onTabSelected: (Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    content: @Composable RowScope.() -> Unit,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val accent = if (dark) Color(0xFF0091FF) else Color(0xFF0088FF)
    val supported = isRenderEffectSupported() && LocalLiquidGlassEnabled.current
    val container = if (dark) Color(0xFF121212).copy(if (supported) 0.4f else 0.92f)
    else Color(0xFFFAFAFA).copy(if (supported) 0.4f else 0.94f)
    val tabsBackdrop = rememberLayerBackdrop()
    val combined = rememberCombinedBackdrop(backdrop, tabsBackdrop)

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val maxW = constraints.maxWidth.toFloat()
        val tabWidth = with(density) { (maxW - 8.dp.toPx()) / tabsCount }
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, maxW) {
            derivedStateOf {
                val f = (offsetAnimation.value / maxW).fastCoerceIn(-1f, 1f)
                with(density) { 4.dp.toPx() * f.sign * EaseOut.transform(abs(f)) }
            }
        }
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember { mutableIntStateOf(selectedTabIndex()) }
        var dragging by remember { mutableStateOf(false) }
        val last = (tabsCount - 1).toFloat().coerceAtLeast(0.0001f)
        val damped = remember(animationScope, tabsCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..last,
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = { dragging = true },
                onDragStopped = {
                    val target = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    dragging = false
                    currentIndex = target
                    animateToValue(target.toFloat())
                    onTabSelected(target)
                    animationScope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
                },
                onDrag = { _, drag ->
                    updateValue((targetValue + drag.x / tabWidth * if (isLtr) 1f else -1f).fastCoerceIn(0f, last))
                    animationScope.launch { offsetAnimation.snapTo(offsetAnimation.value + drag.x) }
                },
            )
        }
        LaunchedEffect(damped) {
            snapshotFlow { selectedTabIndex() }.collectLatest { i ->
                if (i != currentIndex) { currentIndex = i; if (!dragging) damped.animateToValue(i.toFloat()) }
            }
        }
        LaunchedEffect(damped) {
            snapshotFlow { pageOffset() }.collectLatest { p ->
                if (!dragging && abs(p - p.fastRoundToInt()) > 0.001f) damped.updateValue(p)
            }
        }
        val highlight = remember(animationScope, damped) {
            InteractiveHighlight(animationScope = animationScope, enabled = supported, position = { size, _ ->
                Offset(
                    if (isLtr) (damped.value + 0.5f) * tabWidth + panelOffset
                    else size.width - (damped.value + 0.5f) * tabWidth + panelOffset,
                    size.height / 2f,
                )
            })
        }

        Row(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .glassOr(supported, container) {
                    drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = { if (supported) { vibrancy(); blur(8.dp.toPx()); lens(24.dp.toPx(), 24.dp.toPx()) } },
                    layerBlock = {
                        val s = lerp(1f, 1f + 16.dp.toPx() / size.width, damped.pressProgress)
                        scaleX = s; scaleY = s
                    },
                    highlight = { if (supported) Highlight.Default else null },
                    shadow = { Shadow(alpha = if (dark) 0.6f else 0.25f) },
                    onDrawSurface = { drawRect(container) },
                ) }
                .then(highlight.modifier)
                .height(64.dp)
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )

        CompositionLocalProvider(LocalTabScale provides { lerp(1f, 1.2f, damped.pressProgress) }) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .then(if (supported) Modifier.layerBackdrop(tabsBackdrop) else Modifier)
                    .graphicsLayer { translationX = panelOffset }
                    .glassOr(supported, container) {
                    drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val p = damped.pressProgress
                            if (supported) { vibrancy(); blur(8.dp.toPx()); lens(24.dp.toPx() * p, 24.dp.toPx() * p) }
                        },
                        highlight = { if (supported) Highlight.Default.copy(alpha = damped.pressProgress) else null },
                        onDrawSurface = { drawRect(container) },
                    ) }
                    .then(highlight.modifier)
                    .height(56.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accent)),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }

        Box(
            Modifier
                .padding(horizontal = 4.dp)
                .graphicsLayer {
                    translationX = if (isLtr) damped.value * tabWidth + panelOffset
                    else size.width - (damped.value + 1f) * tabWidth + panelOffset
                }
                .then(highlight.gestureModifier)
                .then(damped.modifier)
                .glassOr(supported, accent.copy(alpha = if (dark) 0.28f else 0.16f)) {
                    drawBackdrop(
                    backdrop = combined,
                    shape = { Capsule() },
                    effects = {
                        val p = damped.pressProgress
                        if (supported) lens(10.dp.toPx() * p, 14.dp.toPx() * p, chromaticAberration = true)
                    },
                    highlight = { if (supported) Highlight.Default.copy(alpha = damped.pressProgress) else null },
                    shadow = { Shadow(alpha = damped.pressProgress) },
                    innerShadow = { InnerShadow(radius = 8.dp * damped.pressProgress, alpha = damped.pressProgress) },
                    layerBlock = {
                        scaleX = damped.scaleX; scaleY = damped.scaleY
                        val v = damped.velocity / 10f
                        scaleX /= 1f - (v * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (v * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val p = damped.pressProgress
                        drawRect(if (dark) Color.White.copy(0.1f) else Color.Black.copy(0.1f), alpha = 1f - p)
                        drawRect(Color.Black.copy(alpha = 0.03f * p))
                    },
                ) }
                .height(56.dp)
                .fillMaxWidth(1f / tabsCount),
        )
    }
}




/** 支持玻璃时用 backdrop 绘制；否则（Android 12 以下 / 截图测试）退化为半透明实色胶囊 */
private fun Modifier.glassOr(supported: Boolean, fallback: Color, glass: Modifier.() -> Modifier): Modifier =
    if (supported) glass() else clip(Capsule()).background(fallback)
