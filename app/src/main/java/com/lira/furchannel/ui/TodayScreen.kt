package com.lira.furchannel.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayItem
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp
import com.lira.furchannel.data.WebFeed
import com.lira.furchannel.data.toPost
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/**
 * 首页：手机版单列信息流（Google Discover 的形态）。
 * 一张帖子一张卡，图固定 4:3，文案 16sp，卡片之间 12dp。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    api: FurApi,
    vdp: Vdp? = null,
    onOpenProfile: (Profile) -> Unit,
    onOpenPost: (TodayPost, Rect?) -> Unit,
    onRandom: () -> Unit = {},
    /** 发帖扩展开着才给：null 表示不显示入口 */
    onCompose: (() -> Unit)? = null,
    /** 第二个数据源：网页版首屏。null 表示还没准备好 */
    webFeed: WebFeed? = null,
    /** 外部要求刷新（比如刚发完一条），值一变就重拉 */
    refreshKey: Int = 0,
    /** 自己的档案。非空才在顶部给「我的名片」入口 */
    me: Profile? = null,
    onOpenBadge: () -> Unit = {},
) {
    var posts by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var offline by remember { mutableStateOf(false) }
    // 刷新失败要单独说：列表里有旧数据时，之前这个错误是彻底看不见的
    var refreshError by remember { mutableStateOf<String?>(null) }
    var refreshedAt by remember { mutableLongStateOf(0L) }
    var loadedOnce by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    var webOnly by remember { mutableIntStateOf(0) }

    suspend fun load(isRefresh: Boolean) = coroutineScope {
        if (isRefresh) refreshing = true else loading = true
        error = null
        refreshError = null

        // 两个源并行：接口给结构与详情，网页版给真实首屏顺序与它独有的新帖
        val webJob = webFeed?.let { wf ->
            async { runCatching { wf.cards(18) }.getOrNull() }
        }

        // 刷新带时间戳，确保真的打到服务器而不是缓存
        val publicFeed = runCatching {
            api.todayFeed(30, bust = if (isRefresh) System.currentTimeMillis() else 0L)
        }

        val proxyTopics = if (vdp?.configured == true) {
            runCatching { vdp.feed(null, 30).first }.getOrNull()
                ?.associate { it.id to it.topics }
                .orEmpty()
        } else emptyMap()

        // 网页版首屏最坏要二十来秒（14s 等首卡 + 两次滚动 + 6s 提取）。
        // 不能拿它当首屏门槛：最多等 3.5 秒，超时就先上接口数据，其余让它自己取消。
        val webCards = webJob?.let { job ->
            val got = withTimeoutOrNull(3_500) { job.await() }
            job.cancel()
            got
        }
        val webPosts = webCards?.map { it.toPost() }.orEmpty()

        publicFeed
            .onSuccess { list ->
                offline = api.servedFromCache
                val apiPosts = list.map { p ->
                    val t = proxyTopics[p.id]
                    if (t.isNullOrEmpty()) p else p.copy(topics = t)
                }
                val apiIds = apiPosts.map { it.id }.toSet()
                val byId = apiPosts.associateBy { it.id }
                val byUuid = apiPosts.filter { it.uuid.isNotBlank() }.associateBy { it.uuid }
                // 网页顺序优先；同一个帖子有接口版本就用接口版本（头像、比例、话题都全）
                val resolved = webPosts.map { w -> byUuid[w.uuid] ?: byId[w.id] ?: w }
                val usedApiIds = resolved.mapNotNull { r -> r.id.takeIf { it in apiIds } }.toSet()
                val ordered = resolved + apiPosts.filter { it.id !in usedApiIds }
                webOnly = ordered.count { it.id !in apiIds }
                posts = ordered
                loadedOnce = true
            }
            .onFailure {
                val msg = it.message ?: "加载失败，检查网络"
                if (webPosts.isNotEmpty()) {
                    // 接口挂了但有网页源：先让人看到内容，别整页报错
                    posts = webPosts
                    webOnly = webPosts.size
                    loadedOnce = true
                    refreshError = "接口失败（$msg），当前显示网页版首屏"
                } else if (posts.isEmpty()) {
                    error = msg
                } else {
                    refreshError = msg
                }
            }

        // 缺头像的（多为网页独有）先用公开用户接口补 —— 匿名就能读，不依赖登录
        if (publicFeed.isSuccess) {
            val noAvatar = posts.filter { it.user.avatar.isNullOrBlank() && it.user.username.isNotBlank() }
            if (noAvatar.isNotEmpty()) {
                launch {
                    val fixed = noAvatar.mapNotNull { p ->
                        runCatching { api.user(p.user.username) }.getOrNull()?.let { prof ->
                            p.user.username to (prof.avatar ?: p.user.avatar)
                        }
                    }.filter { it.second != null }.toMap()
                    if (fixed.isNotEmpty()) {
                        posts = posts.map { p ->
                            val a = fixed[p.user.username] ?: return@map p
                            p.copy(user = p.user.copy(avatar = a))
                        }
                    }
                }
            }
        }

        // 网页独有的帖子没有头像、也没有图片比例：按 id/uuid 回查一次详情补齐（最多 8 条）
        if (publicFeed.isSuccess) {
            val need = posts.filter { it.user.avatar.isNullOrBlank() && it.id.isNotBlank() }
            if (need.isNotEmpty()) {
                launch {
                    val fixed = need.take(8).mapNotNull { p ->
                        val key = p.uuid.ifBlank { p.id }
                        runCatching { api.postDetail(p.id).first }.getOrNull()?.let { r ->
                            key to p.copy(
                                id = r.id.ifBlank { p.id },
                                uuid = r.uuid.ifBlank { key },
                                user = r.user.copy(nickname = r.user.nickname.ifBlank { p.user.nickname }),
                                images = p.images.ifEmpty { r.images },
                                aspect = if (r.aspect > 0f) r.aspect else p.aspect,
                                likes = if (r.likes > 0) r.likes else p.likes,
                                views = if (r.views > 0) r.views else p.views,
                                topics = r.topics.ifEmpty { p.topics },
                            )
                        }
                    }.toMap()
                    if (fixed.isNotEmpty()) {
                        posts = posts.map { fixed[it.uuid.ifBlank { it.id }] ?: it }
                    }
                }
            }
        }

        if (publicFeed.isSuccess) refreshedAt = System.currentTimeMillis()
        loading = false
        refreshing = false
    }

    LaunchedEffect(Unit) { if (!loadedOnce) load(false) }
    LaunchedEffect(refreshKey) { if (refreshKey > 0 && !refreshing) load(true) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = Pad.screen, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("今天", style = MaterialTheme.typography.headlineMedium)
                if (refreshedAt > 0L && !refreshing) {
                    Text(
                        "更新于 " + android.text.format.DateFormat.format("HH:mm:ss", refreshedAt) +
                            if (webOnly > 0) " · 网页源补 $webOnly 条" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onCompose != null) {
                IconButton(onClick = onCompose) {
                    Icon(
                        Icons.Filled.Edit, "发 Today",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onRandom) {
                Icon(Icons.Filled.Shuffle, "随机吸兽", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { if (!refreshing) scope.launch { load(true) } }) {
                if (refreshing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        Icons.Filled.Refresh, "刷新",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        refreshError?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "刷新失败：$msg",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { scope.launch { load(true) } }) { Text("重试") }
                    IconButton(onClick = { refreshError = null }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.Close, "关闭",
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }

        if (offline && posts.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.CloudOff, null,
                        Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "离线缓存：这是上次同步的今天，网络恢复后下拉刷新",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        if (loading && posts.isEmpty()) {
            // 动效开着走骨架屏：占位块和真卡片同形同高，数据到了原地收成内容
            if (Motion.enabled) SkeletonFeed() else StateBox(loading = true, error = null, empty = null)
            return@Column
        }
        if (error != null && posts.isEmpty()) {
            StateBox(
                loading = false,
                error = error,
                empty = null,
                onRetry = { scope.launch { load(false) } },
            )
            return@Column
        }
        if (posts.isEmpty()) {
            StateBox(loading = false, error = null, empty = "今天还没有人发动态")
            return@Column
        }

        // 名片钉在这里：不滚动、不位移，下面列表自己滚自己的
        me?.let { self ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                MyBadgeEntry(
                    me = self,
                    onClick = onOpenBadge,
                    modifier = Modifier.padding(start = Pad.screen, end = Pad.screen, top = Gap.s, bottom = Gap.s),
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { load(true) } },
            modifier = Modifier.weight(1f),
        ) {
            // 视口按卡片宽度内缩、顶边给 20dp 圆角：内容滑到这条线时，
            // 切口两端顺着卡片圆角收进去，而不是被一刀切平（与其它页面同一个外壳）
            ListViewport {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                    verticalArrangement = Arrangement.spacedBy(Gap.m),
                ) {
                    itemsIndexed(posts, key = { _, p -> p.id }) { i, post ->
                        PostCard(
                            post = post,
                            index = i,
                            onClick = { origin -> onOpenPost(post, origin) },
                            onAuthor = { onOpenProfile(post.user) },
                        )
                    }
                }
            }
        }
    }
}

/** 单条帖子卡片 */
@Composable
internal fun PostCard(
    post: TodayPost,
    onClick: (Rect?) -> Unit,
    onAuthor: () -> Unit,
    index: Int = 0,
) {
    val img = post.images.firstOrNull()
    // 首屏前 5 张错峰上浮：只在进入组合时跑一次，滚动回来不再重播
    val enter = remember { Animatable(if (Motion.enabled && index in 0..4) 0f else 1f) }
    LaunchedEffect(index) {
        if (Motion.enabled && index in 0..4) {
            delay(Motion.stagger(index))
            enter.animateTo(1f, Motion.pop())
        } else {
            enter.snapTo(1f)
        }
    }
    // 记下卡片在窗口里的位置，交给「从哪来到哪去」的展开动画当起点
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Card(
        onClick = { onClick(bounds) },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                // 动画值只在 draw 阶段读：不触发重组，也不触发重新布局
                val p = enter.value
                if (p < 1f) {
                    translationY = (1f - p) * 12.dp.toPx()
                    alpha = 0.2f + 0.8f * p
                }
            }
            .onGloballyPositioned { bounds = it.boundsInWindow() },
    ) {
        Column(Modifier.padding(14.dp)) {
            // 作者行
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(CircleShape).clickable(onClick = onAuthor)) {
                    Avatar(post.user.avatar, AvatarSize.row)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        post.user.displayName.ifBlank { "兽兽" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(niceDate(post.date), "@${post.user.username}".takeIf {
                            post.user.username.isNotBlank()
                        }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            if (!img.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                // 卡片图给个高度上限：大屏上一张竖图不该占满整屏。
                // 超出时把显示比例往下拉（Crop 掉边上），而不是让卡片无限变高。
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val maxH = 460.dp
                    val minRatio = maxWidth / maxH
                    val raw = post.aspect.takeIf { it.isFinite() && it > 0f } ?: (4f / 3f)
                    val ratio = raw.coerceIn(0.7f, 1.6f).coerceAtLeast(minRatio)
                    // 形状交给 Surface 定：内容一定被裁进圆角，跟图片本身的比例无关
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth().aspectRatio(ratio),
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = img,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                            if (post.images.size > 1) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                                ) {
                                    Text(
                                        "${post.images.size} 张",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (post.text.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    post.text,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (post.topics.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    post.topics.take(3).forEach { t ->
                        AssistChip(
                            onClick = {},
                            label = { Text("#${t.name}", style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }

            // 指标行
            if (post.likes > 0 || post.views > 0) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Pets,
                        contentDescription = "击爪",
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "${post.likes}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "${post.views} 次浏览",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 号主的时间线条目转成首页同款的数据形态：时间线 = 号主发过的 Today 汇总 */
internal fun TodayItem.asPost(owner: Profile): TodayPost = TodayPost(
    id = id,
    text = text,
    images = images,
    user = owner,
    likes = likes,
    comments = 0,
    views = 0,
    date = time,
    aspect = 4f / 3f,
)

internal fun niceDate(s: String?): String? {
    if (s == null || s.length < 10) return s
    return runCatching {
        val m = s.substring(5, 7).trimStart('0')
        val d = s.substring(8, 10).trimStart('0')
        "${m}月${d}日"
    }.getOrNull()
}

/**
 * 首屏骨架：形状、内边距、圆角都跟真卡片一致。
 * 整块只用一个 graphicsLayer 做呼吸，脉冲值在 draw 阶段读，不产生每帧重组。
 */
@Composable
private fun SkeletonFeed() {
    val pulse = rememberInfiniteTransition(label = "skeleton")
    val a by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    ListViewport {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = Gap.s)
                .graphicsLayer { alpha = if (Motion.enabled) a else 0.6f },
            verticalArrangement = Arrangement.spacedBy(Gap.m),
        ) {
            repeat(3) { i -> SkeletonCard(i) }
        }
    }
}

@Composable
private fun SkeletonCard(index: Int) {
    val fill = MaterialTheme.colorScheme.surfaceContainerHighest
    val tone = MaterialTheme.colorScheme.surfaceContainerLow
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = tone),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(AvatarSize.row)
                        .clip(CircleShape)
                        .background(fill),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.32f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(fill),
                    )
                    Spacer(Modifier.height(7.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(0.22f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(fill.copy(alpha = 0.6f)),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            // 图区跟真卡片同一个高度上限：真卡 460dp 封顶，骨架也封顶，
            // 否则大窗口下单张占位比后续内容高一截，数据一到整页会往上蹿一下
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val maxH = 460.dp
                val minRatio = maxWidth / maxH
                val base = if (index % 2 == 0) 1.4f else 1f
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(base.coerceAtLeast(minRatio))
                        .clip(MaterialTheme.shapes.large)
                        .background(fill),
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.82f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(fill),
            )
            Spacer(Modifier.height(7.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.46f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(fill),
            )
        }
    }
}
