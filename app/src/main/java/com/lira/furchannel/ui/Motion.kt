package com.lira.furchannel.ui

import android.view.Choreographer
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 动效模块：整套「手感」的可插拔开关。
 *
 * 关掉之后所有规格退化成 tween(0)（等价于瞬间完成），
 * 页面结构、间距、圆角一律不变 —— 只撤动效，不动布局。
 * 这样即使哪天觉得手感不对，在设置里一关就回到 0.50.1 的观感。
 */
object Motion {

    /** 总开关：由 MainActivity 按 prefs 注入 */
    var enabled by mutableStateOf(true)

    /** 帧耗时浮层：自测手柄，默认关 */
    var meter by mutableStateOf(false)

    /** 弹入：卡片进场、击爪回落、图片微放大回到原位 */
    fun pop(): FiniteAnimationSpec<Float> =
        if (enabled) spring(dampingRatio = 0.9f, stiffness = 380f) else tween(0)

    /** 位移：页面滑入滑出、覆盖层切换 */
    fun slide(): FiniteAnimationSpec<Float> =
        if (enabled) tween(320, easing = FastOutSlowInEasing) else tween(0)

    /** 快：淡入淡出、骨架屏让位给内容 */
    fun quick(): FiniteAnimationSpec<Float> =
        if (enabled) tween(220, easing = FastOutSlowInEasing) else tween(0)

    /** 轻弹：带一点回弹，只用在「被按下」这类小反馈上，避免回弹两次 */
    fun soft(): FiniteAnimationSpec<Float> =
        if (enabled) spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium) else tween(0)

    /** 列表进场错峰：前 5 项各差 22ms，第 6 项起同批进场 */
    fun stagger(index: Int): Long =
        if (enabled && index in 0..4) index * 22L else 0L
}

/**
 * 帧耗时浮层。
 *
 * 用 Choreographer 逐帧量「上一帧到这一帧」的间隔：稳定 60Hz 时约 16.7ms，
 * 超过 32ms 记一次卡顿。数值每 40 帧汇总刷新一次，避免自己成为掉帧源。
 * 只在 draw 阶段写文字，不参与任何业务重组。
 */
@Composable
internal fun FrameMeterOverlay(modifier: Modifier = Modifier) {
    var line by remember { mutableStateOf("帧 --") }
    DisposableEffect(Unit) {
        val choreographer = Choreographer.getInstance()
        var last = 0L
        var sum = 0.0
        var peak = 0.0
        var n = 0
        var jank = 0
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (last != 0L) {
                    val ms = (frameTimeNanos - last) / 1_000_000.0
                    sum += ms
                    n++
                    if (ms > peak) peak = ms
                    if (ms > 32.0) jank++
                    if (n >= 40) {
                        line = String.format("%.1f ms · 峰 %.0f · 卡 %d", sum / n, peak, jank)
                        sum = 0.0
                        n = 0
                        peak = 0.0
                        jank = 0
                    }
                }
                last = frameTimeNanos
                choreographer.postFrameCallback(this)
            }
        }
        choreographer.postFrameCallback(cb)
        onDispose { choreographer.removeFrameCallback(cb) }
    }
    Surface(
        color = Color.Black.copy(alpha = 0.62f),
        shape = RoundedCornerShape(6.dp),
        modifier = modifier,
    ) {
        Text(
            line,
            color = Color.White,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
