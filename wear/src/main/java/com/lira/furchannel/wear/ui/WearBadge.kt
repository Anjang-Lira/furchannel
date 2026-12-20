package com.lira.furchannel.wear.ui

import android.graphics.Bitmap
import android.graphics.Color as AColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Profile

/** 对外链接：官方主页一律 /@username */
fun profileLink(username: String): String = "${FurApi.SITE}/@$username"

/**
 * 二维码：跟手机版同一套 zxing 编码，纯本地算。
 * 表屏 204dp，码画到 108dp 就够对面手机对焦了，再大只是浪费。
 */
fun qrBitmap(text: String, sizePx: Int = 512): Bitmap {
    val hints = mapOf(
        EncodeHintType.MARGIN to 1,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val bmp = Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888)
    for (x in 0 until m.width) {
        for (y in 0 until m.height) {
            bmp.setPixel(x, y, if (m.get(x, y)) AColor.BLACK else AColor.WHITE)
        }
    }
    return bmp
}

/** 我的名片：名字 + 二维码 + 链接文字。抬腕让对面扫一下就能进主页 */
@Composable
fun WearBadge(me: Profile, onBack: (() -> Unit)? = null) {
    val link = remember(me.username) { profileLink(me.username) }
    val qr = remember(link) { runCatching { qrBitmap(link) }.getOrNull() }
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
            item { PageTop("我的名片", onBack) }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WearAvatar(me.avatar, 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            me.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "@" + me.username,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Box(
                    Modifier
                        .size(112.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(androidx.compose.ui.graphics.Color.White)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (qr != null) {
                        Image(
                            bitmap = qr.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text("码没生成", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            item {
                Text(
                    link,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Spacer(Modifier.height(2.dp))
                Text(
                    "对面用手机相机扫这个码，直接进你的兽频道主页。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}
