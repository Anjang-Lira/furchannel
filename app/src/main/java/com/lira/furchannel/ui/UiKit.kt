package com.lira.furchannel.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 全站间距刻度。只允许用这几个值，别再随手写 10dp / 14dp / 18dp ——
 * 之前「看着不协调」就是因为同一类间距出现了 8、10、12、14 四种写法。
 */
object Gap {
    /** 4dp：图标与文字之间 */
    val xs = 4.dp
    /** 8dp：行内元素 */
    val s = 8.dp
    /** 12dp：卡片之间 */
    val m = 12.dp
    /** 16dp：屏幕左右边距 / 卡片内边距 */
    val l = 16.dp
    /** 24dp：区块之间 */
    val xl = 24.dp
}

/** 列表与卡片的内边距 */
object Pad {
    /** 屏幕左右统一 16dp */
    val screen = Gap.l

    /** 卡片内边距统一 16dp */
    val card = Gap.l

    /** 列表行上下内边距 */
    val rowV = Gap.m
}

/**
 * 列表视口的形状：只给上边两角，下边直通屏幕底。
 * 列表左右内缩到卡片宽度之后，20dp 正好落在卡片两个上角，
 * 内容往上滑到这条线时，切口两端跟着圆角收进去，而不是被一刀切平。
 */
val ViewportShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

/**
 * 所有「卡片流」列表的统一外壳：先按 Pad.screen 内缩，再按 ViewportShape 裁切。
 * 现在搜藏、好友动态、兽聚、收藏、名片柜这些页面共用同一套切口，
 * 别再把内缩写进各自的 contentPadding —— 裁切加在铺满全屏的列表上是看不见圆角的。
 */
@Composable
internal fun ListViewport(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .padding(horizontal = Pad.screen)
            .clip(ViewportShape),
    ) {
        content()
    }
}

/** 头像尺寸档位：列表 40、卡片 48、页头 64、主页大图 84 */
object AvatarSize {
    val row = 40.dp
    val card = 48.dp
    val header = 64.dp
    val hero = 84.dp
}

/**
 * 二级页统一顶栏：返回 + 标题 + 可选副标题 + 右侧动作。
 * 之前每个页面各写一份 Row，字号、间距、返回图标都不完全一样。
 */
@Composable
internal fun OverlayTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Gap.xs, end = Gap.s, top = Gap.xs, bottom = Gap.xs / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
        }
        Spacer(Modifier.width(Gap.xs))
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

/** 区块小标题（列表上方的「设置」「最常访问」这类） */
@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = Gap.s, top = Gap.m),
    )
}
