package com.lira.furchannel.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.darkColorScheme

/**
 * 手表主题：直接走 Wear Compose Material3 的配色体系。
 *
 * 这套 token 和手机版 M3 是同一套语义（primary / surfaceContainer / onSurfaceVariant），
 * 所以手机版那套「深色底 + 略亮卡片 + 蓝色强调」可以一比一搬过来，
 * 只是底色压到纯黑 —— Pixel Watch 2 是 OLED，黑像素不耗电。
 */
private val WearColors = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF00305E),
    primaryContainer = Color(0xFF0B57D0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFBFC6DC),
    onSecondary = Color(0xFF293041),
    surfaceContainerLowest = Color(0xFF0A0A0C),
    surfaceContainerLow = Color(0xFF111114),
    surfaceContainer = Color(0xFF17171B),
    surfaceContainerHigh = Color(0xFF1E1E23),
    surfaceContainerHighest = Color(0xFF26262B),
    onSurface = Color(0xFFE3E3E3),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF44464F),
    background = Color.Black,
    onBackground = Color(0xFFE3E3E3),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

@Composable
fun WearTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WearColors, content = content)
}
