package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayItem
import com.lira.furchannel.data.Vdp
import kotlinx.coroutines.launch

@Composable
fun FavoritesScreen(favs: FavoriteStore, version: Int, onOpen: (Profile) -> Unit) {
    val list = remember(version) { favs.all() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("收藏", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text("${list.size} 只兽兽", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        if (list.isEmpty()) {
            CenterBox {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Bookmark,
                        null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(30.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("还没有收藏，去探索页看看吧", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(list, key = { it.username }) { p ->
                    UserCard(p) { onOpen(p) }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

/* ======================= 我的：功能 / 我的主页 / 时间线 ======================= */

private val TABS = listOf("功能", "我的主页", "时间线")

@Composable
fun MineScreen(
    api: FurApi,
    vdp: Vdp? = null,
    loggedIn: Boolean,
    favCount: Int,
    dynamicColor: Boolean = true,
    onToggleDynamic: (Boolean) -> Unit = {},
    restoreTabs: Boolean = true,
    onToggleRestoreTabs: (Boolean) -> Unit = {},
    autoGroup: Boolean = true,
    onToggleAutoGroup: (Boolean) -> Unit = {},
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpen: (Profile) -> Unit,
    onOpenFavs: () -> Unit = {},
) {
    var tab by remember { mutableIntStateOf(0) }
    var me by remember { mutableStateOf<Profile?>(null) }
    var meError by remember { mutableStateOf<String?>(null) }
    var loadingMe by remember { mutableStateOf(false) }
    var showVdp by remember { mutableStateOf(false) }

    LaunchedEffect(loggedIn) {
        if (!loggedIn) { me = null; return@LaunchedEffect }
        loadingMe = true; meError = null
        runCatching { api.me() }
            .onSuccess { me = it }
            .onFailure { meError = it.message ?: "读取账号失败" }
        loadingMe = false
    }

    val profile = me

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(6.dp))
        TabRow(
            selectedTabIndex = tab,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            TABS.forEachIndexed { i, label ->
                Tab(
                    selected = tab == i,
                    onClick = { tab = i },
                    text = {
                        Text(
                            label,
                            fontSize = 13.5.sp,
                            fontWeight = if (tab == i) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                )
            }
        }

        Box(Modifier.fillMaxSize()) {
            when (tab) {
                0 -> FunctionTab(
                    api = api,
                    vdp = vdp,
                    onOpenVdp = { showVdp = true },
                    loggedIn = loggedIn,
                    profile = profile,
                    loadingProfile = loadingMe,
                    profileError = meError,
                    favCount = favCount,
                    dynamicColor = dynamicColor,
                    onToggleDynamic = onToggleDynamic,
                    restoreTabs = restoreTabs,
                    onToggleRestoreTabs = onToggleRestoreTabs,
                    autoGroup = autoGroup,
                    onToggleAutoGroup = onToggleAutoGroup,
                    onLogin = onLogin,
                    onLogout = onLogout,
                    onOpen = { onOpen(it) },
                    onOpenFavs = onOpenFavs,
                )

                1 -> ProfileTab(
                    loggedIn = loggedIn,
                    profile = profile,
                    loading = loadingMe,
                    error = meError,
                    onLogin = onLogin,
                )

                else -> TimelineTab(
                    api = api,
                    loggedIn = loggedIn,
                    profile = profile,
                    onLogin = onLogin,
                )
            }
        }
    }

    if (showVdp && vdp != null) {
        VdpDialog(vdp) { showVdp = false }
    }
}

@Composable
private fun FunctionTab(
    api: FurApi,
    vdp: Vdp? = null,
    onOpenVdp: () -> Unit = {},
    loggedIn: Boolean,
    profile: Profile?,
    loadingProfile: Boolean,
    profileError: String?,
    favCount: Int,
    dynamicColor: Boolean,
    onToggleDynamic: (Boolean) -> Unit,
    restoreTabs: Boolean,
    onToggleRestoreTabs: (Boolean) -> Unit,
    autoGroup: Boolean,
    onToggleAutoGroup: (Boolean) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpen: (Profile) -> Unit,
    onOpenFavs: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (profile != null) {
                        Avatar(profile.avatar, 52.dp)
                    } else {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Person,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                loadingProfile -> "读取账号中…"
                                profile != null -> profile.displayName
                                loggedIn -> "已登录"
                                else -> "未登录"
                            },
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            when {
                                profile != null -> "@${profile.username}" +
                                    if (profile.level > 0) " · Lv${profile.level}" else ""
                                profileError != null -> profileError
                                loggedIn -> "令牌已保存"
                                else -> "浏览、搜索、探索都不需要登录"
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (profile != null) {
                        TextButton(onClick = { onOpen(profile) }) { Text("主页", fontSize = 12.5.sp) }
                    } else {
                        FilledTonalButton(onClick = onLogin, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Filled.Login, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("登录", fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("收藏", "$favCount", Modifier.weight(1f), onClick = onOpenFavs)
                StatCard("身份", if (loggedIn) "已登录" else "游客", Modifier.weight(1f))
            }
        }

        item {
            Spacer(Modifier.height(20.dp))
            SectionLabel("外观")
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("动态取色", fontSize = 13.5.sp)
                    Text(
                        "跟随系统壁纸（Android 12 及以上）",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = dynamicColor, onCheckedChange = onToggleDynamic)
            }

            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("启动时恢复标签页", fontSize = 13.5.sp)
                    Text(
                        "下次打开接着上次开着的页面，关掉就是一启动只有首页",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = restoreTabs, onCheckedChange = onToggleRestoreTabs)
            }

            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("自动整理标签页组", fontSize = 13.5.sp)
                    Text(
                        "新开的标签自动按页面类型归组；关掉后自己拖到想要的位置",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = autoGroup, onCheckedChange = onToggleAutoGroup)
            }
        }

        item {
            Spacer(Modifier.height(20.dp))
            SectionLabel("开放平台")
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpenVdp() },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Key,
                        null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("开放平台接入", fontSize = 13.5.sp)
                        Text(
                            when {
                                vdp?.configured != true -> "未配置 · 点此填入 App ID 与 App Secret"
                                vdp.usingBuiltIn -> "已接入（内置密钥）· 聚会 / 热门 / 物种"
                                else -> "已接入 · ${vdp.appId}"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
                }
            }
        }

        item {
            Spacer(Modifier.height(20.dp))
            SectionLabel("关于")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("兽名片 v0.6.0 早期预览", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "非官方第三方客户端，只读公开数据，用于个人浏览。\n" +
                            "结构对齐官方 v1.2.3：首页 / 聚会 / 地图 / 探索 / 我的。\n" +
                            "数据来源 fursuit.tv；若原作者要求停止，本项目即刻下线。",
                        fontSize = 11.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (loggedIn) {
            item {
                Spacer(Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Row(
                        Modifier.fillMaxWidth().clickable { onLogout() }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Logout,
                            null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "退出登录",
                            fontSize = 13.5.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Filled.ChevronRight,
                            null,
                            tint = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTab(
    loggedIn: Boolean,
    profile: Profile?,
    loading: Boolean,
    error: String?,
    onLogin: () -> Unit,
) {
    if (!loggedIn) {
        CenterBox {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("登录后查看数字名片", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "横幅、物种、地区、学校与自我介绍都来自 /api/auth/me",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                FilledTonalButton(onClick = onLogin) { Text("登录兽频道") }
            }
        }
        return
    }
    if (loading) { CenterBox { CircularProgressIndicator(strokeWidth = 2.5.dp) }; return }
    if (profile == null) {
        CenterBox {
            Text(error ?: "没有读到账号信息", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(170.dp)) {
                if (!profile.banner.isNullOrBlank()) {
                    AsyncImage(
                        model = profile.banner,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.surfaceVariant,
                                )
                            )
                        )
                    )
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.offset(y = (-26).dp)) { Avatar(profile.avatar, 78.dp) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.padding(bottom = 8.dp, top = 8.dp)) {
                        Text(
                            profile.displayName,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "@${profile.username}" + if (profile.level > 0) " · Lv${profile.level}" else "",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))

                FlowChips(
                    listOfNotNull(
                        profile.species?.takeIf { it.isNotBlank() },
                        profile.birthday?.takeIf { it.isNotBlank() },
                        profile.location?.takeIf { it.isNotBlank() },
                    )
                )

                if (!profile.intro.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    SectionLabel("自我介绍")
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Text(
                            profile.intro,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }

                if (profile.interests.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    SectionLabel("兴趣爱好")
                    FlowChips(profile.interests)
                }

                if (profile.socials.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    SectionLabel("社交账号")
                    FlowChips(profile.socials.map { it.name })
                }

                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("浏览", "${profile.views}", Modifier.weight(1f))
                    StatCard("获赞", "${profile.likes}", Modifier.weight(1f))
                    StatCard("Lv", "${profile.level}", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TimelineTab(
    api: FurApi,
    loggedIn: Boolean,
    profile: Profile?,
    onLogin: () -> Unit,
) {
    if (!loggedIn || profile == null) {
        CenterBox {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("登录后查看我的个人主页", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "匿名访问 /api/today/users/{id} 只会拿到空列表",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                FilledTonalButton(onClick = onLogin) { Text("登录兽频道") }
            }
        }
        return
    }

    var timeline by remember { mutableStateOf<List<TodayItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(profile.id) {
        loading = true
        runCatching { api.today(profile.id) }
            .onSuccess { timeline = it }
            .onFailure { err = it.message }
        loading = false
    }

    when {
        loading -> CenterBox { CircularProgressIndicator(strokeWidth = 2.5.dp) }
        err != null -> CenterBox {
            Text("个人主页读取失败：$err", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error)
        }
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 个人专页头部：头像 + 昵称 + 统计
            item("profile") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.widthIn(max = 760.dp).fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(profile.avatar, 52.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                profile.displayName.ifBlank { profile.username },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                "@${profile.username} · 个人主页",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (timeline.isEmpty()) {
                item("empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "还没有发过 Today",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            items(timeline, key = { it.id }) { item ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimelineCard(item)
                }
            }
        }
    }
}

/** 个人主页的一条 Today：卡片式，图在上、文案与击爪在下，和主页信息流同一套视觉 */
@Composable
private fun TimelineCard(item: TodayItem) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
    ) {
        Column {
            val img = item.images.firstOrNull()
            if (!img.isNullOrBlank()) {
                Box {
                    AsyncImage(
                        model = img,
                        contentDescription = null,
                        modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                        contentScale = ContentScale.Crop,
                    )
                    if (item.images.size > 1) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f),
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        ) {
                            Text(
                                "${item.images.size} 张",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                if (item.text.isNotBlank()) {
                    Text(
                        item.text,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(9.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        niceDate(item.time) ?: "",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Filled.Pets,
                        null,
                        Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "${item.likes}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/* ---------------- 小组件 ---------------- */

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) { StatInner(label, value) }
    } else {
        Card(
            modifier = modifier,
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) { StatInner(label, value) }
    }
}

@Composable
private fun StatInner(label: String, value: String) {
    Column(Modifier.padding(14.dp)) {
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FlowChips(list: List<String>) {
    if (list.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { s ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            s,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}


/** 开放平台凭据设置：App ID + App Secret，保存后立刻换一次令牌验证 */
@Composable
private fun VdpDialog(vdp: Vdp, onDismiss: () -> Unit) {
    var id by remember { mutableStateOf(vdp.appId) }
    var secret by remember { mutableStateOf(if (vdp.usingBuiltIn) "" else vdp.secret) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("开放平台接入", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text(
                    "在 developer.vds.pub 的「应用与密钥」里复制 App ID 和 App Secret。"
                        + "密钥只存在这台设备上，不会写进代码或上传。",
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = id,
                    onValueChange = { id = it },
                    label = { Text("App ID", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = { Text("App Secret", fontSize = 12.sp) },
                    placeholder = { Text("留空则沿用内置密钥", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
                result?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        it,
                        fontSize = 12.sp,
                        color = if (ok) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    result = null
                    vdp.appId = id.trim()
                    if (secret.isNotBlank()) vdp.secret = secret.trim()
                    scope.launch {
                        runCatching { vdp.rawToken(force = true) }
                            .onSuccess {
                                ok = true
                                result = "接入成功，正在使用开放平台数据"
                            }
                            .onFailure {
                                ok = false
                                result = it.message ?: "接入失败"
                            }
                        busy = false
                    }
                },
            ) { Text(if (busy) "验证中…" else "保存并验证", fontSize = 13.sp) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭", fontSize = 13.sp) }
        },
    )
}
