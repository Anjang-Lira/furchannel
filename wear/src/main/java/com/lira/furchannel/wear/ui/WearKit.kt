package com.lira.furchannel.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import okhttp3.Headers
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

/**
 * 头像。
 *
 * 两个坑一起填：
 * 1. 接口给的常常是 `/uploads/xx.png` 这种相对路径，直接丢给 Coil 会当非法 URL 静默失败 ——
 *    这里统一补成站点绝对地址（Parser 里也补了一层，这里是双保险）
 * 2. 站点按 UA 和 Referer 分流，缺了会被 CDN 挡成 403，图就一直是空的渐变底
 */
@Composable
fun WearAvatar(url: String?, size: Dp) {
    val ctx = LocalContext.current
    // 渐变底要 remember：列表滚动时每个头像都会重组，原来每帧新建一个 Brush 对象 + 两个 Color，
    // 一屏七八个就是每帧十几次分配，回收压力直接体现在掉帧上。
    val cs = MaterialTheme.colorScheme
    val placeholder = remember(cs) {
        Brush.linearGradient(listOf(cs.primaryContainer, cs.surfaceContainerHigh))
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(placeholder),
    ) {
        val abs = absoluteMediaUrl(url)
        if (abs != null) {
            // 第一次带站点头；被挡（403/防盗链）就自动改用裸请求再试一次，
            // 两种口径总有一种能过，用户不必知道是哪一种。
            var bare by remember(abs) { mutableStateOf(false) }
            AsyncImage(
                model = ImageRequest.Builder(ctx)
                    .data(abs)
                    .size((size.value * 3).toInt().coerceAtLeast(72))
                    .apply { if (!bare) headers(mediaHeaders) }
                    .crossfade(false)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { if (!bare) bare = true },
            )
        }
    }
}

/** 站点会看 UA / Referer，裸请求头容易被当成爬虫挡掉 */
private val mediaHeaders: Headers = Headers.headersOf(
    "User-Agent", "Mozilla/5.0 (Linux; Android 15; Pixel Watch 2) FurchannelWear/0.4.8",
    "Referer", "https://fursuit.tv/",
)

/** 相对路径补成站点绝对地址；空值和 `None` 一律当没有 */
internal fun absoluteMediaUrl(raw: String?): String? {
    val v = raw?.trim().orEmpty()
    if (v.isBlank() || v == "null" || v == "None") return null
    return when {
        v.startsWith("http://") || v.startsWith("https://") -> v
        v.startsWith("//") -> "https:" + v
        v.startsWith("/") -> "https://fursuit.tv" + v
        else -> "https://fursuit.tv/" + v
    }
}

/**
 * 内容图：固定高度 + Crop，请求 360px。
 * 表屏最宽 408px，拿原图解码再缩要多占一倍以上内存 —— 手表掉帧多半来自这里。
 */
@Composable
fun WearImage(url: String, height: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(WearRadius.image))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        val abs = absoluteMediaUrl(url)
        if (abs != null) {
            var bare by remember(abs) { mutableStateOf(false) }
            AsyncImage(
                model = ImageRequest.Builder(ctx)
                    .data(abs)
                    .size(360)
                    .apply { if (!bare) headers(mediaHeaders) }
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
 * 统一的一行容器。
 *
 * 不再用 Card：Wear M3 的 Card 自带一层内边距和 elevation，和页面自己写的 padding
 * 叠在一起，卡片里的字就永远对不齐列表标题。这里一层面 + 一套 padding，全站一个节拍。
 */
@Composable
fun WearTile(
    onClick: (() -> Unit)? = null,
    minHeight: Dp = WearTouchMin,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Wear OS 7 的官方卡片：形状、色调、按下波纹、可点击语义全部来自 CardDefaults，
    // 不再自己 background(surfaceContainer) + clickable 拼一张假卡片。
    val m = Modifier
        .fillMaxWidth()
        .heightIn(min = minHeight)
    if (onClick != null) {
        androidx.wear.compose.material3.Card(onClick = onClick, modifier = m) { content() }
    } else {
        androidx.wear.compose.material3.Card(modifier = m) { content() }
    }
}

/** 帖卡：今天和探索共用一份，改一处两页一起变 */
@Composable
fun WearPostCard(post: TodayPost, onClick: () -> Unit) {
    WearTile(onClick = onClick, minHeight = 0.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WearAvatar(post.user.avatar, 28.dp)
            Spacer(Modifier.width(WearSpace.m))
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
            Spacer(Modifier.height(WearSpace.m))
            WearImage(img, WearSize.feedImage, Modifier.fillMaxWidth())
        }

        if (post.text.isNotBlank()) {
            Spacer(Modifier.height(WearSpace.m))
            Text(
                post.text,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(WearSpace.s))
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

/** 加载 / 出错 / 空：Wear 上不用转圈，一句提示 + 一行可点的「重试」就够 */
@Composable
fun WearHint(text: String, onClick: (() -> Unit)? = null) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = WearSize.side + WearSpace.m),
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
                        .padding(top = WearSpace.m)
                        .clip(RoundedCornerShape(WearRadius.pill))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClick = onClick)
                        .padding(horizontal = WearSpace.xl, vertical = WearSpace.m),
                )
            }
        }
    }
}

