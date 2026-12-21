package com.lira.furchannel.wear.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.dynamicColorScheme

/**
 * 手表主题：优先用系统的动态取色（Material You）。
 *
 * Wear OS 4 / Android 12 以上的系统会把表盘主题色算成一套 tonal palette，
 * `dynamicColorScheme` 读的就是这套 —— 用户换表盘配色，App 的高亮色跟着变，
 * 这才是系统应用的观感。取不到（老系统、被 OEM 裁剪）才退回 MD3 默认深色方案。
 *
 * 注意 1.7.2 这套 API 里没有 `darkColorScheme(...)`，也没有 `material3.Surface`，
 * 自造 ColorScheme 反而会和 TimeText、页码点、卡片的默认对比度打架，所以不硬编配色。
 */
@Composable
fun WearTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dynamic = remember(ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { dynamicColorScheme(ctx) }.getOrNull()
        } else {
            null
        }
    }

    if (dynamic != null) {
        MaterialTheme(colorScheme = dynamic, content = content)
    } else {
        MaterialTheme(content = content)
    }
}
