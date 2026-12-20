package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.lira.furchannel.wear.BuildConfig

/**
 * 发帖：手机版是完整的编辑器（多图、话题、@、聚会绑定）。
 * 手表上先如实说明现状，等令牌同步做完再接表单 —— 假装能用比没有更糟。
 */
@Composable
fun WearCompose(onBack: () -> Unit) {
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
            item { PageTop("发帖", onBack) }
            item {
                Text(
                    "手机版的编辑器有正文、多图上传、话题、@ 和聚会绑定，这一套在表盘上打字不成立。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item {
                Text(
                    "等手机到手表的一次性令牌同步做完，这里会接一个「一句话 + 一张图」的极简版本。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Text(
                    BuildConfig.VERSION_NAME,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}
