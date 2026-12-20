package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text

/**
 * 登录：手表上这条路走不通，就把原因写完，不给一个点不动的按钮。
 *
 * OAuth 需要浏览器承载站点授权页，Wear OS 没有可用的浏览器。
 * 正解是通过 Wearable Data Layer 从配对的手机版取令牌，那是下一步的事。
 */
@Composable
fun WearLogin(onBack: () -> Unit) {
    val state = rememberScalingLazyListState()
    Box(Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(
                start = WearSize.side,
                end = WearSize.side,
                top = WearSize.top,
                bottom = WearSize.bottom,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { PageTop("登录", onBack) }
            item {
                Text(
                    "手表的兽频道授权要开浏览器、输账号、点同意，这一串在 204dp 的表盘上做不了。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item {
                Text(
                    "眼下能用的：今天、探索、聚会、他人主页、帖子详情、搜索、随机、收藏、名片 —— 全是匿名可读的那部分，一条都不少。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item {
                Text(
                    "击爪、通知、扩列、发帖、云端档案要登录态。下一步我会做手机版到手表的一次性令牌同步：你在手机版登录后，手表自动拿到同一份 token，不用再输一次密码。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Text(
                    "想先看功能？直接返回，匿名能看的部分已经全接上了。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}
