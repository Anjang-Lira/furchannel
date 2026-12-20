package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.*
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 扩展：云端档案 —— 浏览足迹 / 名片夹 / 权益中心。
 *
 * 三块都是服务端的数据（官方网页版同一套接口），不是本地自嗨：
 *   GET /api/user/footprints?page=&limit=      浏览足迹
 *   GET /api/user/footprints/stats             足迹统计
 *   GET /api/cards?page=&limit=               名片夹
 *   GET /api/users/me/benefits                等级与权益
 * 每次进来先读本地缓存立刻出内容，再拉一次服务端覆盖（云端同步 + 本地缓存）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudScreen(
    api: FurApi,
    store: CloudStore,
    loggedIn: Boolean,
    onBack: () -> Unit,
    onOpenProfile: (Profile) -> Unit,
    onLogin: () -> Unit,
    onMessage: (String) -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fps by remember { mutableStateOf<List<Footprint>>(emptyList()) }
    var fpsTotal by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf(FootprintStats()) }
    var cards by remember { mutableStateOf<List<CardItem>>(emptyList()) }
    var cardTotal by remember { mutableIntStateOf(0) }
    var benefits by remember { mutableStateOf<Benefits?>(null) }
    var syncedAt by remember { mutableStateOf<Long?>(null) }
    var fromCache by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    /** 足迹条目里的头像服务端经常不给，用匿名可读的 /users/{username} 补，并记进本地映射 */
    fun applyCachedAvatars(list: List<Footprint>): List<Footprint> {
        val map = store.avatars()
        if (map.isEmpty()) return list
        return list.map { f ->
            if (f.avatar.isNullOrBlank()) f.copy(avatar = map[f.username]) else f
        }
    }

    suspend fun fillAvatars(list: List<Footprint>): List<Footprint> {
        val missing = list.asSequence()
            .filter { it.avatar.isNullOrBlank() && it.username.isNotBlank() }
            .map { it.username }
            .distinct()
            .take(10)
            .toList()
        if (missing.isEmpty()) return list
        val got = HashMap<String, String>()
        missing.forEach { name ->
            runCatching { api.user(name) }.getOrNull()
                ?.avatar?.takeIf { it.isNotBlank() }
                ?.let { url ->
                    got[name] = url
                    store.putAvatar(name, url)
                }
        }
        if (got.isEmpty()) return list
        return list.map { f ->
            if (f.avatar.isNullOrBlank()) f.copy(avatar = got[f.username]) else f
        }
    }

    // 先把上一次同步的原文解析出来，界面立刻有东西看
    fun readCache() {
        store.load("footprints")?.let { (raw, at) ->
            parseRoot(raw)?.let { root ->
                val (list, total) = Parser.footprints(root)
                if (list.isNotEmpty()) {
                    fps = applyCachedAvatars(list)
                    fpsTotal = total
                    syncedAt = at
                    fromCache = true
                }
            }
        }
        store.load("stats")?.let { (raw, _) ->
            parseRoot(raw)?.let { stats = Parser.footprintStats(it) }
        }
        store.load("cards")?.let { (raw, at) ->
            parseRoot(raw)?.let { root ->
                val (list, total) = Parser.cards(root)
                if (list.isNotEmpty()) {
                    cards = list
                    cardTotal = total
                    syncedAt = maxOf(syncedAt ?: 0L, at)
                    fromCache = true
                }
            }
        }
        store.load("benefits")?.let { (raw, _) ->
            parseRoot(raw)?.let { benefits = Parser.benefits(it) }
        }
    }

    suspend fun sync() {
        loading = true
        error = null
        var ok = 0
        var lastError: String? = null

        suspend fun step(key: String, path: String, apply: (JsonObject) -> Unit) {
            try {
                val raw = api.raw(path)
                val root = parseRoot(raw)
                if (root == null) throw ApiException("返回内容无法解析")
                store.save(key, raw)
                apply(root)
                ok++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.message ?: "同步失败"
            }
        }

        step("footprints", "/api/user/footprints?page=1&limit=20") { root ->
            val (list, total) = Parser.footprints(root)
            fps = applyCachedAvatars(list)
            fpsTotal = total
        }
        if (fps.isNotEmpty()) fps = fillAvatars(fps)
        step("stats", "/api/user/footprints/stats") { root ->
            stats = Parser.footprintStats(root)
        }
        step("cards", "/api/cards?page=1&limit=24") { root ->
            val (list, total) = Parser.cards(root)
            cards = list
            cardTotal = total
        }
        step("benefits", "/api/users/me/benefits") { root ->
            benefits = Parser.benefits(root) ?: benefits
        }

        if (ok > 0) {
            syncedAt = System.currentTimeMillis()
            fromCache = false
        }
        error = if (ok == 0) (lastError ?: "同步失败") else null
        loading = false
    }

    LaunchedEffect(loggedIn, tick) {
        if (!loggedIn) return@LaunchedEffect
        readCache()
        sync()
    }

    // 覆盖层是全屏 Surface，不带 Scaffold 的 inset，这里自己避开状态栏
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        OverlayTopBar(
            title = "云端档案",
            subtitle = when {
                !loggedIn -> "登录后同步服务端的足迹与名片"
                syncedAt != null -> "同步于 " + fmtTime(syncedAt!!) +
                    if (fromCache) " · 本地缓存" else " · 已是最新"
                loading -> "正在同步…"
                else -> "足迹 · 名片夹 · 权益"
            },
            onBack = onBack,
        ) {
            IconButton(
                onClick = { tick++ },
                enabled = loggedIn && !loading,
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Refresh, "同步")
                }
            }
        }

        if (!loggedIn) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "足迹、名片夹和权益都挂在你的账号上，登录后才能拉取",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onLogin) { Text("登录兽频道") }
            }
            return@Column
        }

        val tabs = listOf("足迹", "名片夹", "权益")
        PrimaryTabRow(selectedTabIndex = tab) {
            tabs.forEachIndexed { i, name ->
                Tab(
                    selected = tab == i,
                    onClick = { tab = i },
                    text = { Text(name) },
                )
            }
        }

        Spacer(Modifier.height(Gap.xs))

        when (tab) {
            0 -> FootprintTab(
                list = fps,
                total = fpsTotal,
                stats = stats,
                loading = loading && fps.isEmpty(),
                error = error,
                onRetry = { tick++ },
                onOpenProfile = onOpenProfile,
            )
            1 -> CardsTab(
                list = cards,
                total = cardTotal,
                loading = loading && cards.isEmpty(),
                error = error,
                onRetry = { tick++ },
                onOpenProfile = onOpenProfile,
            )
            else -> BenefitsTab(
                data = benefits,
                loading = loading && benefits == null,
                error = error,
                onRetry = { tick++ },
            )
        }
    }

    if (error != null && (fps.isNotEmpty() || cards.isNotEmpty())) {
        // 有缓存时错误不占满屏，用 snackbar 一样的提示行代替（由上层 message 显示）
        LaunchedEffect(error) {
            onMessage("同步失败，正在显示本地缓存：$error")
        }
    }
}

