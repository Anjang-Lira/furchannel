package com.lira.furchannel.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost

/**
 * 随机吸兽：今天流 + 探索图墙混成一个池子，随机抽一条给你看。
 * 信息流看腻了就换一只 —— 这是网页版做不到的事。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RandomScreen(
    api: FurApi,
    onBack: () -> Unit,
    onOpenPost: (TodayPost, Rect?) -> Unit,
    onOpenProfile: (Profile) -> Unit,
) {
    var pool by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var onlyImage by remember { mutableStateOf(true) }
    var bounds by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        error = null
        val a = runCatching { api.todayFeed(50) }.getOrDefault(emptyList())
        val b = runCatching { api.exploreFeed(50) }.getOrDefault(emptyList())
        val all = (a + b).distinctBy { it.id }
        if (all.isEmpty()) error = "没取到内容，检查网络后重试"
        pool = all.shuffled()
        loading = false
    }

    val deck = remember(pool, onlyImage) {
        if (onlyImage) pool.filter { it.images.isNotEmpty() } else pool
    }
    val current = deck.getOrNull(index % deck.size.coerceAtLeast(1))

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "返回") }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text("随机吸兽", style = MaterialTheme.typography.titleLarge)
                Text(
                    "池子 ${deck.size} 条 · 今天 + 探索",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilterChip(
                selected = onlyImage,
                onClick = { onlyImage = !onlyImage },
                label = { Text("只看有图") },
                leadingIcon = { Icon(Icons.Filled.FilterAlt, null, Modifier.size(16.dp)) },
            )
        }

        if (loading) {
            StateBox(loading = true, error = null, empty = null)
            return@Column
        }
        if (error != null) {
            StateBox(loading = false, error = error, empty = null, onRetry = {
                loading = true
                error = null
                pool = emptyList()
                index = 0
            })
            if (pool.isEmpty()) return@Column
        }
        if (current == null) {
            StateBox(loading = false, error = null, empty = "这个筛选下没有内容")
            return@Column
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            AnimatedContent(
                targetState = current.id,
                transitionSpec = {
                    (slideInVertically(tween(260)) { it / 12 } + fadeIn(tween(220))) togetherWith
                        fadeOut(tween(120))
                },
                label = "random-card",
            ) { _ ->
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .onGloballyPositioned { bounds = it.boundsInWindow() }
                        .clickable { onOpenPost(current, bounds) },
                ) {
                    if (current.images.isNotEmpty()) {
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val ratio = current.aspect.coerceIn(0.62f, 1.6f)
                            val h = (maxWidth / ratio).coerceAtMost(420.dp)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(h)
                                    .clip(MaterialTheme.shapes.large)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncImage(
                                    model = current.images.first(),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
                    }
                    Column(Modifier.padding(16.dp)) {
                        if (current.text.isNotBlank()) {
                            Text(
                                current.text,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(current.user.avatar, 28.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    current.user.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                                if (current.user.username.isNotBlank()) {
                                    Text(
                                        "@${current.user.username}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Text(
                                "${current.likes} 击爪 · ${current.views} 浏览",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }

            /* 作者卡：顺手把人看了 */
            if (current.user.username.isNotBlank()) {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clickable { onOpenProfile(current.user) },
                ) {
                    ListItem(
                        headlineContent = { Text("看 ${current.user.displayName} 的主页") },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    current.user.species?.takeIf { it.isNotBlank() },
                                    current.user.location?.takeIf { it.isNotBlank() },
                                ).joinToString(" · ").ifBlank { "资料 · 时间线 · 扩列" },
                            )
                        },
                        leadingContent = {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Pets, null,
                                    Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        },
                        trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                        colors = ListItemDefaults.colors(
                            containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        ),
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = { index = (index + 1).coerceAtLeast(0) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Shuffle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("换一只")
                }
                OutlinedButton(
                    onClick = { onOpenPost(current, bounds) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("打开详情")
                }
            }

            Text(
                "池子来自 /api/today/feed 与 /api/today/explore，每次进页面重新洗牌",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
