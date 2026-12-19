package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import kotlinx.coroutines.delay

/** 条件前缀，官方探索页提示「物种: / 地区: / 爱好: / 去向:」 */
private val PREFIXES = listOf("物种:", "地区:", "爱好:", "去向:")

/** 官方没有公开「热门兽兽 / 省区人数」接口（实测 404），这里给出可视化的物种快捷入口 */
private val SPECIES = listOf("狐", "狼", "犬", "猫", "龙", "兔", "虎", "熊")

@Composable
fun ExploreScreen(
    api: FurApi,
    columns: Int,
    onOpenProfile: (Profile) -> Unit,
    onOpenPost: (TodayPost) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var feed by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var feedLoading by remember { mutableStateOf(true) }
    var feedError by remember { mutableStateOf<String?>(null) }

    // 探索图墙：匿名可读，只取一页
    LaunchedEffect(Unit) {
        runCatching { api.exploreFeed() }
            .onSuccess { feed = it; feedError = null }
            .onFailure { feedError = it.message ?: "加载失败" }
        feedLoading = false
    }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty() || q.endsWith(":")) {
            results = emptyList(); searched = false; searchError = null; searching = false
            return@LaunchedEffect
        }
        delay(420)
        searching = true; searchError = null
        runCatching { api.search(q) }
            .onSuccess { (list, _) -> results = list; searched = true }
            .onFailure { searchError = it.message ?: "搜索失败"; results = emptyList() }
        searching = false
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(26.dp))
            Text("在找什么?", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))
            Text(
                "输入 ID、昵称、装师名称，或用「物种:」「地区:」前缀筛选",
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("在找什么?", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "清空") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PREFIXES.forEach { p ->
                    AssistChip(
                        onClick = { query = query.trim().ifEmpty { "" } + p },
                        label = { Text(p, fontSize = 12.sp) },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Box(Modifier.fillMaxSize()) {
            when {
                query.isNotBlank() -> when {
                    searching -> CenterBox { CircularProgressIndicator(strokeWidth = 2.5.dp) }

                    searchError != null -> CenterBox {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(searchError!!, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { query = query + " " }) { Text("重试") }
                        }
                    }

                    searched && results.isEmpty() -> CenterBox {
                        Text("没找到这只兽兽", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    results.isNotEmpty() -> LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Text(
                                "找到 ${results.size} 位",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }
                        items(results, key = { it.username + it.id }) { p -> UserCard(p) { onOpenProfile(p) } }
                    }

                    else -> CenterBox {
                        Text("按前缀筛选，或直接搜昵称", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(if (columns >= 3) 3 else 2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Text(
                            "按物种逛逛",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                        )
                    }
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SPECIES.take(4).forEach { s ->
                                FilterChip(
                                    selected = query == "物种:$s",
                                    onClick = { query = "物种:$s" },
                                    label = { Text(s, fontSize = 12.sp) },
                                )
                            }
                        }
                    }
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SPECIES.drop(4).forEach { s ->
                                FilterChip(
                                    selected = query == "物种:$s",
                                    onClick = { query = "物种:$s" },
                                    label = { Text(s, fontSize = 12.sp) },
                                )
                            }
                        }
                    }
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Text(
                            "探索",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                        )
                    }
                    when {
                        feedLoading -> item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(strokeWidth = 2.5.dp)
                            }
                        }

                        feedError != null -> item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            Text(
                                "图墙加载失败：$feedError",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(8.dp),
                            )
                        }

                        else -> items(feed, key = { it.id }) { p -> ExploreCard(p) { onOpenPost(p) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreCard(p: TodayPost, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column {
            val img = p.images.firstOrNull()
            if (!img.isNullOrBlank()) {
                AsyncImage(
                    model = img,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                    contentScale = ContentScale.FillWidth,
                )
            }
            Column(Modifier.padding(10.dp)) {
                if (p.text.isNotBlank()) {
                    Text(
                        p.text,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.user.avatar, 20.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        p.user.displayName,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (p.likes > 0) {
                        Text("🐾 ${p.likes}", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}
