package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.Profile

/** 收藏：跟手机版共用同一份 SharedPreferences 结构，但跟手机是两个 App，各自一份 */
@Composable
fun WearFavs(
    favs: FavoriteStore,
    version: Int,
    onBack: () -> Unit,
    onOpen: (Profile) -> Unit,
) {
    val list = remember(version) { favs.all() }
    val state = rememberScalingLazyListState(0, 0)

    WearScreen(state = state) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = padding,
            autoCentering = null,
            verticalArrangement = Arrangement.spacedBy(WearSpace.m, Alignment.Top),
        ) {
            item { PageTop("收藏 ${list.size}", onBack) }
            if (list.isEmpty()) {
                item { RowCard("还空着", "在别人的主页点「收藏」，这里就会有一条") }
            }
            items(list, key = { it.username }) { p ->
                WearUserRow(p) { onOpen(p) }
            }
        }
    }
}
