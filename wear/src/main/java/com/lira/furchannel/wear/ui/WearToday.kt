package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.TodayPost

/**
 * 今天：一屏一卡。
 *
 * 手机上可以连排三张卡，手表上一屏只放得下一张 —— 所以图给 92dp、正文压到两行，
 * 剩下的靠上下滑动。列表底部放「刷新」和「关于」两行，让它们能被滚到，而不是塞进标题栏。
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
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = WearSize.side,
                end = WearSize.side,
                top = WearSize.edge,
                bottom = WearSize.edge,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (offline) {
                item { OfflineNote() }
            }
            items(posts, key = { it.id }) { p ->
                WearPostCard(p) { onOpen(p) }
            }
            item {
                HorizontalDivider(
                    Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                )
            }
            item { TextAction("刷新今天") { tick++ } }
            item { TextAction("关于这个表盘应用", onAbout) }
        }
    }
}

@Composable
private fun WearPostCard(post: TodayPost, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(WearSize.cardCorner),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(10.dp)) {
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
                ).joinToString(" · ").ifBlank { "点开看全文" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OfflineNote() {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "离线缓存：上次同步的今天",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/** 纯文字行：手表上按钮太大，这类低优先级入口用一行可点文字就够 */
@Composable
private fun TextAction(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}
