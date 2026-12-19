package com.lira.furchannel.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayItem

/**
 * 兽兽主页：官方 TopAppBar + 横幅 + 资料 + 简介 + 兴趣 + 社交 + 时间线。
 * 时间线是信息流卡片（不是相册网格）。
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
) {
    var p by remember(profileKey) { mutableStateOf(seed) }
    var timeline by remember(profileKey) { mutableStateOf<List<TodayItem>>(emptyList()) }
    var loading by remember(profileKey) { mutableStateOf(true) }
    var err by remember(profileKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(profileKey) {
        loading = true
        runCatching { api.user(profileKey) }.onSuccess { p = it }
        runCatching { api.today(p.id.ifBlank { profileKey }) }
            .onSuccess { timeline = it }
            .onFailure { err = it.message }
        loading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "返回") }
                },
                actions = {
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
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (!p.banner.isNullOrBlank()) {
                item("banner") {
                    AsyncImage(
                        model = p.banner,
                        contentDescription = null,
                        modifier = Modifier.fillMaxWidth().height(170.dp),
                        contentScale = ContentScale.Crop,
                    )
                }
            }

            item("head") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(if (p.banner.isNullOrBlank()) 8.dp else 12.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Avatar(p.avatar, 84.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    p.displayName.ifBlank { "兽兽" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (p.verified) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.Filled.Verified,
                                        "已认证",
                                        Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Text(
                                "@${p.username}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // 统计
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        StatBlock("${p.views}", "浏览")
                        StatBlock("${p.likes}", "获赞")
                        StatBlock("Lv${p.level}", "等级")
                    }

                    val meta = listOfNotNull(
                        p.species?.takeIf { it.isNotBlank() },
                        p.location?.takeIf { it.isNotBlank() },
                        p.birthday?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (!p.intro.isNullOrBlank() && !p.intro!!.startsWith("这只兽兽很神秘")) {
                        Spacer(Modifier.height(12.dp))
                        Text(p.intro!!, style = MaterialTheme.typography.bodyLarge)
                    }

                    if (p.interests.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            p.interests.take(12).forEach { i ->
                                SuggestionChip(onClick = {}, label = { Text(i) })
                            }
                        }
                    }
                }
            }

            if (p.socials.isNotEmpty()) {
                item("social-label") {
                    Text(
                        "社交账号",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(p.socials, key = { it.name + it.url }) { s ->
                    ListItem(
                        headlineContent = { Text(s.name) },
                        supportingContent = {
                            Text(s.url, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        leadingContent = { Icon(Icons.Filled.Link, null) },
                        modifier = Modifier.padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(
                            containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        ),
                    )
                }
            }

            item("tl-label") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("时间线", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (timeline.isNotEmpty()) {
                        Text(
                            "${timeline.size} 条",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            err ?: if (loggedIn) "还没有发过 Today" else "登录后可以看到 TA 的时间线",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!loggedIn) {
                            Spacer(Modifier.height(10.dp))
                            FilledTonalButton(onClick = onLogin) { Text("登录兽频道") }
                        }
                    }
                }
                else -> items(timeline, key = { it.id }) { item ->
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
                        TimelineCard(item)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBlock(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 一条 Today：卡片式，图 4:3，文案与击爪在下 */
@Composable
private fun TimelineCard(item: TodayItem) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            val img = item.images.firstOrNull()
            if (!img.isNullOrBlank()) {
                Box {
                    AsyncImage(
                        model = img,
                        contentDescription = null,
                        modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                        contentScale = ContentScale.Crop,
                    )
                    if (item.images.size > 1) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                        ) {
                            Text(
                                "${item.images.size} 张",
                                style = MaterialTheme.typography.labelSmall,
                                color = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(14.dp)) {
                if (item.text.isNotBlank()) {
                    Text(
                        item.text,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        niceDate(item.time) ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Filled.Pets,
                        null,
                        Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "${item.likes}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
