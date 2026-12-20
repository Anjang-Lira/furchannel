package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.FavoriteStore
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.data.TodayPost

/**
 * 他人主页：名片（物种 / 位置 / 数据）+ 兽设 + 时间线。
 * 信誉为 0 的字段不显示 —— 手表上一行空间太贵，不塞「0 浏览」这种噪音。
 */
@Composable
fun WearUser(
    api: FurApi,
    favs: FavoriteStore,
    key: String,
    seed: Profile,
    loggedIn: Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onOpenPost: (TodayPost) -> Unit,
    onOpenProfile: (Profile) -> Unit,
) {
    var p by remember { mutableStateOf(seed) }
    var posts by remember { mutableStateOf<List<TodayPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var isFav by remember { mutableStateOf(favs.contains(seed.username)) }

    LaunchedEffect(key) {
        loading = true
        runCatching {
            val full = api.resolve(seed.copy(username = key.ifBlank { seed.username }))
            val feed = runCatching {
                api.timeline(full.username.ifBlank { key }).first
            }.getOrDefault(emptyList())
            full to feed
        }.onSuccess { (full, feed) ->
            p = full
            posts = feed
            isFav = favs.contains(full.username)
        }.onFailure { error = it.message ?: "打不开这个主页" }
        loading = false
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
            item { PageTop(p.displayName.ifBlank { "主页" }, onBack) }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(WearSize.cardCorner),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WearAvatar(p.avatar, 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    p.displayName.ifBlank { "兽兽" },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "@" + p.username,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val meta = listOfNotNull(
                            p.species?.takeIf { it.isNotBlank() },
                            p.location?.takeIf { it.isNotBlank() },
                            p.maker?.takeIf { it.isNotBlank() }?.let { "制作者 $it" },
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(meta, style = MaterialTheme.typography.bodySmall)
                        }
                        val nums = listOfNotNull(
                            p.views.takeIf { it > 0 }?.let { "$it 浏览" },
                            p.likes.takeIf { it > 0 }?.let { "$it 获赞" },
                            p.level.takeIf { it > 0 }?.let { "Lv.$it" },
                        ).joinToString("   ")
                        if (nums.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                nums,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                RowCard(
                    if (isFav) "已收藏" else "收藏",
                    if (isFav) "再点一次取消" else "存进收藏夹，下次直接在「我的」里找到",
                ) {
                    favs.toggle(p)
                    isFav = favs.contains(p.username)
                    onFavorite()
                }
            }

            val intro = p.intro
            if (!intro.isNullOrBlank()) {
                item {
                    Text(
                        intro,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            if (p.characters.isNotEmpty()) {
                item { SectionLabel("兽设") }
                items(p.characters, key = { "c-" + it.id }) { c ->
                    Column {
                        if (c.images.isNotEmpty()) {
                            WearImage(c.images.first(), WearSize.detailImage, Modifier.fillMaxWidth())
                        }
                        RowCard(
                            c.name,
                            listOfNotNull(c.species, c.gender).joinToString(" · "),
                        )
                    }
                }
            }

            if (p.contactState.isNotBlank()) {
                item {
                    RowCard(
                        "扩列",
                        p.contactState,
                        trailing = if (p.hasContacted) "已扩" else null,
                    ) {
                        // 未登录时点下去由外层给提示；这里只做能做的
                    }
                }
            }

            item { SectionLabel("时间线") }
            when {
                loading -> item { RowCard("正在读…") }
                error != null -> item { RowCard("打不开", error) }
                posts.isEmpty() -> item { RowCard("还没有发过") }
                else -> items(posts, key = { "p-" + it.id }) { post ->
                    RowCard(
                        post.text.trim().replace("\n", " ").take(26).ifBlank { "一条今天" },
                        listOfNotNull(
                            post.date?.takeIf { it.isNotBlank() },
                            "${post.likes} 击爪".takeIf { post.likes > 0 },
                        ).joinToString(" · "),
                        onClick = { onOpenPost(post) },
                    )
                }
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}
