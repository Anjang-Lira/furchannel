package com.lira.furchannel.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val Amber = Color(0xFFF2C14E)

/** 兜底配色：只有 Android 12 以下或用户关掉动态取色时才会用到 */
private val Light = lightColorScheme(
    primary = Color(0xFF7A5900),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDF9E),
    onPrimaryContainer = Color(0xFF261A00),
    secondary = Color(0xFF6A5E3E),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFBFF),
    onBackground = Color(0xFF1D1B16),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF1D1B16),
    surfaceVariant = Color(0xFFEDE1CF),
    onSurfaceVariant = Color(0xFF4D4536),
    outline = Color(0xFF7F7663),
    outlineVariant = Color(0xFFD1C5B4),
)

private val Dark = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF3F2E00),
    primaryContainer = Color(0xFF5B4300),
    onPrimaryContainer = Color(0xFFFFDF9E),
    secondary = Color(0xFFD5C5A1),
    onSecondary = Color(0xFF3A3018),
    background = Color(0xFF14120B),
    onBackground = Color(0xFFE8E2D6),
    surface = Color(0xFF14120B),
    onSurface = Color(0xFFE8E2D6),
    surfaceVariant = Color(0xFF3B3427),
    onSurfaceVariant = Color(0xFFD1C5B4),
    outline = Color(0xFF99907C),
    outlineVariant = Color(0xFF4D4536),
)

/** M3 形状：12dp 为主，避免过度圆角的"AI 味" */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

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
    MaterialTheme(colorScheme = scheme, shapes = AppShapes, content = content)
}