/* ---------------- 足迹 ---------------- */

@Composable
private fun FootprintTab(
    list: List<Footprint>,
    total: Int,
    stats: FootprintStats,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onOpenProfile: (Profile) -> Unit,
) {
    if (list.isEmpty()) {
        StateBox(loading = loading, error = error, empty = "还没有浏览足迹", onRetry = onRetry)
        return
    }
    val grouped = list.groupBy { it.day.ifBlank { "更早" } }
    ListViewport {
        LazyColumn(
                contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                verticalArrangement = Arrangement.spacedBy(Gap.m),
            ) {
                item("stats") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = Pad.card, vertical = Pad.card)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Column {
                                    Text(
                                        (if (stats.total > 0) stats.total else total).toString(),
                                        style = MaterialTheme.typography.displaySmall,
                                    )
                                    Text(
                                        "总足迹",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(Gap.xl))
                                Column {
                                    Text(
                                        stats.today.toString(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        "今天",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (stats.most.isNotEmpty()) {
                                Spacer(Modifier.height(Gap.l))
                                HorizontalDivider()
                                Spacer(Modifier.height(Gap.m))
                                Text(
                                    "最常访问",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(Gap.s))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(Gap.m)) {
                                    itemsIndexed(stats.most.take(8)) { _, f ->
                                        Row(
                                            Modifier
                                                .clip(MaterialTheme.shapes.small)
                                                .clickable { onOpenProfile(f.asProfile()) },
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Avatar(f.avatar, AvatarSize.row)
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    f.displayName,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    "访问 " + f.visitCount + " 次",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                grouped.forEach { (day, rows) ->
                    item("d-$day") {
                        Text(
                            dayLabel(day),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = Gap.s, top = Gap.m),
                        )
                    }
                    itemsIndexed(rows) { i, f ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onOpenProfile(f.asProfile()) },
                        ) {
                            Row(
                                Modifier.padding(horizontal = Pad.card, vertical = Pad.rowV),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(f.avatar, AvatarSize.row)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        f.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "@" + f.username,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    if (f.visitCount > 1) "${f.visitCount} 次" else fmtDayTime(f.visitedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item("tail") {
                    Text(
                        "共 $total 条足迹 · 来自服务端，本地只留一份缓存",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    )
                }
            }
    }
}

/* ---------------- 名片夹 ---------------- */

@Composable
private fun CardsTab(
    list: List<CardItem>,
    total: Int,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onOpenProfile: (Profile) -> Unit,
) {
    if (list.isEmpty()) {
        StateBox(loading = loading, error = error, empty = "名片夹还是空的", onRetry = onRetry)
        return
    }
    ListViewport {
        LazyColumn(
                contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                verticalArrangement = Arrangement.spacedBy(Gap.m),
            ) {
                item("head") {
                    Text(
                        "共 $total 张名片",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                items(list, key = { it.id.ifBlank { it.username } }) { c ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onOpenProfile(c.asProfile()) },
                    ) {
                        Row(
                            Modifier.padding(horizontal = Pad.card, vertical = Pad.rowV),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(c.avatar, AvatarSize.card)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        c.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (c.group.isNotBlank()) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                        ) {
                                            Text(
                                                c.group,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    "@" + c.username,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (c.notes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        c.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }
}

/* ---------------- 权益 ---------------- */

@Composable
private fun BenefitsTab(
    data: Benefits?,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
) {
    if (data == null || data.level == 0) {
        StateBox(loading = loading, error = error, empty = "服务端没有返回权益数据", onRetry = onRetry)
        return
    }
    ListViewport {
        LazyColumn(
                contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
                verticalArrangement = Arrangement.spacedBy(Gap.m),
            ) {
                item("level") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Lv" + data.level,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        data.title.ifBlank { "Lv" + data.level },
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        if (data.nextExp > 0) "${data.exp} / ${data.nextExp} EXP"
                                        else "${data.exp} EXP",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    (data.progress * 100).toInt().toString() + "%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { data.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                if (data.current.isNotEmpty()) {
                    item("cur") {
                        BenefitBlock("当前等级权益", data.current)
                    }
                }
                if (data.next.isNotEmpty()) {
                    item("next") {
                        BenefitBlock("下一级权益", data.next)
                    }
                }

                if (data.tasks.isNotEmpty()) {
                    item("task-title") {
                        Text(
                            "升级任务",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    itemsIndexed(data.tasks) { i, t ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleSmall)
                                    if (t.desc.isNotBlank()) {
                                        Text(
                                            t.desc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (t.completed) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.Check,
                                            null,
                                            Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            if (t.claimed) "已领取" else "已完成",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else {
                                    Text(
                                        "未完成",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                            }
                        }
                    }
                }

                item("tail") {
                    Text(
                        "等级、权益与任务都取自 /api/users/me/benefits；领取奖励需要网页版操作。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                }
            }
    }
}

@Composable
private fun BenefitBlock(title: String, items: List<String>) {
    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            items.forEach { line ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(
                        "·",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/* ---------------- 小工具 ---------------- */

private fun Footprint.asProfile(): Profile = Profile(
    id = userId,
    username = username,
    nickname = nickname,
    avatar = avatar,
)

private fun CardItem.asProfile(): Profile = Profile(
    id = userId,
    username = username,
    nickname = nickname,
    avatar = avatar,
)

private fun fmtTime(ms: Long): String =
    SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ms))

private fun fmtDayTime(raw: String): String {
    if (raw.isBlank()) return ""
    val t = raw.replace("T", " ")
    return if (t.length >= 16) t.substring(11, 16) else t
}

private fun dayLabel(day: String): String {
    if (day.isBlank()) return "更早"
    return runCatching {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
        val yesterday = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
            .format(Date(System.currentTimeMillis() - 86_400_000L))
        when (day) {
            today -> "今天"
            yesterday -> "昨天"
            else -> {
                val d = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).parse(day)
                if (d == null) day
                else SimpleDateFormat("M月d日 · EEE", Locale.CHINA).format(d)
            }
        }
    }.getOrDefault(day)
}
