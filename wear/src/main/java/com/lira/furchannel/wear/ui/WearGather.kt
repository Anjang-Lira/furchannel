package com.lira.furchannel.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.lira.furchannel.data.Gathering
import com.lira.furchannel.data.Vdp
import java.time.YearMonth

/**
 * 聚会数据的进程内缓存。
 *
 * 一级页放在 HorizontalPager 里，切到别的页这一页就会被销毁；没有缓存的话
 * 每次回来都要重新拉三个月、列表在加载态和内容之间来回切 —— 用户看到的就是「疯狂跳页」。
 * 缓存只活在进程里，不落盘，杀进程即失效。
 */
private object GatherCache {
    var year: Int = -1
    var months: List<Int> = listOf(-1, 0, 1)
    var list: List<Gathering> = emptyList()
}

/**
 * 聚会：走 VDS 开放平台的月度场次表。
 *
 * 手表不该一次拉全年十二个月：每个月的请求都要唤醒网络芯片。
 * 这里只取「上个月 / 这个月 / 下个月」三窗，滚到底再点一次「往后看」。
 */
@Composable
fun WearGather(vdp: Vdp) {
    val now = remember { YearMonth.now() }
    var months by remember { mutableStateOf(GatherCache.months) }
    var list by remember { mutableStateOf(GatherCache.list) }
    var loading by remember { mutableStateOf(GatherCache.list.isEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<Gathering?>(null) }

    LaunchedEffect(months) {
        // 命中缓存就不发请求，也不闪加载态
        if (GatherCache.year == now.year && GatherCache.months == months && GatherCache.list.isNotEmpty()) {
            list = GatherCache.list
            error = null
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        runCatching {
            val out = mutableListOf<Gathering>()
            months.forEach { off ->
                val ym = now.plusMonths(off.toLong())
                out += runCatching { vdp.monthly(ym.year, ym.monthValue) }.getOrDefault(emptyList())
            }
            out.sortedBy { it.eventDate.orEmpty() }
        }.onSuccess {
            list = it
            GatherCache.year = now.year
            GatherCache.months = months
            GatherCache.list = it
            loading = false
        }.onFailure {
            error = it.message ?: "取不到聚会表"
            loading = false
        }
    }

    when {
        loading && list.isEmpty() -> WearHint("正在取聚会…")
        error != null && list.isEmpty() -> WearHint(error ?: "加载失败") { months = months.toList() }
        // 详情和列表互斥：叠在一起就是两个滚动容器同屏抢状态，滑一下就炸
        detail != null -> GatheringSheet(detail!!) { detail = null }
        else -> {
            // 三个月窗口会拿到重复场次（同一条聚会可能同时落在相邻两窗），
            // 拿 id 当 key 会撞成重复 key，滑动组合新项时直接抛异常 —— 先按 id 去重
            val rows = remember(list) {
                list.distinctBy { it.id.ifBlank { it.title + "|" + it.eventDate } }
            }
            val state = rememberScalingLazyListState(0, 0)
            WearScreen(state = state) { padding ->
                ScalingLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = state,
                    contentPadding = padding,
            autoCentering = null,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Top),
                ) {
                    item {
                        Text(
                            "聚会 ${now.year}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (list.isEmpty()) {
                        item { RowCard("这三个月没有场次", "找到的聚会会显示在这里") }
                    }
                    itemsIndexed(rows) { _, g ->
                        RowCard(
                            title = g.title,
                            sub = listOfNotNull(
                                g.monthDay.takeIf { it.isNotBlank() },
                                g.weekday,
                                g.time,
                                g.place.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            trailing = "${g.participants} 人",
                            onClick = { detail = g },
                        )
                    }
                    item {
                        RowCard("往后看三个月") {
                            months = months + (months.max() + 1)
                        }
                    }
                }

            }
        }
    }
}

/** 单个场次的详情：不跳网页，手表上直接读得到时间地点和说明 */
@Composable
private fun GatheringSheet(g: Gathering, onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // 这里不再套一层 WearScreen：详情是盖在聚会列表上的，外面已经有一个
        // ScreenScaffold 在管安全区和滚动指示器，两层脚手架叠在一起会在滑动时打架
        val state = rememberScalingLazyListState(0, 0)
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 22.dp),
            autoCentering = null,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Top),
        ) {
            item { PageTop("聚会", onClose) }
            item { RowCard(g.title, g.type, trailing = "${g.participants} 人") }
            item {
                RowCard(
                    "时间",
                    listOfNotNull(
                        listOfNotNull(g.eventDate, g.endDate).distinct().joinToString(" 至 "),
                        g.weekday,
                        listOfNotNull(g.time, g.endTime).joinToString(" 至 "),
                    ).joinToString(" · "),
                )
            }
            if (g.place.isNotBlank()) item { RowCard("地点", g.place) }
            if (!g.description.isNullOrBlank()) item { RowCard("说明", g.description) }
            if (g.sources.isNotEmpty()) {
                item { SectionLabel("来源") }
                g.sources.forEach { (name, _) ->
                    item { RowCard(name) }
                }
            }
        }
    }
}
