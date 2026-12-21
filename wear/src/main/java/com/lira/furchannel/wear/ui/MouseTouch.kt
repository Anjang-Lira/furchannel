package com.lira.furchannel.wear.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.pager.PagerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 让鼠标按住拖动 = 手指滑动。
 *
 * 在电脑或手机上预览手表界面时，Compose 只把「触摸」当滚动手势，
 * 鼠标按住拖是拖不动的 —— 而这块表上真正的手指操作（上滑看下一屏、横滑翻页）
 * 在预览里就没有等价物，只能靠滚轮一格一格蹭。这里补上。
 *
 * 只接管 `PointerType.Mouse`，触摸走原本的路径，互不影响。
 */

/** 移动超过这个距离才算拖动，避免手抖把点击吃掉 */
private val mouseSlopDp = 4f

/** 竖向拖动 -> 列表滚动。手指上滑是看下面，所以位移取反 */
internal fun Modifier.mouseDragScrollList(state: ScalingLazyListState): Modifier =
    pointerInput(state) {
        val slop = mouseSlopDp.dp.toPx()
        awaitPointerEventScope {
            var active = false
            var lastY = 0f
            var travel = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.type == PointerType.Mouse } ?: continue
                when (event.type) {
                    PointerEventType.Press -> {
                        active = true
                        lastY = change.position.y
                        travel = 0f
                    }

                    PointerEventType.Move -> if (active) {
                        val dy = change.position.y - lastY
                        lastY = change.position.y
                        travel += abs(dy)
                        if (travel > slop) {
                            change.consume()
                            // 回弹中派发会被拒，包住；丢一两帧比整页崩掉好
                            runCatching { state.dispatchRawDelta(-dy) }
                        }
                    }

                    PointerEventType.Release, PointerEventType.Exit -> {
                        active = false
                        travel = 0f
                    }

                    else -> {}
                }
            }
        }
    }

/**
 * 横向拖动 -> 翻页。拖的时候页面跟着走，松手吸附到最近一页，
 * 和手指横滑的观感一致（动画和弹簧仍由 Wear 的 flingBehavior 收尾）。
 */
internal fun Modifier.mouseDragPagerPages(pager: PagerState, scope: CoroutineScope): Modifier =
    pointerInput(pager) {
        val slop = mouseSlopDp.dp.toPx()
        awaitPointerEventScope {
            var active = false
            var lastX = 0f
            var travel = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.type == PointerType.Mouse } ?: continue
                when (event.type) {
                    PointerEventType.Press -> {
                        active = true
                        lastX = change.position.x
                        travel = 0f
                    }

                    PointerEventType.Move -> if (active) {
                        val dx = change.position.x - lastX
                        lastX = change.position.x
                        travel += abs(dx)
                        if (travel > slop) {
                            change.consume()
                            // 向左拖 = 看下一页，所以取反再派发
                            runCatching { pager.dispatchRawDelta(-dx) }
                        }
                    }

                    PointerEventType.Release, PointerEventType.Exit -> {
                        if (active && travel > slop) {
                            // 松手吸附到最近一页：动画收尾交给 pager 自己
                            scope.launch { runCatching { pager.animateScrollToPage(pager.currentPage) } }
                        }
                        active = false
                        travel = 0f
                    }

                    else -> {}
                }
            }
        }
    }
