package com.lira.furchannel.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import kotlinx.coroutines.delay

private data class TabItem(val label: String, val icon: ImageVector)

private val TABS = listOf(
    TabItem("今天", Icons.Filled.Today),
    TabItem("搜索", Icons.Filled.Search),
    TabItem("收藏", Icons.Filled.Bookmark),
    TabItem("我的", Icons.Filled.Person),
)

@Composable
fun AppRoot(
    api: FurApi,
    favs: FavoriteStore,
    dynamicColor: Boolean = true,
    onToggleDynamic: (Boolean) -> Unit = {},
    deepLink: android.net.Uri? = null,
    onDeepLinkHandled: () -> Unit = {},
) {

    var tab by remember { mutableIntStateOf(0) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var profileKey by remember { mutableStateOf("") }
    var post by remember { mutableStateOf<TodayPost?>(null) }
    var showLogin by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(api.loggedIn) }
    var favVersion by remember { mutableIntStateOf(0) }

    var message by remember { mutableStateOf<String?>(null) }
    val snackHost = remember { SnackbarHostState() }

    // 外部浏览器授权回来：拿 code 换 token
    LaunchedEffect(deepLink) {
        val uri = deepLink ?: return@LaunchedEffect
        onDeepLinkHandled()
        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        val err = uri.getQueryParameter("error")
        if (!err.isNullOrBlank()) {
            message = "授权失败：$err"
            return@LaunchedEffect
        }
        if (code.isNullOrBlank()) {
            message = "回跳里没有授权码"
            return@LaunchedEffect
        }
        message = "正在用授权码登录…"
        runCatching { api.exchangeCode(code, state) }
            .onSuccess {
                loggedIn = true
                message = "登录成功：${it.displayName}"
            }
            .onFailure { message = "换取登录失败：${it.message}" }
    }

    LaunchedEffect(message) {
        message?.let {
            snackHost.showSnackbar(it)
            message = null
        }
    }

    val openProfile: (Profile) -> Unit = {
        profileKey = it.id.ifBlank { it.username }
        profile = it
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 响应式：手机用底部导航，≥600dp 换成侧边 Rail，帖子网格随之加列
        val compact = maxWidth < 600.dp
        val columns = when {
            maxWidth < 600.dp -> 1
            maxWidth < 900.dp -> 2
            else -> 3
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackHost) },
            bottomBar = {
                if (compact) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        TABS.forEachIndexed { i, item ->
                            NavigationBarItem(
                                selected = tab == i,
                                onClick = { tab = i },
                                icon = { Icon(item.icon, item.label) },
                                label = { Text(item.label) },
                            )
                        }
                    }
                }
            },
        ) { pad ->
            Row(Modifier.fillMaxSize().padding(pad)) {
                if (!compact) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        Spacer(Modifier.height(12.dp))
                        TABS.forEachIndexed { i, item ->
                            NavigationRailItem(
                                selected = tab == i,
                                onClick = { tab = i },
                                icon = { Icon(item.icon, item.label) },
                                label = { Text(item.label, fontSize = 11.sp) },
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(Modifier.weight(1f)) {
                    when (tab) {
                        0 -> TodayScreen(
                            api = api,
                            columns = columns,
                            onOpenProfile = openProfile,
                            onOpenPost = { post = it },
                        )

                        1 -> SearchScreen(api, onOpen = openProfile)
                        2 -> FavoritesScreen(favs, favVersion, onOpen = openProfile)
                        else -> MineScreen(
                            api = api,
                            loggedIn = loggedIn,
                            favCount = favs.count(),
                            dynamicColor = dynamicColor,
                            onToggleDynamic = onToggleDynamic,
                            onLogin = { showLogin = true },
                            onLogout = { api.token = null; loggedIn = false },
                            onOpen = openProfile,
                        )
                    }
                }
            }
        }
    }

    /* ---------- 覆盖层：帖子详情 → 用户资料 → 登录 ---------- */

    post?.let { p ->
        BackHandler { post = null }
        PostDetailScreen(
            post = p,
            onBack = { post = null },
            onOpenProfile = { u -> post = null; openProfile(u) },
        )
    }

    profile?.let { shown ->
        BackHandler { profile = null }
        DetailScreen(
            api = api,
            seed = shown,
            profileKey = profileKey,
            loggedIn = loggedIn,
            isFav = favs.contains(shown.username),
            onToggleFav = { p -> favs.toggle(p); favVersion++ },
            onBack = { profile = null },
            onLogin = { showLogin = true },
        )
    }

    if (showLogin) {
        BackHandler { showLogin = false }
        LoginScreen(
            api = api,
            onDone = { ok ->
                loggedIn = ok
                showLogin = false
            },
            onCancel = { showLogin = false },
        )
    }
}

/* ---------------- 搜索 ---------------- */

@Composable
private fun SearchScreen(api: FurApi, onOpen: (Profile) -> Unit) {

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var next by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            results = emptyList(); next = null; hasSearched = false; error = null
            return@LaunchedEffect
        }
        delay(420)
        loading = true; error = null
        runCatching { api.search(q) }
            .onSuccess { (list, cursor) ->
                results = list; next = cursor; hasSearched = true
            }
            .onFailure {
                error = it.message ?: "搜索失败，检查网络后重试"
                results = emptyList(); next = null
            }
        loading = false
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {

        Spacer(Modifier.height(18.dp))
        Text("搜索", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "找兽兽，看数字名片",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("昵称 / 用户名 / 关键词") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "清空") }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
        )

        Spacer(Modifier.height(12.dp))

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                loading -> CenterBox { CircularProgressIndicator(strokeWidth = 2.5.dp) }

                error != null -> CenterBox {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error!!, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { query = query + " " }) { Text("重试") }
                    }
                }

                hasSearched && results.isEmpty() -> CenterBox {
                    Text("没找到这只兽兽", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                !hasSearched -> CenterBox {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("输入关键词开始找兽兽", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "例如：狼、狐、南宁、工作室",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }

                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(results, key = { it.username + it.id }) { p ->
                        UserCard(p) { onOpen(p) }
                    }
                    if (next != null) {
                        item {
                            Text(
                                "仅显示前 20 条结果，换个更精确的关键词吧",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ---------------- 通用小件 ---------------- */

@Composable
internal fun CenterBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun UserCard(p: Profile, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(p.avatar, 56.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        p.displayName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (p.verified) {
                        Spacer(Modifier.width(5.dp))
                        Badge()
                    }
                }
                Spacer(Modifier.height(2.dp))
                val meta = listOfNotNull(
                    p.species?.takeIf { it.isNotBlank() },
                    p.location?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(meta, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                p.intro?.takeIf { it.isNotBlank() && !it.startsWith("这只兽兽很神秘") }?.let {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        it,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text("@${p.username}", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline, maxLines = 1)
        }
    }
}

@Composable
internal fun Avatar(url: String?, size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surfaceVariant,
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            Text("兽", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Badge() {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.primary)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text("认证", fontSize = 9.sp, color = MaterialTheme.colorScheme.onPrimary)
    }
}
