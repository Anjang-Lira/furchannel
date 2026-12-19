package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pets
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
import com.lira.furchannel.data.CityStat
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.SpeciesStat
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 条件前缀，官方探索页提示「物种: / 地区: / 爱好: / 去向:」 */
private val PREFIXES = listOf("物种:", "地区:", "爱好:", "去向:")

@Composable
fun ExploreScreen(
    api: FurApi,
    vdp: Vdp? = null,
    columns: Int,
    onOpenProfile: (Profile) -> Unit,
    onOpenPost: (TodayPost) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var searchCursor by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var feed by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var feedLoading by remember { mutableStateOf(true) }
    var feedError by remember { mutableStateOf<String?>(null) }

    var hotUsers by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var cities by remember { mutableStateOf<List<CityStat>>(emptyList()) }
    var species by remember { mutableStateOf<List<SpeciesStat>>(emptyList()) }
    var openDataFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val vdpReady = vdp?.configured == true
    // 窗口越宽给越多列，别让三块方块被拉成一条
    val cityCols = when {
        columns >= 5 -> 6
        columns >= 4 -> 4
        columns >= 3 -> 3
        else -> 2
    }
    val chipCols = if (columns >= 4) 6 else 4
    val feedCols = when {
        columns >= 5 -> 3
        columns >= 3 -> 3
        else -> 2
    }

    // 官方图墙：匿名可读（带图片地址）
    LaunchedEffect(Unit) {
        runCatching { api.exploreFeed() }
            .onSuccess { feed = it; feedError = null }
            .onFailure { feedError = it.message ?: "加载失败" }
        feedLoading = false
    }

    // 开放平台：热门兽兽 / 热门城市 / 物种统计
    LaunchedEffect(vdpReady) {
        if (!vdpReady || vdp == null) return@LaunchedEffect
        var failed = false
        runCatching { vdp.popularUsers(18) }
            .onSuccess { hotUsers = it }
            .onFailure { failed = true }
        runCatching { vdp.popularCities() }
            .onSuccess { cities = it.take(12) }
            .onFailure { failed = true }
        runCatching { vdp.species() }
            .onSuccess { species = it.take(12) }
            .onFailure { failed = true }
        openDataFailed = failed
    }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty() || q.endsWith(":")) {
            results = emptyList(); searched = false; searchError = null; searching = false
            searchCursor = null
            return@LaunchedEffect
        }
        delay(420)
        searching = true; searchError = null
        val res = if (vdpReady && vdp != null) {
            runCatching { vdp.searchUsers(q) }
        } else {
            runCatching { api.search(q) }
        }
        res.onSuccess { (list, cursor) ->
            results = list
            searchCursor = cursor
            searched = true
        }.onFailure {
            searchError = it.message ?: "搜索失败"
            results = emptyList()
        }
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

        if (query.isNotBlank()) {
            SearchResults(
                searching = searching,
                error = searchError,
                searched = searched,
                results = results,
                cursor = searchCursor,
                onLoadMore = {
                    val c = searchCursor
                    if (c != null && vdp != null && !searching) {
                        searching = true
                        scope.launch {
                            runCatching { vdp.searchUsers(query.trim(), c) }
                                .onSuccess { (list, next) ->
                                    results = results + list
                                    searchCursor = next
                                }
                            searching = false
                        }
                    }
                },
                onOpenProfile = onOpenProfile,
            )
            return
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (hotUsers.isNotEmpty()) {
                item { SectionTitle("热门兽兽") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(hotUsers, key = { "hot-" + it.id + it.username }) { u ->
                            HotUserCard(u) { onOpenProfile(u) }
                        }
                    }
                }
            }

            if (cities.isNotEmpty()) {
                item { SectionTitle("按地区探索") }
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        cities.chunked(cityCols).forEach { row ->
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { c ->
                                    CityTile(c, Modifier.weight(1f))
                                }
                                repeat(cityCols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Text(
                            "人数来自官方统计；官方没有开放「按城市列出用户」的接口，这里只做热度展示。",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                        )
                    }
                }
            }

            if (species.isNotEmpty()) {
                item { SectionTitle("按物种逛逛") }
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        species.chunked(chipCols).forEach { row ->
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { s ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { query = "物种:${s.species}" },
                                        label = {
                                            Text(
                                                "${s.species} ${s.count}",
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!vdpReady) {
                item { SectionTitle("个性化推荐") }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Text("热门兽兽与地区统计未接入", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "这些数据要 VDS 开放平台密钥。到「我的 → 开放平台接入」填入 App ID 与 App Secret 后自动出现。",
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (openDataFailed) {
                item {
                    Text(
                        "部分开放平台数据加载失败，稍后重试",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            item { SectionTitle("探索") }
            when {
                feedLoading -> item {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.5.dp)
                    }
                }

                feedError != null -> item {
                    Text(
                        "图墙加载失败：$feedError",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp),
                    )
                }

                else -> items(feed.chunked(feedCols), key = { it.first().id }) { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { p ->
                            Box(Modifier.weight(1f)) { ExploreCard(p) { onOpenPost(p) } }
                        }
                        repeat(feedCols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResults(
    searching: Boolean,
    error: String?,
    searched: Boolean,
    results: List<Profile>,
    cursor: String?,
    onLoadMore: () -> Unit,
    onOpenProfile: (Profile) -> Unit,
) {
    when {
        searching -> CenterBox { CircularProgressIndicator(strokeWidth = 2.5.dp) }

        error != null -> CenterBox {
            Text(error, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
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
            items(results, key = { it.username + it.id }) { p ->
                UserCard(p) { onOpenProfile(p) }
            }
            if (cursor != null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        TextButton(onClick = onLoadMore) { Text("加载更多", fontSize = 12.5.sp) }
                    }
                }
            }
        }

        else -> CenterBox {
            Text("按前缀筛选，或直接搜昵称", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
    )
}

@Composable
private fun HotUserCard(u: Profile, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(112.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Avatar(u.avatar, 54.dp)
            Spacer(Modifier.height(8.dp))
            Text(
                u.displayName,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                u.species?.takeIf { it.isNotBlank() },
                u.views.takeIf { it > 0 }?.let { "$it 浏览" },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    meta,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CityTile(c: CityStat, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            c.city,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "${c.count} 位",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (c.province.isNotBlank() && c.province != c.city) {
            Text(
                c.province,
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ExploreCard(p: TodayPost, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        interactionSource = interaction,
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
                        Icon(
                            Icons.Filled.Pets,
                            contentDescription = "击爪",
                            modifier = Modifier.size(11.dp),
                            tint = MaterialTheme.colorScheme.outline,
                        )
                        Spacer(Modifier.width(2.dp))
                        Text("${p.likes}", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}
