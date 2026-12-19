package com.lira.furchannel.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Amber = Color(0xFFF2C14E)

/**
 * 兜底配色：只有 Android 12 以下或用户关掉动态取色时才用到。
 * 严格按 M3 color role 成套给值（surface 家族必须成套，否则卡片层级就塌了）。
 */
private val Light = lightColorScheme(
    primary = Color(0xFF7A5900),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDF9E),
    onPrimaryContainer = Color(0xFF261A00),
    secondary = Color(0xFF6A5E3E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2E1BC),
    onSecondaryContainer = Color(0xFF231B04),
    tertiary = Color(0xFF4C6455),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFBFF),
    onBackground = Color(0xFF1D1B16),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF1D1B16),
    surfaceVariant = Color(0xFFEDE1CF),
    onSurfaceVariant = Color(0xFF4D4536),
    surfaceDim = Color(0xFFE0D9CC),
    surfaceBright = Color(0xFFFFFBFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF3E6),
    surfaceContainer = Color(0xFFF4EDE0),
    surfaceContainerHigh = Color(0xFFEEE7DA),
    surfaceContainerHighest = Color(0xFFE9E2D5),
    outline = Color(0xFF7F7663),
    outlineVariant = Color(0xFFD1C5B4),
    inverseSurface = Color(0xFF33302A),
    inverseOnSurface = Color(0xFFF7F0E3),
    inversePrimary = Color(0xFFF2C14E),
)

private val Dark = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF3F2E00),
    primaryContainer = Color(0xFF5B4300),
    onPrimaryContainer = Color(0xFFFFDF9E),
    secondary = Color(0xFFD5C5A1),
    onSecondary = Color(0xFF3A3018),
    secondaryContainer = Color(0xFF52462C),
    onSecondaryContainer = Color(0xFFF2E1BC),
    tertiary = Color(0xFFB3CCB9),
    onTertiary = Color(0xFF1E3529),
    background = Color(0xFF14120B),
    onBackground = Color(0xFFE8E2D6),
    surface = Color(0xFF14120B),
    onSurface = Color(0xFFE8E2D6),
    surfaceVariant = Color(0xFF3B3427),
    onSurfaceVariant = Color(0xFFD1C5B4),
    surfaceDim = Color(0xFF14120B),
    surfaceBright = Color(0xFF3B372F),
    surfaceContainerLowest = Color(0xFF0F0D07),
    surfaceContainerLow = Color(0xFF1C1A13),
    surfaceContainer = Color(0xFF201E17),
    surfaceContainerHigh = Color(0xFF2B281F),
    surfaceContainerHighest = Color(0xFF363329),
    outline = Color(0xFF99907C),
    outlineVariant = Color(0xFF4D4536),
    inverseSurface = Color(0xFFE8E2D6),
    inverseOnSurface = Color(0xFF33302A),
    inversePrimary = Color(0xFF7A5900),
)

/** M3 形状：接近 expressive 的视觉重量，但不大面积使用超大圆角 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** expressive 排版：行高按 M3 type scale 收紧，大屏一行不至于占掉半个屏幕 */
private val AppTypography: Typography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(lineHeight = 32.sp, letterSpacing = (-0.2).sp),
        titleLarge = titleLarge.copy(lineHeight = 28.sp, letterSpacing = (-0.1).sp),
        titleMedium = titleMedium.copy(lineHeight = 24.sp),
        bodyLarge = bodyLarge.copy(lineHeight = 24.sp),
        bodyMedium = bodyMedium.copy(lineHeight = 20.sp),
        labelLarge = labelLarge.copy(letterSpacing = 0.1.sp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FurCardTheme(
    dark: Boolean = isSystemInDarkTheme(),
    dynamic: Boolean = true,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)

        dark -> Dark
        else -> Light
    }
    // M3 Expressive：弹簧运动方案 + expressive 形状与排版
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}

/** 页面底板：统一给不透明底色，别让内容浮在透明窗口上 */
@Composable
fun PageSurface(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        content = content,
    )
}
