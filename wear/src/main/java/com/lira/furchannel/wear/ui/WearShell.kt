package com.lira.furchannel.wear.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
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
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.material3.ScreenScaffold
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
    AppScaffold { content() }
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
        // 页内不再画时间：全球 TimeText 已经由外层 AppScaffold 锚定，
        // 两套叠在一起就是顶上那一大片空地 + 两条时钟
        timeText = {},
        // M3 的 ScrollIndicator 是直条，切到圆盘上像根尺子；
        // M2 的 PositionIndicator 才是沿表盘右弧弯的那根
        scrollIndicator = { PositionIndicator(scalingLazyListState = state) },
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
                        // dispatchRawDelta 是同步派发，比起协程 scrollBy 更跟手，也省一次调度
                        state.dispatchRawDelta(steps * 60f)
                    }
                }
            },
    ) { inner ->
        // ScreenScaffold 给的底部安全区是给「边缘按钮 + 页码点」两样一起算的，
        // 但在 pager 里页码点已经由 PagerScaffold 单独占位，两套叠起来就是半屏空白。
        // 这里把底部收掉一截，只留够最后一张卡露出圆角。
        val ld = LocalLayoutDirection.current
        val trimmed = with(LocalDensity.current) {
            PaddingValues(
                start = inner.calculateStartPadding(ld),
                top = inner.calculateTopPadding(),
                end = inner.calculateEndPadding(ld),
                bottom = (inner.calculateBottomPadding() - 14.dp).coerceAtLeast(6.dp),
            )
        }
        content(trimmed)
    }
}
