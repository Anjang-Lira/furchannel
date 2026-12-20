package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.Gathering
import com.lira.furchannel.data.Vdp
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 聚会：月份横选 + 场次卡片。数据来自开放平台的 gatherings/monthly。
 */
@Composable
fun GatheringScreen(
    vdp: Vdp?,
    loggedIn: Boolean,
    onLogin: () -> Unit,
    onOpenWeb: (String) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var year by remember { mutableIntStateOf(today.year) }
    var month by remember { mutableIntStateOf(today.monthValue) }
    var list by remember { mutableStateOf<List<Gathering>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val ready = vdp?.configured == true

    suspend fun load() {
        if (!ready) {
            loading = false
            return
        }
        loading = true
        err = null
        runCatching { vdp!!.monthly(year, month) }
            .onSuccess { list = it }
            .onFailure { err = it.message }
        runCatching { vdp!!.gatheringsThisYear() }.onSuccess { total = it }
        loading = false
    }

    LaunchedEffect(year, month) { load() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = Pad.screen, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("聚会", style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (total > 0) "本年共 $total 次" else "兽频道的线下场次",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { scope.launch { load() } }) {
                Icon(Icons.Filled.Refresh, "刷新", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (!ready) {
            CenterBox {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp),
                ) {
                    Text("聚会数据需要开放平台密钥", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "去「我的」里填入密钥，或者直接看官网",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = { onOpenWeb("https://fursuit.tv/gatherings") }) {
                        Text("打开官网聚会页")
                    }
                    if (!loggedIn) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = onLogin) { Text("登录兽频道") }
                    }
                }
            }
            return@Column
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${year}年", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { year -= 1 }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("上一个")
            }
            TextButton(onClick = { year += 1 }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("下一个")
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${list.size} 场",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items((1..12).toList(), key = { it }) { m ->
                FilterChip(
                    selected = m == month,
                    onClick = { month = m },
                    label = { Text("${m}月") },
                )
            }
        }

        when {
            loading -> StateBox(loading = true, error = null, empty = null)
            err != null -> StateBox(
                loading = false,
                error = err,
                empty = null,
                onRetry = { scope.launch { load() } },
            )
            list.isEmpty() -> StateBox(loading = false, error = null, empty = "$year 年 $month 月还没有场次")
            else -> ListViewport {
        LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                        verticalArrangement = Arrangement.spacedBy(Gap.m),
                    ) {
                        items(list, key = { it.id }) { g -> GatheringCard(g) }
                    }
            }
        }
    }
}

@Composable
private fun GatheringCard(g: Gathering) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp)) {
            Column(
                Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    g.monthDay.take(2).trimStart('0') + "月",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    g.dayOfMonth,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        g.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!g.type.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                g.type!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Place,
                        null,
                        Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        listOfNotNull(
                            g.place.takeIf { it.isNotBlank() },
                            g.time?.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!g.description.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        g.description!!.replace("\n", " "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (g.participants > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${g.participants} 人参与",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
