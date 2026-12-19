package com.lira.furchannel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.lira.furchannel.data.GatheringPoint
import com.lira.furchannel.data.Vdp
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File

private const val DEFAULT_LAT = 22.8170
private const val DEFAULT_LNG = 108.3665

/**
 * 地图页：原生 osmdroid 渲染，点位来自开放平台 gatherings/nearby。
 * 不再嵌官方 WebView —— 网页端 /live-map 是 SPA 的 404 兜底页，嵌进去只会得到「哎呀，你迷路了」。
 */
@Composable
fun MapScreen(
    vdp: Vdp?,
    loggedIn: Boolean,
    onLogin: () -> Unit,
    onOpenWeb: (String) -> Unit = {},
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current

    var points by remember { mutableStateOf<List<GatheringPoint>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<GatheringPoint?>(null) }
    var mapReady by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }

    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = ctx.packageName
            val base = File(ctx.cacheDir, "osmdroid")
            osmdroidBasePath = base
            osmdroidTileCache = File(base, "tiles")
            load(ctx, ctx.getSharedPreferences("osmdroid", android.content.Context.MODE_PRIVATE))
        }
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setBuiltInZoomControls(false)
            controller.setZoom(10.5)
            controller.setCenter(GeoPoint(DEFAULT_LAT, DEFAULT_LNG))
        }
    }

    suspend fun reload() {
        if (vdp == null || !vdp.configured) return
        loading = true
        error = null
        runCatching { vdp.nearby() }
            .onSuccess { points = it }
            .onFailure { error = it.message ?: "点位加载失败" }
        loading = false
    }

    LaunchedEffect(vdp?.configured, retry) { reload() }

    // 点位变化后重绘标记
    LaunchedEffect(points, mapReady) {
        if (!mapReady) return@LaunchedEffect
        mapView.overlays.clear()
        points.forEach { p ->
            val m = Marker(mapView).apply {
                position = GeoPoint(p.lat, p.lng)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = p.title
                snippet = p.address
                setOnMarkerClickListener { _, _ ->
                    selected = p
                    true
                }
            }
            mapView.overlays.add(m)
        }
        mapView.invalidate()
        if (points.isNotEmpty()) {
            val box = org.osmdroid.util.BoundingBox(
                points.maxOf { it.lat }, points.maxOf { it.lng },
                points.minOf { it.lat }, points.minOf { it.lng },
            )
            runCatching { mapView.zoomToBoundingBox(box, false, 90) }
        }
    }

    DisposableEffect(mapView) {
        onDispose { runCatching { mapView.onDetach() } }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.apply { mapReady = true }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // 右上角：回到默认视野
        SmallFloatingActionButton(
            onClick = {
                mapView.controller.animateTo(GeoPoint(DEFAULT_LAT, DEFAULT_LNG))
                mapView.controller.setZoom(10.5)
                selected = null
            },
            modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Icon(Icons.Filled.MyLocation, "回到当前位置附近", modifier = Modifier.size(18.dp))
        }

        // 底部信息卡
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            when {
                selected != null -> PointCard(
                    p = selected!!,
                    onClose = { selected = null },
                    onOpenWeb = onOpenWeb,
                )

                vdp == null || !vdp.configured -> HintCard(
                    title = "地图只显示底图",
                    body = "聚会点位来自 VDS 开放平台。在「我的 → 开放平台」填入 App ID 与 App Secret 后，这里会标出全国的场次。",
                    action = "去登录",
                    onAction = onLogin,
                )

                loading -> HintCard(
                    title = "正在读取聚会点位…",
                    body = "数据来自开放平台 gatherings/nearby",
                    action = null,
                    onAction = {},
                )

                error != null -> HintCard(
                    title = "点位加载失败",
                    body = error!!,
                    action = "重试",
                    onAction = { retry++ },
                )

                points.isEmpty() -> HintCard(
                    title = "暂时没有带坐标的场次",
                    body = "官方只给已登记场次打点，空是正常的，不是地图挂了。",
                    action = null,
                    onAction = {},
                )

                else -> HintCard(
                    title = "共 ${points.size} 个聚会点位",
                    body = "点地图上的标记看场次；双击或滚轮缩放。",
                    action = "打开聚会日历",
                    onAction = { onOpenWeb("https://fursuit.tv/gathering") },
                )
            }
        }
    }
}

@Composable
private fun PointCard(p: GatheringPoint, onClose: () -> Unit, onOpenWeb: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.LocationOn,
                    null,
                    Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    p.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Filled.Close, "关闭", Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    p.eventDate?.let { append(it) }
                    if (p.endDate != null && p.endDate != p.eventDate) append(" – ${p.endDate}")
                    if (p.address.isNotBlank()) append("\n${p.address}")
                },
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { onOpenWeb("https://fursuit.tv/gathering") },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Filled.OpenInNew, null, Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("官方日历", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun HintCard(title: String, body: String, action: String?, onAction: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(
                body,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (action != null) {
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onAction) { Text(action, fontSize = 12.5.sp) }
            }
        }
    }
}
