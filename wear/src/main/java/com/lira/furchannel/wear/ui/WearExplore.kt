package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.lira.furchannel.data.CityStat
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.SpeciesStat
import com.lira.furchannel.data.Vdp

/**
 * 探索：跟手机版同一份数据源（开放平台的热门用户 / 城市 / 物种），
 * 只是手表上一屏只能放三行，所以拆成三段列表往下滚。
 */
@Composable
fun WearExplore(
    vdp: Vdp?,
    onOpenUser: (Profile) -> Unit,
    onOpenSearch: () -> Unit,
) {
    var users by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var cities by remember { mutableStateOf<List<CityStat>>(emptyList()) }
    var species by remember { mutableStateOf<List<SpeciesStat>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching {
            // 三个列表都必须去重。ScalingLazyColumn 的 key 一重复就抛
            // IllegalArgumentException（"Key ... was already used"），整页渲染失败、看起来像
            // 被 pager 直接划过去 —— 当年聚会页就是这个毛病，靠 distinctBy 修好的。
            users = vdp?.popularUsers(18).orEmpty()
                .distinctBy { it.username.ifBlank { it.id.toString() } }
            cities = runCatching { vdp?.popularCities().orEmpty() }.getOrDefault(emptyList())
                .distinctBy { it.city }
            species = runCatching { vdp?.species().orEmpty() }.getOrDefault(emptyList())
                .distinctBy { it.species }
        }.onFailure { error = it.message ?: "开放平台没配好" }
        loading = false
    }

    if (loading) {
        WearHint("正在取热门…")
        return
    }

    val state = rememberScalingLazyListState(0, 0)
    WearScreen(state = state) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = padding,
            autoCentering = null,
            verticalArrangement = Arrangement.spacedBy(WearSpace.m, Alignment.Top),
        ) {
                item { WearPageTitle("探索") }
            item { RowCard("搜人", "按昵称或 ID 找兽兽", onClick = onOpenSearch) }

            if (users.isNotEmpty()) {
                item { SectionLabel("热门兽兽") }
                items(users, key = { "u-" + it.id + it.username }) { p ->
                    WearUserRow(p) { onOpenUser(p) }
                }
            }

            if (cities.isNotEmpty()) {
                item { SectionLabel("兽兽都在哪") }
                items(cities, key = { "c-" + it.city }) { c ->
                    RowCard(
                        c.city,
                        c.province.ifBlank { "热门城市" },
                        trailing = "${c.count} 人",
                    )
                }
            }

            if (species.isNotEmpty()) {
                item { SectionLabel("物种") }
                items(species, key = { "s-" + it.species }) { s ->
                    RowCard(s.species, trailing = "${s.count} 只")
                }
            }

            if (error != null && users.isEmpty()) {
                item { RowCard("开放平台暂时取不到", error) }
            }
            if (users.isEmpty() && cities.isEmpty() && species.isEmpty() && error == null) {
                item { RowCard("暂时没有数据", "过一会儿再看看") }
            }
        }

    }
}
