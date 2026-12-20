package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.ApiException
import com.lira.furchannel.data.ContactRecord
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Notice
import kotlinx.coroutines.launch

/**
 * 「社交」扩展：通知中心 + 扩列。
 *
 * 两块都是服务端接口，网页版的实现就是几条请求：
 *   通知  GET /notifications、PUT /notifications/{id}/read、PUT /notifications/read-all
 *   扩列  GET /users/me/contact-request-records、POST /users/contact-requests/{uuid}/approve|reject
 * 所以这里不再需要「网页版补充数据」那一套兜底。
 */
@Composable
fun SocialScreen(
    api: FurApi,
    loggedIn: Boolean,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }

    var notices by remember { mutableStateOf<List<Notice>>(emptyList()) }
    var unread by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var onlyUnread by remember { mutableStateOf(false) }
    var loadingNotices by remember { mutableStateOf(false) }
    var moreBusy by remember { mutableStateOf(false) }
    var noticeErr by remember { mutableStateOf<String?>(null) }

    var records by remember { mutableStateOf<List<ContactRecord>>(emptyList()) }
    var loadingRecords by remember { mutableStateOf(false) }
    var recordErr by remember { mutableStateOf<String?>(null) }
    var busyUuid by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    // 通知第一页：切换「全部 / 未读」和手动刷新都要重拉
    LaunchedEffect(loggedIn, tick, onlyUnread) {
        if (!loggedIn) return@LaunchedEffect
        loadingNotices = true
        noticeErr = null
        runCatching { api.notices(page = 1, limit = 20, unreadOnly = onlyUnread) }
            .onSuccess {
                notices = it.items
                unread = it.unread
                page = 1
                hasMore = it.hasMore
            }
            .onFailure {
                noticeErr = it.message ?: "通知拉取失败"
                notices = emptyList()
            }
        loadingNotices = false
    }

    LaunchedEffect(loggedIn, tick) {
        if (!loggedIn) return@LaunchedEffect
        loadingRecords = true
        recordErr = null
        runCatching { api.contactRecords() }
            .onSuccess { records = it }
            .onFailure { recordErr = it.message ?: "扩列申请拉取失败" }
        loadingRecords = false
    }

    fun loadMore() {
        if (moreBusy || !hasMore || loadingNotices) return
        moreBusy = true
        scope.launch {
            runCatching { api.notices(page = page + 1, limit = 20, unreadOnly = onlyUnread) }
                .onSuccess {
                    // 去重：服务端在翻页时可能重复给同一条
                    val seen = notices.map { n -> n.id }.toSet()
                    notices = notices + it.items.filter { n -> n.id !in seen }
                    unread = it.unread
                    page += 1
                    hasMore = it.hasMore
                }
                .onFailure { onMessage(it.message ?: "加载更多失败") }
            moreBusy = false
        }
    }

    fun markRead(n: Notice) {
        if (n.isRead) return
        notices = notices.map { if (it.id == n.id) it.copy(isRead = true) else it }
        unread = (unread - 1).coerceAtLeast(0)
        scope.launch {
            runCatching { api.noticeRead(n.id) }
                .onFailure { onMessage(it.message ?: "标记已读失败") }
        }
    }

    fun readAll() {
        if (unread == 0) return
        notices = notices.map { it.copy(isRead = true) }
        unread = 0
        scope.launch {
            runCatching { api.noticesReadAll() }
                .onSuccess { onMessage("已全部标记为已读") }
                .onFailure { onMessage(it.message ?: "全部已读失败"); tick++ }
        }
    }

    fun settle(r: ContactRecord, approve: Boolean) {
        if (busyUuid != null) return
        busyUuid = r.uuid
        scope.launch {
            runCatching {
                if (approve) api.contactApprove(r.uuid) else api.contactReject(r.uuid)
            }
                .onSuccess {
                    onMessage(if (approve) "已同意 ${r.displayName} 的扩列申请" else "已拒绝这条扩列申请")
                    records = records.map {
                        if (it.uuid == r.uuid) {
                            it.copy(
                                status = if (approve) "approved" else "rejected",
                                canApprove = false,
                                canReject = false,
                            )
                        } else it
                    }
                }
                .onFailure { onMessage((it as? ApiException)?.message ?: "操作失败") }
            busyUuid = null
        }
    }

    val pending = records.count { it.canApprove || it.status == "pending" }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        OverlayTopBar(
            title = "社交",
            subtitle = when {
                !loggedIn -> "通知与扩列都挂在账号上，登录后才能用"
                else -> buildString {
                    append(if (unread > 0) "$unread 条未读" else "没有未读")
                    if (pending > 0) append(" · $pending 条扩列待处理")
                }
            },
            onBack = onBack,
        ) {
            if (tab == 0 && loggedIn && unread > 0) {
                IconButton(onClick = { readAll() }) {
                    Icon(Icons.Filled.DoneAll, "全部已读")
                }
            }
            IconButton(onClick = { tick++ }, enabled = loggedIn) {
                Icon(Icons.Filled.Refresh, "刷新")
            }
        }

        if (!loggedIn) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "通知中心和扩列都是账号级接口，匿名一律返回「未提供认证令牌」",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Gap.l))
                Button(onClick = onLogin) { Text("登录兽频道") }
            }
            return@Column
        }

        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(if (unread > 0) "通知 $unread" else "通知") },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text(if (pending > 0) "扩列 $pending" else "扩列") },
            )
        }
        Spacer(Modifier.height(Gap.xs))

        if (tab == 0) {
            NoticeTab(
                notices = notices,
                loading = loadingNotices && notices.isEmpty(),
                error = noticeErr,
                onlyUnread = onlyUnread,
                onToggleUnread = { onlyUnread = !onlyUnread },
                hasMore = hasMore,
                moreBusy = moreBusy,
                onLoadMore = ::loadMore,
                onRetry = { tick++ },
                onOpen = { n ->
                    markRead(n)
                    when {
                        n.todayUuid.isNotBlank() -> onOpenPost(n.todayUuid)
                        n.type.startsWith("contact_request") -> {
                            tab = 1
                        }
                        else -> Unit
                    }
                },
            )
        } else {
            ContactTab(
                records = records,
                loading = loadingRecords && records.isEmpty(),
                error = recordErr,
                busyUuid = busyUuid,
                onRetry = { tick++ },
                onApprove = { settle(it, true) },
                onReject = { settle(it, false) },
                onOpenProfile = onOpenProfile,
            )
        }
    }
}

