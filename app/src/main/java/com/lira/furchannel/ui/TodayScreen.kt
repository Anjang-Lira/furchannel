package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    api: FurApi,
    columns: Int = 1,
    onOpenProfile: (Profile) -> Unit,
    onOpenPost: (TodayPost) -> Unit,
) {

    var posts by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadedOnce by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load(isRefresh: Boolean) {
        if (isRefresh) refreshing = true else loading = true
        error = null
        runCatching { api.todayFeed(24) }
            .onSuccess { posts = it; loadedOnce = true }
            .onFailure { error = it.message ?: "加载失败，检查网络" }
        loading = false
        refreshing = false
    }

    LaunchedEffect(Unit) { if (!loadedOnce) load(false) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("今天", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "兽兽们此刻的日常",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { if (!refreshing) scope.launch { load(true) } }) {
                Icon(
                    Icons.Filled.Refresh,
                    "刷新",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        when {
            loading -> CenterBox { CircularProgressIndicator(strokeWidth = 2.5.dp) }

            error != null && posts.isEmpty() -> CenterBox {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { scope.launch { load(false) } }) { Text("重新加载") }
                }
            }

            posts.isEmpty() -> CenterBox {
                Text("今天还没有人发动态", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            else -> PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { scope.launch { load(true) } },
                modifier = Modifier.weight(1f),
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(posts, key = { it.id }) { post ->
                        PostCard(
                            post = post,
                            onClick = { onOpenPost(post) },
                            onAuthor = { onOpenProfile(post.user) },
                        )
                    }
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Text(
                            "只显示最近一页动态 · 下拉刷新",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PostCard(post: TodayPost, onClick: () -> Unit, onAuthor: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onAuthor)) {
                    Avatar(post.user.avatar, 36.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        post.user.displayName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onAuthor),
                    )
                    Text(
                        listOfNotNull(
                            post.user.species?.takeIf { it.isNotBlank() },
                            niceDate(post.date),
                        ).joinToString(" · "),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            if (post.text.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    post.text,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (post.images.isNotEmpty()) {
                Spacer(Modifier.height(9.dp))
                if (post.images.size == 1) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        AsyncImage(
                            model = post.images.first(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                } else {
                    val shown = post.images.take(4)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        shown.chunked(2).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                rowItems.forEach { url ->
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        AsyncImage(
                                            model = url,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                }
                                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Metric("爪", post.likes)
                Spacer(Modifier.width(16.dp))
                Metric("评", post.comments)
                Spacer(Modifier.width(16.dp))
                Metric("看", post.views)
                Spacer(Modifier.weight(1f))
                post.user.username.takeIf { it.isNotBlank() }?.let {
                    Text(
                        "@$it",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(3.dp))
        Text(value.toString(), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun niceDate(s: String?): String? {
    if (s == null || s.length < 10) return s
    return runCatching {
        val m = s.substring(5, 7).trimStart('0')
        val d = s.substring(8, 10).trimStart('0')
        "${m}月${d}日"
    }.getOrNull()
}
