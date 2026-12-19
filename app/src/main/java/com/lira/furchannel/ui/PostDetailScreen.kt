package com.lira.furchannel.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Topic
import com.lira.furchannel.data.Vdp

/**
 * 帖子详情页，对齐官方形态：
 * 顶部沉浸大图 → 日期·浏览 → 大标题 → 作者 → 击爪/分享/更多 三按钮 → 更多探索内容（双列瀑布）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    api: FurApi,
    vdp: Vdp? = null,
    post: TodayPost,
    onBack: () -> Unit,
    onOpenProfile: (Profile) -> Unit,
    onOpenPost: (TodayPost) -> Unit = {},
) {
    val ctx = LocalContext.current
    var reco by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var menuOpen by remember { mutableStateOf(false) }
    var fullImage by remember { mutableStateOf<String?>(null) }
    var topics by remember(post.id) { mutableStateOf(post.topics) }

    LaunchedEffect(post.id) {
        runCatching { api.exploreFeed(20) }
            .onSuccess { list -> reco = list.filter { it.id != post.id }.take(12) }
        // 话题圈只有开放平台给
        if (vdp?.configured == true && topics.isEmpty()) {
            runCatching { vdp.todayDetail(post.id) }
                .onSuccess { (one, _) ->
                    val t = one?.topics.orEmpty()
                    if (t.isNotEmpty()) topics = t
                }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
      Box(Modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 30.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalItemSpacing = 10.dp,
        ) {
            // 顶部大图
            item(span = StaggeredGridItemSpan.FullLine) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp)
                        .clipToBounds()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    val img = post.images.firstOrNull()
                    if (!img.isNullOrBlank()) {
                        AsyncImage(
                            model = img,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(post.aspect.coerceIn(0.66f, 1.5f))
                                .clickable { fullImage = img },
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            Modifier.fillMaxWidth().height(220.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("纯文字动态", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // 元信息 + 标题 + 作者
            item(span = StaggeredGridItemSpan.FullLine) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        listOfNotNull(niceDate(post.date), if (post.views > 0) "${post.views}浏览" else null)
                            .joinToString(" · "),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (post.text.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            post.text,
                            fontSize = 23.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onOpenProfile(post.user) },
                    ) {
                        Avatar(post.user.avatar, 26.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            post.user.displayName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "@${post.user.username}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TopicRow(topics)
                }
            }

            // 其余图片
            if (post.images.size > 1) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column(
                        Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        post.images.drop(1).forEach { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { fullImage = url },
                                contentScale = ContentScale.FillWidth,
                            )
                        }
                    }
                }
            }

            // 击爪 / 分享 / 更多
            item(span = StaggeredGridItemSpan.FullLine) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ActionTile(
                        icon = Icons.Filled.Pets,
                        value = "${post.likes}",
                        label = "击爪",
                        modifier = Modifier.weight(1f),
                    ) {
                        Toast.makeText(ctx, "只读客户端：击爪需要在官方 App 里点", Toast.LENGTH_SHORT).show()
                    }
                    ActionTile(
                        icon = Icons.Filled.Share,
                        value = "",
                        label = "分享",
                        modifier = Modifier.weight(1f),
                    ) {
                        val text = buildString {
                            append(post.text)
                            append("\n—— ")
                            append(post.user.displayName)
                            if (post.user.username.isNotBlank()) append(" @${post.user.username}")
                        }
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        ctx.startActivity(Intent.createChooser(send, "分享这条 Today"))
                    }
                    Box(Modifier.weight(1f)) {
                        ActionTile(
                            icon = Icons.Filled.MoreHoriz,
                            value = "",
                            label = "更多",
                            modifier = Modifier.fillMaxWidth(),
                        ) { menuOpen = true }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("复制文案", fontSize = 13.sp) },
                                onClick = {
                                    menuOpen = false
                                    val clip = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                            as android.content.ClipboardManager
                                    clip.setPrimaryClip(
                                        android.content.ClipData.newPlainText("today", post.text)
                                    )
                                    Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("在浏览器打开主页", fontSize = 13.sp) },
                                onClick = {
                                    menuOpen = false
                                    val u = "https://fursuit.tv/@${Uri.encode(post.user.username)}"
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                                },
                            )
                        }
                    }
                }
            }

            // 更多探索内容
            item(span = StaggeredGridItemSpan.FullLine) {
                Text(
                    "更多探索内容",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
                )
            }

            items(reco, key = { "r" + it.id }) { p ->
                RecoTile(p) { onOpenPost(p) }
            }
        }

        // 悬浮返回
        Box(
            Modifier
                .padding(start = 12.dp, top = 12.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                "返回",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    }

    fullImage?.let { url ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { fullImage = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier.fillMaxSize().background(Color.Black).clickable { fullImage = null },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

/** 官方详情页的「@绘画 3个话题圈」，这里按话题逐个列出 */
@Composable
private fun TopicRow(topics: List<Topic>) {
    if (topics.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        topics.take(4).forEach { t ->
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    if (t.count > 0) "#${t.name} ${t.count}" else "#${t.name}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            Modifier.clickable(onClick = onClick).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, null, modifier = Modifier.size(18.dp))
            if (value.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(value, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RecoTile(p: TodayPost, onClick: () -> Unit) {
    val img = p.images.firstOrNull()
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (!img.isNullOrBlank()) {
          Box {
            AsyncImage(
                model = img,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(p.aspect),
                contentScale = ContentScale.Crop,
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 7.dp),
            ) {
                Text(
                    p.user.displayName,
                    fontSize = 10.5.sp,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (p.text.isNotBlank()) {
                    Text(
                        p.text,
                        fontSize = 10.5.sp,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
          }
        } else {
            Text(
                p.text,
                fontSize = 12.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}
