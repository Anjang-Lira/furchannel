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
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.Gathering
import com.lira.furchannel.data.Vdp
import java.time.YearMonth

/**
 * 聚会：走 VDS 开放平台的月度场次表。
 *
 * 手表不该一次拉全年十二个月：每个月的请求都要唤醒网络芯片。
 * 这里只取「上个月 / 这个月 / 下个月」三窗，滚到底再点一次「往后看」。
 */
@Composable
fun WearGather(vdp: Vdp) {
    val now = remember { YearMonth.now() }
    var months by remember { mutableStateOf(listOf(-1, 0, 1)) }
    var list by remember { mutableStateOf<List<Gathering>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<Gathering?>(null) }

    LaunchedEffect(months) {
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
            loading = false
        }.onFailure {
            error = it.message ?: "取不到聚会表"
            loading = false
        }
    }

    when {
        loading && list.isEmpty() -> WearHint("正在取聚会…")
        error != null && list.isEmpty() -> WearHint(error ?: "加载失败") { months = months.toList() }
        else -> {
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
                    items(list, key = { it.id }) { g ->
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

                TimeText(modifier = Modifier.align(Alignment.TopCenter))

                detail?.let { g ->
                    GatheringSheet(g) { detail = null }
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
        val state = rememberScalingLazyListState()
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
