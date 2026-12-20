package com.lira.furchannel.wear.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 手表配色：全程深色。
 *
 * 不是为了"暗黑风"，是为了 Pixel Watch 2 那块 OLED —— 纯黑像素不发光，
 * 大面积黑底在常亮/浏览时是实打实的省电。所以这里不给亮色分支。
 */
private val WearColors = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF00305E),
    primaryContainer = Color(0xFF0B57D0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFBFC6DC),
    onSecondary = Color(0xFF293041),
    background = Color.Black,
    onBackground = Color(0xFFE3E3E3),
    surface = Color.Black,
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF1B1B1F),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF44464F),
    error = Color(0xFFFFB4AB),
)

/**
 * 手表字号：基准比手机小两档。
 * 屏幕只有 204dp 宽（408px / 2x），用手机的 bodyLarge 一行只能放十来个字。
 */
private val WearType = Typography(
    titleMedium = TextStyle(fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 11.sp, lineHeight = 14.sp),
    bodySmall = TextStyle(fontSize = 10.sp, lineHeight = 13.sp),
    labelSmall = TextStyle(fontSize = 9.sp, lineHeight = 11.sp),
    labelMedium = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun WearTheme(content: @Composable () -> Unit) {
    // isSystemInDarkTheme 只用来确认系统状态，配色始终是深色
    isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = WearColors,
        typography = WearType,
        content = content,
    )
}

/** 手表尺寸常量：圆屏要留出切边，内容一律按这个内缩 */
object WearSize {
    /** 圆屏左右内缩：204dp 宽的圆，直边只有中间一段，两侧必须让开 */
    val side = 20.dp

    /** 上下内缩：圆顶弧线更容易切字，比左右再多留一点 */
    val edge = 26.dp

    /** 卡片圆角：参考手机版的 large，但按手表比例缩一档 */
    val cardCorner = 18.dp

    /** 头像：手表上 22dp 已经能看清脸，再大就吃掉正文空间 */
    val avatar = 20.dp

    /** 列表里图的高度：一屏一卡，图占一半高度最舒服 */
    val feedImage = 92.dp

    /** 详情页图的高度 */
    val detailImage = 132.dp
}
