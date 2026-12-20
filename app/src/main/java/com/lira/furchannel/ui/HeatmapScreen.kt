package com.lira.furchannel.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Login
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.TodayPost
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 发帖热力图：把时间线按天聚合成 GitHub 那种年历格子。
 * 官方只给你一条无尽的列表，这里能一眼看出「哪段时间在产粮、断更多久」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeatmapScreen(
    api: FurApi,
    username: String?,
    onBack: () -> Unit,
    onLogin: () -> Unit,
) {
    var posts by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var hasMore by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var pages by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun pull(rounds: Int) {
        if (username == null) return
        if (loading) return
        loading = true
        error = null
        repeat(rounds) {
            if (!hasMore) return@repeat
            runCatching { api.timeline(username, cursor) }
                .onSuccess { (list, next) ->
                    posts = (posts + list).distinctBy { it.id }
                    pages += 1
                    cursor = next
                    hasMore = next != null && list.isNotEmpty()
                }
                .onFailure {
                    error = it.message ?: "读取时间线失败"
                    hasMore = false
                }
        }
        loading = false
    }

    LaunchedEffect(username) { if (posts.isEmpty()) pull(3) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "返回") }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text("发帖热力图", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (username == null) "登录后统计你自己的时间线" else "@$username · 最近 52 周",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (username == null) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Filled.CalendarMonth, null,
                    Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(12.dp))
                Text("热力图需要读到你的时间线", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "匿名接口不返回任意用户的历史，登录后只读地拉你自己的条目。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onLogin) {
                    Icon(Icons.Filled.Login, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("登录兽频道")
                }
            }
            return@Column
        }

        if (loading && posts.isEmpty()) {
            StateBox(loading = true, error = null, empty = null)
            return@Column
        }
        if (error != null && posts.isEmpty()) {
            StateBox(loading = false, error = error, empty = null)
            return@Column
        }

        val days = remember(posts) { dayCounts(posts) }
        val stats = remember(days) { statsOf(days) }
        val today = remember { LocalDate.now() }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
        ) {
            /* 统计四格 */
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatCell("总条目", "${stats.total}", Modifier.weight(1f))
                StatCell("有发帖天数", "${stats.activeDays}", Modifier.weight(1f))
                StatCell("当前连击", "${stats.currentStreak} 天", Modifier.weight(1f))
                StatCell("最长连击", "${stats.longestStreak} 天", Modifier.weight(1f))
            }

            Spacer(Modifier.height(8.dp))

            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            ) {
                Column(Modifier.padding(vertical = 14.dp)) {
                    Text(
                        "最近 52 周",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    HeatGrid(days = days, today = today)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "少",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(6.dp))
                        val prim = MaterialTheme.colorScheme.primary
                        val base = MaterialTheme.colorScheme.surfaceContainerHighest
                        val alphas = listOf(0f, 0.3f, 0.55f, 0.8f, 1f)
                        alphas.forEach { a ->
                            Box(
                                Modifier
                                    .padding(end = 3.dp)
                                    .size(11.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                                    .background(if (a == 0f) base else prim.copy(alpha = a)),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "多",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${pages * 30} 条已载入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasMore) {
                    FilledTonalButton(
                        onClick = { scope.launch { pull(3) } },
                        enabled = !loading,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (loading) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Filled.Bolt, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (loading) "正在拉取更早" else "继续拉取更早的条目")
                    }
                } else {
                    Text(
                        "已经拉到最早一条了",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }

            if (error != null) {
                Text(
                    error ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** 周一为列首、一行一周，用 Canvas 画完 53×7 格 + 月/星期标签 */
@Composable
private fun HeatGrid(days: Map<LocalDate, Int>, today: LocalDate) {
    val tm = rememberTextMeasurer()
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val baseColor = MaterialTheme.colorScheme.primary
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    val startMonday = today.with(DayOfWeek.MONDAY).minusWeeks(52)
    val weeks = (ChronoUnit.WEEKS.between(startMonday, today.with(DayOfWeek.MONDAY)) + 1).toInt()

    val step = 16.dp
    val cell = 13.dp
    val leftGutter = 22.dp
    val topGutter = 16.dp
    val width = leftGutter + step * weeks
    val height = topGutter + step * 7

    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Canvas(Modifier.width(width).height(height)) {
            val stepPx = step.toPx()
            val cellPx = cell.toPx()
            val gutter = leftGutter.toPx()
            val top = topGutter.toPx()

            /* 月份标签：该列跨月就写一次 */
            var lastMonth = -1
            for (i in 0 until weeks) {
                val d = startMonday.plusWeeks(i.toLong())
                if (d.monthValue != lastMonth) {
                    lastMonth = d.monthValue
                    drawText(
                        textMeasurer = tm,
                        text = "${d.monthValue}月",
                        topLeft = Offset(gutter + i * stepPx, 0f),
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = 9.sp,
                            color = labelColor,
                        ),
                    )
                }
            }

            /* 星期标签：一 / 三 / 五 */
            val weekLabels = listOf(0 to "一", 2 to "三", 4 to "五")
            weekLabels.forEach { (row, text) ->
                drawText(
                    textMeasurer = tm,
                    text = text,
                    topLeft = Offset(4f, top + row * stepPx + 1f),
                    style = androidx.compose.ui.text.TextStyle(
                        fontSize = 9.sp,
                        color = labelColor,
                    ),
                )
            }

            for (i in 0 until weeks) {
                for (r in 0 until 7) {
                    val date = startMonday.plusWeeks(i.toLong()).plusDays(r.toLong())
                    if (date.isAfter(today)) continue
                    val n = days[date] ?: 0
                    val color = when {
                        n <= 0 -> emptyColor
                        n == 1 -> baseColor.copy(alpha = 0.32f)
                        n == 2 -> baseColor.copy(alpha = 0.55f)
                        n <= 4 -> baseColor.copy(alpha = 0.8f)
                        else -> baseColor
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(gutter + i * stepPx, top + r * stepPx),
                        size = Size(cellPx, cellPx),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
            }
        }
    }
}

private fun dayCounts(posts: List<TodayPost>): Map<LocalDate, Int> =
    posts.mapNotNull { p ->
        p.date?.take(10)?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() }
    }.groupingBy { it }.eachCount()

private data class HeatStats(
    val total: Int,
    val activeDays: Int,
    val currentStreak: Int,
    val longestStreak: Int,
)

private fun statsOf(days: Map<LocalDate, Int>): HeatStats {
    val total = days.values.sum()
    val active = days.keys.sorted()
    var longest = 0
    var run = 0
    var prev: LocalDate? = null
    active.forEach { d ->
        run = if (prev != null && prev!!.plusDays(1) == d) run + 1 else 1
        if (run > longest) longest = run
        prev = d
    }
    // 当前连击：从今天（或昨天）往回数
    var cur = 0
    var d = LocalDate.now()
    if (!days.containsKey(d)) d = d.minusDays(1)
    while (days.containsKey(d)) {
        cur += 1
        d = d.minusDays(1)
    }
    return HeatStats(total = total, activeDays = days.size, currentStreak = cur, longestStreak = longest)
}
