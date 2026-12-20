package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.lira.furchannel.data.ContactRecord
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Notice
import kotlinx.coroutines.launch

/**
 * 社交：通知中心 + 扩列申请。
 *
 * 手机上这两块是两个 tab，手表上合成一条列表、用分组标题隔开 ——
 * 204dp 宽度塞不下 tab 条，而通知和扩列本来就是「有人找你」一件事。
 */
@Composable
fun WearSocial(
    api: FurApi,
    loggedIn: Boolean,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
) {
    var notices by remember { mutableStateOf<List<Notice>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<ContactRecord>>(emptyList()) }
    var unread by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(loggedIn, tick) {
        if (!loggedIn) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        runCatching {
            val page = api.notices(page = 1, limit = 20)
            val recs = runCatching { api.contactRecords(limit = 50) }.getOrDefault(emptyList())
            Triple(page.items, page.unread, recs)
        }.onSuccess { (items, u, recs) ->
            notices = items
            unread = u
            contacts = recs
        }.onFailure { error = it.message ?: "取不到通知" }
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
            item { PageTop(if (unread > 0) "社交 · $unread" else "社交", onBack) }

            if (!loggedIn) {
                item {
                    RowCard(
                        "还没登录",
                        "通知和扩列都要登录态。手表上没有浏览器，这一步暂时留给手机版。",
                    )
                }
            } else {
                when {
                    loading -> item { RowCard("正在取…") }
                    error != null -> item { RowCard("取不到", error) { tick++ } }
                    else -> {
                        item {
                            RowCard("全部标为已读", if (unread > 0) "$unread 条未读" else "没有未读") {
                                scope.launch {
                                    runCatching { api.noticesReadAll() }
                                    tick++
                                }
                            }
                        }
                        if (notices.isEmpty()) {
                            item { RowCard("没有通知", "有人击爪、评论、扩列会来这里") }
                        } else {
                            item { SectionLabel("通知") }
                            items(notices, key = { "n-" + it.id }) { n ->
                                RowCard(
                                    n.title.ifBlank { n.typeLabel },
                                    n.body.ifBlank { n.typeLabel },
                                    trailing = if (n.isRead) null else "未读",
                                ) {
                                    scope.launch {
                                        runCatching { api.noticeRead(n.id) }
                                        if (n.todayUuid.isNotBlank()) onOpenPost(n.todayUuid)
                                        tick++
                                    }
                                }
                            }
                        }

                        item { SectionLabel("扩列") }
                        if (contacts.isEmpty()) {
                            item { RowCard("没有扩列申请", "别人申请后在这里同意或拒绝") }
                        } else {
                            items(contacts, key = { "c-" + it.uuid + it.username }) { r ->
                                if (r.canApprove || r.canReject) {
                                    RowCard(
                                        r.displayName,
                                        "待你处理 · 同意后互换 QQ",
                                        trailing = r.statusLabel,
                                    ) {
                                        scope.launch {
                                            runCatching { api.contactApprove(r.uuid) }
                                            tick++
                                        }
                                    }
                                } else {
                                    RowCard(
                                        r.displayName,
                                        listOfNotNull(
                                            r.statusLabel,
                                            r.qq.takeIf { it.isNotBlank() }?.let { "QQ $it" },
                                        ).joinToString(" · "),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}
