package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.TodayPost

/**
 * 探索：全站热门，跟今天用同一套卡片。
 * 只在进入这一页时取一次，不做预加载 —— 手表上多一次网络就多一段亮屏耗电。
 */
@Composable
fun WearExplore(api: FurApi, onOpen: (TodayPost) -> Unit) {
    var posts by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick) {
        loading = true
        error = null
        runCatching { api.exploreFeed(limit = 20) }
            .onSuccess {
                posts = it
                loading = false
            }
            .onFailure {
                error = it.message ?: "网络不给力"
                loading = false
            }
    }

    when {
        loading && posts.isEmpty() -> WearHint("正在取热门…")
        error != null && posts.isEmpty() -> WearHint(error ?: "加载失败") { tick++ }
        posts.isEmpty() -> WearHint("暂时没有热门内容") { tick++ }
        else -> {
            val listState = rememberScalingLazyListState()
            Box(Modifier.fillMaxSize()) {
                ScalingLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = WearSize.side,
                        end = WearSize.side,
                        top = WearSize.top,
                        bottom = WearSize.bottom,
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item {
                        Text(
                            "探索",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(posts, key = { it.id }) { p ->
                        WearPostCard(p) { onOpen(p) }
                    }
                    item { TextAction("换一批") { tick++ } }
                }

                TimeText(modifier = Modifier.align(Alignment.TopCenter))
            }
        }
    }
}
