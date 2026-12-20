package com.lira.furchannel.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PositionIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.TodayPost

/**
 * 今天：Wear 原生的一屏一卡。
 *
 * 用 ScalingLazyColumn 而不是普通 LazyColumn —— 内容滑到圆屏上下弧线处会自动缩小并淡出，
 * 这是 Wear OS 系统应用的标准行为。顶部 TimeText、右侧 PositionIndicator 也交给官方组件，
 * 风格才跟系统一致。
 */
@Composable
fun WearToday(
    api: FurApi,
    onOpen: (TodayPost) -> Unit,
    onAbout: () -> Unit,
) {
    var posts by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var offline by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick) {
        loading = true
        error = null
        runCatching {
            api.todayFeed(limit = 12, bust = if (tick > 0) System.currentTimeMillis() else 0L)
        }.onSuccess {
            posts = it
            offline = api.servedFromCache
            loading = false
        }.onFailure {
            error = it.message ?: "网络不给力"
            loading = false
        }
    }

    when {
        loading && posts.isEmpty() -> WearHint("正在取今天…")
        error != null && posts.isEmpty() -> WearHint(error ?: "加载失败") { tick++ }
        posts.isEmpty() -> WearHint("今天还没有人发动态") { tick++ }
        else -> {
            val listState = rememberScalingLazyListState()
            Box(Modifier.fillMaxSize()) {
                ScalingLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = WearSize.side,
                        end = WearSize.side,
                        top = WearSize.top,
                        bottom = WearSize.bottom,
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (offline) {
                        item { OfflineNote() }
                    }
                    items(posts, key = { it.id }) { p ->
                        WearPostCard(p) { onOpen(p) }
                    }
                    item { TextAction("刷新今天") { tick++ } }
                    item { TextAction("关于这个应用") { onAbout() } }
                }

                TimeText(modifier = Modifier.align(Alignment.TopCenter))

                PositionIndicator(
                    scalingLazyListState = listState,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }
}

@Composable
private fun WearPostCard(post: TodayPost, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(WearSize.cardCorner),
        contentPadding = PaddingValues(10.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WearAvatar(post.user.avatar, WearSize.avatar)
                Spacer(Modifier.width(6.dp))
                Text(
                    post.user.displayName.ifBlank { "兽兽" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            val img = post.images.firstOrNull()
            if (!img.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                WearImage(img, WearSize.feedImage, Modifier.fillMaxWidth())
            }

            if (post.text.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    post.text,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                listOfNotNull(
                    "${post.likes} 击爪".takeIf { post.likes > 0 },
                    "${post.views} 浏览".takeIf { post.views > 0 },
                ).joinToString("   ").ifBlank { "点开看全文" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OfflineNote() {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            "离线缓存：上次同步的今天",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 手表上按钮太占地方，这类低优先级入口用一行可点文字，跟系统应用的习惯一致 */
@Composable
private fun TextAction(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
