package com.lira.furchannel.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.lira.furchannel.data.TodayPost

/**
 * 手表尺寸常量。
 *
 * Pixel Watch 2 是 408×408 像素、约 320dpi，换算下来可用宽度只有 **204dp**。
 * 手机上能连排三张卡，这里一屏只放得下一张；下面这些数字都按 204dp 推。
 */
object WearSize {
    /** 表盘物理边长（px） */
    const val px = 408f

    /** 圆屏安全边：弧线从两侧切进来，正文必须让到 12dp 以里 */
    val side = 12.dp

    /** 顶部给 TimeText 让位 */
    val top = 30.dp

    /** 底部给导航条让位：条高 30 + 离底 6 + 一点余量 */
    val bottom = 46.dp

    /** 卡片圆角：手机版 large 是 20，手表等比缩到 16 */
    val cardCorner = 16.dp

    /** 头像 */
    val avatar = 24.dp

    /** 列表图高度：一屏一卡，图占一半 */
    val feedImage = 78.dp

    /** 详情图高度 */
    val detailImage = 96.dp
}

/** 三个一级页面，对应底部导航条的三格 */
enum class WearTab(val label: String) {
    Today("今天"),
    Explore("探索"),
    Me("我的"),
}

/**
 * 手表框：在非手表设备上，按手表的物理规格画一个圆，把界面塞进去。
 *
 * 尺寸推导：内部按 density = 2 × scale 排版，204dp 就是 408 × scale 像素；
 * 外框直接用**同一批像素**换算成当前环境的 dp，所以无论宿主机是 1x 桌面还是 3x 手机，
 * 圆和内容永远严丝合缝，不会被裁掉半屏。
 * 窗口比圆还小的时候整体等比缩，而不是照旧画。
 */
@Composable
fun WatchFrame(content: @Composable () -> Unit) {
    val outer = LocalDensity.current
    val wantScale = 1.6f

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF15161A)),
        contentAlignment = Alignment.Center,
    ) {
        val availPx = minOf(maxWidth.value * outer.density, maxHeight.value * outer.density)
        val scale = if (availPx > WearSize.px * wantScale) wantScale
        else (availPx - 16f * outer.density).coerceAtLeast(WearSize.px * 0.5f) / WearSize.px

        val frameSide = with(outer) { (WearSize.px * scale).toDp() }

        Box(
            Modifier
                .size(frameSide)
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

/**
 * 底部导航条：手表上没有 Tab 栏的位置，做成一枚悬浮的小胶囊，
 * 三格图标，选中格子上亮一层色。整体宽度压在圆屏底部的弦长以内，不会被弧线切掉。
 */
@Composable
fun WearNavBar(current: WearTab, onSelect: (WearTab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .width(108.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(WearTab.Today, WearTab.Explore, WearTab.Me).forEach { tab ->
            val on = tab == current
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    )
                    .clickable { onSelect(tab) },
                contentAlignment = Alignment.Center,
            ) {
                WearTabIcon(
                    tab,
                    if (on) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    17.dp,
                )
            }
        }
    }
}

/** 图标自己画：手表这条路不引 material-icons，省几百 KB 也省启动时类加载 */
@Composable
fun WearTabIcon(tab: WearTab, tint: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.11f
        when (tab) {
            WearTab.Today -> {
                listOf(0.2f, 0.5f, 0.8f).forEachIndexed { i, y ->
                    val len = if (i == 1) w * 0.72f else w * 0.9f
                    drawLine(
                        tint,
                        Offset(w * 0.05f, h * y),
                        Offset(w * 0.05f + len, h * y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }

            WearTab.Explore -> {
                drawCircle(
                    tint,
                    radius = w * 0.28f,
                    center = Offset(w * 0.42f, h * 0.42f),
                    style = Stroke(stroke),
                )
                drawLine(
                    tint,
                    Offset(w * 0.63f, h * 0.63f),
                    Offset(w * 0.92f, h * 0.92f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }

            WearTab.Me -> {
                drawCircle(
                    tint,
                    radius = w * 0.17f,
                    center = Offset(w * 0.5f, h * 0.31f),
                    style = Stroke(stroke),
                )
                drawArc(
                    tint,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.14f, h * 0.5f),
                    size = Size(w * 0.72f, h * 0.62f),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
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
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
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

/** 帖卡：今天和探索共用一份，改一处两页一起变 */
@Composable
fun WearPostCard(post: TodayPost, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(WearSize.cardCorner),
        contentPadding = PaddingValues(10.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WearAvatar(post.user.avatar, WearSize.avatar)
                Spacer(Modifier.width(6.dp))
                Text(
                    post.user.displayName.ifBlank { "兽兽" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            val img = post.images.firstOrNull()
            if (!img.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                WearImage(img, WearSize.feedImage, Modifier.fillMaxWidth())
            }

            if (post.text.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    post.text,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                listOfNotNull(
                    "${post.likes} 击爪".takeIf { post.likes > 0 },
                    "${post.views} 浏览".takeIf { post.views > 0 },
                ).joinToString("   ").ifBlank { "点开看全文" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
