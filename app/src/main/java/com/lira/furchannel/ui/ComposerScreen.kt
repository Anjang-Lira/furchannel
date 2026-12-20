package com.lira.furchannel.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.MentionGathering
import com.lira.furchannel.data.MentionTopic
import com.lira.furchannel.data.MentionUser
import com.lira.furchannel.data.Mentions
import com.lira.furchannel.data.TodayPost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * 原生发帖：完全照网页版「发 Today」的规格做，不显示任何网页。
 *
 * 规格是实测出来的：正文是单行、上限 20 字（自动补「今天，」前缀），
 * 最多 3 张图，可见期 1/3/5/7 天或永久，另有存原图 / 禁截图 / 加明水印三个开关。
 * 提交走网页版同一条链路：/upload-image（multipart）→ /today（JSON）。
 */
private data class Picked(val uri: Uri, val bytes: ByteArray, val mime: String)

private const val CAPTION_MAX = 20
private const val MAX_IMAGES = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerScreen(
    api: FurApi,
    onBack: () -> Unit,
    onOpenWeb: () -> Unit,
    onPosted: (TodayPost?) -> Unit,
    /** 传入就是「再编辑」模式：预填正文与已有图片，保存走 PATCH /api/today/{id} */
    initial: TodayPost? = null,
) {
    val editing = initial != null
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var text by remember {
        mutableStateOf(
            initial?.text?.removePrefix("今天，")?.removePrefix("今天,")?.trim().orEmpty(),
        )
    }
    // 编辑模式：已有图片是远端地址，不重新上传，原样回传
    val existing = remember {
        mutableStateListOf<String>().apply { initial?.images?.let { addAll(it.take(MAX_IMAGES)) } }
    }
    val picked = remember { mutableStateListOf<Picked>() }
    var visibility by remember { mutableIntStateOf(0) } // 0 = 永久，其余是天数
    var allowOriginal by remember { mutableStateOf(false) }
    var allowShot by remember { mutableStateOf(true) }
    var watermark by remember { mutableStateOf(false) }

    /* ---------- @ 提及：人 / 话题圈 / 聚会 ---------- */
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<Mentions?>(null) }
    var finding by remember { mutableStateOf(false) }
    var mentionErr by remember { mutableStateOf<String?>(null) }
    val selUsers = remember { mutableStateListOf<MentionUser>() }
    val selTopics = remember { mutableStateListOf<MentionTopic>() }
    var selGathering by remember { mutableStateOf<MentionGathering?>(null) }

    // 编辑模式回填已有的 @ 与话题圈
    LaunchedEffect(Unit) {
        val init = initial ?: return@LaunchedEffect
        selUsers.addAll(init.mentionUsers.take(10))
        selTopics.addAll(init.topics.take(3).map { MentionTopic(it.name, it.name, it.count) })
        selGathering = init.mentionGathering
    }

    // 输入停顿 300ms 后搜一次
    LaunchedEffect(query) {
        kotlinx.coroutines.delay(300)
        finding = true
        runCatching { api.mentions(query.trim()) }
            .onSuccess { found = it; mentionErr = null }
            .onFailure { mentionErr = it.message }
        finding = false
    }

    var busy by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var denied by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val room = MAX_IMAGES - existing.size - picked.size
            uris.take(room).forEach { u ->
                val p = withContext(Dispatchers.IO) { readAndShrink(ctx, u) }
                if (p != null) picked.add(p)
            }
        }
    }

    val canPublish = !busy && (text.isNotBlank() || picked.isNotEmpty() || existing.isNotEmpty())

    fun publish() {
        if (!canPublish) return
        busy = true
        error = null
        denied = false
        scope.launch {
            runCatching {
                val urls = ArrayList<String>(existing)
                picked.forEachIndexed { i, p ->
                    stage = "上传图片 ${i + 1}/${picked.size}"
                    urls.add(api.uploadImage(p.bytes, p.mime))
                }
                stage = if (editing) "保存中" else "发布中"
                if (editing) {
                    api.editToday(
                        id = initial.id,
                        text = text,
                        imageUrls = urls,
                        keepVisibility = true,
                        allowOriginalSave = allowOriginal,
                        allowScreenshot = allowShot,
                        watermark = watermark,
                        topics = selTopics.map { it.name },
                        userIds = selUsers.map { it.id.ifBlank { it.username } },
                        gatheringId = selGathering?.id,
                    )
                } else {
                    api.publishToday(
                        text = text,
                        imageUrls = urls,
                        visibilityDays = visibility.takeIf { it > 0 },
                        allowOriginalSave = allowOriginal,
                        allowScreenshot = allowShot,
                        watermark = watermark,
                        topics = selTopics.map { it.name },
                        userIds = selUsers.map { it.id.ifBlank { it.username } },
                        gatheringId = selGathering?.id,
                    )
                }
            }.onSuccess { post ->
                stage = ""
                busy = false
                onPosted(post)
            }.onFailure { e ->
                val msg = e.message ?: "发布失败"
                error = msg
                denied = msg.contains("权限")
                stage = ""
                busy = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        /* ---------- 顶栏 ---------- */
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, enabled = !busy) {
                Icon(Icons.Filled.Close, "关闭")
            }
            Text(
                if (editing) "编辑 Today" else "发 Today",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { publish() }, enabled = canPublish) {
                if (busy) {
                    CircularProgressIndicator(
                        Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stage.ifBlank { "发送中" })
                } else {
                    Text(if (editing) "保存" else "发布")
                }
            }
        }

        ListViewport(Modifier.weight(1f)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            /* ---------- 正文 ---------- */
            item("caption") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "今天，",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextField(
                                value = text,
                                onValueChange = { if (it.length <= CAPTION_MAX) text = it },
                                placeholder = { Text("怎么样？") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleMedium,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                    unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            "${text.length}/$CAPTION_MAX",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.align(Alignment.End),
                        )
                    }
                }
            }

            /* ---------- 图片 ---------- */
            item("images") {
                SectionTitle("图片", "${existing.size + picked.size}/$MAX_IMAGES")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    existing.forEachIndexed { index, url ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(112.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                            if (!busy) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                                        .clickable { existing.removeAt(index) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.Close, "移除",
                                        Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.inverseOnSurface,
                                    )
                                }
                            }
                        }
                    }
                    picked.forEachIndexed { index, p ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(112.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            AsyncImage(
                                model = p.uri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                            if (!busy) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                                        .clickable { picked.removeAt(index) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.Close, "移除",
                                        Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.inverseOnSurface,
                                    )
                                }
                            }
                        }
                    }
                    if (existing.size + picked.size < MAX_IMAGES) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(112.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .clickable { picker.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Filled.AddPhotoAlternate, null,
                                    Modifier.size(22.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "添加",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // 空位补齐，保持 3 格等宽
                        repeat(MAX_IMAGES - existing.size - picked.size - 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            /* ---------- @ 提及 ---------- */
            item("mentions") {
                val total = selUsers.size + selTopics.size + (if (selGathering != null) 1 else 0)
                SectionTitle("@ 提及", if (total > 0) "$total 项" else "可选")
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("搜兽兽 / 话题圈 / 聚会") },
                            singleLine = true,
                            enabled = !busy,
                            trailingIcon = {
                                if (finding) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                }
                            },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // 已选
                        SelectedMentions(
                            users = selUsers,
                            topics = selTopics,
                            gathering = selGathering,
                            onRemoveUser = { selUsers.remove(it) },
                            onRemoveTopic = { selTopics.remove(it) },
                            onRemoveGathering = { selGathering = null },
                        )

                        if (mentionErr != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "搜不了：$mentionErr（需要登录兽频道）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        val f = found
                        if (f != null) {
                            if (f.recent.isNotEmpty() && query.isBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Label("最近的聚会")
                                ChipFlow {
                                    f.recent.forEach { g ->
                                        FilterChip(
                                            selected = selGathering?.id == g.id,
                                            onClick = {
                                                selGathering = if (selGathering?.id == g.id) null else g
                                            },
                                            label = { Text(g.title.ifBlank { "聚会" }) },
                                        )
                                    }
                                }
                            }
                            if (f.users.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Label("用户")
                                ChipFlow {
                                    f.users.take(8).forEach { u ->
                                        val on = selUsers.any { it.username == u.username }
                                        FilterChip(
                                            selected = on,
                                            enabled = on || selUsers.size < 10,
                                            onClick = {
                                                if (on) selUsers.removeAll { it.username == u.username }
                                                else selUsers.add(u)
                                            },
                                            label = { Text(u.name.ifBlank { u.username }) },
                                        )
                                    }
                                }
                            }
                            if (f.topics.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Label("话题圈")
                                ChipFlow {
                                    f.topics.take(6).forEach { t ->
                                        val on = selTopics.any { it.name == t.name }
                                        FilterChip(
                                            selected = on,
                                            enabled = on || selTopics.size < 3,
                                            onClick = {
                                                if (on) selTopics.removeAll { it.name == t.name }
                                                else selTopics.add(t)
                                            },
                                            label = { Text("#" + t.name) },
                                        )
                                    }
                                }
                            }
                            if (f.gatherings.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Label("聚会")
                                ChipFlow {
                                    f.gatherings.take(6).forEach { g ->
                                        val on = selGathering?.id == g.id
                                        FilterChip(
                                            selected = on,
                                            onClick = {
                                                selGathering = if (on) null else g
                                            },
                                            label = { Text(g.title.ifBlank { "聚会" }) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            /* ---------- 可见期 ---------- */
            if (editing) item("visEdit") {
                Text(
                    "可见期保持原样，编辑不会改动它",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!editing) item("vis") {
                SectionTitle("可见期", if (visibility == 0) "永久" else "${visibility} 天")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 3, 5, 7, 0).forEach { d ->
                        FilterChip(
                            selected = visibility == d,
                            onClick = { visibility = d },
                            enabled = !busy,
                            label = { Text(if (d == 0) "永久" else "$d 天") },
                        )
                    }
                }
            }

            /* ---------- 安全开关 ---------- */
            item("safety") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        SwitchRow("允许保存原图", "别人可以存下未压缩的原图", allowOriginal) {
                            allowOriginal = it
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SwitchRow("允许截图", "关掉后别人截不了这条", allowShot) { allowShot = it }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SwitchRow("加明水印", "在图上叠加账号水印", watermark) { watermark = it }
                    }
                }
            }

            if (error != null) {
                item("err") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(
                                error!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = { publish() }, enabled = !busy) {
                                    Text("重试")
                                }
                                if (denied) {
                                    OutlinedButton(onClick = onOpenWeb) { Text("改用网页版") }
                                }
                            }
                        }
                    }
                }
            }

            item("note") {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.Info, null,
                        Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (editing) {
                            "走网页版同一个接口：PATCH /today/{id}。可见期不变，剩余可编辑次数由服务端判定。"
                        } else {
                            "走网页版同一条接口（/upload-image → /today）。登录令牌只有读权限时会被服务端拒绝，那时只能改用网页版。"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(content: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedMentions(
    users: List<MentionUser>,
    topics: List<MentionTopic>,
    gathering: MentionGathering?,
    onRemoveUser: (MentionUser) -> Unit,
    onRemoveTopic: (MentionTopic) -> Unit,
    onRemoveGathering: () -> Unit,
) {
    if (users.isEmpty() && topics.isEmpty() && gathering == null) return
    Spacer(Modifier.height(8.dp))
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        gathering?.let { g ->
            InputChip(
                selected = true,
                onClick = onRemoveGathering,
                label = { Text(g.title.ifBlank { "聚会" }) },
                trailingIcon = { Icon(Icons.Filled.Close, "移除", Modifier.size(14.dp)) },
            )
        }
        topics.forEach { t ->
            InputChip(
                selected = true,
                onClick = { onRemoveTopic(t) },
                label = { Text("#" + t.name) },
                trailingIcon = { Icon(Icons.Filled.Close, "移除", Modifier.size(14.dp)) },
            )
        }
        users.forEach { u ->
            InputChip(
                selected = true,
                onClick = { onRemoveUser(u) },
                label = { Text(u.name.ifBlank { u.username }) },
                trailingIcon = { Icon(Icons.Filled.Close, "移除", Modifier.size(14.dp)) },
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            Text(
                trailing,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    desc: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * 读图并按长边 2048 压成 JPEG。原图动辄几 MB，直接传会被服务端或网络拖死。
 */
private fun readAndShrink(ctx: Context, uri: Uri): Picked? = runCatching {
    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2

    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        ?: return Picked(uri, bytes, mime)

    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
    bmp.recycle()
    val shrunk = out.toByteArray()
    Picked(uri, if (shrunk.size < bytes.size) shrunk else bytes, "image/jpeg")
}.getOrNull()
