package com.lira.furchannel.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import android.util.LruCache
import com.lira.furchannel.data.NearbyGathering
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh

/**
 * 自绘的 Web Mercator 瓦片地图。
 *
 * 底图来自 OpenStreetMap 公开瓦片，不依赖任何地图 SDK、不需要 API key，
 * 所以不会像花瓣地图那样被包名 / 签名证书绑死。瓦片按 OSM 的瓦片使用政策
 * 带可识别的 User-Agent，并且有 64MB 磁盘缓存，同一块瓦片不会重复拉。
 *
 * 只画我们真的有数据的点：兽聚点位、你自己的位置。官方地图上那些「全世界用户
 * 坐标点」属于 /api/live-map 的数据，服务端不放行就不会有点，这里不编。
 */

private const val TILE_PX = 256.0
private const val MIN_Z = 2f
private const val MAX_Z = 17f

private fun worldW(z: Int): Double = TILE_PX * (1 shl z)

fun tileWorldX(lng: Double, z: Int): Double = (lng + 180.0) / 360.0 * worldW(z)

fun tileWorldY(lat: Double, z: Int): Double {
    val s = sin(Math.toRadians(lat.coerceIn(-85.0, 85.0)))
    return (0.5 - ln((1 + s) / (1 - s)) / (4 * PI)) * worldW(z)
}

fun tileLngOf(x: Double, z: Int): Double = x / worldW(z) * 360.0 - 180.0

fun tileLatOf(y: Double, z: Int): Double =
    Math.toDegrees(atan(sinh(PI * (1 - 2 * y / worldW(z)))))

/** 给定缩放级别与中心点，把屏幕位移换算成新的中心点（纬度在前） */
fun panCenter(
    center: Pair<Double, Double>,
    zoom: Float,
    dxPx: Float,
    dyPx: Float,
): Pair<Double, Double> {
    val z = zoom.roundToInt().coerceIn(MIN_Z.toInt(), MAX_Z.toInt())
    val scale = 2.0.pow((zoom - z).toDouble())
    val wx = tileWorldX(center.second, z) - dxPx / scale
    val wy = tileWorldY(center.first, z) - dyPx / scale
    val lat = tileLatOf(wy, z).coerceIn(-82.0, 82.0)
    return lat to tileLngOf(wx, z)
}

private class TileFetcher(ctx: Context) {
    private val client: OkHttpClient
    private val mem = LruCache<String, ImageBitmap>(96)

    init {
        val dir = File(ctx.cacheDir, "osm_tiles")
        runCatching { dir.mkdirs() }
        client = OkHttpClient.Builder()
            .cache(Cache(dir, 64L * 1024 * 1024))
            .build()
    }

    private fun cached(key: String): ImageBitmap? = mem.get(key)

    suspend fun load(z: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$z/$x/$y"
        mem.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val n = 1 shl z
            if (y < 0 || y >= n) return@withContext null
            val xx = ((x % n) + n) % n
            val req = Request.Builder()
                .url("https://tile.openstreetmap.org/$z/$xx/$y.png")
                .header(
                    "User-Agent",
                    "FurCard/0.28 (Android; third-party client for fursuit.tv)",
                )
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp == null) null else bmp.asImageBitmap().also { mem.put(key, it) }
                }
            } catch (t: Throwable) {
                null
            }
        }
    }
}

