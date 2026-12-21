package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.material3.ScreenScaffold

/**
 * 手表骨架。这一层全部走 Wear Compose Material 3 官方组件，不再自绘：
 *
 * AppScaffold            每个 App 只有一个，钉住全局 TimeText（翻页、返回时时钟不动）
 * └ HorizontalPagerScaffold  管圆屏底部的页码点，和 TimeText 之间做过渡
 *   └ HorizontalPager        翻页手势 + 回弹物理
 *     └ AnimatedPage         页面切换时的缩放与压暗
 *       └ ScreenScaffold     每页自己的滚动指示条 + 圆形安全边 contentPadding
 *         └ 页面内容
 *
 * 为什么要这么套：圆表盘上内容的上下是被弧线切掉的，官方用 ScreenScaffold 的
 * contentPadding 把这个安全区算好了，再让列表项在滚动到弧线处自动缩小。
 * 自己拍一个 PaddingValues 永远会顶到边。
 */

/** 全局根容器：只允许一个，TimeText 由它锚定 */
@Composable
fun WearApp(content: @Composable () -> Unit) {
    AppScaffold { content() }
}

/**
 * 一级页横向翻页：今天 / 聚会 / 探索 / 我的。
 *
 * 手表没有底部 Tab 栏的位置 —— 官方做法是横滑翻页 + 圆屏底部页码点，
 * tab 概念退化成「第几页」。页码点由 PagerScaffold 自己画，不占内容区。
 */
@Composable
fun WearHomePager(
    current: Int,
    onSettle: (Int) -> Unit,
    page: @Composable (Int) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = current, pageCount = { 4 })

    // 外部（比如「我的」里的入口回来）要求跳到某页
    LaunchedEffect(current) {
        if (pagerState.currentPage != current) pagerState.animateScrollToPage(current)
    }
    // 用户横滑停了，把当前页回传给上层，tab 状态以 pager 为准
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != current) onSettle(pagerState.currentPage)
    }

    HorizontalPagerScaffold(pagerState = pagerState) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            flingBehavior = PagerScaffoldDefaults.snapWithSpringFlingBehavior(state = pagerState),
        ) { index ->
            AnimatedPage(pageIndex = index, pagerState = pagerState) {
                page(index)
            }
        }
    }
}

/**
 * 单页骨架：一级页和二级覆盖层都用它。
 *
 * 传进来的 state 得喂给页面自己的列表，ScreenScaffold 才能画出右侧的滚动指示条，
 * 并把圆形安全边的 contentPadding 交回来。
 */
@Composable
fun WearScreen(
    state: ScalingLazyListState,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    ScreenScaffold(
        scrollState = state,
        modifier = modifier.fillMaxSize(),
    ) { inner ->
        content(inner)
    }
}
