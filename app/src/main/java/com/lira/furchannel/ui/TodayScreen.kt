package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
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
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("首页", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text(
                "今天",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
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
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(if (columns >= 3) 3 else 2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 3.dp, end = 3.dp, top = 3.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalItemSpacing = 3.dp,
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

/** 拼贴式卡片：图片按真实比例，文案压在底部渐变上；纯文字帖走实体卡片 */
@Composable
private fun FeedTile(post: TodayPost, onClick: () -> Unit, onAuthor: () -> Unit) {
    val img = post.images.firstOrNull()
    if (!img.isNullOrBlank()) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onClick),
        ) {
            AsyncImage(
                model = img,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(post.aspect),
                contentScale = ContentScale.Crop,
            )

            // 多图角标
            if (post.images.size > 1) {
                Text(
                    "×${post.images.size}",
                    fontSize = 10.sp,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }

            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(start = 9.dp, end = 9.dp, top = 22.dp, bottom = 8.dp),
            ) {
                if (post.text.isNotBlank()) {
                    Text(
                        post.text,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(5.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onAuthor)) {
                        Avatar(post.user.avatar, 17.dp)
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        post.user.displayName,
                        fontSize = 10.5.sp,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (post.views > 0) {
                        Text(
                            "${post.views}浏览",
                            fontSize = 9.5.sp,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }
    } else {
        Card(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(Modifier.padding(11.dp)) {
                Text(
                    post.text,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onAuthor)) {
                        Avatar(post.user.avatar, 17.dp)
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        post.user.displayName,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Filled.Pets,
                        contentDescription = "击爪",
                        modifier = Modifier.size(11.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        "${post.likes}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.outline,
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
