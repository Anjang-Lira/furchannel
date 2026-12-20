package com.lira.furchannel.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Surface
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * 手表尺寸常量。
 *
 * Pixel Watch 2 是 408×408 像素、约 320dpi，换算下来可用宽度只有 **204dp**。
 * 手机上能连排三张卡，这里一屏只放得下一张；下面这些数字都按 204dp 推。
 */
object WearSize {
    /** 圆屏安全边：弧线从两侧切进来，正文必须让到 12dp 以里 */
    val side = 12.dp

    /** 顶部给 TimeText 让位 */
    val top = 30.dp

    /** 底部给页码指示和手势区让位 */
    val bottom = 22.dp

    /** 卡片圆角：手机版 large 是 20，手表等比缩到 16 */
    val cardCorner = 16.dp

    /** 头像 */
    val avatar = 24.dp

    /** 列表图高度：一屏一卡，图占一半 */
    val feedImage = 78.dp

    /** 详情图高度 */
    val detailImage = 96.dp
}

/**
 * 手表框：在非手表设备上，按手表的物理规格画一个圆，把界面塞进去。
 *
 * 尺寸推导：408px / 2.0x = 204dp 逻辑宽度。外框按 1.7 倍放大显示（约 347dp），
 * LocalDensity 也乘同一系数 —— 内部仍按 204dp 排版，所以字距、卡片比例、
 * 留白密度跟真表一模一样，只是整体被放大，方便在手机和桌面上看细节。
 */
@Composable
fun WatchFrame(content: @Composable () -> Unit) {
    val scale = 1.7f
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF15161A)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(204.dp * scale)
                .clip(CircleShape)
                .background(Color.Black)
                .border(1.5.dp, Color(0xFF3A3C42), CircleShape),
        ) {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 2f * scale, fontScale = 1f),
            ) {
                Box(Modifier.fillMaxSize()) { content() }
            }
        }
    }
}

/** 头像：渐变兜底，图来了盖上去。像素尺寸按 2x 屏取，别拿原图 */
@Composable
fun WearAvatar(url: String?, size: Dp) {
    val ctx = LocalContext.current
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ),
            ),
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(ctx)
                    .data(url)
                    .size((size.value * 2).toInt().coerceAtLeast(48))
                    .crossfade(false)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 内容图：固定高度 + Crop，请求 320px。
 * 表屏最宽 408px，拿原图解码再缩要多占一倍以上内存 —— 手表掉帧多半来自这里。
 */
@Composable
fun WearImage(url: String, height: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.height(height),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(ctx)
                .data(url)
                .size(320)
                .crossfade(false)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** 加载 / 出错 / 空：Wear 上不用转圈，一句提示 + 一行可点的「重试」就够 */
@Composable
fun WearHint(text: String, onClick: (() -> Unit)? = null) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = WearSize.side + 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (onClick != null) {
                Text(
                    "重试",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClick = onClick)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}
