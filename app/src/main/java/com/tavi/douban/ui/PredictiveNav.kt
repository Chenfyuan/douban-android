package com.tavi.douban.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * 自定义栈的预测性返回：
 * - 纯横向、线性跟手滑动：底层上一页从 -25% 宽度平滑滑入到 0，当前页线性随手指滑出，不做缩放或透明淡出
 * - 手势确认：平滑补完剩余滑动动画后再 pop，跳过 AnimatedContent 避免叠两次动画
 * - 手势取消：平滑弹回原位
 * - 使用 SaveableStateHolder 保持每个栈页的滚动位置和界面状态
 */
@Composable
fun PredictiveNavHost(
    navigator: Navigator,
    modifier: Modifier = Modifier,
    content: @Composable (Entry) -> Unit,
) {
    val stack = navigator.stack
    val current = stack.last()
    val previous = stack.getOrNull(stack.lastIndex - 1)
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val stateHolder = rememberSaveableStateHolder()

    // 清理已经 pop 出栈的页面状态，防止内存泄漏
    val activeIds = stack.map { it.id }.toSet()
    val knownIds = remember { mutableSetOf<String>() }
    SideEffect {
        val removed = knownIds.filter { it !in activeIds }
        removed.forEach { stateHolder.removeState(it); knownIds.remove(it) }
        knownIds.addAll(activeIds)
    }

    var predictive by remember { mutableStateOf(false) }
    var swipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val progress = remember { Animatable(0f) }
    var skipNextTransition by remember { mutableStateOf(false) }

    fun slideSign(edge: Int): Float {
        val fromLeft = edge == BackEventCompat.EDGE_LEFT
        return when {
            rtl && fromLeft -> -1f
            rtl && !fromLeft -> 1f
            fromLeft -> 1f
            else -> -1f
        }
    }

    PredictiveBackHandler(enabled = previous != null) { events ->
        predictive = true
        swipeEdge = BackEventCompat.EDGE_LEFT
        try {
            events.collect { ev ->
                swipeEdge = ev.swipeEdge
                progress.snapTo(ev.progress.coerceIn(0f, 1f))
            }
            // 手势确认：平滑滑完剩余距离，再无动画 pop
            withContext(NonCancellable) {
                if (progress.value < 1f) {
                    progress.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
                }
                skipNextTransition = true
                navigator.pop()
                predictive = false
                progress.snapTo(0f)
            }
        } catch (e: CancellationException) {
            // 手势取消：平滑弹回
            withContext(NonCancellable) {
                progress.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                predictive = false
            }
            throw e
        }
    }

    Box(modifier.fillMaxSize()) {
        // 预测性返回时底层露出上一页（纯横向视差滑入，无缩放、无透明衰减）
        if (predictive && previous != null) {
            val p = progress.value
            val sign = slideSign(swipeEdge)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = -sign * size.width * 0.25f * (1f - p)
                    },
            ) {
                stateHolder.SaveableStateProvider(previous.id) { content(previous) }
            }
        }

        // 常规导航动画；预测手势进行中关闭 AnimatedContent 过渡，改用线性跟手位移
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                if (skipNextTransition || predictive) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val dir = if (navigator.forward) 1 else -1
                    if (dir > 0) {
                        slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it } togetherWith
                            slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 4 }
                    } else {
                        slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 4 } togetherWith
                            slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it }
                    }
                }
            },
            label = "nav",
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!predictive) return@graphicsLayer
                    val p = progress.value
                    val sign = slideSign(swipeEdge)
                    translationX = sign * size.width * p
                    shadowElevation = with(density) { (8.dp.toPx()) * (1f - p) }
                },
        ) { e ->
            LaunchedEffect(e) { skipNextTransition = false }
            key(e.id) {
                stateHolder.SaveableStateProvider(e.id) { content(e) }
            }
        }
    }
}
