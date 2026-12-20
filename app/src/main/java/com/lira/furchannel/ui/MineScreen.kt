package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.CloudRepo
import com.lira.furchannel.data.CloudStore
import com.lira.furchannel.data.CloudSummary
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import kotlinx.coroutines.launch

/**
 * 我的：官方 ListItem 组成的设置列表 + 个人资料卡。
 * 全部用 M3 现成组件（Card / ListItem / Switch / FilledTonalButton），不自绘。
 */
@Composable
fun MineScreen(
    api: FurApi,
    loggedIn: Boolean,
    me: Profile?,
    onMeLoaded: (Profile) -> Unit,
    favCount: Int,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpen: (Profile) -> Unit,
    onOpenFavs: () -> Unit,
    onOpenRandom: () -> Unit,
    onOpenHeat: () -> Unit,
    onOpenSettings: () -> Unit,
    /** 「全文搜索」扩展：打开后才在这里出现入口 */
    searchEnabled: Boolean = false,
    onOpenSearch: () -> Unit = {},
    /** 「云端档案」扩展：足迹 / 名片夹 / 权益 */
    cloudEnabled: Boolean = false,
    onOpenCloud: () -> Unit = {},
    cloudStore: CloudStore? = null,
    /** 「社交」扩展：通知中心 + 扩列 */
    socialEnabled: Boolean = false,
    onOpenSocial: () -> Unit = {},
    onToggleSocial: (Boolean) -> Unit = {},
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var loadingMe by remember { mutableStateOf(false) }

    // 云端档案置顶栏目的汇总数据：先出缓存，再对一次服务端
    var summary by remember { mutableStateOf(CloudSummary()) }
    val cloudRepo = remember(cloudStore) {
        cloudStore?.let { CloudRepo(api, it) }
    }
    LaunchedEffect(loggedIn, cloudEnabled) {
        val repo = cloudRepo
        if (!loggedIn || !cloudEnabled || repo == null) return@LaunchedEffect
        summary = repo.cached()
        summary = runCatching { repo.refresh() }.getOrDefault(summary)
    }

    // 社交扩展的未读数：只拉 1 条做探测，服务端无论给几条都会带 unread_count
    var unread by remember { mutableIntStateOf(0) }
    LaunchedEffect(loggedIn, socialEnabled) {
        if (!loggedIn || !socialEnabled) {
            unread = 0
            return@LaunchedEffect
        }
        runCatching { api.notices(page = 1, limit = 1) }
            .onSuccess { unread = it.unread }
    }

    LaunchedEffect(loggedIn) {
        if (loggedIn && me == null) {
            loadingMe = true
            runCatching { api.me() }
                .onSuccess { onMeLoaded(it) }
                .onFailure { onMessage("读取账号失败：${it.message}") }
            loadingMe = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        // 页标题常驻：往下翻卡片时它不动，卡片从它下沿的 20dp 圆角里收进去
        Box(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(start = Pad.screen, end = Pad.screen, top = 12.dp, bottom = 4.dp),
        ) {
            Text("我的", style = MaterialTheme.typography.headlineMedium)
        }

        ListViewport(Modifier.weight(1f)) {
        LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                verticalArrangement = Arrangement.spacedBy(Gap.m),
            ) {
                /* ---------- 个人资料 ---------- */
                item("profile") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (!loggedIn) {
                            Column(Modifier.padding(20.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Filled.Person, null, Modifier.size(26.dp))
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("还没有登录", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "登录后可以看自己的主页、时间线与收藏",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Filled.Login, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("登录兽频道")
                                }
                            }
                        } else {
                            val p = me
                            Column(Modifier.padding(20.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(p?.avatar, AvatarSize.header)
                                    Spacer(Modifier.width(16.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                p?.displayName ?: "正在读取…",
                                                style = MaterialTheme.typography.titleLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (p?.verified == true) {
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    Icons.Filled.Verified,
                                                    "已认证",
                                                    Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                        if (p != null && p.username.isNotBlank()) {
                                            Text(
                                                "@${p.username}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        val meta = listOfNotNull(
                                            p?.species?.takeIf { it.isNotBlank() },
                                            p?.location?.takeIf { it.isNotBlank() },
                                            p?.level?.takeIf { it > 0 }?.let { "Lv$it" },
                                        ).joinToString(" · ")
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (p != null && !p.intro.isNullOrBlank() &&
                                    !p.intro!!.startsWith("这只兽兽很神秘")
                                ) {
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        p.intro!!,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    p?.let {
                                        FilledTonalButton(
                                            onClick = { onOpen(it) },
                                            modifier = Modifier.weight(1f),
                                        ) { Text("我的主页") }
                                    }
                                    OutlinedButton(
                                        onClick = onOpenFavs,
                                        modifier = Modifier.weight(1f),
                                    ) { Text("收藏 $favCount") }
                                }
                            }
                        }
                    }
                }

                /* ---------- 社交（置顶栏目，通知 + 扩列） ---------- */
                if (loggedIn && socialEnabled) {
                    item("social") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable(onClick = onOpenSocial),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(Pad.card),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.Forum, null, Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(Gap.m))
                                Column(Modifier.weight(1f)) {
                                    Text("社交", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        if (unread > 0) "通知 $unread 条未读 · 扩列申请"
                                        else "通知中心 · 扩列申请",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (unread > 0) {
                                    Badge(containerColor = MaterialTheme.colorScheme.error) {
                                        Text(
                                            if (unread > 99) "99+" else unread.toString(),
                                            modifier = Modifier.padding(horizontal = 6.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(Gap.s))
                                }
                                Icon(
                                    Icons.Filled.ChevronRight, null, Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                /* ---------- 云端档案（置顶栏目） ---------- */
                if (loggedIn && cloudEnabled) {
                    item("cloud-label") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("云端档案", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = onOpenCloud) { Text("全部") }
                        }
                    }

                    item("cloud-row") {
                        Row(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                            CloudTile(
                                title = "浏览足迹",
                                value = summary.stats.total.toString(),
                                sub = if (summary.stats.today > 0) "今天 ${summary.stats.today} 次" else "共 ${summary.stats.total} 条",
                                icon = Icons.Filled.History,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenCloud,
                            )
                            CloudTile(
                                title = "名片夹",
                                value = summary.cardCount.toString(),
                                sub = "张名片",
                                icon = Icons.Filled.Contacts,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenCloud,
                            )
                        }
                    }

                    item("cloud-benefit") {
                        val b = summary.benefit
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable(onClick = onOpenCloud),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("权益中心", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Text(
                                        when {
                                            b == null -> "查看"
                                            b.level > 0 -> "Lv" + b.level
                                            else -> "查看"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    when {
                                        b == null -> "等级权益、升级任务与认证权益"
                                        b.nextExp > 0 -> "${b.exp} / ${b.nextExp} EXP · 距下一级还有 ${(b.nextExp - b.exp).coerceAtLeast(0)}"
                                        else -> "${b.exp} EXP"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (b != null && b.level > 0) {
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { b.progress },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }

                /* ---------- 设置列表 ---------- */
                item("s-label") {
                    Text(
                        "设置",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 8.dp),
                    )
                }

                item("s-card") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            ListItem(
                                headlineContent = { Text("收藏的兽兽") },
                                supportingContent = { Text("$favCount 只") },
                                leadingContent = { Icon(Icons.Filled.Bookmark, null) },
                                trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                                modifier = Modifier.clickable(onClick = onOpenFavs),
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            )

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))

                            ListItem(
                                headlineContent = { Text("随机吸兽") },
                                supportingContent = { Text("从今天流与探索图墙里随机抽一条") },
                                leadingContent = { Icon(Icons.Filled.Shuffle, null) },
                                trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                                modifier = Modifier.clickable(onClick = onOpenRandom),
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            )

                            if (searchEnabled) {
                                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                ListItem(
                                    headlineContent = { Text("全文搜索") },
                                    supportingContent = { Text("本地索引：正文 / 作者 / 昵称") },
                                    leadingContent = { Icon(Icons.Filled.Search, null) },
                                    trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                                    modifier = Modifier.clickable(onClick = onOpenSearch),
                                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                                )
                            }

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))

                            ListItem(
                                headlineContent = { Text("发帖热力图") },
                                supportingContent = { Text("最近 52 周的产粮节奏") },
                                leadingContent = { Icon(Icons.Filled.Timeline, null) },
                                trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                                modifier = Modifier.clickable(onClick = onOpenHeat),
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            )

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp))

                            ListItem(
                                headlineContent = { Text("设置") },
                                supportingContent = { Text("个性化 · 缓存 · 扩展 · 关于") },
                                leadingContent = { Icon(Icons.Filled.Settings, null) },
                                trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                                modifier = Modifier.clickable(onClick = onOpenSettings),
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            )
                        }
                    }
                }

                if (loggedIn) {
                    item("logout") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ListItem(
                                headlineContent = {
                                    Text("退出登录", color = MaterialTheme.colorScheme.error)
                                },
                                leadingContent = {
                                    Icon(
                                        Icons.Filled.Logout,
                                        null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                },
                                modifier = Modifier.clickable {
                                    onLogout()
                                    onMessage("已退出登录")
                                },
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            )
                        }
                    }
                }

                item("about") {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "兽名片 · 第三方只读客户端",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "数据来自兽频道 fursuit.tv",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
    }
    }
}

/** 收藏列表 */
@Composable
fun FavoritesScreen(
    favs: FavoriteStore,
    version: Int,
    onBack: () -> Unit,
    onOpen: (Profile) -> Unit,
) {
    val list = remember(version) { favs.all() }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        OverlayTopBar(
            title = "收藏",
            subtitle = "${list.size} 只兽兽",
            onBack = onBack,
        )
        if (list.isEmpty()) {
            StateBox(loading = false, error = null, empty = "还没有收藏任何兽兽")
            return@Column
        }
        ListViewport {
        LazyColumn(
                    contentPadding = PaddingValues(top = Gap.s, bottom = Gap.m),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(list, key = { it.username }) { p ->
                        UserRow(p) { onOpen(p) }
                    }
                }
        }
    }
}

/** 「我的」页置顶栏目里的方块卡：一个数 + 一句说明 */
@Composable
private fun CloudTile(
    title: String,
    value: String,
    sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    null,
                    Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
