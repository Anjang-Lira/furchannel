package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val MONTHS = List(8) { YearMonth.now().plusMonths(it.toLong()) }

@Composable
fun GatheringScreen(
    loggedIn: Boolean,
    onLogin: () -> Unit,
    onOpenWeb: (String) -> Unit,
) {
    var selected by remember { mutableIntStateOf(0) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)) {
                Text(
                    if (loggedIn) "聚会日历" else "本年共 — 次聚会",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    items(MONTHS.size) { i ->
                        val ym = MONTHS[i]
                        val on = i == selected
                        Column(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selected = i }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "${ym.year}",
                                fontSize = 11.sp,
                                color = if (on) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "${ym.monthValue}月",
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
            Spacer(Modifier.height(16.dp))
        }

        item { GroupTitle("正在进行") }
        item {
            PlaceholderCard(
                title = "聚会数据源待接入",
                body = if (loggedIn)
                    "已登录，但官方聚会日历接口（/api/gathering 系列）未公开返回结构，抓包前无法保证字段正确，暂不显示可能错误的数据。"
                else
                    "官方聚会日历需要登录令牌（/api/live-map 实测 401）。登录后本页会自动尝试同步。",
                action = if (loggedIn) "打开官方聚会页" else "登录兽频道",
                onAction = { if (loggedIn) onOpenWeb("https://fursuit.tv/gathering") else onLogin() },
            )
        }
        item { GroupTitle("即将开始") }
        item {
            PlaceholderCard(
                title = "${MONTHS[selected].year} 年 ${MONTHS[selected].monthValue} 月",
                body = "分组结构已就位：日期区间、类型徽章（面基 / 聚会 / 展会 / 演出 / 工作坊）、城市与距离、多数据源聚合标记。",
                action = "查看官方日历",
                onAction = { onOpenWeb("https://fursuit.tv/gathering") },
            )
        }
        item { GroupTitle("后续聚会") }
        item {
            PlaceholderCard(
                title = "数据聚合来源",
                body = "官方标注「从 N 个数据源聚合」，第三方客户端只能读到聚合后的结果，无法自行补充场次。",
                action = null,
                onAction = {},
            )
        }
    }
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
private fun PlaceholderCard(
    title: String,
    body: String,
    action: String?,
    onAction: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Event,
                    null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                body,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (action != null) {
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = onAction, shape = RoundedCornerShape(12.dp)) {
                    Text(action, fontSize = 12.5.sp)
                }
            }
        }
    }
}
