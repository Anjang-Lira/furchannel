package com.lira.furchannel.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.ColorScheme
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
import androidx.compose.ui.graphics.toArgb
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

/**
 * 预设配色方案。Android 12 以下没有动态取色，只能靠这些种子色成套生成。
 * 种子只提供色相与饱和倾向，各 color role 的明度是按 M3 tonal 关系算出来的。
 */
enum class Palette(val label: String, val seed: Color) {
    Amber("琥珀（默认）", Color(0xFFF2C14E)),
    Blue("Google 蓝", Color(0xFF1A73E8)),
    Teal("青", Color(0xFF00897B)),
    Green("绿", Color(0xFF2E7D32)),
    Purple("紫", Color(0xFF7B4DFF)),
    Pink("粉", Color(0xFFD81B60)),
    Orange("橙", Color(0xFFE8710A)),
    Gray("中性灰", Color(0xFF5F6368)),
    ;

    companion object {
        fun of(id: String?): Palette = entries.firstOrNull { it.name == id } ?: Amber
    }
}

/** HSV 里取一个「色调值」：h 0..360，s 0..1，t 是目标明度 0..1 */
private fun tone(h: Float, s: Float, t: Float): Color {
    val v = (t * 1.12f).coerceIn(0f, 1f)
    // 明度越低越要保留饱和，越高越发灰，接近 M3 的 tonal palette 观感
    val sat = (s * (1f - 0.55f * t)).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)))
}

private fun seedHue(seed: Color): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seed.toArgb(), hsv)
    return hsv[0]
}

private fun seedSat(seed: Color): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seed.toArgb(), hsv)
    return hsv[1]
}

/** 种子色 → 一整套 M3 color role（surface 家族成套给，避免卡片层级塌掉） */
fun schemeFromSeed(seed: Color, dark: Boolean): ColorScheme {
    val h = seedHue(seed)
    val s = seedSat(seed).coerceIn(0.18f, 0.95f)
    val h2 = (h + 24f) % 360f
    val h3 = (h + 300f) % 360f
    return if (dark) {
        darkColorScheme(
            primary = tone(h, s * 0.85f, 0.80f),
            onPrimary = tone(h, s * 0.9f, 0.18f),
            primaryContainer = tone(h, s * 0.75f, 0.32f),
            onPrimaryContainer = tone(h, s * 0.7f, 0.92f),
            secondary = tone(h2, s * 0.45f, 0.78f),
            onSecondary = tone(h2, s * 0.5f, 0.20f),
            secondaryContainer = tone(h2, s * 0.40f, 0.30f),
            onSecondaryContainer = tone(h2, s * 0.4f, 0.92f),
            tertiary = tone(h3, s * 0.50f, 0.78f),
            onTertiary = tone(h3, s * 0.5f, 0.20f),
            tertiaryContainer = tone(h3, s * 0.42f, 0.30f),
            onTertiaryContainer = tone(h3, s * 0.4f, 0.92f),
            background = tone(h, s * 0.22f, 0.06f),
            onBackground = tone(h, s * 0.12f, 0.92f),
            surface = tone(h, s * 0.22f, 0.06f),
            onSurface = tone(h, s * 0.12f, 0.92f),
            surfaceVariant = tone(h, s * 0.20f, 0.20f),
            onSurfaceVariant = tone(h, s * 0.16f, 0.80f),
            surfaceDim = tone(h, s * 0.20f, 0.06f),
            surfaceBright = tone(h, s * 0.20f, 0.26f),
            surfaceContainerLowest = tone(h, s * 0.20f, 0.04f),
            surfaceContainerLow = tone(h, s * 0.20f, 0.10f),
            surfaceContainer = tone(h, s * 0.20f, 0.13f),
            surfaceContainerHigh = tone(h, s * 0.20f, 0.17f),
            surfaceContainerHighest = tone(h, s * 0.20f, 0.21f),
            outline = tone(h, s * 0.18f, 0.62f),
            outlineVariant = tone(h, s * 0.18f, 0.32f),
            inverseSurface = tone(h, s * 0.12f, 0.92f),
            inverseOnSurface = tone(h, s * 0.2f, 0.16f),
            inversePrimary = tone(h, s * 0.8f, 0.42f),
        )
    } else {
        lightColorScheme(
            primary = tone(h, s * 0.85f, 0.36f),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = tone(h, s * 0.70f, 0.86f),
            onPrimaryContainer = tone(h, s * 0.8f, 0.14f),
            secondary = tone(h2, s * 0.40f, 0.42f),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = tone(h2, s * 0.35f, 0.90f),
            onSecondaryContainer = tone(h2, s * 0.4f, 0.16f),
            tertiary = tone(h3, s * 0.45f, 0.40f),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = tone(h3, s * 0.35f, 0.90f),
            onTertiaryContainer = tone(h3, s * 0.4f, 0.16f),
            background = tone(h, s * 0.18f, 0.99f),
            onBackground = tone(h, s * 0.25f, 0.12f),
            surface = tone(h, s * 0.18f, 0.99f),
            onSurface = tone(h, s * 0.25f, 0.12f),
            surfaceVariant = tone(h, s * 0.22f, 0.92f),
            onSurfaceVariant = tone(h, s * 0.18f, 0.32f),
            surfaceDim = tone(h, s * 0.16f, 0.86f),
            surfaceBright = tone(h, s * 0.12f, 0.99f),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = tone(h, s * 0.16f, 0.97f),
            surfaceContainer = tone(h, s * 0.16f, 0.95f),
            surfaceContainerHigh = tone(h, s * 0.16f, 0.93f),
            surfaceContainerHighest = tone(h, s * 0.16f, 0.90f),
            outline = tone(h, s * 0.15f, 0.50f),
            outlineVariant = tone(h, s * 0.15f, 0.80f),
            inverseSurface = tone(h, s * 0.20f, 0.20f),
            inverseOnSurface = tone(h, s * 0.12f, 0.95f),
            inversePrimary = tone(h, s * 0.6f, 0.78f),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FurCardTheme(
    dark: Boolean = isSystemInDarkTheme(),
    dynamic: Boolean = true,
    /** 预设配色：非 Amber 时优先于动态取色（Android 12 以下本来就没有动态取色） */
    palette: Palette = Palette.Amber,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = when {
        palette != Palette.Amber -> schemeFromSeed(palette.seed, dark)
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
