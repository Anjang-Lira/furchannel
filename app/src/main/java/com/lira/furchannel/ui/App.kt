package com.lira.furchannel.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp
import kotlinx.coroutines.launch

private class NavEntry(val kind: PageKind, val label: String, val icon: ImageVector)

private val NAV = listOf(
    NavEntry(PageKind.HOME, "首页", Icons.Filled.Tv),
    NavEntry(PageKind.GATHERING, "聚会", Icons.Filled.Groups),
    NavEntry(PageKind.EXPLORE, "探索", Icons.Filled.Search),
    NavEntry(PageKind.MINE, "我的", Icons.Filled.Person),
)

private const val RAIL_COLLAPSED = 76f
private const val RAIL_MIN = 220f
private const val RAIL_MAX = 300f

@Composable
fun AppRoot(
    api: FurApi,
    favs: FavoriteStore,
    vdp: Vdp? = null,
    dynamicColor: Boolean = true,
    onToggleDynamic: (Boolean) -> Unit = {},
    deepLink: Uri? = null,
    onDeepLinkHandled: () -> Unit = {},
    restoreTabs: Boolean = true,
    onToggleRestoreTabs: (Boolean) -> Unit = {},
    autoGroup: Boolean = true,
    onToggleAutoGroup: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("furcard", Context.MODE_PRIVATE) }

    val restored = remember { if (restoreTabs) TabStore.restore(prefs) else null }
    var tabs by remember {
        mutableStateOf(restored?.first ?: listOf(PageTab("t0", PageKind.HOME, "首页")))
    }
    var activeId by remember { mutableStateOf(restored?.second ?: "t0") }
    var seq by remember { mutableIntStateOf(tabs.size + 1) }
    var postCache by remember { mutableStateOf<Map<String, TodayPost>>(emptyMap()) }

    // 侧边栏：宽度可拖、可折叠，宽度记在 prefs 里
    var railExpanded by remember { mutableStateOf(prefs.getBoolean("rail_expanded", true)) }
    var railWidth by remember { mutableFloatStateOf(prefs.getFloat("rail_width", 248f)) }

    var profile by remember { mutableStateOf<Profile?>(null) }
    var profileKey by remember { mutableStateOf("") }
    var overlayPost by remember { mutableStateOf<TodayPost?>(null) }
    var showLogin by remember { mutableStateOf(false) }
    var showFavs by remember { mutableStateOf(false) }
    var showNewTab by remember { mutableStateOf(false) }
    var collapsedGroups by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loggedIn by remember { mutableStateOf(api.loggedIn) }
    var favVersion by remember { mutableIntStateOf(0) }

    var message by remember { mutableStateOf<String?>(null) }
    val snackHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val openWeb: (String) -> Unit = { url ->
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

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

    // 标签页落盘 / 清盘
    LaunchedEffect(tabs, activeId, restoreTabs) {
        if (restoreTabs) TabStore.save(prefs, tabs, activeId) else TabStore.clear(prefs)
    }

    val openProfile: (Profile) -> Unit = {
        profileKey = it.id.ifBlank { it.username }
        profile = it
    }

    val newTab: (PageKind) -> Unit = { kind ->
        val t = PageTab(
            "t${seq++}", kind, kind.label,
            group = if (autoGroup) kind.label else null,
        )
        tabs = tabs + t
        activeId = t.id
    }

    // 点导航项：同类页面只保留一个标签（多开靠帖子详情，不靠重复的首页）
    val pickKind: (PageKind) -> Unit = { kind ->
        val exist = tabs.firstOrNull { it.kind == kind }
        if (exist != null) activeId = exist.id else newTab(kind)
    }

    val closeTab: (String) -> Unit = { id ->
        val idx = tabs.indexOfFirst { it.id == id }
        val left = tabs.filterNot { it.id == id }
        if (left.isEmpty()) {
            tabs = listOf(PageTab("t0", PageKind.HOME, "首页"))
            activeId = "t0"
        } else {
            tabs = left
            if (activeId == id) activeId = left[idx.coerceIn(0, left.lastIndex)].id
        }
    }

    val activeTab = tabs.firstOrNull { it.id == activeId } ?: tabs.first()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        val compact = maxWidth < 600.dp
        val columns = when {
            maxWidth < 600.dp -> 1
            maxWidth < 900.dp -> 2
            maxWidth < 1280.dp -> 3
            else -> 4
        }
        val contentMax = when {
            maxWidth >= 1800.dp -> 1560.dp
            maxWidth >= 1280.dp -> 1200.dp
            else -> 980.dp
        }

        val openPost: (TodayPost) -> Unit = { p ->
            if (wide) {
                postCache = postCache + (p.id to p)
                val exist = tabs.firstOrNull { it.kind == PageKind.POST && it.arg == p.id }
                if (exist != null) {
                    activeId = exist.id
                } else {
                    val t = PageTab(
                        "t${seq++}", PageKind.POST, postTitle(p), p.id,
                        group = if (autoGroup) PageKind.POST.label else null,
                    )
                    tabs = tabs + t
                    activeId = t.id
                }
            } else {
                overlayPost = p
            }
        }

        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

        Column(
            Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (e.key != Key.Escape && e.key != Key.Back) return@onPreviewKeyEvent false
                    when {
                        overlayPost != null -> { overlayPost = null; true }
                        profile != null -> { profile = null; true }
                        showFavs -> { showFavs = false; true }
                        showLogin -> { showLogin = false; true }
                        showNewTab -> { showNewTab = false; true }
                        wide && tabs.size > 1 -> { closeTab(activeId); true }
                        else -> false
                    }
                },
        ) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (!compact) {
                    SideNav(
                        expanded = railExpanded && wide,
                        width = railWidth,
                        activeKind = activeTab.kind,
                        onToggle = {
                            railExpanded = !railExpanded
                            prefs.edit().putBoolean("rail_expanded", railExpanded).apply()
                        },
                        onWidthChange = { railWidth = it },
                        onWidthCommit = { w -> prefs.edit().putFloat("rail_width", w).apply() },
                        onPick = pickKind,
                        loggedIn = loggedIn,
                        me = profile,
                        onAccount = { if (loggedIn) pickKind(PageKind.MINE) else showLogin = true },
                    )
                }

                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (!compact) {
                        TabStrip(
                            tabs = tabs,
                            activeId = activeId,
                            autoGroup = autoGroup,
                            collapsed = collapsedGroups,
                            onSelect = { activeId = it },
                            onClose = closeTab,
                            onNewTab = { showNewTab = true },
                            onMove = { id, d ->
                                val i = tabs.indexOfFirst { it.id == id }
                                val j = i + d
                                if (i >= 0 && j in tabs.indices) {
                                    val l = tabs.toMutableList()
                                    val tmp = l[i]
                                    l[i] = l[j]
                                    l[j] = tmp
                                    tabs = l
                                }
                            },
                            onSetGroup = { id, g ->
                                tabs = tabs.map { if (it.id == id) it.copy(group = g) else it }
                            },
                            onToggleGroup = { g ->
                                collapsedGroups = if (g in collapsedGroups) collapsedGroups - g
                                else collapsedGroups + g
                            },
                        )
                    }

                    Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            Modifier
                                .widthIn(max = contentMax)
                                .fillMaxWidth()
                                .fillMaxHeight(),
                        ) {
                            PageHost(
                                tab = activeTab,
                                api = api,
                                vdp = vdp,
                                favs = favs,
                                favVersion = favVersion,
                                loggedIn = loggedIn,
                                dynamicColor = dynamicColor,
                                columns = columns,
                                postCache = postCache,
                                onPostLoaded = { postCache = postCache + (it.id to it) },
                                onOpenPost = openPost,
                                onOpenProfile = openProfile,
                                onLogin = { showLogin = true },
                                onOpenFavs = { showFavs = true },
                                onToggleDynamic = onToggleDynamic,
                                restoreTabs = restoreTabs,
                                onToggleRestoreTabs = onToggleRestoreTabs,
                                autoGroup = autoGroup,
                                onToggleAutoGroup = onToggleAutoGroup,
                                onOpenWeb = openWeb,
                                onLogout = { api.token = null; loggedIn = false },
                                onBack = { if (tabs.size > 1) closeTab(activeId) },
                                onToggleFav = { p -> favs.toggle(p); favVersion++ },
                            )
                        }
                    }
                }
            }

            if (compact) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    NAV.forEach { n ->
                        NavigationBarItem(
                            selected = activeTab.kind == n.kind,
                            onClick = { pickKind(n.kind) },
                            icon = { Icon(n.icon, n.label) },
                            label = { Text(n.label, fontSize = 11.sp) },
                        )
                    }
                }
            }
        }

        SnackbarHost(snackHost, Modifier.align(Alignment.BottomCenter).padding(16.dp))

        /* ---------- 覆盖层 ---------- */
        overlayPost?.let { p ->
            BackHandler { overlayPost = null }
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                PostDetailScreen(
                    api = api,
                    vdp = vdp,
                    post = p,
                    onBack = { overlayPost = null },
                    onOpenProfile = { u -> overlayPost = null; openProfile(u) },
                    onOpenPost = { np -> overlayPost = np },
                )
            }
        }

        profile?.let { shown ->
            BackHandler { profile = null }
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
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
        }

        if (showFavs) {
            BackHandler { showFavs = false }
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { showFavs = false }) { Icon(Icons.Filled.Close, "关闭") }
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
                onDone = { ok -> loggedIn = ok; showLogin = false },
                onCancel = { showLogin = false },
            )
        }

        if (showNewTab) {
            BackHandler { showNewTab = false }
            Surface(
                Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.widthIn(max = 460.dp).padding(24.dp),
                    ) {
                        NewTabSheet { kind ->
                            showNewTab = false
                            newTab(kind)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 侧边导航（M3 navigation drawer 的常驻形态）。
 * 顶部是品牌行（图标 + 兽名片 + 折叠钮），下面是 40dp 高的胶囊导航项；
 * 选中项是 secondaryContainer 整行胶囊 —— 这是 M3 规范里导航项的标准表达。
 * 拖右缘可以改宽（220–300dp），折叠后只剩图标。
 */
@Composable
private fun SideNav(
    expanded: Boolean,
    width: Float,
    activeKind: PageKind,
    onToggle: () -> Unit,
    onWidthChange: (Float) -> Unit,
    onWidthCommit: (Float) -> Unit,
    onPick: (PageKind) -> Unit,
    loggedIn: Boolean,
    me: Profile?,
    onAccount: () -> Unit,
) {
    val density = LocalDensity.current
    val target = if (expanded) width else RAIL_COLLAPSED
    val animated by animateDpAsState(target.dp, label = "railWidth")

    Row {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier
                    .width(animated)
                    .fillMaxHeight(),
            ) {
                // 品牌行
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(start = if (expanded) 20.dp else 0.dp, end = if (expanded) 8.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Tv,
                            null,
                            Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    if (expanded) {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "兽名片",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Filled.Menu,
                                "收起侧边栏",
                                Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (!expanded) {
                    IconButton(onClick = onToggle, modifier = Modifier.align(Alignment.CenterHorizontally).size(36.dp)) {
                        Icon(
                            Icons.Filled.Menu,
                            "展开侧边栏",
                            Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                NAV.forEach { n ->
                    val selected = activeKind == n.kind
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.secondaryContainer
                                else Color.Transparent
                            )
                            .clickable { onPick(n.kind) }
                            .padding(horizontal = if (expanded) 16.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
                    ) {
                        Icon(
                            n.icon,
                            n.label,
                            Modifier.size(20.dp),
                            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (expanded) {
                            Spacer(Modifier.width(16.dp))
                            Text(
                                n.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                // 底部账号区（Google 应用的常驻做法）
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .height(56.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onAccount)
                        .padding(horizontal = if (expanded) 12.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
                ) {
                    if (me != null && loggedIn) {
                        Avatar(me.avatar, 28.dp)
                        if (expanded) {
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    me.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "@${me.username}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    } else {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Person,
                                null,
                                Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (expanded) {
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "登录兽频道",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (expanded) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            val d = with(density) { delta.toDp().value }
                            onWidthChange((width + d).coerceIn(RAIL_MIN, RAIL_MAX))
                        },
                        onDragStopped = { onWidthCommit(width) },
                    ),
            )
        }

        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PageHost(
    tab: PageTab,
    api: FurApi,
    vdp: Vdp?,
    favs: FavoriteStore,
    favVersion: Int,
    loggedIn: Boolean,
    dynamicColor: Boolean,
    columns: Int,
    postCache: Map<String, TodayPost>,
    onPostLoaded: (TodayPost) -> Unit,
    onOpenPost: (TodayPost) -> Unit,
    onOpenProfile: (Profile) -> Unit,
    onLogin: () -> Unit,
    onOpenFavs: () -> Unit,
    onToggleDynamic: (Boolean) -> Unit,
    restoreTabs: Boolean,
    onToggleRestoreTabs: (Boolean) -> Unit,
    autoGroup: Boolean,
    onToggleAutoGroup: (Boolean) -> Unit,
    onOpenWeb: (String) -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit,
    onToggleFav: (Profile) -> Unit,
) {
    when (tab.kind) {
        PageKind.HOME -> TodayScreen(
            api = api,
            vdp = vdp,
            columns = columns,
            onOpenProfile = onOpenProfile,
            onOpenPost = onOpenPost,
        )

        PageKind.GATHERING -> GatheringScreen(
            vdp = vdp,
            loggedIn = loggedIn,
            onLogin = onLogin,
            onOpenWeb = onOpenWeb,
        )

        PageKind.EXPLORE -> ExploreScreen(
            api = api,
            vdp = vdp,
            columns = columns,
            onOpenProfile = onOpenProfile,
            onOpenPost = onOpenPost,
        )

        PageKind.MINE -> MineScreen(
            api = api,
            vdp = vdp,
            loggedIn = loggedIn,
            favCount = favs.count(),
            dynamicColor = dynamicColor,
            onToggleDynamic = onToggleDynamic,
            restoreTabs = restoreTabs,
            onToggleRestoreTabs = onToggleRestoreTabs,
            autoGroup = autoGroup,
            onToggleAutoGroup = onToggleAutoGroup,
            onLogin = onLogin,
            onLogout = onLogout,
            onOpen = onOpenProfile,
            onOpenFavs = onOpenFavs,
        )

        PageKind.POST -> {
            val cached = postCache[tab.arg]
            if (cached != null) {
                PostDetailScreen(
                    api = api,
                    vdp = vdp,
                    post = cached,
                    onBack = onBack,
                    onOpenProfile = onOpenProfile,
                    onOpenPost = onOpenPost,
                )
            } else {
                PostTabFallback(uuid = tab.arg, title = tab.title, vdp = vdp, onLoaded = onPostLoaded)
            }
        }
    }
}

/** 上次会话恢复出来的帖子标签，正文要重新取一次 */
@Composable
private fun PostTabFallback(
    uuid: String,
    title: String,
    vdp: Vdp?,
    onLoaded: (TodayPost) -> Unit,
) {
    var error by remember(uuid) { mutableStateOf<String?>(null) }
    var loading by remember(uuid) { mutableStateOf(true) }

    LaunchedEffect(uuid) {
        if (vdp == null || !vdp.configured) {
            loading = false
            error = "需要开放平台密钥才能重新载入这条内容"
            return@LaunchedEffect
        }
        runCatching { vdp.todayDetail(uuid) }
            .onSuccess { pair ->
                val p = pair.first
                if (p != null) onLoaded(p) else error = "这条内容已经取不到了"
            }
            .onFailure { error = it.message }
        loading = false
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        if (loading) {
            LinearProgressIndicator(Modifier.width(160.dp))
            Spacer(Modifier.height(8.dp))
            Text("正在重新载入…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                error ?: "内容已过期",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun postTitle(p: TodayPost): String {
    val t = p.text.trim().replace("\n", " ")
    return when {
        t.isNotEmpty() -> if (t.length > 18) t.take(18) + "…" else t
        p.user.displayName.isNotBlank() -> "${p.user.displayName} 的今天"
        else -> "兽频道 · 今天"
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
internal fun Avatar(url: String?, size: Dp) {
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
            .size(14.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text("V", fontSize = 8.sp, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
    }
}
