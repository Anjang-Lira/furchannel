package com.lira.furchannel.wear.ui

import androidx.compose.foundation.gestures.ScrollableState

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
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
internal fun Modifier.mouseDragScrollList(state: androidx.compose.foundation.gestures.ScrollableState): Modifier =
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
 * 横向拖动 -> 翻页。
 *
 * 关键约束：**一次拖动最多只走一页**。
 * 早先版本是「拖多少派发多少」，鼠标一划就是两三页宽的距离，于是落点全看手速 ——
 * 用户体感就是「我就想滑一页，它自己跑到别处去了」。
 * 现在拖动过程中位移封顶在一页以内，松手按方向定页，和官方手表一致。
 */
internal fun Modifier.mouseDragPagerPages(pager: PagerState, scope: CoroutineScope): Modifier =
    pointerInput(pager) {
        val slop = mouseSlopDp.dp.toPx()
        awaitPointerEventScope {
            var active = false
            var lastX = 0f
            var accum = 0f
            var startPage = 0

            fun pageWidth(): Float = size.width.toFloat().coerceAtLeast(1f)

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.type == PointerType.Mouse } ?: continue
                when (event.type) {
                    PointerEventType.Press -> {
                        active = true
                        lastX = change.position.x
                        accum = 0f
                        startPage = pager.currentPage
                    }

                    PointerEventType.Move -> if (active) {
                        val dx = change.position.x - lastX
                        lastX = change.position.x
                        accum += dx
                        if (abs(accum) > slop) {
                            change.consume()
                            // 跟手，但最多只允许移动一页的 90%，不会拖出第二页
                            if (abs(accum) <= pageWidth() * 0.9f) {
                                runCatching { pager.dispatchRawDelta(-dx) }
                            }
                        }
                    }

                    PointerEventType.Release, PointerEventType.Exit -> {
                        if (active) {
                            val threshold = pageWidth() * 0.18f
                            if (abs(accum) > maxOf(threshold, slop)) {
                                val dir = if (accum < 0f) 1 else -1
                                val target = (startPage + dir).coerceIn(0, pager.pageCount - 1)
                                scope.launch { runCatching { pager.animateScrollToPage(target) } }
                            } else {
                                scope.launch { runCatching { pager.animateScrollToPage(startPage) } }
                            }
                        }
                        active = false
                        accum = 0f
                    }

                    else -> {}
                }
            }
        }
    }
