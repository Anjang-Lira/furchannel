package com.lira.furchannel.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp
import kotlinx.coroutines.flow.collect
import kotlin.coroutines.cancellation.CancellationException

/** 四个一级目的地。全部走 M3 NavigationBar，不再有标签页 / 侧边栏那套桌面范式。 */
private enum class Dest(val label: String, val icon: ImageVector) {
    HOME("今天", Icons.Filled.Tv),
    GATHER("聚会", Icons.Filled.Groups),
    EXPLORE("探索", Icons.Filled.Search),
    MINE("我的", Icons.Filled.Person),
}

/** 覆盖层：真实的后退栈，支持预测式返回。 */
private sealed interface Overlay {
    /** origin 是点击时那张卡片在窗口里的相对中心点（0..1），用来做展开动画 */
    data class Post(val post: TodayPost, val origin: Offset? = null) : Overlay
    data class User(val key: String, val seed: Profile) : Overlay
    data object Favs : Overlay
    data object Random : Overlay
    data object Heat : Overlay
    data object Settings : Overlay
    /** 扩展：原生发帖（按网页版规格做的原生界面） */
    data object Write : Overlay
    /** 扩展兜底：网页版发帖（令牌没有写权限时用） */
    data object WebPost : Overlay
    /** 扩展：再编辑一条已经发出去的 Today */
    data class Edit(val post: TodayPost) : Overlay
    /** 扩展：本地索引的全文搜索 */
    data object Search : Overlay
    /** 扩展：云端档案（浏览足迹 / 名片夹 / 权益） */
    data object Cloud : Overlay
    /** 扩展：我的名片（名牌 + 二维码 + 链接） */
    data object Badge : Overlay
    /** 扩展：社交（通知中心 + 扩列） */
    data object Social : Overlay
}