@Composable
fun TileMapView(
    center: Pair<Double, Double>,
    zoom: Float,
    markers: List<NearbyGathering>,
    myPos: Pair<Double, Double>?,
    onPan: (Float, Float) -> Unit,
    onZoom: (Float) -> Unit,
    onMarkerClick: (NearbyGathering) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val fetcher = remember { TileFetcher(ctx) }
    val tiles = remember { mutableStateMapOf<String, ImageBitmap>() }
    val density = LocalDensity.current

    val tileZ = zoom.roundToInt().coerceIn(MIN_Z.toInt(), MAX_Z.toInt())
    val scale = 2f.pow(zoom - tileZ)
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val accent = MaterialTheme.colorScheme.primary
    val mine = MaterialTheme.colorScheme.tertiary

    BoxWithConstraints(modifier) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val cwx = tileWorldX(center.second, tileZ)
        val cwy = tileWorldY(center.first, tileZ)
        val spanX = wPx / scale
        val spanY = hPx / scale
        val x0 = floor((cwx - spanX / 2) / TILE_PX).toInt()
        val x1 = floor((cwx + spanX / 2) / TILE_PX).toInt()
        val y0 = floor((cwy - spanY / 2) / TILE_PX).toInt()
        val y1 = floor((cwy + spanY / 2) / TILE_PX).toInt()

        LaunchedEffect(tileZ, x0, x1, y0, y1) {
            val need = ArrayList<Triple<Int, Int, Int>>()
            for (x in x0..x1) {
                for (y in y0..y1) {
                    if (!tiles.containsKey("$tileZ/$x/$y")) need.add(Triple(tileZ, x, y))
                }
            }
            if (need.isEmpty()) return@LaunchedEffect
            coroutineScope {
                val jobs = need.map { t ->
                    async { t to fetcher.load(t.first, t.second, t.third) }
                }
                val done = jobs.awaitAll()
                done.forEach { pair ->
                    val t = pair.first
                    val bmp = pair.second
                    if (bmp != null) tiles["${t.first}/${t.second}/${t.third}"] = bmp
                }
            }
        }

        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        if (pan != Offset.Zero) onPan(pan.x, pan.y)
                        if (gestureZoom != 1f) {
                            onZoom((zoom + ln(gestureZoom) / ln(2f)).coerceIn(MIN_Z, MAX_Z))
                        }
                    }
                }
                .pointerInput(markers) {
                    detectTapGestures { tap ->
                        val hitR = with(density) { 26.dp.toPx() }
                        var best: NearbyGathering? = null
                        var bestD = Float.MAX_VALUE
                        markers.forEach { g ->
                            val sx = ((tileWorldX(g.lng, tileZ) - cwx) * scale + wPx / 2).toFloat()
                            val sy = ((tileWorldY(g.lat, tileZ) - cwy) * scale + hPx / 2).toFloat()
                            val d = kotlin.math.hypot(tap.x - sx, tap.y - sy)
                            if (d < bestD && d <= hitR) {
                                bestD = d
                                best = g
                            }
                        }
                        best?.let(onMarkerClick)
                    }
                },
        ) {
            drawRect(surface)
            for (x in x0..x1) {
                for (y in y0..y1) {
                    val bmp = tiles["$tileZ/$x/$y"] ?: continue
                    val left = ((x * TILE_PX - cwx) * scale + wPx / 2).toFloat()
                    val top = ((y * TILE_PX - cwy) * scale + hPx / 2).toFloat()
                    val size = (TILE_PX * scale).roundToInt() + 1
                    drawImage(
                        image = bmp,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(bmp.width, bmp.height),
                        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                        dstSize = IntSize(size, size),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }

            // 兽聚点位：实心圆 + 描边，官方合作场多一圈
            markers.forEach { g ->
                val sx = ((tileWorldX(g.lng, tileZ) - cwx) * scale + wPx / 2).toFloat()
                val sy = ((tileWorldY(g.lat, tileZ) - cwy) * scale + hPx / 2).toFloat()
                if (sx < -40f || sy < -40f || sx > wPx + 40f || sy > hPx + 40f) return@forEach
                val c = Offset(sx, sy)
                if (g.coop) {
                    drawCircle(
                        color = accent.copy(alpha = 0.22f),
                        radius = 13.dp.toPx(),
                        center = c,
                    )
                }
                drawCircle(Color.White, radius = 7.dp.toPx(), center = c)
                drawCircle(accent, radius = 5.dp.toPx(), center = c)
            }

            // 你自己的位置
            myPos?.let { (lat, lng) ->
                val sx = ((tileWorldX(lng, tileZ) - cwx) * scale + wPx / 2).toFloat()
                val sy = ((tileWorldY(lat, tileZ) - cwy) * scale + hPx / 2).toFloat()
                val c = Offset(sx, sy)
                drawCircle(mine.copy(alpha = 0.18f), radius = 16.dp.toPx(), center = c)
                drawCircle(Color.White, radius = 8.dp.toPx(), center = c)
                drawCircle(mine, radius = 6.dp.toPx(), center = c)
                drawCircle(
                    color = mine,
                    radius = 6.dp.toPx(),
                    center = c,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }

        Column(
            Modifier.align(Alignment.TopEnd).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                tonalElevation = 2.dp,
            ) {
                Column {
                    androidx.compose.material3.IconButton(
                        onClick = { onZoom((zoom + 1f).coerceAtMost(MAX_Z)) },
                    ) { Icon(Icons.Filled.Add, "放大") }
                    androidx.compose.material3.IconButton(
                        onClick = { onZoom((zoom - 1f).coerceAtLeast(MIN_Z)) },
                    ) { Icon(Icons.Filled.Remove, "缩小") }
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
            ) {
                Text(
                    "z${zoom.roundToInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
        ) {
            Text(
                "底图 © OpenStreetMap contributors",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
    }
}
