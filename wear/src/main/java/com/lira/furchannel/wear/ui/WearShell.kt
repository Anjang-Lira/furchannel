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
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.AppScaffold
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
 * 当前这一页是不是「正在显示的那一页」。
 *
 * pager 会同时组合相邻页，而每个页面里的 WearScreen 都会 requestFocus，
 * 结果焦点落在最后组合的那一页上 —— 表冠、滚轮、方向键操作的是看不见的那一页，
 * 表现就是「拨表冠，翻/滚的是别的页」。用这个 CompositionLocal 把非当前页的
 * 输入通道全部关掉。
 */
val LocalPageActive = androidx.compose.runtime.compositionLocalOf { true }

/**
 * 一级页横向翻页：今天 / 聚会 / 探索 / 我的。
 *
 * 手表没有底部 Tab 栏的位置 —— 官方做法是横滑翻页 + 圆屏底部页码点，
 * tab 概念退化成「第几页」。页码点由 PagerScaffold 自己画，不占内容区。
 */
@Composable
fun WearHomePager(
    pagerState: androidx.wear.compose.foundation.pager.PagerState,
    active: Boolean = true,
    onSettle: (Int) -> Unit,
    page: @Composable (Int) -> Unit,
) {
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

    val view = LocalView.current

    // 二级页盖在上面时（active = false）不再受理横滑，避免「明明在看详情页却被翻到下一页」
    val gestureModifier = if (!active) Modifier else Modifier
        .pointerInput(pagerState) {
            val slop = 8.dp.toPx()
            val flipAt = 22.dp.toPx()
            awaitPointerEventScope {
                var startX = 0f
                var startY = 0f
                var horizontal = false
                var fired = false
                var lastFlip = 0L
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull() ?: continue
                    when (event.type) {
                        PointerEventType.Press -> {
                            startX = change.position.x
                            startY = change.position.y
                            horizontal = false
                            fired = false
                        }

                        PointerEventType.Move -> {
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!horizontal && abs(dx) > slop && abs(dx) > abs(dy)) {
                                horizontal = true
                            }
                            if (!horizontal) continue
                            change.consume()
                            if (fired) continue
                            if (abs(dx) >= flipAt) {
                                fired = true
                                val now = System.currentTimeMillis()
                                if (pagerState.isScrollInProgress || now - lastFlip < 320L) continue
                                lastFlip = now
                                val dir = if (dx < 0f) 1 else -1
                                val target = (pagerState.currentPage + dir)
                                    .coerceIn(0, pagerState.pageCount - 1)
                                if (target != pagerState.currentPage) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    scope.launch { pagerState.animateScrollToPage(target) }
                                }
                            }
                        }

                        PointerEventType.Release, PointerEventType.Exit -> {
                            horizontal = false
                            fired = false
                        }

                        else -> {}
                    }
                }
            }
        }

    Box(
        Modifier
            .fillMaxSize()
            // 横滑「一次只翻一张」。
            // pager 自带手势会把一次划动的位移+速度换算成连续翻页，在 204dp 的圆屏上
            // 一次划过去就能穿过两三张，表现就是「跳来跳去」。这里把它关掉（下面
            // userScrollEnabled = false），自己量位移：过了阈值只翻一张，本次手势就锁死。
            // 触屏、鼠标按住拖、触控板拖动都走这一条，手感和结果一致。
            .then(gestureModifier)
    ) {
        // Wear OS 7 官方翻页骨架：PagerScaffold 自带 Expressive 的弧形页码指示器
        // （HorizontalPageIndicator），不再自绘一排圆点。
        // 它内部**没有** rotaryScrollable，所以不会像旧的 HorizontalPagerScaffold 那样
        // 把列表滚到边界后的表冠旋转当成翻页指令。
        HorizontalPagerScaffold(pagerState = pagerState) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // 手势由上层统一接管：一次只翻一张，不跟手、不产生惯性连翻
                userScrollEnabled = false,
            ) { index ->
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalPageActive provides (active && index == pagerState.currentPage),
                ) {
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
    // 只有正在显示的那一页才抢焦点 / 响应表冠滚轮。pager 会预组合相邻页，
    // 每页都 requestFocus 的话焦点会落在最后组合的那页上，操作就跑到别的页去了。
    val pageActive = LocalPageActive.current

    LaunchedEffect(state, pageActive) {
        if (pageActive) runCatching { focusRequester.requestFocus() }
    }

    val lastCentered = remember(state) { mutableIntStateOf(Int.MIN_VALUE) }
    LaunchedEffect(state, pageActive) {
        if (!pageActive) return@LaunchedEffect
        snapshotFlow { state.centerItemIndex }.collect { idx ->
            val prev = lastCentered.intValue
            if (prev != Int.MIN_VALUE && idx != prev) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            lastCentered.intValue = idx
        }
    }

    val input: Modifier =
        if (!pageActive) Modifier
        else Modifier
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
                        val steps = if (abs(dy) > 4f) (dy / 64f).coerceIn(-4f, 4f) else dy.coerceIn(-4f, 4f)
                        runCatching { state.dispatchRawDelta(steps * 60f) }
                    }
                }
            }

    // Wear OS 7 官方页面骨架：安全区、顶部的滚动渐隐、右侧弧形滚动条都由 ScreenScaffold 提供。
    // timeText 传 null —— 时钟已经在 AppScaffold 那一层画了，这里再画就是两条。
    ScreenScaffold(
        scrollState = state,
        modifier = modifier.then(input),
        // 圆盘弦长算出来的安全区，交给官方的 contentPadding 参数，页面直接拿去当列表内边距
        contentPadding = WearInsets,
        timeText = null,
        scrollIndicator = { if (pageActive) ScrollIndicator(state) },
    ) { padding ->
        content(padding)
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
val WearInsets: PaddingValues =
    // 顶部 34 → 30：TimeText 只占到 ~28dp，原来多留的 6dp 就是首屏顶上那片空白。
    // 底部 20 → 26：页码点（HorizontalPagerScaffold 画的）压在最后一行上，
    // 原来「99 击爪 140 浏览」被圆点盖住一半。
    PaddingValues(start = 18.dp, top = 30.dp, end = 18.dp, bottom = 26.dp)




