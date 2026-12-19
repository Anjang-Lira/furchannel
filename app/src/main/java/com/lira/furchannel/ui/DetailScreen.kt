package com.lira.furchannel.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayItem

@OptIn(ExperimentalMaterial3Api::class)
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
    val ctx = LocalContext.current
    var p by remember { mutableStateOf(seed) }
    var loading by remember { mutableStateOf(true) }
    var fail by remember { mutableStateOf<String?>(null) }
    var todays by remember { mutableStateOf<List<TodayItem>>(emptyList()) }
    var todayLoading by remember { mutableStateOf(false) }
    var todayMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(profileKey) {
        runCatching { api.user(profileKey) }
            .onSuccess { p = it; fail = null }
            .onFailure { fail = it.message ?: "加载失败" }
        loading = false
    }

    LaunchedEffect(loggedIn) {
        if (!loggedIn) {
            todayMsg = "登录后可查看 TA 的今日动态"
            return@LaunchedEffect
        }
        todayLoading = true
        runCatching { api.today(p.id) }
            .onSuccess {
                todays = it
                todayMsg = if (it.isEmpty()) "TA 最近没有发布动态" else null
            }
            .onFailure { todayMsg = it.message ?: "动态加载失败" }
        todayLoading = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(p.displayName, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { onToggleFav(p) }) {
                        Icon(
                            if (isFav) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            "收藏",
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
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {

            item { Banner(p) }

            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(Modifier.offset(y = (-28).dp)) {
                        Box(
                            Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(3.dp)
                        ) {
                            Avatar(p.avatar, 82.dp)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                p.displayName,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (p.verified) {
                                Spacer(Modifier.width(6.dp))
                                AssistChip(
                                    onClick = {},
                                    label = { Text("已认证", fontSize = 10.sp) },
                                )
                            }
                        }
                        Text(
                            "@${p.username}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (loading && fail == null) {
                item {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                }
            }
            if (fail != null) {
                item {
                    Text(
                        fail!!,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            item { MetaChips(p) }

            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Stat("浏览", p.views)
                    Spacer(Modifier.width(20.dp))
                    Stat("喜欢", p.likes)
                    Spacer(Modifier.width(20.dp))
                    Stat("等级", p.level)
                }
            }

            if (!p.intro.isNullOrBlank()) {
                item {
                    SectionTitle("简介")
                    Text(
                        p.intro!!,
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }

            if (p.characters.isNotEmpty()) {
                item { SectionTitle("角色") }
                items(p.characters) { c ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(c.name, fontSize = 13.sp)
                        c.gender?.let {
                            Spacer(Modifier.width(6.dp))
                            Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item { Spacer(Modifier.height(10.dp)) }
            }

            if (p.images.isNotEmpty()) {
                item { SectionTitle("返图") }
                items(p.images.chunked(3)) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)) {
                        row.forEach { url ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                AsyncImage(
                                    model = url,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                item { Spacer(Modifier.height(10.dp)) }
            }

            if (p.socials.isNotEmpty()) {
                item { SectionTitle("联系方式") }
                items(p.socials) { s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(s.url))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.OpenInNew,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(s.name, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(
                            s.url.take(34),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                item { Spacer(Modifier.height(10.dp)) }
            }

            item { SectionTitle("今日动态") }

            if (todayLoading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    }
                }
            } else if (todayMsg != null) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            todayMsg!!,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (!loggedIn) {
                            TextButton(onClick = onLogin) { Text("去登录", fontSize = 12.sp) }
                        }
                    }
                }
            } else {
                items(todays) { t ->
                    TodayCard(t)
                }
            }
        }
    }
}

@Composable
private fun Banner(p: Profile) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(132.dp)
            .background(
                Brush.linearGradient(
                    listOf(cs.primaryContainer, cs.surfaceVariant)
                )
            )
    ) {
        if (!p.banner.isNullOrBlank()) {
            AsyncImage(
                model = p.banner,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaChips(p: Profile) {
    val chips = buildList {
        p.species?.takeIf { it.isNotBlank() }?.let { add("物种 · $it") }
        p.maker?.takeIf { it.isNotBlank() }?.let { add("装师 · $it") }
        p.location?.takeIf { it.isNotBlank() }?.let { add(it) }
        p.birthday?.takeIf { it.length >= 10 }?.let { add("生日 · ${it.take(10)}") }
        p.destinations.forEach { add(it) }
    }
    if (chips.isEmpty()) return
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        chips.forEach {
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(it, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            value.toString(),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    )
}

@Composable
private fun TodayCard(t: TodayItem) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(13.dp)
    ) {
        t.time?.takeIf { it.length >= 10 }?.let {
            Text(it.take(10), fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(4.dp))
        }
        Text(t.text, fontSize = 13.sp, lineHeight = 20.sp)
        if (t.images.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                t.images.take(3).forEach {
                    Box(
                        Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        AsyncImage(
                            model = it,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
        }
        if (t.likes > 0) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = "击爪",
                    modifier = Modifier.size(11.dp),
                    tint = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.width(3.dp))
                Text("${t.likes}", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
