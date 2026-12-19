package com.lira.furchannel.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp

/** 四个一级目的地。全部走 M3 NavigationBar，不再有标签页 / 侧边栏那套桌面范式。 */
private enum class Dest(val label: String, val icon: ImageVector) {
    HOME("今天", Icons.Filled.Tv),
    GATHER("聚会", Icons.Filled.Groups),
    EXPLORE("探索", Icons.Filled.Search),
    MINE("我的", Icons.Filled.Person),
}

@Composable
fun AppRoot(
    api: FurApi,
    favs: FavoriteStore,
    vdp: Vdp? = null,
    dynamicColor: Boolean = true,
    onToggleDynamic: (Boolean) -> Unit = {},
    deepLink: Uri? = null,
    onDeepLinkHandled: () -> Unit = {},
) {
    val ctx = LocalContext.current

    var dest by rememberSaveable { mutableStateOf(Dest.HOME.name) }
    var overlayPost by remember { mutableStateOf<TodayPost?>(null) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var profileKey by remember { mutableStateOf("") }
    var showLogin by remember { mutableStateOf(false) }
    var showFavs by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(api.loggedIn) }
    var me by remember { mutableStateOf<Profile?>(null) }
    var favVersion by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val snackHost = remember { SnackbarHostState() }

    val openWeb: (String) -> Unit = { url ->
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    val openProfile: (Profile) -> Unit = {
        profileKey = it.id.ifBlank { it.username }
        profile = it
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

    BackHandler(enabled = overlayPost != null || profile != null || showFavs) {
        when {
            overlayPost != null -> overlayPost = null
            profile != null -> profile = null
            showFavs -> showFavs = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackHost) },
        bottomBar = {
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
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter,
        ) {
            // 手机版布局：内容最宽 600dp 居中，在平板上不会拉成一条长横线
            Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
                when (Dest.valueOf(dest)) {
                    Dest.HOME -> TodayScreen(
                        api = api,
                        vdp = vdp,
                        onOpenProfile = openProfile,
                        onOpenPost = { overlayPost = it },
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
                        vdp = vdp,
                        loggedIn = loggedIn,
                        me = me,
                        onMeLoaded = { me = it },
                        favCount = favs.count(),
                        dynamicColor = dynamicColor,
                        onToggleDynamic = onToggleDynamic,
                        onLogin = { showLogin = true },
                        onLogout = {
                            api.token = null
                            loggedIn = false
                            me = null
                        },
                        onOpen = openProfile,
                        onOpenFavs = { showFavs = true },
                        onOpenWeb = openWeb,
                        onMessage = { message = it },
                    )
                }
            }
        }
    }

    /* ---------------- 全屏覆盖层 ---------------- */

    overlayPost?.let { p ->
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            FavoritesScreen(
                favs = favs,
                version = favVersion,
                onBack = { showFavs = false },
                onOpen = { showFavs = false; openProfile(it) },
            )
        }
    }

    if (showLogin) {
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

/* ---------------- 通用件 ---------------- */

/** 每页统一的大标题头（M3 headlineMedium），随列表一起滚 */
@Composable
internal fun ScreenHeader(title: String, subtitle: String? = null) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)) {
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
            .clip(if (size <= 32.dp) CircleShape else MaterialTheme.shapes.medium)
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
            leadingContent = { Avatar(p.avatar, 48.dp) },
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
