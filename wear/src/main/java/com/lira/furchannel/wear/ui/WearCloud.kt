package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.lira.furchannel.data.Benefits
import com.lira.furchannel.data.CardItem
import com.lira.furchannel.data.CloudStore
import com.lira.furchannel.data.Footprint
import com.lira.furchannel.data.FootprintStats
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Parser
import com.lira.furchannel.data.parseRoot
import com.lira.furchannel.data.Profile

/**
 * 云端档案：足迹 / 名片夹 / 权益。
 *
 * 跟手机版读同一批接口，只是手表上一次只拉三段里的一段 ——
 * 四个请求并发在手表上足够让网络芯片连醒三次。
 */
@Composable
fun WearCloud(
    api: FurApi,
    store: CloudStore,
    loggedIn: Boolean,
    onBack: () -> Unit,
    onOpenUser: (Profile) -> Unit,
) {
    var segment by remember { mutableIntStateOf(0) }

    var footprints by remember { mutableStateOf<List<Footprint>>(emptyList()) }
    var fpTotal by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf<FootprintStats?>(null) }
    var cards by remember { mutableStateOf<List<CardItem>>(emptyList()) }
    var benefits by remember { mutableStateOf<Benefits?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(segment, loggedIn) {
        if (!loggedIn) return@LaunchedEffect
        loading = true
        error = null
        runCatching {
            when (segment) {
                0 -> {
                    val raw = store.load("footprints")?.first ?: api.raw("/api/user/footprints?page=1&limit=20")
                    parseRoot(raw)?.let { root ->
                        val (list, total) = Parser.footprints(root)
                        footprints = list
                        fpTotal = total
                    }
                    val rawStats = store.load("stats")?.first
                        ?: api.raw("/api/user/footprints/stats").also { store.save("stats", it) }
                    parseRoot(rawStats)?.let { stats = Parser.footprintStats(it) }
                }

                1 -> {
                    val raw = store.load("cards")?.first ?: api.raw("/api/cards?page=1&limit=24")
                    parseRoot(raw)?.let { root ->
                        val (list, _) = Parser.cards(root)
                        cards = list
                    }
                }

                else -> {
                    val raw = store.load("benefits")?.first ?: api.raw("/api/users/me/benefits")
                    parseRoot(raw)?.let { benefits = Parser.benefits(it) }
                }
            }
        }.onFailure { error = it.message ?: "取不到" }
        loading = false
    }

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
            item { PageTop("云端档案", onBack) }

            if (!loggedIn) {
                item { RowCard("还没登录", "这三块都是「你自己的」数据，登录后才读得到") }
            } else {
                item {
                    RowCard(
                        listOf("足迹", "名片夹", "权益")[segment],
                        "点一下切到下一段",
                        trailing = "${segment + 1}/3",
                    ) { segment = (segment + 1) % 3 }
                }

                when {
                    loading -> item { RowCard("正在取…") }
                    error != null -> item { RowCard("取不到", error) }
                    else -> when (segment) {
                        0 -> {
                            item {
                                RowCard(
                                    "足迹 $fpTotal 条",
                                    stats?.let { "今天 ${it.today} 次" } ?: "按天分组",
                                )
                            }
                            items(footprints, key = { "f-" + it.id }) { f ->
                                WearUserRow(
                                    Profile(
                                        id = f.userId,
                                        username = f.username,
                                        nickname = f.nickname,
                                        avatar = f.avatar,
                                    ),
                                ) {
                                    onOpenUser(
                                        Profile(
                                            id = f.userId,
                                            username = f.username,
                                            nickname = f.nickname,
                                            avatar = f.avatar,
                                        ),
                                    )
                                }
                            }
                            if (footprints.isEmpty()) item { RowCard("还没有足迹") }
                        }

                        1 -> {
                            item { RowCard("名片夹 ${cards.size} 张", "在手机版可以给名片加备注") }
                            items(cards, key = { "c-" + it.id }) { c ->
                                val p = Profile(
                                    id = c.userId,
                                    username = c.username,
                                    nickname = c.nickname,
                                    avatar = c.avatar,
                                )
                                RowCard(
                                    c.displayName,
                                    listOfNotNull(
                                        c.group.takeIf { it.isNotBlank() },
                                        c.notes.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ").ifBlank { "@" + c.username },
                                ) { onOpenUser(p) }
                            }
                            if (cards.isEmpty()) item { RowCard("名片夹还空着") }
                        }

                        else -> {
                            val b = benefits
                            if (b == null) {
                                item { RowCard("没有权益数据") }
                            } else {
                                item {
                                    RowCard(
                                        "Lv.${b.level} ${b.title}",
                                        "经验 ${b.exp}" + if (b.nextExp > 0) " / ${b.nextExp}" else "",
                                    )
                                }
                                if (b.current.isNotEmpty()) {
                                    item { SectionLabel("已有") }
                                    items(b.current, key = { "cur-" + it }) { line ->
                                        RowCard(line)
                                    }
                                }
                                if (b.next.isNotEmpty()) {
                                    item { SectionLabel("下一级解锁") }
                                    items(b.next, key = { "nxt-" + it }) { line ->
                                        RowCard(line)
                                    }
                                }
                                if (b.tasks.isNotEmpty()) {
                                    item { SectionLabel("任务") }
                                    items(b.tasks, key = { "t-" + it.key }) { t ->
                                        RowCard(
                                            t.title,
                                            t.desc.ifBlank { null },
                                            trailing = when {
                                                t.claimed -> "已领"
                                                t.completed -> "可领"
                                                else -> null
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}
