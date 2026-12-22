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
import androidx.wear.compose.material3.AnimatedPage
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

    val view = LocalView.current

    Box(
        Modifier
            .fillMaxSize()
            // 横滑「一次只翻一张」。
            // pager 自带手势会把一次划动的位移+速度换算成连续翻页，在 204dp 的圆屏上
            // 一次划过去就能穿过两三张，表现就是「跳来跳去」。这里把它关掉（下面
            // userScrollEnabled = false），自己量位移：过了阈值只翻一张，本次手势就锁死。
            // 触屏、鼠标按住拖、触控板拖动都走这一条，手感和结果一致。
            // 横滑「一次只翻一张」，而且**不允许任何惯性**。
            // 上一版用 detectHorizontalDragGestures + userScrollEnabled = false，
            // 结果 pager 自己的拖拽/惯性并没有真的被关掉（wear 的 pager 对这个开关不严格），
            // 一次划动还是能连翻两三页。这里换成自己收事件：
            //   · 在 Initial pass 拿，抢在 pager 的 draggable 之前；
            //   · 判定为横向之后，**整段手势的每个 Move 都 consume**，pager 一点都收不到；
            //   · 位移过阈值只翻一张，本次手势锁死，松手才解锁；
            //   · 翻页用 animateScrollToPage（点到点动画，不带速度），再加冷却，杜绝连翻。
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
                                // 竖向列表滚动手势（|dy| 更大）已经在上面被放行，这里吞掉的一定是横滑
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
                        if (pagerState.isScrollInProgress || now - lastFlip < 320L) continue
                        lastFlip = now
                        val target = (pagerState.currentPage + if (dx > 0f) 1 else -1)
                            .coerceIn(0, pagerState.pageCount - 1)
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                }
            },
    ) {
        // 这里**故意不用** HorizontalPagerScaffold。
        // 它内部自带一条 rotaryScrollable 翻页通道：页面里列表滚到顶/底之后，表冠或滚轮
        // 的剩余旋转会被它接走，一页一页往后翻，于是「自己一直跳到我的」。
        // 翻页入口只留上面那两个手势 + 自绘页码点。
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            // 手势由上层统一接管：一次只翻一张，不跟手、不产生惯性连翻
            userScrollEnabled = false,
        ) { index ->
            AnimatedPage(pageIndex = index, pagerState = pagerState) {
                page(index)
            }
        }
        PagerDots(
            current = pagerState.currentPage,
            count = pagerState.pageCount,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
        )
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
val WearInsets: PaddingValues =
    // 顶部 34 → 30：TimeText 只占到 ~28dp，原来多留的 6dp 就是首屏顶上那片空白。
    // 底部 20 → 26：页码点（HorizontalPagerScaffold 画的）压在最后一行上，
    // 原来「99 击爪 140 浏览」被圆点盖住一半。
    PaddingValues(start = 18.dp, top = 30.dp, end = 18.dp, bottom = 26.dp)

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
    val p by animateFloatAsState(progress, tween(durationMillis = 160), label = "arc-pos")
    // 只在滚动时淡入。圆屏上常驻一根弧，静止时和表盘边缘争attention，看着就「硬」
    val alpha by animateFloatAsState(
        if (state.isScrollInProgress) 1f else 0f,
        tween(durationMillis = 200),
        label = "arc-alpha",
    )
    if (alpha <= 0.01f) return
    val color = MaterialTheme.colorScheme.primary

    Canvas(Modifier.fillMaxSize()) {
        val stroke = 4.dp.toPx()
        // 圆心贴屏幕中心、半径贴屏幕圆边，弧才是「顺着表盘走」的
        val radius = size.minDimension / 2f - stroke / 2f - 1.dp.toPx()
        if (radius <= 0f) return@Canvas
        val span = 96f    // 可走的总弧范围（右侧，以 3 点钟为中心）
        // 之前 sweep 只有 26°：在 ~100dp 半径上弦高才 2.6dp，看上去就是根直棍。
        // 拉到 42° 弦高约 7dp，才读得出是弧。
        val sweep = 42f
        val startAngle = -span / 2f + p * (span - sweep)
        drawArc(
            color = color.copy(alpha = alpha),
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset((size.width - radius * 2f) / 2f, (size.height - radius * 2f) / 2f),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * 页码点：取代 PagerScaffold 自带的那个。
 * 四颗 4dp 的圆点，当前页拉成 12dp 的胶囊，颜色走 MD3 的 primary / onSurfaceVariant。
 */
@Composable
private fun PagerDots(current: Int, count: Int, modifier: Modifier = Modifier) {
    if (count <= 1) return
    val active = androidx.wear.compose.material3.MaterialTheme.colorScheme.primary
    val idle = androidx.wear.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
        .copy(alpha = 0.38f)
    Canvas(modifier = modifier.size(width = 56.dp, height = 8.dp)) {
        val gap = 4.dp.toPx()
        val dot = 4.dp.toPx()
        val pill = 12.dp.toPx()
        val total = pill + (count - 1) * dot + (count - 1) * gap
        var x = (size.width - total) / 2f
        val cy = size.height / 2f
        for (i in 0 until count) {
            val w = if (i == current) pill else dot
            drawRoundRect(
                color = if (i == current) active else idle,
                topLeft = Offset(x, cy - dot / 2f),
                size = Size(w, dot),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(dot / 2f),
            )
            x += w + gap
        }
    }
}
