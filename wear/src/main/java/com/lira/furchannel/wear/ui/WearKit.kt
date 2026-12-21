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
    Gather("聚会"),
    Explore("探索"),
    Me("我的"),
}

/**
 * 手表框：在非手表设备上，按手表的物理规格画一个圆，把界面塞进去。
 *
 * 尺寸推导：Pixel Watch 2 是 408px / 204dp，也就是 density = 2。
 * 圆框画多大，内部就按 density = 2 × scale 排版 —— 表盘里的 204dp 正好铺满这个圆，
 * 换算用的是同一批像素，所以宿主机是 1x 桌面还是 3x 手机都不会错位。
 *
 * 圆永远完整落在窗口里：取窗口较短边减掉四周留白再定 scale，窗口再小也只是整圆变小，
 * 不会出现「圆被窗口切掉一半」或者「内容比圆大一倍」的情况。
 */
@Composable
fun WatchFrame(content: @Composable () -> Unit) {
    val outer = LocalDensity.current

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101114)),
        contentAlignment = Alignment.Center,
    ) {
        // 四周各留 20dp，圆边不至于贴死窗口
        val marginPx = with(outer) { 20.dp.toPx() }
        val availPx = minOf(with(outer) { maxWidth.toPx() }, with(outer) { maxHeight.toPx() }) - marginPx * 2
        val scale = (availPx / WearSize.px).coerceIn(0.5f, 2.2f)
        val frameSide = with(outer) { (WearSize.px * scale).toDp() }

        Box(
            Modifier
                .size(frameSide)
                .clip(CircleShape)
                .background(Color.Black)
                .border(1.dp, Color(0xFF2B2D33), CircleShape),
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

/** 一级页标题：翻页之后靠它认页，样式贴官方 ListHeader 的字号 */
@Composable
fun WearPageTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
    )
}

/** 分组小标题：手表上一层 24dp 的卡片太占地方，标题就是标题，不加底 */
@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
}

/** 通用行：一份标题 + 一份副文案，整行可点。二级页的入口、列表、设置项都用它 */
@Composable
fun RowCard(
    title: String,
    sub: String? = null,
    trailing: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Card(
        onClick = { onClick?.invoke() },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!trailing.isNullOrBlank()) {
                    Text(
                        trailing,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!sub.isNullOrBlank()) {
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** 二级页头：一行「返回」+ 页名。手表没有标题栏，返回这件事必须能单手点到 */
@Composable
fun PageTop(title: String, onBack: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    "返回",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}

/** 用户行：头像 + 名字 + 一行元信息。列表里重复出现二十次的组件 */
@Composable
fun WearUserRow(p: com.lira.furchannel.data.Profile, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WearAvatar(p.avatar, 28.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    p.displayName.ifBlank { "兽兽" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    p.species?.takeIf { it.isNotBlank() },
                    p.location?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
