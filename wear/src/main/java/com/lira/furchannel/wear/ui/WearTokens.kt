package com.lira.furchannel.wear.ui

import androidx.compose.ui.unit.dp

/**
 * 全站间距。
 *
 * 之前每页各写各的：列表间隔 6、卡片内边距靠 Card 默认、标题 start 4、
 * 头像和文字之间 6 或 8 混着来 —— 一屏之内就有四套节拍，看上去就是「没对齐」。
 * 这里只留五个档，所有页面、所有组件都从这套里取。
 */
object WearSpace {
    /** 4dp：图标与文字的贴合、标签内部 */
    val xs = 4.dp

    /** 6dp：行内两段文字的紧凑间隔 */
    val s = 6.dp

    /** 8dp：列表项之间的标准间隔 */
    val m = 8.dp

    /** 12dp：卡片左右内边距，也是页面标题的左对齐基准 */
    val l = 12.dp

    /** 16dp：分区之间的呼吸 */
    val xl = 16.dp
}

/** 全站圆角：卡片、图片、胶囊三档，别再出现 12/14/16 三种近似值 */
object WearRadius {
    /** 卡片、格子 */
    val card = 16.dp

    /** 卡片里的图 */
    val image = 12.dp

    /** 按钮、返回、标签这类胶囊 */
    val pill = 18.dp
}

/** 触控最小高度：手表上低于这个数字就开始点不中 */
val WearTouchMin = 44.dp