/**
 * 一级页标题：左对齐基准取卡片内文字的起点（卡片左右内边距 12dp），
 * 这样标题和它下面每一行的首字在同一条竖线上。
 */
@Composable
fun WearPageTitle(text: String) {
    // 官方页面标题：titleLarge + 居中。字号、行高、字距都走 MaterialTheme.typography，
    // 不再自己挑 titleSmall，避免每页标题大小都不一样。
    androidx.wear.compose.material3.Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = WearSpace.xs),
    )
}

/** 分组小标题：用官方 ListHeader，居中、加粗、垂直留白都按 Expressive 规范 */
@Composable
fun SectionLabel(text: String) {
    androidx.wear.compose.material3.ListHeader(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = WearSpace.xs),
    ) {
        androidx.wear.compose.material3.Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

/** 通用行：标题 + 副文案 + 右侧数字。可点击时走官方 TitleCard（列表项标准版式） */
@Composable
fun RowCard(
    title: String,
    sub: String? = null,
    trailing: String? = null,
    onClick: (() -> Unit)? = null,
) {
    if (onClick != null) {
        val titleSlot: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
            androidx.wear.compose.material3.Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val timeSlot: (@Composable () -> Unit)? = if (trailing.isNullOrBlank()) null else
            { {
                androidx.wear.compose.material3.Text(
                    trailing,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } }
        val subSlot: (@Composable ColumnScope.() -> Unit)? = if (sub.isNullOrBlank()) null else
            { {
                androidx.wear.compose.material3.Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } }
        androidx.wear.compose.material3.TitleCard(
            onClick = onClick,
            title = titleSlot,
            time = timeSlot,
            subtitle = subSlot,
        )
        return
    }

    WearTile {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!trailing.isNullOrBlank()) {
                Spacer(Modifier.width(WearSpace.s))
                Text(
                    trailing,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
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

/** 二级页头：一行「返回」+ 页名。手表没有标题栏，返回这件事必须能单手点到 */
@Composable
fun PageTop(title: String, onBack: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = WearSpace.l, top = WearSpace.xs, bottom = WearSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .heightIn(min = 30.dp)
                    .clip(RoundedCornerShape(WearRadius.pill))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onBack)
                    .padding(horizontal = WearSpace.l, vertical = WearSpace.s),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "返回",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(WearSpace.m))
        }
        if (onBack == null) {
            // 没有返回按钮时标题居中，和一级页的 WearPageTitle 对齐
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        } else {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}

/**
 * 名片快捷入口。
 *
 * 手表上没有「头像点开个人中心」这种习惯路径，名片又是个高频功能（要扫码给对面看），
 * 所以直接做成首页第一张卡：头像 + 名字 + 右侧「名片」胶囊，一眼能认、一下能开。
 * 未登录时头像位是默认渐变、副标题写「登录后生成」，点进去就是登录页。
 */
@Composable
fun BadgeEntry(p: com.lira.furchannel.data.Profile?, onClick: () -> Unit) {
    WearTile(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WearAvatar(p?.avatar, 28.dp)
            Spacer(Modifier.width(WearSpace.m))
            // 文字区垂直居中、并且给它整列基线对齐：
            // 之前头像与两行文字是「顶部对齐拼出来的居中」，字号一变就看着偏
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    p?.displayName?.takeIf { it.isNotBlank() } ?: "我的名片",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    // 原来「扫码 · 分享 · 收藏」在 66dp 宽里必然被硬切，
                    // 而且原来没给 ellipsis，是被裁而不是被省略，看着像坏了
                    if (p == null) "登录后生成" else "扫码 · 分享",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(WearSpace.xs))
            Box(
                Modifier
                    .clip(RoundedCornerShape(WearRadius.pill))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = WearSpace.s, vertical = 2.dp),
            ) {
                Text(
                    "名片",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 用户行：头像 + 名字 + 一行元信息。列表里重复出现二十次的组件 */
@Composable
fun WearUserRow(p: com.lira.furchannel.data.Profile, onClick: () -> Unit) {
    WearTile(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WearAvatar(p.avatar, 30.dp)
            Spacer(Modifier.width(WearSpace.l))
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
