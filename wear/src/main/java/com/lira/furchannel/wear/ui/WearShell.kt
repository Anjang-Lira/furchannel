package com.lira.furchannel.wear.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.PagerDefaults
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.MaterialTheme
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
    onSettle: (Int) -> Unit,
    page: @Composable (Int) -> Unit,
) {
    // 页码只有 pager 自己是真相。外部再传一个 initialPage 回来，等于给「谁说了算」
    // 留了第二个入口，滑到一半被重建就会落到别的页上。
    val pagerState = rememberPagerState(pageCount = { 4 })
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
            // 鼠标按住左右拖 = 手指横滑翻页；滚轮横向仍走下面的逻辑
            .mouseDragPagerPages(pagerState, scope)
            // 鼠标横向滚轮 = 翻页；竖向滚轮留给页内列表，这里不抢
            .pointerInput(pagerState) {
                var lastFlip = 0L
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val dx = change.scrollDelta.x
                        val dy = change.scrollDelta.y
                        if (dx == 0f || abs(dx) <= abs(dy)) continue
                        change.consume()
                        // 滚轮一格会连发好几个事件，每个都翻页就变成「一滚跳三页」。
                        // 一次翻页动画期间直接丢弃，再加 260ms 冷却兜住慢速连滚。
                        val now = System.currentTimeMillis()
                        if (pagerState.isScrollInProgress || now - lastFlip < 260L) continue
                        lastFlip = now
                        val target = (pagerState.currentPage + if (dx > 0f) 1 else -1)
                            .coerceIn(0, pagerState.pageCount - 1)
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                }
            },
    ) {
        HorizontalPagerScaffold(pagerState = pagerState) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // 一次手势最多翻一页：手机/桌面预览时表盘只有 204dp 宽，
                // 一指划过去的速度换算成「页/秒」会大到一次跨三页 —— 想去聚会直接落在我的
                flingBehavior = PagerDefaults.snapFlingBehavior(state = pagerState, maxFlingPages = 1),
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
    /** 列表已经在顶部时再往下拉一次要做什么（默认主页用来掀开个人卡片） */
    pullDownTo: (() -> Unit)? = null,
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

    // 这一层不再用 ScreenScaffold。
    // 它的 contentPadding 是按「TimeText + 边缘按钮」一起算的，在 pager 里页码点又占一次，
    // 结果就是每页上下各一大片空地、首屏内容被推到看不见得自己滑一下才出来。
    // 安全区改成写死的四边，页面拿到就能直接用。
    Box(
        modifier
            .fillMaxSize()
            // 桌面/手机预览：鼠标按住拖动 = 手指上滑下滑
            .mouseDragScrollList(state)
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
                        // dispatchRawDelta 在列表正被回弹时可能拒绝派发，包住免得整页崩
                        runCatching { state.dispatchRawDelta(steps * 60f) }
                    }
                }
            },
    ) {
        content(WearInsets)

        // 顶部继续下滑 = 把回弹动作变成一个入口：
        // 只在「第一项 + 已经顶到头」时认，手指再往下走 40dp 就掀开个人卡片。
        // 用 Initial pass 观察但不 consume，所以列表回弹、卡片点击都不受影响。
        if (pullDownTo != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(state, pullDownTo) {
                        val threshold = 40.dp.toPx()
                        var startY = 0f
                        var fired = false
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                val c = e.changes.firstOrNull() ?: continue
                                when (e.type) {
                                    PointerEventType.Press -> {
                                        startY = c.position.y
                                        fired = false
                                    }

                                    PointerEventType.Move -> if (!fired) {
                                        val atTop = state.centerItemIndex == 0 &&
                                            state.centerItemScrollOffset <= 0
                                        if (atTop && c.position.y - startY > threshold) {
                                            fired = true
                                            view.performHapticFeedback(
                                                HapticFeedbackConstants.LONG_PRESS,
                                            )
                                            pullDownTo()
                                        }
                                    }

                                    else -> {}
                                }
                            }
                        }
                    },
            )
        }

        // 一键回顶：离开第一项才出现。用 scrollToItem 不用 animate —— 长列表从底滚回来要好几秒。
        if (state.centerItemIndex > 0) {
            val scope = rememberCoroutineScope()
            val arrow = MaterialTheme.colorScheme.primary
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 44.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        scope.launch { runCatching { state.scrollToItem(0) } }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(16.dp)) {
                    val st = 2.dp.toPx()
                    val cx = size.width / 2f
                    drawLine(arrow, Offset(cx, size.height), Offset(cx, size.height * 0.18f), st, StrokeCap.Round)
                    drawLine(
                        arrow, Offset(size.width * 0.16f, size.height * 0.46f),
                        Offset(cx, size.height * 0.14f), st, StrokeCap.Round,
                    )
                    drawLine(
                        arrow, Offset(size.width * 0.84f, size.height * 0.46f),
                        Offset(cx, size.height * 0.14f), st, StrokeCap.Round,
                    )
                }
            }
        }

        // 画在最上层：不吃点击，只在自己那圈轨道上描一段弧
        ArcScrollIndicator(state)
    }
}

/**
 * 页面内容的安全区。
 *
 * 圆盘直径 204dp，卡片只要宽度超过「圆在这个高度上的弦长」，四角就会被弧切掉。
 * 左右各 18dp 时可用宽度 168dp，纵向到 ±52dp 都还在弦内 —— 和 Wear 官方建议的
 * 192dp 内容区一个量级。顶部 34dp 是给时间条让的位（之前 26 太小，第一行会被 12:21 压住），
 * 底部 20dp 让最后一张卡完整露出圆角。
 */
val WearInsets: PaddingValues = PaddingValues(start = 18.dp, top = 34.dp, end = 18.dp, bottom = 20.dp)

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
