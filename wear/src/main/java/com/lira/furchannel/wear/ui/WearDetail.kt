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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PositionIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.TodayPost

/**
 * 帖子详情：跟今天页同一个 ScalingLazyColumn 骨架，内容换成图 + 全文。
 * 返回交给系统手势，同时留一行「回到今天」，避免有人找不到手势。
 */
@Composable
fun WearDetail(post: TodayPost, onBack: () -> Unit) {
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
            item {
                post.images.firstOrNull()?.takeIf { it.isNotBlank() }?.let { img ->
                    WearImage(img, WearSize.detailImage, Modifier.fillMaxWidth())
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WearAvatar(post.user.avatar, WearSize.avatar)
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            post.user.displayName.ifBlank { "兽兽" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOfNotNull(
                                post.date?.takeIf { it.isNotBlank() },
                                "@${post.user.username}".takeIf { post.user.username.isNotBlank() },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (post.images.size > 1) {
                item {
                    Text(
                        "共 ${post.images.size} 张，手表端只显示第一张",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (post.text.isNotBlank()) {
                item {
                    Text(post.text, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (post.topics.isNotEmpty()) {
                item {
                    Text(
                        post.topics.take(4).joinToString("   ") { "#" + it.name },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item {
                Text(
                    listOfNotNull(
                        "${post.likes} 击爪".takeIf { post.likes > 0 },
                        "${post.views} 浏览".takeIf { post.views > 0 },
                        "${post.comments} 评论".takeIf { post.comments > 0 },
                    ).joinToString("   "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClick = onBack)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        "回到今天",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item {
                Text(
                    "击爪与发帖在手表端不开放：写操作要登录态，而手表没有浏览器完成授权",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
        PositionIndicator(
            scalingLazyListState = listState,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}
