package com.lira.furchannel.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lira.furchannel.data.CityCluster
import com.lira.furchannel.data.MapPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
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
 * 底图用 OpenStreetMap 体系的公开瓦片（WGS-84，和官方接口的坐标同一套），
 * 不需要任何地图 SDK、不需要 API key。国内直连 OSM 官方瓦片经常超时，
 * 所以这里放了多个镜像，谁通就用谁：连续失败会自动换源，也可以手动点状态条换。
 *
 * 瓦片全挂也不会白屏：退回经纬网格模式，点位仍然画在正确位置 ——
 * 投影是自己算的，不依赖底图。
 */

private const val TILE_PX = 256.0
private const val MIN_Z = 2f
private const val MAX_Z = 17f

data class TileSource(
    val id: String,
    val label: String,
    val attribution: String,
    val url: (Int, Int, Int) -> String,
)

/** 顺序即尝试顺序：德国镜像在国内相对最容易通，官方源留给海外网络 */
val TILE_SOURCES: List<TileSource> = listOf(
    TileSource(
        "de", "OSM 德国镜像", "© OpenStreetMap contributors",
    ) { z, x, y -> "https://tile.openstreetmap.de/$z/$x/$y.png" },
    TileSource(
        "org", "OSM 官方", "© OpenStreetMap contributors",
    ) { z, x, y -> "https://a.tile.openstreetmap.org/$z/$x/$y.png" },
    TileSource(
        "fr", "OSM 法国镜像", "© OpenStreetMap contributors",
    ) { z, x, y -> "https://tile.openstreetmap.fr/osmfr/$z/$x/$y.png" },
)

fun worldTileCount(z: Int): Double = TILE_PX * (1 shl z)

fun tileWorldX(lng: Double, z: Int): Double = (lng + 180.0) / 360.0 * worldTileCount(z)

fun tileWorldY(lat: Double, z: Int): Double {
    val s = sin(Math.toRadians(lat.coerceIn(-85.0, 85.0)))
    return (0.5 - ln((1 + s) / (1 - s)) / (4 * PI)) * worldTileCount(z)
}

fun tileLngOf(x: Double, z: Int): Double = x / worldTileCount(z) * 360.0 - 180.0

