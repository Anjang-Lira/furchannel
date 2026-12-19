package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import com.lira.furchannel.data.Vdp

/**
 * 帖子详情：官方 TopAppBar + 沉浸大图 + 内容 + 同作者/更多探索。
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
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("今天", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "返回") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            // 大图
            item("images") {
                post.images.forEachIndexed { index, url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(post.aspect.coerceIn(0.75f, 1.6f))
                            .then(if (index == 0) Modifier else Modifier.padding(top = 2.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
            }

            // 作者 + 正文
            item("body") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        Modifier
                            .clip(MaterialTheme.shapes.large)
                            .clickable { onOpenProfile(post.user) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(post.user.avatar, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                post.user.displayName.ifBlank { "兽兽" },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                listOfNotNull(niceDate(post.date), "@${post.user.username}".takeIf {
                                    post.user.username.isNotBlank()
                                }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (post.text.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(post.text, style = MaterialTheme.typography.bodyLarge)
                    }

                    if (post.topics.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            post.topics.take(4).forEach { t ->
                                AssistChip(
                                    onClick = {},
                                    label = { Text("#${t.name}") },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Pets,
                            contentDescription = "击爪",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${post.likes} 击爪",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(
                            "${post.views} 次浏览",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item("divider") {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}
