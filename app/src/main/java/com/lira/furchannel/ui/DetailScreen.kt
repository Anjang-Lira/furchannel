package com.lira.furchannel.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.ApiException
import com.lira.furchannel.data.Character
import com.lira.furchannel.data.ContactResult
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import kotlinx.coroutines.launch

/**
 * 兽兽主页：官方纸质资料卡 + 兽设 + 返图空间 + 社交 + 时间线。
 * 时间线就是这位号主发过的 Today 汇总，卡片与首页完全同一套，点开就是详情。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    api: FurApi,
    seed: Profile,
    profileKey: String,
    loggedIn: Boolean,
    isFav: Boolean,
    onToggleFav: (Profile) -> Unit,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenPost: (TodayPost, Rect?) -> Unit,
    onOpenWeb: (String) -> Unit,
    onReadWeb: suspend (String) -> String? = { null },
) {
    var p by remember(profileKey) { mutableStateOf(seed) }
    var timeline by remember(profileKey) { mutableStateOf<List<TodayPost>>(emptyList()) }
    var cursor by remember(profileKey) { mutableStateOf<String?>(null) }
    var loading by remember(profileKey) { mutableStateOf(true) }
    var loadingMore by remember(profileKey) { mutableStateOf(false) }
    var err by remember(profileKey) { mutableStateOf<String?>(null) }
    var introExpanded by remember(profileKey) { mutableStateOf(false) }
    var webLines by remember(profileKey) { mutableStateOf<List<String>?>(null) }
    var webBusy by remember(profileKey) { mutableStateOf(false) }
    var webErr by remember(profileKey) { mutableStateOf<String?>(null) }
    // 扩列：原生发一条 POST，成功即互换 QQ
    var contactBusy by remember(profileKey) { mutableStateOf(false) }
    var contactErr by remember(profileKey) { mutableStateOf<String?>(null) }
    var contactOk by remember(profileKey) { mutableStateOf<ContactResult?>(null) }
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    // 进页面先把资料补全：username 优先（接口不认数字 id，这正是之前
    // 他人主页浏览/获赞/等级全是 0 的原因），再按 id 兜底。
    LaunchedEffect(profileKey) {
        loading = true
        err = null
        p = api.resolve(seed)
        val key = p.username.ifBlank { profileKey }
        runCatching { api.timeline(key) }
            .onSuccess { (list, next) ->
                timeline = list
                cursor = next
            }
            .onFailure { err = it.message }
        loading = false
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        p.displayName.ifBlank { "兽兽主页" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { onOpenWeb("${FurApi.SITE}/u/${p.username}") }) {
                        Icon(Icons.Filled.Language, "在网页版打开")
                    }
                    IconButton(onClick = { onToggleFav(p) }) {
                        Icon(
                            if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            if (isFav) "取消收藏" else "收藏",
                            tint = if (isFav) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
        // 扩列结果对话框：必须在 @Composable 作用域里，不能写在 LazyColumn 的 scope 里
            if (contactOk != null) {
                val r = contactOk!!
                AlertDialog(
                    onDismissRequest = { contactOk = null },
                    title = { Text("扩列成功") },
                    text = {
                        Text(
                            if (r.qq.isNotBlank())
                                "已和 ${p.displayName} 互换联系方式：QQ ${r.qq}"
                            else r.message.ifBlank { "申请已发出，等对方同意" },
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { contactOk = null }) { Text("知道了") }
                    },
                    dismissButton = {
                        if (r.qq.isNotBlank()) {
                            TextButton(onClick = {
                                clip.setText(AnnotatedString(r.qq))
                                contactOk = null
                            }) { Text("复制 QQ") }
                        }
                    },
                )
            }

        LazyColumn(
            modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize(),
            contentPadding = PaddingValues(bottom = Gap.xl),
        ) {
            /* ---------- 横幅 + 头像 ---------- */
            item("head") {
                Column {
                    // 横幅高度跟着列宽走：窄屏 150dp，宽屏最多 260dp，
                    // 不然在 1120dp 的列里会变成一条细带
                    Spacer(Modifier.height(12.dp))
                    BoxWithConstraints(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                    val bannerH = (maxWidth / 4.2f).coerceIn(140.dp, 260.dp)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(bannerH)
                            .clip(MaterialTheme.shapes.large),
                    ) {
                        if (!p.banner.isNullOrBlank()) {
                            AsyncImage(
                                model = p.banner,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Box(
                                Modifier.fillMaxSize().background(
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            )
                        }
                    }
                    }
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Box(Modifier.offset(y = (-36).dp)) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.padding(3.dp),
                            ) {
                                Avatar(p.avatar, AvatarSize.hero)
                            }
                        }
                        Column(Modifier.offset(y = (-24).dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    p.displayName.ifBlank { "兽兽" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (p.verified) {
                                    Spacer(Modifier.width(5.dp))
                                    Icon(
                                        Icons.Filled.Verified, "已认证",
                                        Modifier.size(19.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            if (p.username.isNotBlank()) {
                                Text(
                                    "@${p.username}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val meta = listOfNotNull(
                                p.species?.takeIf { it.isNotBlank() },
                                p.location?.takeIf { it.isNotBlank() },
                                p.birthday?.takeIf { it.isNotBlank() }?.let { "${it.take(4)} 年生" },
                                p.maker?.takeIf { it.isNotBlank() }?.let { "制作者 $it" },
                            )
                            if (meta.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    meta.forEach { SuggestionChip(onClick = {}, label = { Text(it) }) }
                                }
                            }
                        }
                    }
                }
            }

            /* ---------- 浏览 / 获赞 / 等级 ---------- */
            item("stats") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .offset(y = (-14).dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        MetricBlock("${p.views}", "浏览")
                        MetricDivider()
                        MetricBlock("${p.likes}", "获赞")
                        MetricDivider()
                        MetricBlock(if (p.level > 0) "Lv${p.level}" else "—", "等级")
                        if (p.contactLevel > 0) {
                            MetricDivider()
                            MetricBlock("C${p.contactLevel}", "扩列信誉")
                        }
                    }
                }
            }

            /* ---------- 扩列（原生：POST /users/{username}/contact-request） ---------- */
            item("contact") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .offset(y = (-6).dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.CheckCircle, null,
                                Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("扩列", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.weight(1f))
                            if (p.hasContacted) {
                                Text(
                                    "已扩列",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else if (p.contactLevel > 0) {
                                Text(
                                    "C${p.contactLevel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(Gap.xs))
                        Text(
                            when {
                                !loggedIn -> "登录后才能扩列"
                                p.hasContacted -> "你们已经互换过联系方式了"
                                p.contactState.isNotBlank() -> p.contactState
                                else -> "发一条扩列申请，对方同意后服务端会把 QQ 互换给对方"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        contactErr?.let {
                            Spacer(Modifier.height(Gap.s))
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Spacer(Modifier.height(Gap.m))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Gap.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when {
                                !loggedIn -> OutlinedButton(onClick = onLogin) { Text("登录兽频道") }

                                p.hasContacted -> FilledTonalButton(
                                    onClick = {},
                                    enabled = false,
                                ) { Text("已扩列") }

                                else -> FilledTonalButton(
                                    onClick = {
                                        if (contactBusy) return@FilledTonalButton
                                        val name = p.username.ifBlank { profileKey }
                                        contactBusy = true
                                        contactErr = null
                                        scope.launch {
                                            runCatching { api.contactRequest(name) }
                                                .onSuccess { r ->
                                                    contactOk = r
                                                    p = p.copy(
                                                        hasContacted = true,
                                                        contactCanRequest = false,
                                                    )
                                                }
                                                .onFailure {
                                                    contactErr = (it as? ApiException)?.message
                                                        ?: it.message ?: "扩列失败"
                                                }
                                            contactBusy = false
                                        }
                                    },
                                    enabled = !contactBusy &&
                                        (p.contactCanRequest || p.contactState.isBlank()),
                                ) {
                                    if (contactBusy) {
                                        CircularProgressIndicator(
                                            Modifier.size(16.dp), strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.Pets, null, Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(Gap.xs))
                                        Text("发扩列申请")
                                    }
                                }
                            }
                            TextButton(
                                onClick = { onOpenWeb("${FurApi.SITE}/u/${p.username}") },
                            ) { Text("网页版") }
                        }
                    }
                }
            }

            /* ---------- 网页版补充（API 没给的字段从网页读） ---------- */
            item("web") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .offset(y = (-6).dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("网页版补充数据", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "关系、返图、学校这些开放平台没开的字段，直接从网页版个人页读取。只读，不点不填。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        when {
                            webBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("正在读取网页版…", style = MaterialTheme.typography.bodySmall)
                            }

                            webLines != null -> Column {
                                webLines!!.forEach { line ->
                                    Text(
                                        "· $line",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(vertical = 1.dp),
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = { webLines = null }) { Text("收起重读") }
                            }

                            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        if (webBusy) return@FilledTonalButton
                                        webBusy = true
                                        webErr = null
                                        scope.launch {
                                            val url = "${FurApi.SITE}/u/${p.username}"
                                            val text = onReadWeb(url)
                                            webLines = text
                                                ?.let { pickWebFacts(it) }
                                                ?.takeIf { it.isNotEmpty() }
                                            if (webLines == null) {
                                                webErr = "网页版没有读到可用内容，试试直接在网页里看"
                                            }
                                            webBusy = false
                                        }
                                    },
                                ) { Text("读取网页版资料") }
                                OutlinedButton(
                                    onClick = { onOpenWeb("${FurApi.SITE}/u/${p.username}") },
                                ) { Text("打开网页版") }
                            }
                        }
                        webErr?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            /* ---------- 简介 ---------- */
            val intro = p.intro?.takeIf {
                it.isNotBlank() && !it.startsWith("这只兽兽很神秘")
            }
            if (intro != null) {
                item("intro") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .animateContentSize()
                            .clickable { introExpanded = !introExpanded },
                    ) {
                        Text("自我介绍", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            intro,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = if (introExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (intro.length > 80) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (introExpanded) "收起" else "展开",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (p.interests.isNotEmpty()) {
                item("interests") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            "兴趣",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            p.interests.take(16).forEach { i ->
                                SuggestionChip(onClick = {}, label = { Text(i) })
                            }
                        }
                    }
                }
            }

            /* ---------- 兽设 ---------- */
            if (p.characters.isNotEmpty()) {
                item("chars") {
                    Column {
                        SectionTitle("兽设", "${p.characters.size} 个")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(Gap.m),
                        ) {
                            items(p.characters, key = { it.id.ifBlank { it.name } }) { c ->
                                CharacterCard(c)
                            }
                        }
                    }
                }
            }

            /* ---------- 返图空间 ---------- */
            if (p.images.isNotEmpty()) {
                item("gallery") {
                    Column {
                        SectionTitle("返图空间", "${p.images.size} 张")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(Gap.m),
                        ) {
                            items(p.images) { url ->
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.size(width = 132.dp, height = 176.dp),
                                ) {
                                    AsyncImage(
                                        model = url,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            /* ---------- 社交账号 ---------- */
            if (p.socials.isNotEmpty()) {
                item("social") {
                    Column {
                        SectionTitle("社交账号", null)
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        ) {
                            Column {
                                p.socials.take(8).forEachIndexed { i, s ->
                                    if (i > 0) {
                                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                    }
                                    ListItem(
                                        headlineContent = {
                                            Text(s.name, style = MaterialTheme.typography.bodyLarge)
                                        },
                                        leadingContent = {
                                            Icon(
                                                Icons.Filled.Language, null,
                                                Modifier.size(20.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        trailingContent = {
                                            Icon(
                                                Icons.Filled.OpenInBrowser, null,
                                                Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        modifier = Modifier.clickable { onOpenWeb(s.url) },
                                        colors = ListItemDefaults.colors(
                                            containerColor = Color.Transparent,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            /* ---------- 时间线 ---------- */
            item("tl-title") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("时间线", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.weight(1f))
                        if (timeline.isNotEmpty()) {
                            Text(
                                "已加载 ${timeline.size} 条",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        "号主发过的今天汇总，和首页一样的卡片",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            when {
                loading -> item("tl-load") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                timeline.isEmpty() -> item("tl-empty") {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Filled.Pets, null,
                            Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.outline,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            err ?: "还没有发过今天",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onOpenWeb("${FurApi.SITE}/u/${p.username}") },
                        ) { Text("到网页版看看") }
                    }
                }

                else -> {
                    items(timeline, key = { it.id }) { post ->
                        Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            PostCard(
                                post = post,
                                onClick = { origin -> onOpenPost(post, origin) },
                                onAuthor = {},
                            )
                        }
                    }
                    if (cursor != null) {
                        item("tl-more") {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                Alignment.Center,
                            ) {
                                if (loadingMore) {
                                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                } else {
                                    FilledTonalButton(onClick = {
                                        if (loadingMore) return@FilledTonalButton
                                        loadingMore = true
                                        scope.launch {
                                            runCatching {
                                                api.timeline(p.username.ifBlank { profileKey }, cursor)
                                            }.onSuccess { (list, next) ->
                                                timeline = (timeline + list)
                                                    .distinctBy { it.id }
                                                cursor = next
                                            }.onFailure { err = it.message }
                                            loadingMore = false
                                        }
                                    }) { Text("加载更多") }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SectionTitle(title: String, trailing: String?) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MetricBlock(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MetricDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(28.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun CharacterCard(c: Character) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.width(190.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(130.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            c.images.firstOrNull()?.let { url ->
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Column(Modifier.padding(12.dp)) {
            Text(
                c.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                c.species?.takeIf { it.isNotBlank() },
                c.gender?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!c.worldview.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    c.worldview!!,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 从网页版个人页的 innerText 里挑出有信息量的行。
 * 只保留计数 / 等级 / 关系 / 返图 / 学校这类短行，正文段落一律丢掉。
 */
private fun pickWebFacts(text: String): List<String> {
    val keys = listOf(
        "关系", "扩列", "返图", "浏览", "获赞", "点赞", "等级", "Lv", "经验",
        "学校", "认证", "加入", "天", "足迹", "名片夹",
    )
    return text.lineSequence()
        .map { it.trim() }
        .filter { it.length in 2..40 }
        .filter { line -> keys.any { line.contains(it) } }
        .distinct()
        .take(10)
        .toList()
}
