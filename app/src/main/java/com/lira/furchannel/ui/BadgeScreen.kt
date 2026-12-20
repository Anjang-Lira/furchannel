package com.lira.furchannel.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 名片对外链接：官方主页一律是 /@username */
fun profileLink(username: String): String = "${FurApi.SITE}/@$username"

/** 生成二维码位图。纯本地计算，不发任何请求。 */
fun qrBitmap(text: String, sizePx: Int = 720): Bitmap {
    val hints = mapOf(
        EncodeHintType.MARGIN to 1,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val bmp = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    val black = android.graphics.Color.BLACK
    val white = android.graphics.Color.WHITE
    for (y in 0 until matrix.height) {
        for (x in 0 until matrix.width) {
            bmp.setPixel(x, y, if (matrix.get(x, y)) black else white)
        }
    }
    return bmp
}

/**
 * 把二维码和署名拼成一张 1080×1350 的图，方便直接存相册或发给别人。
 * 只用白底黑码，保证任何相册/聊天软件里都扫得出来。
 */
fun badgeImage(me: Profile, qrSize: Int = 720): Bitmap {
    val w = 1080
    val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(android.graphics.Color.WHITE)

    val qr = qrBitmap(profileLink(me.username), qrSize)
    c.drawBitmap(qr, ((w - qrSize) / 2).toFloat(), 120f, null)

    val name = Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(24, 24, 27)
        textSize = 62f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    c.drawText(me.displayName, w / 2f, 960f, name)

    val handle = Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(110, 110, 118)
        textSize = 40f
        textAlign = Paint.Align.CENTER
    }
    c.drawText("@${me.username}", w / 2f, 1024f, handle)

    val foot = Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.rgb(160, 160, 168)
        textSize = 30f
        textAlign = Paint.Align.CENTER
    }
    c.drawText("兽名片 · 扫一扫打开主页", w / 2f, 1210f, foot)
    return bmp
}

/** 存相册：Android 10+ 走 MediaStore，旧系统落在应用自己的图片目录（不需要任何存储权限）。 */
private suspend fun saveToGallery(ctx: Context, bmp: Bitmap, baseName: String): Pair<Uri?, String> =
    withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$baseName.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/兽名片")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null to "相册不可写"
                ctx.contentResolver.openOutputStream(uri)?.use {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                } ?: return@runCatching null to "写入失败"
                uri to "已保存到相册 Pictures/兽名片"
            } else {
                val dir = File(
                    ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: ctx.filesDir,
                    "兽名片",
                ).apply { mkdirs() }
                val f = File(dir, "$baseName.png")
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                null to "已保存到 ${f.absolutePath}"
            }
        }.getOrElse { null to (it.message ?: "保存失败") }
    }

/** 分享走 FileProvider 的 cache 文件，避免把相册 Uri 交给别的应用时踩权限。 */
private suspend fun shareImage(ctx: Context, bmp: Bitmap): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "furchannel-badge.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "分享名片").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    }.getOrElse { it.message ?: "分享失败" }
}

/** 首页顶部的「我的名片」入口：只在登录且拿到自己的档案时出现。 */
@Composable
fun MyBadgeEntry(me: Profile, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarBubble(me, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "我的名片",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "@${me.username} · 二维码与链接",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Filled.Badge, null,
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Icon(
                Icons.Filled.ChevronRight, null,
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AvatarBubble(me: Profile, size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = me.avatar,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (me.avatar.isNullOrBlank()) {
            Text(
                me.displayName.take(1),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** 名牌页：自己的卡片、二维码、复制链接、存图、分享。全部离线可用。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BadgeScreen(
    me: Profile,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val link = profileLink(me.username)

    val qr by produceState<Bitmap?>(initialValue = null, me.username) {
        value = withContext(Dispatchers.IO) { runCatching { qrBitmap(link) }.getOrNull() }
    }
    var busy by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("我的名片") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
            )
        },
    ) { pad ->
        // 大屏上名牌不能铺满整块画布：限宽后居中，读起来才像一张卡
        Box(
            Modifier
                .padding(pad)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AvatarBubble(me, 88.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        me.displayName,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "@${me.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val meta = listOfNotNull(
                        me.species?.takeIf { it.isNotBlank() }?.let { "物种 $it" },
                        me.maker?.takeIf { it.isNotBlank() }?.let { "装师 $it" },
                        me.location?.takeIf { it.isNotBlank() },
                    )
                    if (meta.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            meta.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    Surface(
                        color = Color.White,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.size(240.dp),
                    ) {
                        Box(Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                            val q = qr
                            if (q == null) {
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            } else {
                                androidx.compose.foundation.Image(
                                    bitmap = q.asImageBitmap(),
                                    contentDescription = "名片二维码",
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        link,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        clip.setText(AnnotatedString(link))
                        onMessage("链接已复制")
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("复制链接")
                }
                FilledTonalButton(
                    onClick = {
                        if (!busy) {
                            busy = true
                            scope.launch {
                                val (_, text) = saveToGallery(ctx, badgeImage(me), "furchannel-${me.username}")
                                busy = false
                                onMessage(text)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("存二维码")
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            val err = shareImage(ctx, badgeImage(me))
                            busy = false
                            err?.let(onMessage)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Share, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("分享图片")
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "二维码只包含你的公开主页链接，不含任何账号凭证；生成与保存都在本机完成，不上传服务器。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
        }
    }
}
