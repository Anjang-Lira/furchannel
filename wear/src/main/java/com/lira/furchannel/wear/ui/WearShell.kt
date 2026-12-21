package com.lira.furchannel.wear.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.TimeText
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 手表骨架。这一层全部走 Wear Compose Material 3 官方组件，不再自绘：
 *
 * AppScaffold            每个 App 只有一个，钉住全局 TimeText（翻页、返回时时钟不动）
 * └ HorizontalPagerScaffold  管圆屏底部的页码点，和 TimeText 之间做过渡
 *   └ HorizontalPager        翻页手势 + 回弹物理
 *     └ AnimatedPage         页面切换时的缩放与压暗
 *       └ ScreenScaffold     每页自己的滚动指示条 + 圆形安全边 contentPadding
 *         └ 页面内容
 *
 * 输入也统一在这一层兜住，页面本身不用管：
 * - 旋转表冠：RotaryScrollableDefaults.snapBehavior，带系统分段震动
 * - 鼠标滚轮：桌面 / 大屏测试时竖向滚列表、横向翻页
 * - 落点震动：列表中心项跨过一格 tick 一次，跟系统应用手感一致
 */

/** 全局根容器：只允许一个，TimeText 由它锚定 */
@Composable
fun WearApp(content: @Composable () -> Unit) {
    // 时间只在这一层画。AppScaffold 的 timeText 没有默认值，不给就整屏没有时钟；
    // 而 ScreenScaffold 那边自带一个默认 TimeText，两处都开就是两条时钟 + 双倍顶部留白。
    AppScaffold(timeText = { TimeText() }) { content() }
}

/**
 * 一级页横向翻页：今天 / 聚会 / 探索 / 我的。
 *
 * 手表没有底部 Tab 栏的位置 —— 官方做法是横滑翻页 + 圆屏底部页码点，
 * tab 概念退化成「第几页」。页码点由 PagerScaffold 自己画，不占内容区。
 */
@Composable
fun WearHomePager(
    current: Int,
    onSettle: (Int) -> Unit,
    page: @Composable (Int) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = current, pageCount = { 4 })
    val scope = rememberCoroutineScope()

    // 只做单向：pager 停稳后把页码告诉上层。
    // 之前是双向的（上层改 current 又反过来 animateScrollToPage），滑动过程中
    // currentPage 还没停稳就被回写、又被 animate 打断，表现就是「疯狂跳页」。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage to pagerState.isScrollInProgress }
            .collect { (page, scrolling) ->
                if (!scrolling) onSettle(page)
            }
    }

    Box(
        Modifier
            .fillMaxSize()
            // 鼠标横向滚轮 = 翻页；竖向滚轮留给页内列表，这里不抢
            .pointerInput(pagerState) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val dx = change.scrollDelta.x
                        val dy = change.scrollDelta.y
                        if (dx == 0f || abs(dx) <= abs(dy)) continue
                        change.consume()
                        val target = (pagerState.currentPage + if (dx > 0f) 1 else -1).coerceIn(0, 3)
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                }
            },
    ) {
        HorizontalPagerScaffold(pagerState = pagerState) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                flingBehavior = PagerScaffoldDefaults.snapWithSpringFlingBehavior(state = pagerState),
            ) { index ->
                AnimatedPage(pageIndex = index, pagerState = pagerState) {
                    page(index)
                }
            }
        }
    }
}

/**
 * 单页骨架：一级页和二级覆盖层都用它。
 *
 * 传进来的 state 得喂给页面自己的列表，ScreenScaffold 才能画出右侧的滚动指示条，
 * 并把圆形安全边的 contentPadding 交回来。
 *
 * 另外三件事在这里一次做完，页面里不用重复写：
 * 1. 表冠：拿到焦点后 rotaryScrollable 把转动直接喂给列表，snapBehavior 自带分段震动
 * 2. 滚轮：桌面测试时竖向滚动列表
 * 3. 落点震动：列表中心项换一格 tick 一次
 */
@Composable
fun WearScreen(
    state: ScalingLazyListState,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val behavior = RotaryScrollableDefaults.snapBehavior(state)
    val view = LocalView.current

    // 进页面就把焦点收过来，否则表冠转的是别处
    LaunchedEffect(state) {
        runCatching { focusRequester.requestFocus() }
    }

    // 跨项震动：中心项变了就 tick，手指 / 滚轮 / 表冠三种输入都能吃到
    val lastCentered = remember(state) { mutableIntStateOf(Int.MIN_VALUE) }
    LaunchedEffect(state) {
        snapshotFlow { state.centerItemIndex }.collect { idx ->
            val prev = lastCentered.intValue
            if (prev != Int.MIN_VALUE && idx != prev) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            lastCentered.intValue = idx
        }
    }

    ScreenScaffold(
        scrollState = state,
        // 页内不画时间：全局那一个已经由 AppScaffold 钉在顶部
        timeText = {},
        // 官方 M3 1.7.2 只有直条 ScrollIndicator，M2 的 PositionIndicator 拉进来会被
        // 这套 M3 脚手架压回直条（实测），所以按官方视觉自己沿圆轨画弧
        scrollIndicator = { ArcScrollIndicator(state) },
        // ScreenScaffold 默认的 contentPadding 是按「TimeText + 边缘按钮」留的，
        // 在 pager 里被页码点再占一次，就成了上下各一大片空地。这里显式给死。
        contentPadding = PaddingValues(start = 8.dp, top = 24.dp, end = 8.dp, bottom = 10.dp),
        modifier = modifier
            .fillMaxSize()
            .rotaryScrollable(behavior, focusRequester)
            .focusRequester(focusRequester)
            .focusable()
            .pointerInput(state) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val dy = change.scrollDelta.y
                        if (dy == 0f) continue
                        change.consume()
                        // 滚轮一格的量级随平台不同：像素级的先除 64，格数级的直接用
                        val steps = if (abs(dy) > 4f) (dy / 64f).coerceIn(-4f, 4f) else dy.coerceIn(-4f, 4f)
                        // dispatchRawDelta 在列表正被系统滚动/回弹时可能拒绝这次派发，
                        // 桌面滚轮连滚十几格就会撞上，包住免得整个页面崩掉
                        runCatching { state.dispatchRawDelta(steps * 60f) }
                    }
                }
            },
    ) { inner ->
        content(inner)
    }
}

/**
 * 圆盘右弧上的滚动指示器。
 *
 * 结构上它和官方 ScrollIndicator 同规格：贴圆边、只在滚动时淡入、长度固定、
 * 顺着内容进度沿弧滑动 —— 区别只是轨迹是弧而不是一根直尺。
 * 进度用「中心项序号 / 总项数」推，和表冠、手指、滚轮三种输入都一致。
 */
@Composable
private fun ArcScrollIndicator(state: ScalingLazyListState) {
    val total = state.layoutInfo.totalItemsCount
    if (total <= 1) return
    val progress = (state.centerItemIndex.toFloat() / (total - 1).toFloat()).coerceIn(0f, 1f)
    val p by animateFloatAsState(progress, tween(durationMillis = 140), label = "arc-indicator")
    val color = MaterialTheme.colorScheme.primary

    Canvas(Modifier.fillMaxSize()) {
        val stroke = 3.5.dp.toPx()
        val radius = size.minDimension / 2f - stroke
        if (radius <= 0f) return@Canvas
        val span = 112f   // 指示器可以走的总弧范围（右侧，以 3 点钟为中心）
        val sweep = 26f   // 指示器自身弧长
        val startAngle = -span / 2f + p * (span - sweep)
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset((size.width - radius * 2f) / 2f, (size.height - radius * 2f) / 2f),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}
