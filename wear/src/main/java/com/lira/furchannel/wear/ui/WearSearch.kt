package com.lira.furchannel.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.Vdp

/**
 * 搜索：优先开放平台的搜索（跟手机版同一个接口），没凭据时退回公开 API 的 search。
 * 手表上打字难，所以输入框只做一件事：回车即搜，不做联想。
 */
@Composable
fun WearSearch(
    api: FurApi,
    vdp: Vdp?,
    onBack: () -> Unit,
    onOpenUser: (Profile) -> Unit,
) {
    var q by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf("") }

    LaunchedEffect(searched) {
        if (searched.isBlank()) {
            hits = emptyList()
            return@LaunchedEffect
        }
        loading = true
        error = null
        runCatching {
            if (vdp?.configured == true) vdp.searchUsers(searched).first
            else api.search(searched).first
        }.onSuccess { hits = it }
            .onFailure { error = it.message ?: "搜不到" }
        loading = false
    }

    val state = rememberScalingLazyListState()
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
        item { PageTop("搜索", onBack) }
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (q.isBlank()) {
                    Text(
                        "昵称或 ID",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item { RowCard("搜一下", if (searched.isBlank()) null else "关键词：$searched") { searched = q } }

        when {
            loading -> item { RowCard("正在搜…") }
            error != null -> item { RowCard("没搜到", error) }
            hits.isNotEmpty() -> items(hits, key = { it.id + it.username }) { p ->
                WearUserRow(p) { onOpenUser(p) }
            }
            searched.isNotBlank() -> item { RowCard("没有结果", "换个关键词试试") }
        }
    }
}