@Composable
fun AppRoot(
    api: FurApi,
    favs: FavoriteStore,
    vdp: Vdp? = null,
    dynamicColor: Boolean = true,
    onToggleDynamic: (Boolean) -> Unit = {},
    themeMode: String = "system",
    onThemeMode: (String) -> Unit = {},
    webPostEnabled: Boolean = false,
    searchEnabled: Boolean = false,
    onToggleSearch: (Boolean) -> Unit = {},
    cloudEnabled: Boolean = false,
    onToggleCloud: (Boolean) -> Unit = {},
    socialEnabled: Boolean = false,
    onToggleSocial: (Boolean) -> Unit = {},
    paletteEnabled: Boolean = false,
    palette: Palette = Palette.Amber,
    onPickPalette: (Palette) -> Unit = {},
    onTogglePalette: (Boolean) -> Unit = {},
    pawEnabled: Boolean = true,
    onTogglePaw: (Boolean) -> Unit = {},
    onToggleWebPost: (Boolean) -> Unit = {},
    deepLink: Uri? = null,
    onDeepLinkHandled: () -> Unit = {},
    initialShortcut: String? = null,
) {
    val ctx = LocalContext.current

    var dest by rememberSaveable { mutableStateOf(Dest.HOME.name) }
    val stack = remember { mutableStateListOf<Overlay>() }
    var showLogin by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(api.loggedIn) }
    var me by remember { mutableStateOf<Profile?>(null) }
    var favVersion by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    // 发帖成功后让今天页重拉一次
    var feedVersion by remember { mutableIntStateOf(0) }
    val snackHost = remember { SnackbarHostState() }
    // 快捷方式只导航一次，避免登录态恢复后重复叠一层覆盖层
    var shortcutHandled by remember { mutableStateOf(false) }

    // 登录态一恢复就把自己的档案拉回来：首页「我的名片」不该等用户走进「我的」页
    LaunchedEffect(loggedIn, api.token) {
        if (loggedIn && me == null) {
            runCatching { api.me() }.getOrNull()?.let { me = it }
        }
    }

    // 长按图标快捷方式：冷启动或后台复用时直接落到对应页面。
    // 名片要等登录态恢复；搜索 / 发帖受对应扩展开关约束，未开启则忽略。
    LaunchedEffect(initialShortcut, loggedIn) {
        if (initialShortcut == null || shortcutHandled) return@LaunchedEffect
        if (initialShortcut == "badge" && !loggedIn) return@LaunchedEffect
        shortcutHandled = true
        when (initialShortcut) {
            "badge" -> stack.add(Overlay.Badge)
            "random" -> stack.add(Overlay.Random)
            "search" -> if (searchEnabled) stack.add(Overlay.Search)
            "write" -> if (webPostEnabled) stack.add(Overlay.Write)
        }
    }

    // 网页兜底：API 没有的字段，用登录态下的网页本身去读（只读、不点不填）
    val probe = remember { WebProbe(ctx) }
    // 第二个数据源宿主：网页版今天的隐藏渲染器
    val webFeed = remember { com.lira.furchannel.data.WebFeed(ctx) }
    val searchIndex = remember { com.lira.furchannel.data.SearchIndex(ctx) }
    val cloudStore = remember { com.lira.furchannel.data.CloudStore(ctx) }
    DisposableEffect(Unit) {
        onDispose {
            probe.destroy()
            webFeed.destroy()
        }
    }
    LaunchedEffect(loggedIn) { probe.setToken(api.token) }

    val openWeb: (String) -> Unit = { url ->
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    // 主页一律按 username 打开：/api/users/{数字 id} 会 404，
    // 这正是上一版「他人主页浏览/获赞/等级都是 0」的根因。
    val openProfile: (Profile) -> Unit = { p ->
        stack.add(Overlay.User(p.username.ifBlank { p.id }, p))
    }
    val windowInfo = LocalWindowInfo.current
    val openPost: (TodayPost, Rect?) -> Unit = { p, r ->
        val w = windowInfo.containerSize.width.toFloat().takeIf { it > 0f } ?: 1f
        val h = windowInfo.containerSize.height.toFloat().takeIf { it > 0f } ?: 1f
        val origin = r?.let { Offset(it.center.x / w, it.center.y / h) }
        stack.add(Overlay.Post(p, origin))
    }

    // 被标记「不允许截图」的 Today 全屏详情：窗口加 FLAG_SECURE，退出详情自动清掉。
    // FLAG_SECURE 是窗口级、不能只遮一条，列表混排不整页加，只在进入全屏详情时生效。
    val topPost = stack.lastOrNull() as? Overlay.Post
    DisposableEffect(topPost) {
        val win = ctx.findActivity()?.window
        val secure = topPost != null && !topPost.post.screenshotAllowed
        if (secure) {
            win?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            win?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { win?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    // 关闭要先播完「收回卡片 / 滑出右栏」再真正出栈，所以多一个 closing 标记
    var closingTop by remember { mutableStateOf(false) }
    val croppedWide = LocalConfiguration.current.screenWidthDp >= 720

    fun popOverlay() {
        if (showLogin) {
            showLogin = false
            return
        }
        if (stack.isEmpty() || closingTop) return
        // 覆盖层套覆盖层（详情里再点进主页）时直接出栈，
        // 只有退到最外层才播「滑出去 / 缩回卡片」的动画
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        } else {
            closingTop = true
        }
    }

    LaunchedEffect(deepLink) {
        val uri = deepLink ?: return@LaunchedEffect
        onDeepLinkHandled()
        val code = uri.getQueryParameter("code")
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
        runCatching { api.exchangeCode(code, uri.getQueryParameter("state")) }
            .onSuccess {
                loggedIn = true
                me = it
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

    /**
     * 预测式返回：手势进行中把当前覆盖层跟着缩小 / 右移，
     * 松手取消就弹回，真正返回才出栈。
     */
    PredictiveBackHandler(enabled = showLogin || stack.isNotEmpty()) { progress ->
        try {
            progress.collect { backProgress = it.progress.coerceIn(0f, 1f) }
            popOverlay()
        } catch (e: CancellationException) {
            throw e
        } finally {
            backProgress = 0f
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 宽度分档：手机竖屏 / 横向手机 < 720dp，平板、桌面模式、折叠屏展开 >= 720dp
        val wide = croppedWide
        val top = stack.lastOrNull()

        // 扩展关闭时连入口都不注册：按钮不存在，就没有误触
        val openCompose: (() -> Unit)? = if (webPostEnabled) {
            ({ stack.add(Overlay.Write) })
        } else {
            null
        }

        /* ---------- 四页内容 ---------- */
        val tabs: @Composable () -> Unit = {
            when (Dest.valueOf(dest)) {
                Dest.HOME -> TodayScreen(
                    api = api,
                    vdp = vdp,
                    onOpenProfile = openProfile,
                    onOpenPost = openPost,
                    onRandom = { stack.add(Overlay.Random) },
                    onCompose = openCompose,
                    webFeed = webFeed,
                    refreshKey = feedVersion,
                    me = me.takeIf { loggedIn },
                    onOpenBadge = { stack.add(Overlay.Badge) },
                )

                Dest.GATHER -> GatheringScreen(
                    vdp = vdp,
                    loggedIn = loggedIn,
                    onLogin = { showLogin = true },
                    onOpenWeb = openWeb,
                )

                Dest.EXPLORE -> ExploreScreen(
                    api = api,
                    vdp = vdp,
                    onOpenProfile = openProfile,
                )

                Dest.MINE -> MineScreen(
                    api = api,
                    loggedIn = loggedIn,
                    me = me,
                    onMeLoaded = { me = it },
                    favCount = favs.count(),
                    onLogin = { showLogin = true },
                    onLogout = {
                        api.token = null
                        loggedIn = false
                        me = null
                    },
                    onOpen = openProfile,
                    onOpenFavs = { stack.add(Overlay.Favs) },
                    onOpenRandom = { stack.add(Overlay.Random) },
                    onOpenHeat = { stack.add(Overlay.Heat) },
                    onOpenSettings = { stack.add(Overlay.Settings) },
                    searchEnabled = searchEnabled,
                    onOpenSearch = { stack.add(Overlay.Search) },
                    cloudEnabled = cloudEnabled,
                    onOpenCloud = { stack.add(Overlay.Cloud) },
                    socialEnabled = socialEnabled,
                    onOpenSocial = { stack.add(Overlay.Social) },
                    onToggleSocial = onToggleSocial,

                    cloudStore = cloudStore,
                    onMessage = { message = it },
                )
            }
        }

        /* ---------- 覆盖层内容（详情 / 主页 / 收藏） ---------- */
        val pane: @Composable (Overlay) -> Unit = { shown ->
            when (shown) {
                is Overlay.Post -> PostDetailScreen(
                    api = api,
                    vdp = vdp,
                    post = shown.post,
                    onBack = { popOverlay() },
                    onOpenProfile = { u ->
                        stack.add(Overlay.User(u.username.ifBlank { u.id }, u))
                    },
                    onOpenPost = openPost,
                    onEdit = { stack.add(Overlay.Edit(it)) },
                    onMessage = { message = it },
                    pawAllowed = pawEnabled,
                    shareAllowed = pawEnabled,
                )

                Overlay.Badge -> {
                    val self = me
                    if (self == null) popOverlay() else BadgeScreen(
                        me = self,
                        onBack = { popOverlay() },
                        onMessage = { message = it },
                    )
                }

                Overlay.Social -> SocialScreen(
                    api = api,
                    loggedIn = loggedIn,
                    onBack = { popOverlay() },
                    onLogin = { showLogin = true },
                    // 通知只带 today_uuid，先给一个空壳，详情页会按 id 重新拉真实内容
                    onOpenPost = { id ->
                        stack.add(
                            Overlay.Post(
                                TodayPost(
                                    id = id,
                                    text = "",
                                    images = emptyList(),
                                    user = Profile(),
                                    likes = 0,
                                    comments = 0,
                                    views = 0,
                                    date = null,
                                ),
                                null,
                            ),
                        )
                    },
                    onOpenProfile = { u ->
                        stack.add(Overlay.User(u, Profile(username = u)))
                    },
                    onMessage = { message = it },
                )

                is Overlay.User -> DetailScreen(
                    api = api,
                    seed = shown.seed,
                    profileKey = shown.key,
                    loggedIn = loggedIn,
                    isFav = favs.contains(shown.seed.username),
                    onToggleFav = { p -> favs.toggle(p); favVersion++ },
                    onBack = { popOverlay() },
                    onLogin = { showLogin = true },
                    onOpenPost = openPost,
                    onOpenWeb = openWeb,
                    onReadWeb = { url -> probe.read(url) },
                )

                Overlay.Random -> RandomScreen(
                    api = api,
                    onBack = { popOverlay() },
                    onOpenPost = openPost,
                    onOpenProfile = { p -> stack.add(Overlay.User(p.username.ifBlank { p.id }, p)) },
                )

                Overlay.Search -> SearchScreen(
                    index = searchIndex,
                    webFeed = webFeed,
                    onBack = { popOverlay() },
                    onOpenPost = openPost,
                    onOpenProfile = { u -> stack.add(Overlay.User(u.username.ifBlank { u.id }, u)) },
                    onMessage = { message = it },
                )

                Overlay.Cloud -> CloudScreen(
                    api = api,
                    store = cloudStore,
                    loggedIn = loggedIn,
                    onBack = { popOverlay() },
                    onOpenProfile = { p -> stack.add(Overlay.User(p.username.ifBlank { p.id }, p)) },
                    onLogin = { showLogin = true },
                    onMessage = { message = it },
                )

                Overlay.Heat -> HeatmapScreen(
                    api = api,
                    username = me?.username?.takeIf { it.isNotBlank() },
                    onBack = { popOverlay() },
                    onLogin = { showLogin = true },
                )

                Overlay.Settings -> SettingsScreen(
                    api = api,
                    vdp = vdp,
                    dynamicColor = dynamicColor,
                    onToggleDynamic = onToggleDynamic,
                    themeMode = themeMode,
                    onThemeMode = onThemeMode,
                    favCount = favs.count(),
                    onBack = { popOverlay() },
                    onOpenFavs = { stack.add(Overlay.Favs) },
                    onOpenRandom = { stack.add(Overlay.Random) },
                    onOpenHeat = { stack.add(Overlay.Heat) },
                    onOpenWeb = openWeb,
                    onMessage = { message = it },
                    webPostEnabled = webPostEnabled,
                    pawEnabled = pawEnabled,
                    onTogglePaw = onTogglePaw,
                    searchEnabled = searchEnabled,
                    onToggleSearch = onToggleSearch,
                    onOpenSearch = { stack.add(Overlay.Search) },
                    cloudEnabled = cloudEnabled,
                    onToggleCloud = onToggleCloud,
                    socialEnabled = socialEnabled,
                    onToggleSocial = onToggleSocial,
                    onOpenSocial = { stack.add(Overlay.Social) },

                    paletteEnabled = paletteEnabled,
                    palette = palette,
                    onPickPalette = onPickPalette,
                    onTogglePalette = onTogglePalette,
                    onToggleWebPost = onToggleWebPost,
                    onOpenWebPost = { stack.add(Overlay.Write) },
                )

                Overlay.Write -> ComposerScreen(
                    api = api,
                    onBack = { popOverlay() },
                    onOpenWeb = { stack.add(Overlay.WebPost) },
                    onPosted = {
                        message = "已发布"
                        feedVersion++
                        popOverlay()
                    },
                )

                is Overlay.Edit -> ComposerScreen(
                    api = api,
                    initial = shown.post,
                    onBack = { popOverlay() },
                    onOpenWeb = { stack.add(Overlay.WebPost) },
                    onPosted = {
                        message = "已保存修改"
                        feedVersion++
                        popOverlay()
                    },
                )

                Overlay.WebPost -> WebPostScreen(
                    onBack = { popOverlay() },
                    onOpenWeb = openWeb,
                )

                Overlay.Favs -> FavoritesScreen(
                    favs = favs,
                    version = favVersion,
                    onBack = { popOverlay() },
                    onOpen = { p -> stack.add(Overlay.User(p.username.ifBlank { p.id }, p)) },
                )
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackHost) },
            bottomBar = {
                // 大屏改用左侧 NavigationRail，底部导航只留给手机
                if (!wide) {
                    NavigationBar {
                        Dest.entries.forEach { d ->
                            NavigationBarItem(
                                selected = dest == d.name,
                                onClick = { dest = d.name },
                                icon = { Icon(d.icon, contentDescription = null) },
                                label = { Text(d.label) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            if (wide) {
                // 没有选中项时列表居中铺到阅读宽度；选中后列表收成左栏、详情占满右侧。
                val listWide = (maxWidth - 88.dp).coerceIn(0.dp, 620.dp)
                val listNarrow = (maxWidth * 0.30f).coerceIn(340.dp, 460.dp)
                val listWidth by animateDpAsState(
                    targetValue = if (top == null) listWide else listNarrow,
                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                    label = "listWidth",
                )

                Row(Modifier.fillMaxSize().padding(padding)) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        header = {
                            Box(
                                Modifier
                                    .padding(top = 10.dp, bottom = 4.dp)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Tv, null,
                                    Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        },
                    ) {
                        Spacer(Modifier.height(4.dp))
                        Dest.entries.forEach { d ->
                            NavigationRailItem(
                                selected = dest == d.name,
                                onClick = { dest = d.name },
                                icon = { Icon(d.icon, contentDescription = null) },
                                label = { Text(d.label) },
                            )
                        }
                    }

                    VerticalDivider()

                    if (top == null) {
                        // 单栏浏览：整体居中，两侧留白对称
                        Box(
                            Modifier.weight(1f).fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Box(Modifier.width(listWidth).fillMaxHeight()) { tabs() }
                        }
                    } else {
                        // List-Detail：左栏固定宽度贴左，右栏吃掉剩余宽度
                        Box(Modifier.width(listWidth).fillMaxHeight()) { tabs() }
                        VerticalDivider()
                        Box(
                            Modifier.weight(1f).fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            PaneSlide(
                                key = top,
                                visible = !closingTop,
                                onHidden = {
                                    if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                                    closingTop = false
                                },
                            ) {
                                Box(
                                    // widthIn 必须在 fill 之前：先定上限再填满，
                                    // 反过来会被父级 minWidth 撑开，限宽整个失效
                                    Modifier
                                        .widthIn(max = 1240.dp)
                                        .fillMaxSize(),
                                ) { pane(top) }
                            }
                        }
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    // 手机：内容最宽 600dp 居中
                    Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) { tabs() }
                }
            }
        }

        /* ---------------- 手机：全屏覆盖层 ---------------- */

        if (!wide && top != null) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = backProgress
                        if (p > 0f) {
                            scaleX = 1f - 0.05f * p
                            scaleY = 1f - 0.05f * p
                            translationX = 56.dp.toPx() * p
                            alpha = 1f - 0.35f * p
                        }
                    },
                color = MaterialTheme.colorScheme.background,
            ) {
                AnimatedContent(
                    targetState = top,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "overlay",
                ) { shown ->
                    // 详情从被点的那张卡片的位置长出来，返回时原路缩回去
                    ContainerTransform(
                        key = shown,
                        origin = (shown as? Overlay.Post)?.origin,
                        visible = !closingTop,
                        onHidden = {
                            if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                            closingTop = false
                        },
                    ) { pane(shown) }
                }
            }
        }

        if (showLogin) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = backProgress
                        if (p > 0f) {
                            scaleX = 1f - 0.05f * p
                            scaleY = 1f - 0.05f * p
                            alpha = 1f - 0.35f * p
                        }
                    },
                color = MaterialTheme.colorScheme.background,
            ) {
                LoginScreen(
                    api = api,
                    onDone = {
                        loggedIn = it
                        me = null
                        showLogin = false
                    },
                    onCancel = { showLogin = false },
                )
            }
        }

        // 第二个隐藏宿主：网页版今天的渲染器（不进可视树，1dp 且裁剪）
        Box(Modifier.size(1.dp).clipToBounds().graphicsLayer { alpha = 0f }) {
            AndroidView(
                factory = { webFeed.create() },
                modifier = Modifier.size(1.dp),
            )
        }

        // 不可见的网页读取宿主：1dp、整层 alpha=0 且裁剪。
        // 只写 size(1.dp) 时 WebView 的白底会盖住整个内容区（四个页面「能点但全白」就是它）。
        Box(Modifier.size(1.dp).clipToBounds().graphicsLayer { alpha = 0f }) {
            AndroidView(
                factory = { probe.create() },
                modifier = Modifier.size(1.dp),
            )
        }
    }
}

/* ---------------- 通用件 ---------------- */

/** 每页统一的大标题头（M3 headlineMedium），随列表一起滚 */
@Composable
internal fun ScreenHeader(title: String, subtitle: String? = null) {
    Column(Modifier.padding(start = Pad.screen, end = Pad.screen, top = 12.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun CenterBox(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

/** 加载 / 出错 / 空 三态统一 */
@Composable
internal fun StateBox(
    loading: Boolean,
    error: String?,
    empty: String?,
    onRetry: (() -> Unit)? = null,
) {
    when {
        loading -> CenterBox { CircularProgressIndicator() }
        error != null -> CenterBox {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(32.dp),
            ) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                if (onRetry != null) {
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(onClick = onRetry) { Text("重试") }
                }
            }
        }
        empty != null -> CenterBox {
            Text(
                empty,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun Avatar(url: String?, size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surfaceContainerHighest,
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
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                "兽",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** 用户卡：官方 ListItem 形态，整卡可点 */
@Composable
internal fun UserRow(p: Profile, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            headlineContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        p.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (p.verified) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Filled.Verified,
                            "已认证",
                            Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            supportingContent = {
                val meta = listOfNotNull(
                    p.species?.takeIf { it.isNotBlank() },
                    p.location?.takeIf { it.isNotBlank() },
                    "@${p.username}".takeIf { p.username.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            leadingContent = { Avatar(p.avatar, AvatarSize.row) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

internal fun postTitle(p: TodayPost): String {
    val t = p.text.trim().replace("\n", " ")
    return when {
        t.isNotEmpty() -> if (t.length > 20) t.take(20) + "…" else t
        p.user.displayName.isNotBlank() -> "${p.user.displayName} 的今天"
        else -> "兽频道 · 今天"
    }
}

/**
 * 「从哪来到哪去」：详情页从被点的那张卡片的位置长出来。
 * origin 是卡片中心的窗口相对坐标，作为缩放原点，所以视觉上是卡片展开成整页。
 */
/** 宽屏右栏：从右侧整列滑入，返回时滑出去再出栈 */
@Composable
private fun PaneSlide(
    key: Any,
    visible: Boolean,
    onHidden: () -> Unit,
    content: @Composable () -> Unit,
) {
    val anim = remember(key) { Animatable(if (visible) 0f else 1f) }
    LaunchedEffect(key, visible) {
        if (visible) {
            anim.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        } else {
            anim.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
            onHidden()
        }
    }
    val p = anim.value
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = (1f - p) * w
                    alpha = 0.35f + 0.65f * p
                },
            contentAlignment = Alignment.TopCenter,
        ) { content() }
    }
}

@Composable
private fun ContainerTransform(
    key: Any,
    origin: Offset?,
    visible: Boolean = true,
    onHidden: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    // 真位移：从卡片中心出发，一路移动到屏幕中心并放大到整页，
    // 返回时完全反向走一遍 —— 从哪来，回哪去。
    val anim = remember(key) { Animatable(0f) }
    LaunchedEffect(key, visible) {
        if (visible) {
            anim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 380f),
            )
        } else {
            anim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            )
            onHidden()
        }
    }
    val p = anim.value
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val ox = (origin?.x ?: 0.5f) * w
        val oy = (origin?.y ?: 0.5f) * h
        val left = (1f - p) * (ox - w / 2f)
        val top = (1f - p) * (oy - h / 2f)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = left
                    translationY = top
                    val s = 0.82f + 0.18f * p
                    scaleX = s
                    scaleY = s
                    alpha = 0.25f + 0.75f * p
                },
        ) { content() }
    }
}

/** 从 Compose 的 context 往回到 Activity（中间可能套了 ContextThemeWrapper） */
private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
