package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.CityStat
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.SpeciesStat
import com.lira.furchannel.data.Vdp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 探索：一个官方 OutlinedTextField 搜索框 + 热门兽兽 + 地区 / 物种筛选。
 * 全部结果统一用 ListItem 形态的用户行展示。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    api: FurApi,
    vdp: Vdp? = null,
    onOpenProfile: (Profile) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    var popular by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var species by remember { mutableStateOf<List<SpeciesStat>>(emptyList()) }
    var cities by remember { mutableStateOf<List<CityStat>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    // username -> avatar_url。热门与搜索结果共用，谁缺头像就往这里补，
    // 渲染时按 username 查表覆盖，避免两个列表各自维护副本。
    val avatarFix = remember { mutableStateMapOf<String, String>() }
    val scope = rememberCoroutineScope()

    // 热门 / 搜索接口本身不带 avatar_url，只能按 username 回查用户资料补齐头像。
    // 分批 + 间隔，避免触发服务端 IP 限流。
    suspend fun backfillAvatars(list: List<Profile>) {
        list.asSequence()
            .filter { it.username.isNotBlank() && it.avatar.isNullOrBlank() }
            .map { it.username }
            .distinct()
            .take(24)
            .chunked(3)
            .forEach { group ->
                group.forEach { name ->
                    if (avatarFix.containsKey(name)) return@forEach
                    runCatching { api.user(name) }.getOrNull()?.avatar
                        ?.takeIf { it.isNotBlank() }
                        ?.let { avatarFix[name] = it }
                }
                delay(200)
            }
    }

    fun decorate(p: Profile): Profile {
        if (!p.avatar.isNullOrBlank()) return p
        val fixed = avatarFix[p.username] ?: return p
        return p.copy(avatar = fixed)
    }

    LaunchedEffect(Unit) {
        loading = true
        if (vdp?.configured == true) {
            runCatching { vdp.popularUsers(18) }.onSuccess { list ->
                popular = list
                scope.launch { backfillAvatars(list) }
            }
            runCatching { vdp.species() }.onSuccess { species = it }
            runCatching { vdp.popularCities() }.onSuccess { cities = it }
        }
        loading = false
    }

    fun runSearch(q: String) {
        if (q.isBlank()) {
            results = emptyList()
            err = null
            return
        }
        scope.launch {
            searching = true
            err = null
            runCatching {
                if (vdp?.configured == true) vdp.searchUsers(q).first else api.search(q).first
            }
                .onSuccess { list ->
                    results = list
                    // 搜索结果同样没有头像，补一遍
                    launch { backfillAvatars(list) }
                }
                .onFailure { err = it.message }
            searching = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        // 标题与搜索框常驻在列表之外：不管底下滚到哪儿，搜索框都伸手可及。
        // 整条铺页面底色，列表才好在它下沿按 20dp 圆角收口，不会透出字。
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
        ) {
            ScreenHeader("探索", "找兽兽、找地区、找物种")
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    if (it.isBlank()) results = emptyList()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.screen),
                placeholder = { Text("搜索名字、兽设、地区") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { query = ""; results = emptyList() }) {
                            Icon(Icons.Filled.Close, "清空")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
            )
            Spacer(Modifier.height(Gap.s))
        }

        // 列表先按 16dp 内缩、再按顶边两角 20dp 裁切：内容滑到这条线时
        // 切口两端顺着卡片圆角收进去，跟首页、搜索页是同一套
        ListViewport(Modifier.weight(1f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
            verticalArrangement = Arrangement.spacedBy(Gap.s),
        ) {
        if (searching) {
            item("load") { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() } }
        }

        if (err != null) {
            item("err") {
                Text(
                    err!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        if (results.isNotEmpty()) {
            item("r-title") {
                Text(
                    "搜索结果 · ${results.size}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
            items(results, key = { "r-" + it.id.ifBlank { it.username } }) { p ->
                val shown = decorate(p)
                UserRow(shown) { onOpenProfile(shown) }
            }
        } else if (query.isBlank()) {
            if (popular.isNotEmpty()) {
                item("p-title") {
                    Text(
                        "热门兽兽",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
                    )
                }
                items(popular, key = { "p-" + it.id.ifBlank { it.username } }) { p ->
                    val shown = decorate(p)
                    UserRow(shown) { onOpenProfile(shown) }
                }
            }

            if (cities.isNotEmpty()) {
                item("c-title") {
                    Text(
                        "按地区",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
                    )
                }
                item("c-chips") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        cities.take(14).forEach { c ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    query = c.city
                                    runSearch(c.city)
                                },
                                label = { Text("${c.city} ${c.count}") },
                            )
                        }
                    }
                }
            }

            if (species.isNotEmpty()) {
                item("s-title") {
                    Text(
                        "按物种",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
                    )
                }
                item("s-chips") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        species.take(16).forEach { s ->
                            FilterChip(
                                selected = false,
                                onClick = { query = s.species; runSearch(s.species) },
                                label = { Text("${s.species} ${s.count}") },
                            )
                        }
                    }
                }
            }

            if (!loading && popular.isEmpty() && cities.isEmpty()) {
                item("tip") {
                    Text(
                        "热门数据需要开放平台密钥；当前只能靠搜索",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }
            }
        }
        }
    }
}
}
