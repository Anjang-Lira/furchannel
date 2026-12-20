package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost
import kotlinx.coroutines.launch

/**
 * 帖子详情：全文 + 全部图片 + 作者 + 相关帖。
 * 击爪要登录，没登录时按钮照样在，点下去给出明确原因，而不是藏起来。
 */
@Composable
fun WearPost(
    api: FurApi,
    seed: TodayPost,
    loggedIn: Boolean,
    onBack: () -> Unit,
    onOpenProfile: (Profile) -> Unit,
    onOpenPost: (TodayPost) -> Unit,
) {
    var post by remember { mutableStateOf(seed) }
    var related by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var loading by remember { mutableStateOf(seed.text.isBlank()) }
    var pawed by remember { mutableStateOf(seed.pawed) }
    var likes by remember { mutableStateOf(seed.likes) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(seed.id) {
        if (seed.text.isBlank()) {
            runCatching { api.postDetail(seed.id) }
                .onSuccess { (p, rel) ->
                    p?.let {
                        post = it
                        pawed = it.pawed
                        likes = it.likes
                    }
                    related = rel
                }
                .onFailure { note = it.message }
            loading = false
        } else {
            runCatching { api.postDetail(seed.id) }
                .onSuccess { (p, rel) ->
                    p?.let {
                        pawed = it.pawed
                        likes = it.likes
                    }
                    related = rel
                }
        }
    }

    val state = rememberScalingLazyListState()
    Box(Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(
                start = WearSize.side,
                end = WearSize.side,
                top = WearSize.top,
                bottom = WearSize.bottom,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { PageTop("帖子", onBack) }

            item {
                RowCard(
                    post.user.displayName.ifBlank { "兽兽" },
                    listOfNotNull(
                        post.date?.takeIf { it.isNotBlank() },
                        "@" + post.user.username.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    onClick = { onOpenProfile(post.user) },
                    trailing = "主页",
                )
            }

            if (loading) {
                item { RowCard("正在读这条…") }
            }

            post.images.forEachIndexed { i, url ->
                item {
                    WearImage(url, WearSize.detailImage, Modifier.fillMaxWidth())
                }
            }

            if (post.text.isNotBlank()) {
                item {
                    Text(
                        post.text,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            if (post.topics.isNotEmpty()) {
                item {
                    Text(
                        post.topics.joinToString("  ") { "#" + it.name },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            item {
                Text(
                    "${likes} 击爪   ${post.comments} 评论   ${post.views} 浏览",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            item {
                RowCard(
                    if (pawed) "已击爪" else "击爪",
                    if (!loggedIn) "登录后才能击爪" else null,
                    trailing = "$likes",
                ) {
                    if (!loggedIn) {
                        note = "击爪要登录，手表上这一步先留给手机版"
                    } else {
                        scope.launch {
                            runCatching { api.pawToggle(post.id) }
                                .onSuccess { (ok, now) ->
                                    if (ok) {
                                        pawed = now
                                        likes = (likes + if (now) 1 else -1).coerceAtLeast(0)
                                    } else {
                                        note = "没击上，再点一次"
                                    }
                                }
                                .onFailure { note = it.message ?: "击爪失败" }
                        }
                    }
                }
            }

            if (note != null) {
                item {
                    Text(
                        note ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            if (related.isNotEmpty()) {
                item { SectionLabel("相关") }
                items(related, key = { "r-" + it.id }) { r ->
                    RowCard(
                        r.text.trim().replace("\n", " ").take(24).ifBlank { "一条今天" },
                        r.user.displayName,
                        onClick = { onOpenPost(r) },
                    )
                }
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}