fun tileLatOf(y: Double, z: Int): Double =
    Math.toDegrees(atan(sinh(PI * (1 - 2 * y / worldTileCount(z)))))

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
    private val mem = LruCache<String, ImageBitmap>(128)

    init {
        val dir = File(ctx.cacheDir, "osm_tiles")
        runCatching { dir.mkdirs() }
        client = OkHttpClient.Builder()
            .cache(Cache(dir, 64L * 1024 * 1024))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    suspend fun load(src: TileSource, z: Int, x: Int, y: Int): ImageBitmap? {
        val key = "${src.id}/$z/$x/$y"
        mem.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val n = 1 shl z
            if (y < 0 || y >= n) return@withContext null
            val xx = ((x % n) + n) % n
            val req = Request.Builder()
                .url(src.url(z, xx, y))
                .header(
                    "User-Agent",
                    "FurCard/0.28 (Android; third-party client for fursuit.tv)",
                )
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    if (bytes.size < 200) return@use null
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
    markers: List<MapPoint>,
    clusters: List<CityCluster> = emptyList(),
    myPos: Pair<Double, Double>?,
    onPan: (Float, Float) -> Unit,
    onZoom: (Float) -> Unit,
    onMarkerClick: (MapPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val fetcher = remember { TileFetcher(ctx) }
    val tiles = remember { mutableStateMapOf<String, ImageBitmap>() }
    val density = LocalDensity.current

    var sourceIdx by remember { mutableIntStateOf(0) }
    var okCount by remember { mutableIntStateOf(0) }
    var failCount by remember { mutableIntStateOf(0) }
    val src = TILE_SOURCES[sourceIdx.coerceIn(0, TILE_SOURCES.lastIndex)]

    val tileZ = zoom.roundToInt().coerceIn(MIN_Z.toInt(), MAX_Z.toInt())
    val scale = 2f.pow(zoom - tileZ)
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val accent = MaterialTheme.colorScheme.primary
    val mine = MaterialTheme.colorScheme.secondary
    val bubbleTint = MaterialTheme.colorScheme.primary
    val avatars = remember { mutableStateMapOf<String, ImageBitmap>() }
    val client = remember { OkHttpClient() }

    // 头像按需加载：只拉视野里出现过的那些，失败就退化成普通圆点
    LaunchedEffect(markers) {
        val urls = markers.mapNotNull { it.avatar }
            .distinct()
            .filterNot { avatars.containsKey(it) }
            .take(180)
        urls.map { url ->
            async(Dispatchers.IO) {
                val bmp = runCatching {
                    client.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        android.graphics.BitmapFactory.decodeStream(resp.body?.byteStream())
                    }
                }.getOrNull()
                url to bmp
            }
        }.awaitAll().forEach { (url, bmp) -> if (bmp != null) avatars[url] = bmp.asImageBitmap() }
    }
    val grid = MaterialTheme.colorScheme.outlineVariant
    val groupTint = MaterialTheme.colorScheme.tertiary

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

        LaunchedEffect(src.id, tileZ, x0, x1, y0, y1) {
            val need = ArrayList<Triple<Int, Int, Int>>()
            for (x in x0..x1) {
                for (y in y0..y1) {
                    if (!tiles.containsKey("${src.id}/$tileZ/$x/$y")) need.add(Triple(tileZ, x, y))
                }
            }
            if (need.isEmpty()) return@LaunchedEffect
            var ok = 0
            var bad = 0
            // 一次最多 6 条并发，避免把镜像打得太狠
            need.chunked(6).forEach { batch ->
                coroutineScope {
                    val jobs = batch.map { t ->
                        async { t to fetcher.load(src, t.first, t.second, t.third) }
                    }
                    jobs.awaitAll().forEach { pair ->
                        val t = pair.first
                        val bmp = pair.second
                        if (bmp != null) {
                            tiles["${src.id}/${t.first}/${t.second}/${t.third}"] = bmp
                            ok++
                        } else {
                            bad++
                        }
                    }
                }
            }
            okCount = tiles.keys.count { it.startsWith("${src.id}/") }
            failCount = bad
            // 这个源基本不通：自动换下一个
            if (bad > 0 && ok == 0 && sourceIdx < TILE_SOURCES.lastIndex) {
                sourceIdx += 1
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
                .pointerInput(markers, center, zoom) {
                    detectTapGestures { tap ->
                        val hitR = with(density) { 26.dp.toPx() }
                        var best: MapPoint? = null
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

            var drawn = 0
            for (x in x0..x1) {
                for (y in y0..y1) {
                    val bmp = tiles["${src.id}/$tileZ/$x/$y"] ?: continue
                    drawn++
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

            // 一块瓦片都没拿到：退回经纬网格，至少能看清点在哪个经纬度
            if (drawn == 0) {
                val step = when {
                    zoom < 3f -> 30.0
                    zoom < 5f -> 10.0
                    zoom < 7f -> 5.0
                    zoom < 9f -> 2.0
                    else -> 0.5
                }
                val topLat = tileLatOf(cwy - spanY / 2, tileZ)
                val botLat = tileLatOf(cwy + spanY / 2, tileZ)
                val leftLng = tileLngOf(cwx - spanX / 2, tileZ)
                val rightLng = tileLngOf(cwx + spanX / 2, tileZ)
                var lng = floor(leftLng / step) * step
                while (lng <= rightLng) {
                    val sx = ((tileWorldX(lng, tileZ) - cwx) * scale + wPx / 2).toFloat()
                    drawLine(grid, Offset(sx, 0f), Offset(sx, hPx), strokeWidth = 1f)
                    lng += step
                }
                var lat = floor(botLat / step) * step
                while (lat <= topLat) {
                    val sy = ((tileWorldY(lat, tileZ) - cwy) * scale + hPx / 2).toFloat()
                    drawLine(grid, Offset(0f, sy), Offset(wPx, sy), strokeWidth = 1f)
                    lat += step
                }
                drawLine(
                    grid,
                    Offset(wPx / 2 - 10f, hPx / 2),
                    Offset(wPx / 2 + 10f, hPx / 2),
                    strokeWidth = 1f,
                )
                drawLine(
                    grid,
                    Offset(wPx / 2, hPx / 2 - 10f),
                    Offset(wPx / 2, hPx / 2 + 10f),
                    strokeWidth = 1f,
                )
            }

            // 城市气泡簇：圆越大 = 该城市聚合到的人越多，中间白字是人数
            if (clusters.isNotEmpty()) {
                val maxCount = clusters.maxOf { it.count }.coerceAtLeast(1)
                val bubble = bubbleTint
                val numPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = android.graphics.Color.WHITE
                    textAlign = android.graphics.Paint.Align.CENTER
                    typeface = android.graphics.Typeface.create(
                        android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD,
                    )
                }
                clusters.forEach { c ->
                    val sx = ((tileWorldX(c.lng, tileZ) - cwx) * scale + wPx / 2).toFloat()
                    val sy = ((tileWorldY(c.lat, tileZ) - cwy) * scale + hPx / 2).toFloat()
                    if (sx < -80f || sx > wPx + 80f || sy < -80f || sy > hPx + 80f) return@forEach
                    val grow = kotlin.math.sqrt(c.count.toFloat() / maxCount)
                    val r = (11f + 25f * grow).dp.toPx()
                    val center = Offset(sx, sy)
                    drawCircle(bubble.copy(alpha = 0.18f), radius = r * 1.12f, center = center)
                    drawCircle(bubble, radius = r, center = center)
                    val label = if (c.count >= 10000) "%.1fw".format(c.count / 10000f) else c.count.toString()
                    numPaint.textSize = (r * 0.78f).coerceIn(9.dp.toPx(), 20.dp.toPx())
                    drawContext.canvas.nativeCanvas.drawText(
                        label, sx, sy + numPaint.textSize * 0.35f, numPaint,
                    )
                }
            }

            // 兽聚点位：实心圆 + 白边，官方合作场多一圈光晕
            markers.forEach { g ->
                val sx = ((tileWorldX(g.lng, tileZ) - cwx) * scale + wPx / 2).toFloat()
                val sy = ((tileWorldY(g.lat, tileZ) - cwy) * scale + hPx / 2).toFloat()
                if (sx < -40f || sy < -40f || sx > wPx + 40f || sy > hPx + 40f) return@forEach
                val c = Offset(sx, sy)
                val bit = g.avatar?.let { avatars[it] }
                if (bit != null) {
                    // 群组成员：头像裁圆 + 白边，放大才画（和官方一样，缩小时不会糊成一坨）
                    val r = 13.dp.toPx()
                    drawCircle(Color.White, radius = r + 2.dp.toPx(), center = c)
                    clipPath(
                        Path().apply { addOval(Rect(sx - r, sy - r, sx + r, sy + r)) },
                    ) {
                        drawImage(
                            image = bit,
                            dstOffset = IntOffset((sx - r).toInt(), (sy - r).toInt()),
                            dstSize = IntSize((r * 2).toInt(), (r * 2).toInt()),
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                    drawCircle(groupTint, radius = r + 2.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx()))
                } else {
                    val extra = (kotlin.math.min(g.weight, 40) * 0.18f).dp
                    val tint = if (g.isGroup) groupTint else accent
                    if (g.weight > 0 || g.isGroup) {
                        drawCircle(tint.copy(alpha = 0.20f), radius = (9.dp + extra).toPx(), center = c)
                    }
                    drawCircle(Color.White, radius = 7.dp.toPx(), center = c)
                    drawCircle(tint, radius = (5.dp + extra).toPx(), center = c)
                }
            }

            // 你自己的位置
            myPos?.let { (lat, lng) ->
                val sx = ((tileWorldX(lng, tileZ) - cwx) * scale + wPx / 2).toFloat()
                val sy = ((tileWorldY(lat, tileZ) - cwy) * scale + hPx / 2).toFloat()
                val c = Offset(sx, sy)
                drawCircle(mine.copy(alpha = 0.18f), radius = 16.dp.toPx(), center = c)
                drawCircle(Color.White, radius = 8.dp.toPx(), center = c)
                drawCircle(mine, radius = 6.dp.toPx(), center = c)
                drawCircle(mine, radius = 6.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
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
                    IconButton(onClick = { onZoom((zoom + 1f).coerceAtMost(MAX_Z)) }) {
                        Icon(Icons.Filled.Add, "放大")
                    }
                    IconButton(onClick = { onZoom((zoom - 1f).coerceAtLeast(MIN_Z)) }) {
                        Icon(Icons.Filled.Remove, "缩小")
                    }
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

        Column(
            Modifier.align(Alignment.BottomStart).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (okCount > 0) {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f)
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                modifier = Modifier.clickable {
                    // 手动换源，清掉计数重新拉
                    sourceIdx = (sourceIdx + 1) % TILE_SOURCES.size
                    okCount = 0
                    failCount = 0
                },
            ) {
                Text(
                    when {
                        okCount > 0 -> "底图 ${src.label} · ${okCount} 块"
                        failCount > 0 -> "底图不通（${src.label}）· 点这里换源"
                        else -> "底图加载中 · ${src.label}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (okCount > 0) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
            ) {
                Text(
                    src.attribution,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
    }
}
