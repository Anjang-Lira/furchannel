package com.lira.furchannel.wear.ui

import androidx.compose.runtime.Composable
import androidx.wear.compose.material3.MaterialTheme

/**
 * 手表主题：走 Wear Compose Material3 的默认配色。
 *
 * 不自己塞 ColorScheme 是刻意的 —— Wear M3 的默认深色方案就是标准 MD3 token
 * （底色近纯黑、卡片比底略亮、强调色蓝），跟系统应用一致；自造一份反而容易和
 * TimeText、卡片、页码条的默认对比度打架。
 */
@Composable
fun WearTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}
