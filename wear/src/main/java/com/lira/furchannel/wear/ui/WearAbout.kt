package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lira.furchannel.wear.BuildConfig

/** 关于：名称、版本、包名、三条适配说明 */
@Composable
fun WearAbout(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = WearSize.side, end = WearSize.side, top = WearSize.edge, bottom = WearSize.edge),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("兽名片", style = MaterialTheme.typography.titleMedium)
        Text(
            "手表版 ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            BuildConfig.APPLICATION_ID,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )

        Note("只读")
        Text(
            "今天与详情匿名可读，不需要登录。写操作（击爪、发帖）留在手机版，手表没有浏览器完成授权。",
            style = MaterialTheme.typography.bodySmall,
        )

        Note("省电")
        Text(
            "不用 WebView，不后台轮询，不预加载下一页。刷新只在你打开页面或点「刷新今天」时发生。",
            style = MaterialTheme.typography.bodySmall,
        )

        Note("显示")
        Text(
            "图按 320px 请求，一屏一卡，圆屏两侧内缩 20dp，避免文字被弧线切掉。",
            style = MaterialTheme.typography.bodySmall,
        )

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
            "非官方客户端，与兽频道官方无隶属关系；数据仅经开放平台只读接口获取，不做代理与缓存再分发。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}
