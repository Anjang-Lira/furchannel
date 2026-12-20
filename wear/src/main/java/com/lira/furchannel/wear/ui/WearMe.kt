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
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.wear.BuildConfig

/** 我的：名称、版本、包名，以及三件为手表改过的事 */
@Composable
fun WearMe() {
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
                Text("兽名片", style = MaterialTheme.typography.titleMedium)
            }
            item {
                Text(
                    "手表版 ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Text(
                    BuildConfig.APPLICATION_ID,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            item { Note("只读") }
            item {
                Text(
                    "今天、探索、详情都匿名可读，不需要登录。击爪与发帖留在手机版：手表上没有浏览器，OAuth 那一步走不完。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item { Note("省电") }
            item {
                Text(
                    "不用 WebView，不后台轮询，不预加载下一页。只在进入页面时取一次，图一律按 320px 解码。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item { Note("显示") }
            item {
                Text(
                    "全程 Wear Compose MD3：ScalingLazyColumn 让内容在圆屏弧线处自然缩小淡出，顶部时间条是系统 TimeText。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item {
                Text(
                    "非官方客户端，与兽频道官方无隶属关系；数据仅经开放平台只读接口获取。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 2.dp),
    )
}
