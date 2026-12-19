package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lira.furchannel.data.Gathering
import com.lira.furchannel.data.Vdp
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun GatheringScreen(
    vdp: Vdp?,
    loggedIn: Boolean,
    onLogin: () -> Unit,
    onOpenWeb: (String) -> Unit,
) {
    val thisMonth = remember { YearMonth.now() }
    val months = remember { List(9) { thisMonth.plusMonths(it.toLong()) } }

    var selected by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<Gathering>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<Gathering?>(null) }
    var retry by remember { mutableIntStateOf(0) }

    val ym = months[selected]

    LaunchedEffect(selected, retry, vdp?.configured) {
        loading = true
        error = null
        if (vdp == null || !vdp.configured) {
            list = emptyList(); loading = false
            return@LaunchedEffect
        }
        runCatching { vdp.monthly(ym.year, ym.monthValue) }
            .onSuccess { list = it }
            .onFailure { error = it.message ?: "聚会日历加载失败" }
        loading = false
    }

    LaunchedEffect(vdp?.configured) {
        if (vdp != null && vdp.configured && total == 0) {
            runCatching { vdp.gatheringsThisYear() }.onSuccess { total = it }
        }
    }

    val today = remember { LocalDate.now().toString() }
    val live = list.filter { it.isLiveOn(today) }
    val upcoming = list.filter { it.isUpcomingFrom(today) }
    val past = list.filter { it.isPastOn(today) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)) {
                Text(
                    when {
                        total > 0 -> "${LocalDate.now().year} 年共 $total 次聚会"
                        vdp?.configured == true -> "正在统计本年场次…"
                        else -> "聚会日历未接入"
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    items(months.size) { i ->
                        val m = months[i]
                        val on = i == selected
                        Column(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selected = i }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "${m.year}",
                                fontSize = 11.sp,
                                color = if (on) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "${m.monthValue}月",
                                fontSize = if (on) 26.sp else 19.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                color = if (on) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                Modifier
                                    .size(if (on) 5.dp else 0.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Spacer(Modifier.height(10.dp))
        }

        if (vdp == null || !vdp.configured) {
            item { NotConnectedCard(onLogin = onLogin, onOpenWeb = onOpenWeb) }
            return@LazyColumn
        }

        if (loading) {
            item {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp)
                }
            }
            return@LazyColumn
        }

        if (error != null) {
            item { ErrorCard(error!!) { retry++ } }
            return@LazyColumn
        }

        if (list.isEmpty()) {
            item {
                EmptyMonth(ym.year, ym.monthValue) { onOpenWeb("https://fursuit.tv/gathering") }
            }
            return@LazyColumn
        }

        if (live.isNotEmpty()) {
            item { GroupTitle("正在进行") }
            items(live, key = { "live-${it.id}" }) { g ->
                GatheringCard(g, thisMonth) { detail = g }
            }
        }
        if (upcoming.isNotEmpty()) {
            item { GroupTitle("即将开始") }
            items(upcoming, key = { "up-${it.id}" }) { g ->
                GatheringCard(g, thisMonth) { detail = g }
            }
        }
        if (past.isNotEmpty()) {
            item { GroupTitle("已经结束") }
            items(past, key = { "past-${it.id}" }) { g ->
                GatheringCard(g, thisMonth, dimmed = true) { detail = g }
            }
        }
    }

    detail?.let { g ->
        GatheringDetailDialog(
            g = g,
            onDismiss = { detail = null },
            onOpen = { url -> detail = null; onOpenWeb(url) },
        )
    }
}

private fun Gathering.isLiveOn(today: String): Boolean {
    val start = eventDate ?: return false
    val end = endDate?.takeIf { it.isNotBlank() } ?: start
    return start <= today && today <= end
}

private fun Gathering.isUpcomingFrom(today: String): Boolean =
    (eventDate ?: "") > today

private fun Gathering.isPastOn(today: String): Boolean {
    val end = endDate?.takeIf { it.isNotBlank() } ?: eventDate ?: return false
    return end < today
}

@Composable
private fun GroupTitle(text: String) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun GatheringCard(g: Gathering, ym: YearMonth, dimmed: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        interactionSource = interaction,
    ) {
        Row(Modifier.padding(14.dp)) {
            Column(
                Modifier.width(46.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    g.dayOfMonth,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (dimmed) MaterialTheme.colorScheme.outline
                    else MaterialTheme.colorScheme.primary,
                )
                Text(
                    g.weekday ?: "",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!g.time.isNullOrBlank() && g.time != "00:00") {
                    Text(
                        g.time,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    g.title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!g.type.isNullOrBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            g.type,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (g.place.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Place,
                            null,
                            Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            g.place,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append(g.monthDay)
                        if (g.endDate != null && g.endDate != g.eventDate) append(" – ${g.endDate}")
                        if (g.participants > 0) append(" · ${g.participants} 人参加")
                        g.sources.firstOrNull()?.first?.let { append(" · $it") }
                    },
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GatheringDetailDialog(g: Gathering, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(g.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    buildString {
                        append(g.monthDay)
                        if (g.endDate != null && g.endDate != g.eventDate) append(" 至 ${g.endDate}")
                        if (!g.place.isNullOrBlank()) append("\n${g.place}")
                        if (!g.type.isNullOrBlank()) append("\n${g.type}")
                    },
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!g.description.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(g.description, fontSize = 12.5.sp, lineHeight = 19.sp)
                }
                if (g.sources.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "来源：" + g.sources.joinToString("、") { it.first },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        },
        confirmButton = {
            val url = g.sources.firstOrNull { it.second.startsWith("http") }?.second
            if (url != null) {
                TextButton(onClick = { onOpen(url) }) {
                    Icon(Icons.Filled.OpenInNew, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("看来源详情", fontSize = 13.sp)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭", fontSize = 13.sp) }
        },
    )
}

@Composable
private fun NotConnectedCard(onLogin: () -> Unit, onOpenWeb: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Event,
                    null,
                    Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text("开放平台密钥未就绪", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "聚会日历、热门兽兽、物种与地区统计都走 VDS 开放平台。"
                    + "在「我的 → 开放平台接入」填入 App ID 和 App Secret 后，这一页会显示真实场次。",
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onLogin, shape = RoundedCornerShape(12.dp)) {
                    Text("先去登录", fontSize = 12.5.sp)
                }
                TextButton(onClick = { onOpenWeb("https://fursuit.tv/gathering") }) {
                    Text("打开官方日历", fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyMonth(year: Int, month: Int, onOpenWeb: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Event,
                    null,
                    Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text("$year 年 $month 月还没有收录场次", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "官方日历只公开已收录的场次，空月份就是真的没有登记，不是加载失败。",
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onOpenWeb) { Text("打开官方日历核对", fontSize = 12.5.sp) }
        }
    }
}

@Composable
private fun ErrorCard(msg: String, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text("聚会日历加载失败", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(msg, fontSize = 12.5.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onRetry) { Text("重试", fontSize = 12.5.sp) }
        }
    }
}
