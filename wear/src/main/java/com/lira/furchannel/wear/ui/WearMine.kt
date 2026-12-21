package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import com.lira.furchannel.wear.BuildConfig
import com.lira.furchannel.wear.AvatarDiag
import com.lira.furchannel.wear.CrashLog

/**
 * 我的：跟手机版一样是所有二级入口的集合。
 * 手表上不能塞满一整页设置，所以按「身份 → 内容 → 工具 → 关于」四段分开。
 */
@Composable
fun WearMine(
    api: FurApi,
    me: Profile?,
    loggedIn: Boolean,
    favCount: Int,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenBadge: () -> Unit,
    onOpenFavs: () -> Unit,
    onOpenRandom: () -> Unit,
    onOpenHeat: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCloud: () -> Unit,
    onOpenSocial: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var unread by remember { mutableIntStateOf(0) }

    LaunchedEffect(loggedIn, me?.username) {
        if (loggedIn) {
            runCatching { api.notices(page = 1, limit = 1) }.getOrNull()?.let { unread = it.unread }
        } else {
            unread = 0
        }
    }

    // 上次进程死掉留下的那一行：有就在最上面顶着，点一下清掉
    val ctx = LocalContext.current
    var crash by remember { mutableStateOf(CrashLog.read(ctx)) }
    // 头像加载不出来时，探索页会把真实字段名与图片实测状态写在这里，点一下清掉
    var avatarDiag by remember { mutableStateOf(AvatarDiag.read(ctx)) }

    val state = rememberScalingLazyListState(0, 0)
    WearScreen(state = state) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = padding,
            autoCentering = null,
            verticalArrangement = Arrangement.spacedBy(WearSpace.m, Alignment.Top),
        ) {
                item { WearPageTitle("我的") }
            avatarDiag?.let { d ->
                item {
                    RowCard(
                        "头像诊断",
                        AvatarDiag.brief(d),
                        trailing = "清",
                        onClick = {
                            AvatarDiag.delete(ctx)
                            avatarDiag = null
                        },
                    )
                }
            }
            crash?.let { c ->
                item {
                    RowCard(
                        "上次崩溃",
                        CrashLog.brief(c),
                        trailing = "清",
                        onClick = {
                            CrashLog.clear(ctx)
                            crash = null
                        },
                    )
                }
            }
            if (loggedIn && me != null) {
                item {
                    RowCard(
                        me.displayName,
                        listOfNotNull(
                            "@" + me.username.takeIf { it.isNotBlank() },
                            me.species?.takeIf { it.isNotBlank() },
                            "Lv.${me.level}".takeIf { me.level > 0 },
                        ).joinToString(" · "),
                        onClick = onOpenBadge,
                        trailing = "名片",
                    )
                }
            } else {
                item {
                    RowCard(
                        "未登录",
                        "手表上没有浏览器，OAuth 走不完。登录后击爪、通知、发帖才会亮起来。",
                        onClick = onLogin,
                        trailing = "去登录",
                    )
                }
            }

            item { SectionLabel("内容") }
            item {
                RowCard(
                    "社交",
                    "通知 ${if (unread > 0) "· $unread 条未读" else "· 没有新消息"}",
                    onClick = onOpenSocial,
                )
            }
            item { RowCard("收藏", "$favCount 只兽兽", onClick = onOpenFavs) }
            item { RowCard("云端档案", "足迹 / 名片夹 / 权益", onClick = onOpenCloud) }
            item { RowCard("我的名片", "带二维码，可给对面扫", onClick = onOpenBadge) }

            item { SectionLabel("工具") }
            item { RowCard("搜索", "按昵称或 ID 找人", onClick = onOpenSearch) }
            item { RowCard("随机一只", "从今天和热门里抽", onClick = onOpenRandom) }
            item { RowCard("发帖节奏", "近 90 天每天的发布量", onClick = onOpenHeat) }
            item { RowCard("设置", null, onClick = onOpenSettings) }

            item { SectionLabel("关于") }
            item {
                RowCard(
                    "FrCard · 兽频道腕上版",
                    "${BuildConfig.VERSION_NAME} · ${BuildConfig.APPLICATION_ID}",
                )
            }
            item {
                Text(
                    "非官方客户端，与兽频道官方无隶属关系。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (loggedIn) {
                item {
                    Spacer(Modifier.height(2.dp))
                    RowCard("退出登录", null, onClick = onLogout)
                }
            }
        }

    }
}
