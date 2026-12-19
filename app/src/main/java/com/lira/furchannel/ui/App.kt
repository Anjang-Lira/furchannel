package com.lira.furchannel.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp

private data class TabItem(val label: String, val icon: ImageVector)

/** 与官方 v1.2.3 底部导航一致：首页 / 聚会 / 地图 / 探索 / 我的 */
private val TABS = listOf(
    TabItem("首页", Icons.Filled.Tv),
    TabItem("聚会", Icons.Filled.Groups),
    TabItem("地图", Icons.Filled.Map),
    TabItem("探索", Icons.Filled.Search),
    TabItem("我的", Icons.Filled.Person),
)

@Composable
fun AppRoot(
    api: FurApi,
    favs: FavoriteStore,
    vdp: Vdp? = null,
    dynamicColor: Boolean = true,
    onToggleDynamic: (Boolean) -> Unit = {},
    deepLink: android.net.Uri? = null,
    onDeepLinkHandled: () -> Unit = {},
) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var profileKey by remember { mutableStateOf("") }
    var post by remember { mutableStateOf<TodayPost?>(null) }
    var showLogin by remember { mutableStateOf(false) }
    var showFavs by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(api.loggedIn) }
    var favVersion by remember { mutableIntStateOf(0) }

    var message by remember { mutableStateOf<String?>(null) }
    val snackHost = remember { SnackbarHostState() }

    val openWeb: (String) -> Unit = { url ->
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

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

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (e.key != Key.Escape && e.key != Key.Back) return@onPreviewKeyEvent false
                when {
                    post != null -> { post = null; true }
                    profile != null -> { profile = null; true }
                    showFavs -> { showFavs = false; true }
                    showLogin -> { showLogin = false; true }
                    else -> false
                }
            },
    ) {
        val compact = maxWidth < 600.dp
        // 大屏不再只是「两列变三列」：窗口越宽给越多列，避免卡片被拉成一条
        val columns = when {
            maxWidth < 700.dp -> 2
            maxWidth < 1000.dp -> 3
            maxWidth < 1400.dp -> 4
            else -> 5
        }
        val contentMax = 1180.dp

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
                                label = { Text(item.label, fontSize = 11.sp) },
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

                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                  Box(
                      Modifier
                          .widthIn(max = contentMax)
                          .fillMaxWidth()
                          .fillMaxHeight(),
                  ) {
                    when (tab) {
                        0 -> TodayScreen(
                            api = api,
                            vdp = vdp,
                            columns = columns,
                            onOpenProfile = openProfile,
                            onOpenPost = { post = it },
                        )

                        1 -> GatheringScreen(
                            vdp = vdp,
                            loggedIn = loggedIn,
                            onLogin = { showLogin = true },
                            onOpenWeb = openWeb,
                        )

                        2 -> MapScreen(
                            vdp = vdp,
                            loggedIn = loggedIn,
                            onLogin = { showLogin = true },
                            onOpenWeb = openWeb,
                        )

                        3 -> ExploreScreen(
                            api = api,
                            vdp = vdp,
                            columns = columns,
                            onOpenProfile = openProfile,
                            onOpenPost = { post = it },
                        )

                        else -> MineScreen(
                            api = api,
                            vdp = vdp,
                            loggedIn = loggedIn,
                            favCount = favs.count(),
                            dynamicColor = dynamicColor,
                            onToggleDynamic = onToggleDynamic,
                            onLogin = { showLogin = true },
                            onLogout = { api.token = null; loggedIn = false },
                            onOpen = openProfile,
                            onOpenFavs = { showFavs = true },
                        )
                    }
                  }
                }
            }
        }
    }

    /* ---------- 覆盖层：帖子详情 → 用户资料 → 收藏 → 登录 ---------- */

    post?.let { p ->
        BackHandler { post = null }
        PostDetailScreen(
            api = api,
            vdp = vdp,
            post = p,
            onBack = { post = null },
            onOpenProfile = { u -> post = null; openProfile(u) },
            onOpenPost = { np -> post = np },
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

    if (showFavs) {
        BackHandler { showFavs = false }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { showFavs = false }) {
                        Icon(Icons.Filled.Close, "关闭")
                    }
                    Text("收藏", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                FavoritesScreen(favs, favVersion) { p -> showFavs = false; openProfile(p) }
            }
        }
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

/* ---------------- 通用小件 ---------------- */

@Composable
internal fun CenterBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun UserCard(p: Profile, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = MaterialTheme.shapes.large,
        interactionSource = interaction,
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
            .clip(if (size <= 30.dp) CircleShape else RoundedCornerShape(22.dp))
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
            Text("兽", fontSize = (size.value / 3).sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
