package com.lira.furchannel.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.FurApi
import java.time.LocalDate

/**
 * 发帖节奏：把你最近 90 天的 Today 按天计数，画成一张 13 周 × 7 天的小格图。
 *
 * 数据来源就是时间线本身（跟手机版一张一张翻同一套接口），
 * 只翻三页就够撑满 90 天，不做全量统计 —— 手表翻一百页等于把电池烧掉。
 */
@Composable
fun WearHeat(api: FurApi, username: String?, onBack: () -> Unit) {
    var days by remember { mutableStateOf<Map<LocalDate, Int>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(username) {
        if (username.isNullOrBlank()) {
            error = "要先在手机版登录，手表这边才知道看谁"
            loading = false
            return@LaunchedEffect
        }
        runCatching {
            val all = mutableListOf<com.lira.furchannel.data.TodayPost>()
            var cursor: String? = null
            var page = 0
            while (page < 3) {
                val (items, next) = api.timeline(username, cursor)
                all += items
                cursor = next
                page++
                if (cursor == null) break
            }
            all
        }.onSuccess { posts ->
            val map = mutableMapOf<LocalDate, Int>()
            posts.forEach { p ->
                val raw = p.date
                val d = runCatching {
                    raw?.let { LocalDate.parse(it.take(10)) }
                }.getOrNull()
                if (d != null) map[d] = (map[d] ?: 0) + 1
            }
            days = map
        }.onFailure { error = it.message ?: "取不到时间线" }
        loading = false
    }

    val total = days.values.sum()
    val today = LocalDate.now()
    val state = rememberScalingLazyListState()

    Box(Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(
                start = WearSize.side,
                end = WearSize.side,
                top = WearSize.top,
                bottom = WearSize.bottom,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { PageTop("发帖节奏", onBack) }

            when {
                loading -> item { RowCard("正在数…") }
                error != null -> item { RowCard("先等等", error) }
                else -> {
                    item {
                        RowCard(
                            "最近 ${days.size} 天里有 ${days.count { it.value > 0 }} 天发过",
                            "合计 $total 条，往后每格代表一天",
                        )
                    }
                    item {
                        HeatGrid(days, today)
                    }
                    item {
                        val best = days.maxByOrNull { it.value }
                        if (best != null && best.value > 0) {
                            RowCard(
                                "发得最多的一天",
                                "${best.key} · ${best.value} 条",
                            )
                        }
                    }
                }
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun HeatGrid(days: Map<LocalDate, Int>, today: LocalDate) {
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val lit = MaterialTheme.colorScheme.primary
    val mid = MaterialTheme.colorScheme.primaryContainer

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(78.dp)
            .padding(horizontal = 4.dp),
    ) {
        val cols = 13
        val rows = 7
        val gap = 1.5.dp.toPx()
        val cw = (size.width - gap * (cols - 1)) / cols
        val ch = (size.height - gap * (rows - 1)) / rows
        val side = minOf(cw, ch) * 0.9f

        // 最后一列是本周：从今天往回推 90 天，按周排
        for (i in 0 until cols * rows) {
            val offsetDays = (cols * rows - 1 - i).toLong()
            val d = today.minusDays(offsetDays)
            val n = days[d] ?: 0
            val col = i / rows
            val row = i % rows
            val color: Color = when {
                n >= 3 -> lit
                n == 2 -> mid
                n == 1 -> mid.copy(alpha = 0.55f)
                else -> base
            }
            drawRect(
                color = color,
                topLeft = Offset(col * (cw + gap), row * (ch + gap)),
                size = Size(side, side),
            )
        }
    }
}
