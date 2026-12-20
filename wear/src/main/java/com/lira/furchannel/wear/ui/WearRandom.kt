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
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.TodayPost

/** 随机：把今天和热门的各 50 条混在一起抽一条，直接打开详情 */
@Composable
fun WearRandom(api: FurApi, onBack: () -> Unit, onOpenPost: (TodayPost) -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tick) {
        loading = true
        error = null
        runCatching {
            val a = runCatching { api.todayFeed(50) }.getOrDefault(emptyList())
            val b = runCatching { api.exploreFeed(50) }.getOrDefault(emptyList())
            (a + b).distinctBy { it.id }.randomOrNull()
        }.onSuccess { post ->
            if (post == null) {
                error = "抓不到任何一条"
            } else {
                onOpenPost(post)
            }
            loading = false
        }.onFailure {
            error = it.message ?: "抽不到"
            loading = false
        }
    }

    val state = rememberScalingLazyListState()
    Box(Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(
                start = WearSize.side,
                end = WearSize.side,
                top = WearSize.top,
                bottom = WearSize.bottom,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { PageTop("随机", onBack) }
            item {
                if (loading) RowCard("正在抽…")
                else RowCard("再抽一只") { tick++ }
            }
            if (error != null) item { RowCard("这次没抽到", error) }
        }
        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}
