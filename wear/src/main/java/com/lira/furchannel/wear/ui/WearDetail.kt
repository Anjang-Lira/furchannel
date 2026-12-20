package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.TodayPost

/**
 * 帖子详情：图在上，文字往下滚。
 *
 * 手表上没有"两栏"，也没有悬浮按钮 —— 返回靠系统手势（BackHandler 在 Activity 那层），
 * 这里只保留一个可点的「返回」行，防止有人找不到手势。
 */
@Composable
fun WearDetail(post: TodayPost, onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = WearSize.side, end = WearSize.side, top = WearSize.edge, bottom = WearSize.edge),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "返回",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 2.dp),
        )

        post.images.firstOrNull()?.takeIf { it.isNotBlank() }?.let { img ->
            WearImage(img, WearSize.detailImage, Modifier.fillMaxWidth())
            if (post.images.size > 1) {
                Text(
                    "共 ${post.images.size} 张，手表端只显示第一张",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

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

        if (post.text.isNotBlank()) {
            Text(post.text, style = MaterialTheme.typography.bodyMedium)
        }

        if (post.topics.isNotEmpty()) {
            Text(
                post.topics.take(4).joinToString("  ") { "#" + it.name },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Text(
            listOfNotNull(
                "${post.likes} 击爪".takeIf { post.likes > 0 },
                "${post.views} 浏览".takeIf { post.views > 0 },
                "${post.comments} 评论".takeIf { post.comments > 0 },
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(4.dp))
        Surface(
            onClick = onBack,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                "回到今天",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        Text(
            "击爪与发帖在手表端不开放：写操作需要登录态，而手表没有浏览器可以完成授权",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}
