package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp
import kotlinx.coroutines.launch

/**
 * 首页信息流：双列瀑布，卡片按首图真实比例排布、间隙压到 3dp，
 * 视觉上像拼贴一样连贯（对齐官方 App 首页形态）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    api: FurApi,
    vdp: Vdp? = null,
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
        // 图片地址只有匿名接口给（开放平台「图片返回」能力审核中），
        // 话题圈只有开放平台给，所以两边都拉、按 today_id 合并。
        val publicFeed = runCatching { api.todayFeed(30) }
        val proxyTopics = if (vdp?.configured == true) {
            runCatching { vdp.feed(null, 30).first }.getOrNull()
                ?.associate { it.id to it.topics }
                .orEmpty()
        } else emptyMap()

        publicFeed
            .onSuccess { list ->
                posts = list.map { p ->
                    val t = proxyTopics[p.id]
                    if (t.isNullOrEmpty()) p else p.copy(topics = t)
                }
                loadedOnce = true
            }
            .onFailure { error = it.message ?: "加载失败，检查网络" }
        loading = false
        refreshing = false
    }

    LaunchedEffect(Unit) { if (!loadedOnce) load(false) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("今天", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { if (!refreshing) scope.launch { load(true) } }) {
                Icon(
                    Icons.Filled.Refresh,
                    "刷新",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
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
                    columns = GridCells.Fixed(columns.coerceAtLeast(1)),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(posts, key = { it.id }) { post ->
                        FeedTile(
                            post = post,
                            onClick = { onOpenPost(post) },
                            onAuthor = { onOpenProfile(post.user) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 信息流卡片：图固定 4:3（等高网格才不会参差），文案与作者行在下。
 * 尺寸全部走 M3 的 4dp 网格与 typography，不用手写小数 sp。
 */
@Composable
private fun FeedTile(post: TodayPost, onClick: () -> Unit, onAuthor: () -> Unit) {
    val img = post.images.firstOrNull()
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (!img.isNullOrBlank()) {
            Box {
                AsyncImage(
                    model = img,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                    contentScale = ContentScale.Crop,
                )
                if (post.images.size > 1) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                    ) {
                        Text(
                            "${post.images.size} 张",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (post.text.isNotBlank()) {
                Text(
                    post.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (img.isNullOrBlank()) 8 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(CircleShape).clickable(onClick = onAuthor)) {
                    Avatar(post.user.avatar, 20.dp)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    post.user.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (post.likes > 0) {
                    Icon(
                        Icons.Filled.Pets,
                        contentDescription = "击爪",
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${post.likes}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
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
