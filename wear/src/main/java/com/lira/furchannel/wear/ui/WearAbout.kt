package com.lira.furchannel.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PositionIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.wear.BuildConfig

/** 关于：名称、版本、包名，以及三件为手表改过的事 */
@Composable
fun WearAbout(onBack: () -> Unit) {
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
                    "今天与详情匿名可读，不需要登录。击爪、发帖留在手机版 —— 手表没有浏览器，OAuth 走不完。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item { Note("省电") }
            item {
                Text(
                    "不用 WebView，不后台轮询，不预加载下一页。刷新只在你打开页面或点「刷新今天」时发生。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item { Note("显示") }
            item {
                Text(
                    "走 Wear Compose MD3：ScalingLazyColumn 让内容在圆屏弧线处自然缩小，顶部 TimeText、右侧页码条都是系统组件。图按 320px 请求。",
                    style = MaterialTheme.typography.bodySmall,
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
                    "非官方客户端，与兽频道官方无隶属关系；数据仅经开放平台只读接口获取。",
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

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 2.dp),
    )
}