/* ---------------- 通知 ---------------- */

@Composable
private fun NoticeTab(
    notices: List<Notice>,
    loading: Boolean,
    error: String?,
    onlyUnread: Boolean,
    onToggleUnread: () -> Unit,
    hasMore: Boolean,
    moreBusy: Boolean,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpen: (Notice) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(listState, hasMore, notices.size) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last to listState.layoutInfo.totalItemsCount
        }.collect { (last, total) ->
            if (hasMore && total > 0 && last >= total - 3) onLoadMore()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Pad.screen),
            horizontalArrangement = Arrangement.spacedBy(Gap.s),
        ) {
            FilterChip(
                selected = !onlyUnread,
                onClick = { if (onlyUnread) onToggleUnread() },
                label = { Text("全部") },
            )
            FilterChip(
                selected = onlyUnread,
                onClick = { if (!onlyUnread) onToggleUnread() },
                label = { Text("未读") },
            )
        }

        when {
            loading -> StateBox(text = "正在拉取通知…", busy = true)
            error != null -> StateBox(text = error, action = "重试" to onRetry)
            notices.isEmpty() -> StateBox(
                text = if (onlyUnread) "没有未读通知" else "还没有通知",
            )
            else -> ListViewport {
        LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                        verticalArrangement = Arrangement.spacedBy(Gap.m),
                    ) {
                        items(notices, key = { it.id }) { n ->
                            NoticeRow(n, onClick = { onOpen(n) })
                        }
                        if (moreBusy) {
                            item("more") {
                                Box(Modifier.fillMaxWidth().padding(Gap.m), Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                }
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun NoticeRow(n: Notice, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (n.isRead) MaterialTheme.colorScheme.surfaceContainerLow
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(Pad.card),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier
                    .padding(top = 7.dp)
                    .size(8.dp)
                    .background(
                        if (n.isRead) androidx.compose.ui.graphics.Color.Transparent
                        else MaterialTheme.colorScheme.primary,
                        CircleShape,
                    )
            )
            Spacer(Modifier.width(Gap.m))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        n.typeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(Gap.s))
                    Text(
                        relTime(n.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (n.title.isNotBlank()) {
                    Spacer(Modifier.height(Gap.xs))
                    Text(
                        n.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (n.body.isNotBlank() && n.body != n.title) {
                    Spacer(Modifier.height(Gap.xs))
                    Text(
                        n.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (n.todayUuid.isNotBlank()) {
                Spacer(Modifier.width(Gap.xs))
                Icon(
                    Icons.Filled.ChevronRight, null, Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/* ---------------- 扩列 ---------------- */

@Composable
private fun ContactTab(
    records: List<ContactRecord>,
    loading: Boolean,
    error: String?,
    busyUuid: String?,
    onRetry: () -> Unit,
    onApprove: (ContactRecord) -> Unit,
    onReject: (ContactRecord) -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    when {
        loading -> StateBox(text = "正在拉取扩列申请…", busy = true)
        error != null -> StateBox(text = error, action = "重试" to onRetry)
        records.isEmpty() -> StateBox(text = "还没有人向你扩列。在别人的主页点「扩列」可以主动申请")
        else -> ListViewport {
        LazyColumn(
                    contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                    verticalArrangement = Arrangement.spacedBy(Gap.m),
                ) {
                    items(records, key = { it.uuid }) { r ->
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(Pad.card)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(r.avatar, AvatarSize.row)
                                    Spacer(Modifier.width(Gap.m))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            r.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.clickable(
                                                enabled = r.username.isNotBlank(),
                                            ) { onOpenProfile(r.username) },
                                        )
                                        Text(
                                            buildString {
                                                append("@")
                                                append(r.username.ifBlank { "-" })
                                                if (r.qq.isNotBlank()) {
                                                    append(" · QQ ")
                                                    append(r.qq)
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        r.statusLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (r.canApprove) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (r.flags.isNotEmpty()) {
                                    Spacer(Modifier.height(Gap.s))
                                    Text(
                                        r.flags.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                                if (relTime(r.requestedAt).isNotBlank()) {
                                    Spacer(Modifier.height(Gap.xs))
                                    Text(
                                        relTime(r.requestedAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (r.canApprove || r.canReject) {
                                    Spacer(Modifier.height(Gap.m))
                                    HorizontalDivider()
                                    Spacer(Modifier.height(Gap.s))
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Gap.s, Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TextButton(
                                            onClick = { onReject(r) },
                                            enabled = busyUuid == null && r.canReject,
                                        ) { Text("拒绝") }
                                        FilledTonalButton(
                                            onClick = { onApprove(r) },
                                            enabled = busyUuid == null,
                                        ) {
                                            if (busyUuid == r.uuid) {
                                                CircularProgressIndicator(
                                                    Modifier.size(16.dp), strokeWidth = 2.dp,
                                                )
                                            } else {
                                                Icon(Icons.Filled.Check, null, Modifier.size(16.dp))
                                                Spacer(Modifier.width(Gap.xs))
                                                Text("同意")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
        }
    }
}

/* ---------------- 小工具 ---------------- */

@Composable
private fun StateBox(
    text: String,
    busy: Boolean = false,
    action: Pair<String, () -> Unit>? = null,
) {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.height(Gap.m))
            }
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (action != null) {
                Spacer(Modifier.height(Gap.s))
                TextButton(onClick = action.second) { Text(action.first) }
            }
        }
    }
}

/** 通知/申请时间：照网页版的口径，7 天内报相对时间 */
private fun relTime(raw: String): String {
    if (raw.isBlank()) return ""
    val t = runCatching { java.time.Instant.parse(raw) }.getOrNull()
        ?: runCatching {
            java.time.OffsetDateTime.parse(raw).toInstant()
        }.getOrNull()
        ?: runCatching {
            java.time.LocalDateTime.parse(raw.replace(" ", "T"))
                .atZone(java.time.ZoneId.systemDefault()).toInstant()
        }.getOrNull()
        ?: return raw.take(16)
    val mins = (System.currentTimeMillis() - t.toEpochMilli()) / 60000
    return when {
        mins < 1 -> "刚刚"
        mins < 60 -> "${mins} 分钟前"
        mins < 60 * 24 -> "${mins / 60} 小时前"
        mins < 60 * 24 * 7 -> "${mins / (60 * 24)} 天前"
        else -> java.time.format.DateTimeFormatter.ofPattern("M月d日")
            .withZone(java.time.ZoneId.systemDefault()).format(t)
    }
}
