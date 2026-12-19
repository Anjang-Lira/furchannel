package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp

/**
 * 帖子详情：沉浸大图（按真实比例，不裁切）+ 作者 + 正文 + 话题 + 指标 + 更多探索。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailScreen(
    api: FurApi,
    vdp: Vdp? = null,
    post: TodayPost,
    onBack: () -> Unit,
    onOpenProfile: (Profile) -> Unit,
    onOpenPost: (TodayPost) -> Unit,
) {
    var more by remember(post.id) { mutableStateOf<List<TodayPost>>(emptyList()) }

    // 官方详情页底部的「更多探索」：只有开放平台有这个接口，拿不到就不显示
    LaunchedEffect(post.id) {
        if (vdp?.configured != true) return@LaunchedEffect
        runCatching { vdp.todayDetail(post.id) }
            .onSuccess { (_, list) -> more = list.filter { it.id != post.id }.take(6) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(post.user.displayName.ifBlank { "今天" }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    if (post.user.username.isNotBlank()) {
                        IconButton(onClick = { onOpenProfile(post.user) }) {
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
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            post.images.forEachIndexed { i, url ->
                item("img-$i") {
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (post.images.size == 1) post.aspect.coerceIn(0.6f, 1.8f) else 1f),
                        contentScale = ContentScale.Fit,
                    )
                }
            }

            item("body") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(post.user) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(post.user.avatar, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                post.user.displayName.ifBlank { "兽兽" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                listOfNotNull(
                                    niceDate(post.date),
                                    "@${post.user.username}".takeIf {
                                        post.user.username.isNotBlank()
                                    },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (post.text.isNotBlank()) {
                        Spacer(Modifier.height(16.dp))
                        Text(post.text, style = MaterialTheme.typography.bodyLarge)
                    }

                    if (post.topics.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        FlowRowChips(post.topics.map { "#${it.name}" })
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Pets, "击爪",
                            Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${post.likes}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(18.dp))
                        Text(
                            "${post.views} 次浏览",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(18.dp))
                        Text(
                            "${post.comments} 评论",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        "本客户端只读：击爪、评论请到网页版",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }

            if (more.isNotEmpty()) {
                item("more-title") {
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                    Text(
                        "更多探索",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
                    )
                }
                items(more, key = { "m-" + it.id }) { p ->
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        PostCard(post = p, onClick = { onOpenPost(p) }, onAuthor = {})
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowChips(items: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { t ->
            AssistChip(onClick = {}, label = { Text(t) })
        }
    }
}
