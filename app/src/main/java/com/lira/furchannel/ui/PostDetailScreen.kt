package com.lira.furchannel.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import android.content.Intent
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 帖子详情：进页面先用 /api/today/{id} 把这条记录补全（原图、真实比例、话题、
 * 官方「更多探索」都在这个接口里），信息流里缺图的条目因此也能看到图。
 *
 * 屏宽够大（>= 880dp）时不再把一列内容缩在屏幕中间，
 * 改成「左图 + 右信息」的两栏详情 —— 空间被用上，图也不会被放大。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    api: FurApi,
    vdp: Vdp? = null,
    post: TodayPost,
    onBack: () -> Unit,
    onOpenProfile: (Profile) -> Unit,
    onOpenPost: (TodayPost, Rect?) -> Unit,
    /** 只有自己的帖子才会拿到这个回调 */
    onEdit: ((TodayPost) -> Unit)? = null,
    onMessage: (String) -> Unit = {},
    /** 「Today 互动」扩展开关：关掉后击爪只显示数字、分享不给入口 */
    pawAllowed: Boolean = true,
    shareAllowed: Boolean = true,
) {
    var live by remember(post.id) { mutableStateOf(post) }
    var more by remember(post.id) { mutableStateOf<List<TodayPost>>(emptyList()) }
    var loading by remember(post.id) { mutableStateOf(post.images.isEmpty()) }
    // 是不是自己的帖子：是才显示编辑入口（服务端另有次数限制）
    var mine by remember(post.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    // 分享：交给系统分享面板，链接用网页版正式路由 /today/{uuid}
    fun share() {
        val link = com.lira.furchannel.data.FurApi.SITE + "/today/" + (live.uuid.ifBlank { live.id })
        val text = buildString {
            append(live.text.ifBlank { "今天" })
            append('\n')
            if (live.user.username.isNotBlank()) append("@" + live.user.username + " · ")
            append(link)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, "兽频道 Today")
        }
        runCatching { ctx.startActivity(Intent.createChooser(send, "分享这条 Today")) }
            .onFailure { onMessage("没有可以接收分享的应用") }
    }
    var pawed by remember(post.id) { mutableStateOf(post.pawed) }
    var pawing by remember(post.id) { mutableStateOf(false) }

    // 击爪：乐观更新，失败回滚并把服务端原话弹出来
    fun paw() {
        if (pawing) return
        pawing = true
        val before = live
        val now = !pawed
        pawed = now
        live = live.copy(
            likes = (live.likes + if (now) 1 else -1).coerceAtLeast(0),
            pawed = now,
        )
        scope.launch {
            runCatching { api.pawToggle(live.id) }
                .onSuccess { (has, _) -> pawed = has }
                .onFailure { e ->
                    pawed = before.pawed
                    live = live.copy(likes = before.likes, pawed = before.pawed)
                    onMessage(e.message ?: "击爪失败")
                }
            pawing = false
        }
    }

    LaunchedEffect(post.id) {
        mine = runCatching { api.me() }.getOrNull()?.username
            ?.let { it.isNotBlank() && it == post.user.username } ?: false
    }

    LaunchedEffect(post.id) {
        runCatching { api.postDetail(post.id) }
            .onSuccess { (one, list) ->
                if (one != null) live = one
                more = list.filter { it.id != post.id }.take(8)
            }
        loading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        live.user.displayName.ifBlank { "今天" },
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
                    if (mine && onEdit != null) {
                        IconButton(onClick = { onEdit.invoke(live) }) {
                            Icon(Icons.Filled.Edit, "编辑这条")
                        }
                    }
                    if (live.user.username.isNotBlank()) {
                        IconButton(onClick = { onOpenProfile(live.user) }) {
                            Icon(Icons.Filled.Language, "作者主页")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            // 单图才走两栏：多图左栏塞不下，老老实实一列往下排
            // 只有「恰好一张图」才值得做左图右信息；纯文字或零图走居中正文
            val twoPane = maxWidth >= 880.dp && live.images.size == 1
            val heroHeight = (maxHeight * 0.68f).coerceIn(280.dp, 720.dp)

            ListViewport {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = Gap.xl),
            ) {
                if (loading) {
                    item("img-load") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(280.dp),
                            Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                }

                when {
                    twoPane -> item("hero") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            FitImage(
                                url = live.images.firstOrNull(),
                                ratio = live.aspect.coerceIn(0.6f, 1.8f),
                                maxHeight = heroHeight,
                                modifier = Modifier.weight(1f),
                            )
                            Column(Modifier.width(360.dp)) {
                                InfoBlock(
                                    live, onOpenProfile, compact = true,
                                    pawed = pawed, pawing = pawing, pawAllowed = pawAllowed,
                                    shareAllowed = shareAllowed, onShare = ::share, onPaw = ::paw,
                                )
                            }
                        }
                    }

                    live.images.size > 1 -> item("gallery") {
                        // 多图：铺成 2 列圆角瓦片，而不是把每张都拉成整列高度
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val tileH = ((maxWidth - 30.dp) / 2f) * 0.74f
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                live.images.chunked(2).forEach { row ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        row.forEach { url ->
                                            Box(
                                                Modifier
                                                    .weight(1f)
                                                    .height(tileH)
                                                    .clip(MaterialTheme.shapes.medium)
                                                    .background(
                                                        MaterialTheme.colorScheme.surfaceContainerLow,
                                                    ),
                                            ) {
                                                AsyncImage(
                                                    model = url,
                                                    contentDescription = null,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop,
                                                )
                                            }
                                        }
                                        if (row.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                                Text(
                                    "共 ${live.images.size} 张 · 大图到网页版看",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }

                    live.images.size == 1 -> item("single") {
                        FitImage(
                            url = live.images.first(),
                            ratio = live.aspect.coerceIn(0.6f, 1.8f),
                            maxHeight = heroHeight,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                // 正文/作者/话题无论如何都要渲染：纯文字帖以前会整块消失
                if (!twoPane) {
                    item("body") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Column(Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                                InfoBlock(
                                    live, onOpenProfile, compact = false,
                                    pawed = pawed, pawing = pawing, pawAllowed = pawAllowed,
                                    shareAllowed = shareAllowed, onShare = ::share, onPaw = ::paw,
                                )
                            }
                        }
                    }
                }

                if (more.isNotEmpty()) {
                    item("more-title") {
                        HorizontalDivider(Modifier.padding(horizontal = 4.dp))
                        Text(
                            "更多探索",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(
                                start = 4.dp, end = 4.dp, top = 16.dp, bottom = 6.dp,
                            ),
                        )
                    }
                    if (twoPane) {
                        // 两栏详情下「更多探索」也铺成两列，别在宽屏里又缩成一条
                        items(more.chunked(2)) { pair ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { p ->
                                    Box(Modifier.weight(1f)) {
                                        PostCard(
                                            post = p,
                                            onClick = { origin -> onOpenPost(p, origin) },
                                            onAuthor = {},
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    } else {
                        items(more, key = { "m-" + it.id }) { p ->
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                Box(
                                    Modifier
                                        .widthIn(max = 680.dp)
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                ) {
                                    PostCard(
                                        post = p,
                                        onClick = { origin -> onOpenPost(p, origin) },
                                        onAuthor = {},
                                    )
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

/**
 * 图片按真实比例整幅展示：宽、高都给上限，取放得下的最大尺寸居中摆放。
 * 不用 fillMaxWidth + Fit —— 那样竖图两侧会露出两块底色灰板。
 */
@Composable
private fun FitImage(
    url: String?,
    ratio: Float,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
) {
    if (url.isNullOrBlank()) return
    BoxWithConstraints(modifier) {
        val h = (maxWidth / ratio).coerceAtMost(maxHeight)
        // 必须铺满再裁：ContentScale.Fit 会在框内留白，图片自身的直角就露出来了
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().height(h),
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

/** 作者行 / 正文 / 话题 / 计数：单栏与两栏共用同一份内容 */
@Composable
private fun InfoBlock(
    live: TodayPost,
    onOpenProfile: (Profile) -> Unit,
    compact: Boolean,
    pawed: Boolean = false,
    pawing: Boolean = false,
    pawAllowed: Boolean = true,
    shareAllowed: Boolean = true,
    onShare: () -> Unit = {},
    onPaw: () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(
                start = if (compact) 0.dp else 20.dp,
                end = if (compact) 0.dp else 20.dp,
                top = if (compact) 4.dp else 16.dp,
                bottom = if (compact) 4.dp else 16.dp,
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { onOpenProfile(live.user) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(live.user.avatar, AvatarSize.row)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    live.user.displayName.ifBlank { "兽兽" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        niceDate(live.date),
                        "@${live.user.username}".takeIf { live.user.username.isNotBlank() },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (live.text.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(live.text, style = MaterialTheme.typography.bodyLarge)
        }

        if (live.topics.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            TopicChips(live.topics.map { "#${it.name}" })
        }

        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 击爪回弹：只在状态真的翻转时弹一次，进页面时不弹
            val bounce = remember { Animatable(1f) }
            var prevPawed by remember { mutableStateOf(pawed) }
            LaunchedEffect(pawed) {
                if (pawed != prevPawed) {
                    prevPawed = pawed
                    if (Motion.enabled && pawed) {
                        bounce.snapTo(1.5f)
                        bounce.animateTo(1f, Motion.soft())
                    }
                }
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = pawAllowed && !pawing) { onPaw() }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Pets, "击爪",
                    Modifier
                        .size(17.dp)
                        .graphicsLayer {
                            scaleX = bounce.value
                            scaleY = bounce.value
                        },
                    tint = if (pawed) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${live.likes}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (pawed) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(18.dp))
            Text(
                "${live.views} 次浏览",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(18.dp))
            Text(
                "${live.comments} 评论",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (shareAllowed) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Share, "分享",
                        Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            if (pawAllowed) {
                "击爪走网页版同一接口（POST /today/{id}/paw/toggle）；Today 没有评论接口，服务端 /today/{id}/comments 直接 404"
            } else {
                "「Today 互动」扩展已关闭，击爪只显示数字。可在 设置 → 扩展 里打开"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicChips(items: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { t ->
            AssistChip(onClick = {}, label = { Text(t) })
        }
    }
}
