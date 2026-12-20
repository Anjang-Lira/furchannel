package com.lira.furchannel.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import com.lira.furchannel.data.JsonShape
import com.lira.furchannel.data.LiveMapParser
import com.lira.furchannel.data.MapPoint
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import coil.compose.AsyncImage
import com.lira.furchannel.data.LiveMapList
import com.lira.furchannel.data.CityCluster
import com.lira.furchannel.data.CityIndex
import com.lira.furchannel.data.LmLoc
import com.lira.furchannel.data.LmGroup
import com.lira.furchannel.data.LmUser
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.NearbyGathering
import com.lira.furchannel.data.NearbyParser
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 「附近」实验扩展。
 *
 * 这个页面刻意做成「先同意、再看数据」：官方 App 的雷达 / 共鸣 / 附近的人
 * 是本客户端复刻不出来的（下面「官方能力对照」写清了原因），
 * 所以这里只承诺两件事：公开兽聚点位能用；其它接口试一下并把原文告诉你。
 */
@Composable
fun NearbyScreen(
    api: FurApi,
    loggedIn: Boolean,
    ackVersion: Int,
    onAck: () -> Unit,
    onBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
) {
    if (ackVersion < NEARBY_ACK_VERSION) {
        DisclaimerGate(onAgree = onAck, onBack = onBack)
        return
    }

    var tab by remember { mutableStateOf(0) }
    var tick by remember { mutableStateOf(0) }
    var coords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var city by remember { mutableStateOf<String?>(null) }
    var locHint by remember { mutableStateOf("还没有位置：点「使用我的位置」或用下面的城市先看看") }
    var list by remember { mutableStateOf<List<NearbyGathering>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var probe by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var probing by remember { mutableStateOf(false) }
    var mapZoom by remember { mutableStateOf(4f) }
    var mapCenter by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var picked by remember { mutableStateOf<MapPoint?>(null) }
    var heat by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var groupPins by remember { mutableStateOf<List<MapPoint>>(emptyList()) }
    var groupRows by remember {
        mutableStateOf<List<Triple<String, Int, String>>>(emptyList())
    }
    var groupKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    var groupCityRows by remember {
        mutableStateOf<List<Triple<String, String, Int>>>(emptyList())
    }
    var memberRows by remember { mutableStateOf<List<LmLoc>>(emptyList()) }
    var mapGroups by remember { mutableStateOf<List<LmGroup>>(emptyList()) }
    var entered by remember { mutableStateOf<LmGroup?>(null) }
    var memberPins by remember { mutableStateOf<List<MapPoint>>(emptyList()) }
    var memStatus by remember { mutableStateOf("未加载") }
    var groupMemberLocs by remember { mutableStateOf<List<LmLoc>>(emptyList()) }
    val clusters = remember(memberRows, groupMemberLocs) {
        (memberRows + groupMemberLocs)
            .filter { it.city.isNotBlank() }
            .groupBy { it.city.trim() }
            .mapNotNull { (city, list) ->
                val c = CityIndex.find(city) ?: return@mapNotNull null
                CityCluster(c.name, c.lat, c.lng, list.size)
            }
            .sortedByDescending { it.count }
    }
    var rawDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var rawMode by remember { mutableStateOf(false) }
    var probeRows by remember {
        mutableStateOf<List<Triple<String, String, Pair<Int, String>>>>(emptyList())
    }
    var tileRows by remember {
        mutableStateOf<List<Triple<String, Int, Int>>>(emptyList())
    }
    // 系统权限框之前先自己讲清楚：用途、发到哪、拒绝会怎样
    var showLocRationale by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    fun locateOnce() {
        @SuppressLint("MissingPermission")
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            locHint = "这台设备没有定位服务"
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                ctx, Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            locHint = "没有定位权限"
            return
        }
        locHint = "正在定位…"
        val last = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { p ->
            runCatching { lm.getLastKnownLocation(p) }.getOrNull()
        }.maxByOrNull { it.time }

        var settled = false
        val listener = object : android.location.LocationListener {
            override fun onLocationChanged(location: Location) {
                if (settled) return
                settled = true
                coords = location.latitude to location.longitude
                locHint = "已定位 · 精度约 ${location.accuracy.toInt()} 米"
                runCatching { lm.removeUpdates(this) }
            }

            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        if (last != null) {
            coords = last.latitude to last.longitude
            locHint = "已用最近一次定位 · 精度约 ${last.accuracy.toInt()} 米"
        }
        runCatching {
            lm.requestLocationUpdates(
                LocationManager.NETWORK_PROVIDER, 0L, 0f, listener, Looper.getMainLooper(),
            )
        }
        scope.launch {
            kotlinx.coroutines.delay(12_000)
            if (!settled && last == null) locHint = "定位超时，用下面的城市先看看"
            runCatching { lm.removeUpdates(listener) }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.any { it }) locateOnce() else locHint = "你拒绝了定位权限，用城市代替"
    }

    fun askLocation() {
        val granted = ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            // 已经授权过：不再打扰，直接取一次位置
            locateOnce()
        } else {
            // 没授权：先弹我们自己的说明，用户点「继续」才去调系统权限框
            showLocRationale = true
        }
    }

    LaunchedEffect(coords, tick) {
        val c = coords ?: return@LaunchedEffect
        loading = true
        err = null
        val found = LinkedHashMap<String, NearbyGathering>()
        fun merge(raw: String) {
            val root = com.lira.furchannel.data.parseRoot(raw) ?: return
            NearbyParser.gatherings(root).forEach { o ->
                val g = NearbyParser.gathering(o) ?: return@forEach
                found[g.id.ifBlank { g.title + g.eventDate }] = g.copy(
                    distanceKm = NearbyParser.distanceKm(c.first, c.second, g.lat, g.lng),
                )
            }
        }
        runCatching { api.nearbyGatherings(c.first, c.second) }
            .onSuccess { merge(it) }
            .onFailure { err = it.message ?: "拉取失败" }
        // 登录后再拉一次全量：匿名接口只给 4 条近期场，全量要令牌
        if (loggedIn) {
            runCatching { api.destinationGatherings("", 45) }.onSuccess { merge(it) }
        }
        list = found.values.sortedBy { it.distanceKm }
        if (list.isEmpty() && err == null) err = null
        loading = false
    }

    // 群组点位：把带参数的各种 /groups 变体都试一遍；有坐标的直接用，只有城市的挂到兽聚城市锚点上
    LaunchedEffect(loggedIn, list.size) {
        if (!loggedIn) return@LaunchedEffect
        val found = LinkedHashMap<String, MapPoint>()
        var cityGroups: List<Triple<String, String, Int>> = emptyList()
        var keys: List<String> = emptyList()
        val rows = ArrayList<Triple<String, Int, String>>()
        GROUP_VARIANTS.forEach { path ->
            val r = runCatching { api.liveProbe(path) }.getOrDefault(-1 to "")
            val pts = if (r.first in 200..299) LiveMapList.groupPoints(r.second) else emptyList()
            pts.forEach { p ->
                found["${p.title}@${"%.3f".format(p.lat)},${"%.3f".format(p.lng)}"] = p
            }
            if (r.first in 200..299) {
                if (cityGroups.isEmpty()) cityGroups = LiveMapList.groupCities(r.second)
                if (keys.isEmpty()) keys = LiveMapList.groupKeys(r.second)
            }
            rows += Triple(
                path, r.first,
                when {
                    r.first !in 200..299 -> r.second.take(60).ifBlank { "空响应" }
                    pts.isNotEmpty() -> "有坐标 ${pts.size} 个"
                    else -> "无坐标"
                },
            )
        }
        // 只有城市名的群组：用兽聚城市坐标当锚点
        val anchorOf = HashMap<String, Pair<Double, Double>>()
        list.forEach { g ->
            val c = g.city.trim().removeSuffix("市")
            if (c.isNotBlank()) anchorOf[c] = g.lat to g.lng
        }
        cityGroups.forEach { (name, city, members) ->
            val key = city.removeSuffix("市")
            val hit = anchorOf.entries.firstOrNull { key.contains(it.key) || it.key.contains(key) }
            if (hit != null) {
                found["G:$name"] = MapPoint(
                    hit.value.first, hit.value.second, name,
                    listOfNotNull("$members 人".takeIf { members > 0 }, city).joinToString(" · "),
                    isGroup = true,
                )
            }
        }
        // 别人的标点：/live-map/locations 里如果带城市或坐标，就全部画出来
        val locs = ArrayList<LmLoc>()
        listOf("/api/live-map/locations", "/api/live-map/locations?scope=all").forEach { path ->
            val r = runCatching { api.liveProbe(path) }.getOrDefault(-1 to "")
            if (r.first in 200..299) {
                LiveMapList.locations(r.second).forEach { l ->
                    if (locs.none { it.name == l.name && it.city == l.city }) locs += l
                }
            }
        }
        locs.forEachIndexed { i, l ->
            val key = "L:${l.name}:${l.city}:$i"
            if (l.lat != null && l.lng != null) {
                found[key] = MapPoint(
                    l.lat, l.lng, l.name,
                    listOfNotNull(l.city.takeIf { it.isNotBlank() }, l.granularity.takeIf { it.isNotBlank() })
                        .joinToString(" · "),
                    isGroup = true,
                )
            } else if (l.city.isNotBlank()) {
                val k = l.city.removeSuffix("市")
                val hit = anchorOf.entries.firstOrNull { k.contains(it.key) || it.key.contains(k) }
                if (hit != null) {
                    found[key] = MapPoint(
                        hit.value.first, hit.value.second, l.name,
                        listOfNotNull(l.city, l.granularity.takeIf { it.isNotBlank() }).joinToString(" · "),
                        isGroup = true,
                    )
                }
            }
        }
        memberRows = locs
        groupRows = rows
        groupKeys = keys
        groupCityRows = cityGroups
        groupPins = found.values.toList()
    }

    // 地图页的「位置共享群组」入口
    LaunchedEffect(loggedIn) {
        if (!loggedIn) return@LaunchedEffect
        val r = runCatching { api.liveProbe("/api/live-map/groups") }.getOrDefault(-1 to "")
        if (r.first in 200..299) mapGroups = LiveMapList.groups(r.second)
    }

    // 进群后按当前视野/缩放拉点位：放大一次就再拉一次，和官方「慢慢显示更多头像」一个逻辑
    LaunchedEffect(entered?.uuid, mapZoom, mapCenter) {
        val g = entered ?: return@LaunchedEffect
        memStatus = "加载中…"
        kotlinx.coroutines.delay(320)
        val uuid = g.uuid.ifBlank { g.id }
        val c = mapCenter ?: (31.0 to 110.0)
        val dLng = 360.0 / Math.pow(2.0, mapZoom.toDouble()) * 1.6
        val dLat = dLng * 0.6
        val z = Math.round(mapZoom)
        val paths = listOf(
            "/api/live-map/locations?group_uuid=$uuid&zoom=$z",
            "/api/live-map/locations?group_uuid=$uuid",
            "/api/live-map/groups/$uuid/locations",
            "/api/live-map/locations?group_uuid=$uuid" +
                "&min_lat=${"%.4f".format(c.first - dLat)}&max_lat=${"%.4f".format(c.first + dLat)}" +
                "&min_lng=${"%.4f".format(c.second - dLng)}&max_lng=${"%.4f".format(c.second + dLng)}",
            "/api/live-map/locations?lat=${"%.4f".format(c.first)}&lng=${"%.4f".format(c.second)}" +
                "&radius=20000&group_uuid=$uuid",
        )
        val acc = LinkedHashMap<String, MapPoint>()
        var src = ""
        var shown = 0
        paths.forEach { path ->
            val r = runCatching { api.liveProbe(path) }.getOrDefault(-1 to "")
            if (r.first in 200..299) {
                val ls = LiveMapList.locations(r.second)
                if (ls.isNotEmpty()) {
                    shown += ls.size
                    if (src.isBlank()) src = path.substringBefore('?')
                    ls.forEach { l ->
                        val key = (l.userId.ifBlank { l.name }) + "@" + (l.lat ?: 0.0) + "," + (l.lng ?: 0.0)
                        if (acc.containsKey(key)) return@forEach
                        val pt = when {
                            l.lat != null && l.lng != null -> MapPoint(
                                l.lat, l.lng, l.name,
                                listOfNotNull(l.city.ifBlank { null }, l.granularity.ifBlank { null })
                                    .joinToString(" · "),
                                isGroup = true, avatar = l.avatar,
                            )
                            l.city.isNotBlank() -> CityIndex.find(l.city)?.let { city ->
                                MapPoint(
                                    city.lat, city.lng, l.name,
                                    listOfNotNull(l.city, "城市粒度").joinToString(" · "),
                                    isGroup = true, avatar = l.avatar,
                                )
                            }
                            else -> null
                        }
                        if (pt != null) acc[key] = pt
                    }
                }
            }
        }
        // 成员名单：官方「查看群组成员」那条路，成员资料的所在地是公开字段
        val memberPaths = listOf(
            "/api/groups/$uuid/members?limit=200",
            "/api/live-map/groups/$uuid/members?limit=200",
            "/api/groups/$uuid/members",
            "/api/live-map/groups/$uuid/members",
        )
        val extra = ArrayList<LmLoc>()
        memberPaths.forEach { path ->
            val r = runCatching { api.liveProbe(path) }.getOrDefault(-1 to "")
            if (r.first in 200..299) {
                LiveMapList.locations(r.second).forEach { l ->
                    if (l.city.isNotBlank() && extra.none { it.userId == l.userId && it.name == l.name }) {
                        extra += l
                    }
                }
            }
        }
        if (extra.isNotEmpty()) {
            groupMemberLocs = extra
            if (src.isBlank()) src = "成员名单"
        }

        extra.forEachIndexed { i, l ->
            val city = CityIndex.find(l.city) ?: return@forEachIndexed
            val key = "m:${l.userId.ifBlank { l.name }}:$i"
            if (acc.containsKey(key)) return@forEachIndexed
            acc[key] = MapPoint(
                city.lat, city.lng, l.name,
                listOfNotNull(l.city, "城市粒度").joinToString(" · "),
                isGroup = true, avatar = l.avatar,
            )
        }

        memberPins = acc.values.toList()
        memStatus = when {
            acc.isEmpty() -> "接口没回点位（$shown 条原始记录）"
            else -> "点位来自 $src · ${acc.size} 个"
        }
    }

    // 城市聚合：把公开资料里出现的所在地，按兽聚城市名数一遍（纯公开信息，不涉及任何位置共享）
    LaunchedEffect(list.size) {
        if (list.isEmpty() || heat.isNotEmpty()) return@LaunchedEffect
        val locs = ArrayList<String>()
        runCatching { api.exploreFeed(24) }.getOrNull()
            ?.forEach { p -> p.user.location?.takeIf { it.isNotBlank() }?.let { locs += it } }
        runCatching { api.todayFeed(16) }.getOrNull()
            ?.forEach { p -> p.user.location?.takeIf { it.isNotBlank() }?.let { locs += it } }
        if (locs.isEmpty()) return@LaunchedEffect
        val counts = HashMap<String, Int>()
        list.forEach { g ->
            val city = g.city.trim().removeSuffix("市")
            if (city.isNotBlank()) {
                val hit = locs.count { it.contains(city) }
                if (hit > 0) counts[g.city.trim()] = hit
            }
        }
        heat = counts
    }

    if (showLocRationale) {
        AlertDialog(
            onDismissRequest = { showLocRationale = false },
            title = { Text("为什么需要定位权限") },
            text = {
                Column {
                    Text(
                        "这个权限只服务于「附近」这一个功能，用途只有一件事：把你当前的经纬度当参数，去问官方接口附近有哪些兽聚，再在本地算距离。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(Gap.m))
                    Text("它会做什么", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "· 只取一次位置（最近一次定位或单次定位，12 秒没结果就放弃）\n" +
                            "· 坐标只作为请求参数发给 api.fursuit.tv，和你用官方 App 时一样\n" +
                            "· 定了位就把那个更新监听立刻摘掉",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Gap.s))
                    Text("它不会做什么", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "· 不申请后台定位，App 退到后台不会再取位置\n" +
                            "· 不持续追踪、不画轨迹、不记录历史位置\n" +
                            "· 坐标不写进本地文件或偏好设置，退出就没了\n" +
                            "· 不经过任何第三方服务器，也不用于广告或统计",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Gap.s))
                    Text(
                        "拒绝也完全能用：下面给了南宁、广州、成都三个参考点，距离照样算，只是不准。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showLocRationale = false
                    permLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }) { Text("继续，去授权") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showLocRationale = false
                    locHint = "没有授权，用城市参考点先看看"
                }) { Text("用城市代替") }
            },
        )
    }

    rawDialog?.let { (path, body) ->
        val clip = LocalClipboardManager.current
        val shape = remember(path, body) { JsonShape.lines(body).joinToString("\n") }
        val shown = if (rawMode) body else shape
        AlertDialog(
            onDismissRequest = { rawDialog = null },
            title = { Text(path, style = MaterialTheme.typography.titleSmall) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = !rawMode,
                            onClick = { rawMode = false },
                            label = { Text("字段结构") },
                        )
                        Spacer(Modifier.width(Gap.s))
                        FilterChip(
                            selected = rawMode,
                            onClick = { rawMode = true },
                            label = { Text("原始 JSON") },
                        )
                    }
                    Spacer(Modifier.height(Gap.s))
                    SelectionContainer {
                        Column(
                            Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        ) {
                            Text(
                                shown,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { clip.setText(AnnotatedString(shown)) }) { Text("复制") }
            },
            dismissButton = {
                TextButton(onClick = { rawDialog = null }) { Text("关闭") }
            },
        )
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        OverlayTopBar(
            title = "附近（实验）",
            subtitle = "第三方实验功能 · 与官方无关 · 随时可能失效",
            onBack = onBack,
        ) {
            IconButton(onClick = { tick++ }, enabled = coords != null && !loading) {
                Icon(Icons.Filled.Refresh, "刷新")
            }
        }

        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("兽聚") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("地图") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("群组") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("对照") })
        }
        Spacer(Modifier.height(Gap.xs))

        if (tab == 1) {
            MapTab(
                center = mapCenter ?: (coords ?: NANNING),
                zoom = mapZoom,
                onZoom = { mapZoom = it },
                onCenter = { mapCenter = it },
                pins = list.map {
                    MapPoint(
                        it.lat, it.lng, it.title,
                        listOfNotNull(it.city, it.eventDate.take(10)).joinToString(" · "),
                        weight = heat[it.city.trim()] ?: 0,
                    )
                } + groupPins + memberPins,
                myPos = coords,
                selected = picked,
                onSelect = { picked = it },
                groupCount = groupPins.size,
                clusters = clusters,
                mapGroups = mapGroups,
                entered = entered,
                onEnter = { g ->
                    entered = g
                    mapCenter = 31.0 to 110.0
                    mapZoom = 4.2f
                },
                onExit = { entered = null },
                memStatus = memStatus,
            )
        }

        if (tab == 2) {
            GroupsTab(
                api = api,
                loggedIn = loggedIn,
                onOpenProfile = onOpenWeb,
                probeRows = groupRows,
                probeKeys = groupKeys,
                cityRows = groupCityRows,
                members = memberRows,
            )
        }

        if (tab == 0) {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = Pad.screen, end = Pad.screen, top = Gap.s, bottom = Gap.xl,
                ),
                verticalArrangement = Arrangement.spacedBy(Gap.m),
            ) {
                item("warn") { ExpWarning() }

                item("loc") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(Modifier.padding(Pad.card)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.MyLocation, null, Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(Gap.s))
                                Text("位置", style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(Gap.xs))
                            Text(
                                locHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Gap.m))
                            Row(horizontalArrangement = Arrangement.spacedBy(Gap.s)) {
                                FilledTonalButton(onClick = { askLocation() }) {
                                    Icon(Icons.Filled.LocationOn, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(Gap.xs))
                                    Text("使用我的位置")
                                }
                                TextButton(onClick = { showLocRationale = true }) {
                                    Text("为什么要这个权限")
                                }
                            }
                            Spacer(Modifier.height(Gap.xs))
                            Text(
                                "只取一次前台位置，坐标只作为参数发给官方接口，不存本地、不上报第三方；拒绝也能用城市参考点。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Gap.s))
                            Text(
                                "没有定位权限时，用这些城市当参考点：",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Gap.xs))
                            Row(horizontalArrangement = Arrangement.spacedBy(Gap.s)) {
                                CityChip("南宁", 22.8170, 108.3665, city) {
                                    city = "南宁"; coords = it; locHint = "参考点：南宁"
                                }
                                CityChip("广州", 23.1291, 113.2644, city) {
                                    city = "广州"; coords = it; locHint = "参考点：广州"
                                }
                                CityChip("成都", 30.5728, 104.0668, city) {
                                    city = "成都"; coords = it; locHint = "参考点：成都"
                                }
                            }
                        }
                    }
                }

                if (coords != null && list.isNotEmpty()) {
                    item("radar") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                        ) {
                            Column(Modifier.padding(Pad.card)) {
                                Text("相对方位示意", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(Gap.xs))
                                Text(
                                    "只是把距离和方位画成极坐标，不是地图，也没有底图",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(Gap.s))
                                CompassPlot(coords!!, list.take(12))
                            }
                        }
                    }
                }

                when {
                    loading -> item("load") {
                        Row(
                            Modifier.fillMaxWidth().padding(Gap.xl),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(Gap.s))
                            Text("正在拉取…", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    err != null -> item("err") { ErrCard(err!!, onRetry = { tick++ }) }

                    coords == null -> item("hint") {
                        EmptyHint("先给一个位置，才能算距离")
                    }

                    list.isEmpty() -> item("empty") { EmptyHint("这个范围内没有公开兽聚") }

                    else -> {
                        item("count") {
                            SectionLabel("${list.size} 场 · 由近到远")
                        }
                        items(list, key = { it.id }) { g ->
                            GatheringCard(g) {
                                onOpenWeb("${FurApi.SITE}/gathering/${g.id}")
                            }
                        }
                    }
                }
            }
        } else if (tab == 3) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = Pad.screen),
            ) {
                Spacer(Modifier.height(Gap.m))
                ExpWarning()
                Spacer(Modifier.height(Gap.m))
                CapabilityTable()
                Spacer(Modifier.height(Gap.m))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(Modifier.padding(Pad.card)) {
                        Text("批量诊断 live-map", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(Gap.xs))
                        Text(
                            if (loggedIn) {
                                "带你自己的令牌依次请求下面这些路径，服务端回什么就显示什么。没有任何一条会写数据。"
                            } else {
                                "未登录时一律 401「未提供认证令牌」。登录后再跑一次，就知道你的令牌能不能读这些数据。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Gap.m))
                        FilledTonalButton(
                            onClick = {
                                if (probing) return@FilledTonalButton
                                probing = true
                                probeRows = emptyList()
                                scope.launch {
                                    val acc = ArrayList<Triple<String, String, Pair<Int, String>>>()
                                    PROBE_PATHS.forEach { (label, path) ->
                                        val r = runCatching { api.liveProbe(path) }
                                            .getOrDefault(-1 to "请求本身失败")
                                        acc += Triple(label, path, r)
                                        probeRows = acc.toList()
                                    }
                                    probing = false
                                }
                            },
                            enabled = !probing,
                        ) {
                            if (probing) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("开始诊断（${PROBE_PATHS.size} 条）")
                            }
                        }
                        if (probeRows.isNotEmpty()) {
                            Spacer(Modifier.height(Gap.m))
                            probeRows.forEach { (label, path, res) ->
                                val (code, body) = res
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                        .clickable { rawDialog = path to body },
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(label, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            path,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (body.isNotBlank()) {
                                            Text(
                                                body.take(120).replace("\n", " "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Text(
                                        if (code < 0) "失败" else "HTTP $code",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            code in 200..299 -> MaterialTheme.colorScheme.primary
                                            code < 0 -> MaterialTheme.colorScheme.error
                                            code == 401 || code == 403 -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(start = Gap.s),
                                    )
                                }
                                HorizontalDivider(
                                    Modifier.padding(vertical = 2.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Gap.m))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(Modifier.padding(Pad.card)) {
                        Text("群组点位探测", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(Gap.xs))
                        Text(
                            "官方地图上那些圆点如果不是兽聚，大概就是位置共享群组。这里把 /groups 的几种参数写法都发一遍，" +
                                "看哪个会回带坐标的群组。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Gap.m))
                        OutlinedButton(
                            onClick = {
                                if (probing) return@OutlinedButton
                                probing = true
                                groupRows = emptyList()
                                scope.launch {
                                    val acc = ArrayList<Triple<String, Int, String>>()
                                    GROUP_VARIANTS.forEach { path ->
                                        val r = runCatching { api.liveProbe(path) }
                                            .getOrDefault(-1 to "")
                                        val hasPoint = LiveMapList.groupPoints(r.second).size
                                        acc += Triple(path, r.first, if (hasPoint > 0) "有坐标 $hasPoint 个" else r.second.take(60))
                                        groupRows = acc.toList()
                                    }
                                    probing = false
                                }
                            },
                            enabled = !probing,
                        ) { Text("探测 ${GROUP_VARIANTS.size} 种写法") }
                        groupRows.forEach { (path, code, note) ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                    .clickable { rawDialog = path to note },
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(path, style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        note.replace("\n", " "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    if (code < 0) "失败" else "HTTP $code",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (code in 200..299) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Gap.m))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(Modifier.padding(Pad.card)) {
                        Text("底图连通性自检", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(Gap.xs))
                        Text(
                            "国内网络经常连不上 OSM 官方瓦片，地图就会只剩网格。点一次，看哪家源在你这台手机上是通的。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Gap.m))
                        OutlinedButton(
                            onClick = {
                                if (probing) return@OutlinedButton
                                probing = true
                                tileRows = emptyList()
                                scope.launch {
                                    val acc = ArrayList<Triple<String, Int, Int>>()
                                    TILE_SOURCES.forEach { src ->
                                        val r = runCatching { api.urlProbe(src.url(4, 12, 6)) }
                                            .getOrDefault(Triple(-1, 0, ""))
                                        acc += Triple(src.label, r.first, r.second)
                                        tileRows = acc.toList()
                                    }
                                    probing = false
                                }
                            },
                            enabled = !probing,
                        ) { Text("测一遍瓦片源") }
                        if (tileRows.isNotEmpty()) {
                            Spacer(Modifier.height(Gap.m))
                            tileRows.forEach { (label, code, bytes) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        when {
                                            code < 0 -> "连不上"
                                            code in 200..299 && bytes > 1000 -> "通 · ${bytes / 1024} KB"
                                            code in 200..299 -> "通但内容异常"
                                            else -> "HTTP $code"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (code in 200..299 && bytes > 1000) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Gap.xl))
            }
        }
    }
}

/* ---------------- 免责声明门槛 ---------------- */

/**
 * 诊断用的只读路径。全部是 GET，不写任何数据；列在这里是为了让结果可复现，
 * 而不是靠我在聊天里转述。
 */
/**
 * 群组点位探测：官方地图上的「位置共享群组」圆点，很可能来自某个带 bbox / 半径参数的 /groups 变体。
 * 这里把可能的参数写法排成一排，谁回了带坐标的群组就用谁；全都没坐标就是真没有。
 */
private val GROUP_VARIANTS = listOf(
    "/api/live-map/groups",
    "/api/live-map/groups?lat=22.8170&lng=108.3665&radius=2000",
    "/api/live-map/groups?latitude=22.8170&longitude=108.3665&radius=2000",
    "/api/live-map/groups?lat=22.8170&lng=108.3665&limit=200",
    "/api/live-map/groups?scope=map",
    "/api/live-map/groups/discover",
    "/api/live-map/groups/nearby?lat=22.8170&lng=108.3665",
)

private val PROBE_PATHS = listOf(
    "地图数据" to "/api/map",
    "附近群组" to "/api/live-map/groups",
    "群组邀请" to "/api/live-map/groups/invites/x",
    "位置点" to "/api/live-map/locations",
    "附近的人" to "/api/live-map/users/search?q=a",
    "共享记录" to "/api/live-map/direct/shares",
    "地图设置" to "/api/live-map/settings",
    "顺缘雷达" to "/api/radar/serendipity",
    "群组详情" to "/api/live-map/groups/f2628274-f053-4850-bd73-f98bf10bfda3",
    "位置点(全量)" to "/api/live-map/locations?scope=all",
    "地图点位" to "/api/live-map/map",
    "标记点" to "/api/live-map/markers",
    "用户列表" to "/api/live-map/users?limit=20",
    "兽聚全量" to "/api/destinations/gatherings/search?q=&limit=45",
)

/** 没有定位时的默认中心：南宁 */
private val NANNING = 22.8170 to 108.3665

/** 改这个数字等于重新要求同意一次 */
private const val NEARBY_ACK_VERSION = 1

@Composable
private fun DisclaimerGate(onAgree: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        OverlayTopBar(title = "附近（实验）", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = Pad.screen),
        ) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                Column(Modifier.padding(Pad.card)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Warning, null, Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.width(Gap.s))
                        Text(
                            "请先读完这段再决定",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    Spacer(Modifier.height(Gap.s))
                    Text(
                        """
                        这是一个第三方客户端里自己开的实验功能，和兽频道官方、VDS 都没有关系，也没有得到他们的授权或认可。

                        它做的事很有限：用公开接口拉附近的兽聚点位，算个距离给你看。官方 App 里的雷达、共鸣、附近的人、精确定位共享，一个都没有实现 —— 那些依赖设备蓝牙、硬件证明和官方请求签名，我不会去伪造。

                        风险你要清楚：
                        · 官方随时可能改接口或封掉，功能说没就没，我不会为此做任何绕过。
                        · 请求会带上你自己的令牌，你的位置坐标会作为参数发给官方 API（和你用官方 App 时一样），不会经过任何第三方服务器，也不会存在本机。
                        · 按官方条款，非官方客户端本身就处在灰色地带。这个功能可能被认定为「动了他们的蛋糕」，你自己决定要不要用。
                        · 请不要用它去跟踪、定位或骚扰任何人。附近的人这一类功能我故意没做。
                        """.trimIndent(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            Spacer(Modifier.height(Gap.l))
            FilledTonalButton(onClick = onAgree, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(Gap.s))
                Text("我了解风险，继续")
            }
            Spacer(Modifier.height(Gap.s))
            TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("算了，返回")
            }
            Spacer(Modifier.height(Gap.xl))
        }
    }
}

/* ---------------- 零件 ---------------- */

@Composable
private fun ExpWarning() {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(Pad.card), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Filled.Info, null, Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(Modifier.width(Gap.s))
            Text(
                "尝试性开发：非官方功能，数据来自公开接口，随时可能失效。不伪造官方签名，不做他人定位。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun CityChip(
    name: String,
    lat: Double,
    lng: Double,
    selectedName: String?,
    onPick: (Pair<Double, Double>) -> Unit,
) {
    FilterChip(
        selected = selectedName == name,
        onClick = { onPick(lat to lng) },
        label = { Text(name) },
    )
}

@Composable
private fun GatheringCard(g: NearbyGathering, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(Pad.card)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    g.title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(Gap.s))
                Text(
                    fmtKm(g.distanceKm),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(Gap.xs))
            Text(
                listOfNotNull(
                    g.city.takeIf { it.isNotBlank() },
                    g.address.takeIf { it.isNotBlank() && it != g.city },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val span = g.eventDate.take(10).let { s ->
                if (s.isBlank()) "" else if (g.endDate.isBlank() || g.endDate.take(10) == s) s
                else "$s → ${g.endDate.take(10)}"
            }
            if (span.isNotBlank()) {
                Spacer(Modifier.height(Gap.xs))
                Text(
                    span,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (g.coop) {
                Spacer(Modifier.height(Gap.xs))
                Text(
                    "官方合作场",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun CapabilityTable() {
    val rows = listOf(
        Triple("附近兽聚", "GET /api/gatherings/nearby（服务端忽略坐标与半径）", "可用"),
        Triple("地图底图", "OpenStreetMap 公开瓦片", "可用"),
        Triple("附近群组", "/api/live-map/groups", "需官方请求签名"),
        Triple("附近的人", "/api/live-map/users/search", "需官方请求签名"),
        Triple("全世界用户坐标", "/api/map + /live-map/locations", "未验证，下方自测"),
        Triple("雷达", "/api/radar/v2/*", "需 FurBeacon 硬件证明"),
        Triple("共鸣", "BLE 本地发现", "需原生蓝牙协议"),
        Triple("精确定位共享", "/live-map/precision/direct/start", "故意不做"),
        Triple("位置共享法律同意", "/live-map/settings/legal-consent", "只能在官方 App 内"),
    )
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Pad.card)) {
            Text("官方能力对照", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Gap.xs))
            Text(
                "从官方 1.2.3 安装包里读出来的实际接口与限制（静态分析，未运行、未伪造签名）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Gap.s))
            rows.forEachIndexed { i, (name, path, state) ->
                if (i > 0) {
                    Spacer(Modifier.height(Gap.s))
                }
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            path,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        state,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            state == "可用" -> MaterialTheme.colorScheme.primary
                            state.startsWith("未验证") -> MaterialTheme.colorScheme.tertiary
                            state == "故意不做" -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(start = Gap.s),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompassPlot(center: Pair<Double, Double>, list: List<NearbyGathering>) {
    val ring = MaterialTheme.colorScheme.outlineVariant
    val dot = MaterialTheme.colorScheme.primary
    val maxKm = (list.maxOfOrNull { it.distanceKm } ?: 1.0).coerceAtLeast(1.0)
    Canvas(Modifier.fillMaxWidth().height(200.dp)) {
        val cx = size.width / 2
        val cy = size.height / 2
        val r = min(cx, cy) - 12.dp.toPx()
        listOf(0.34f, 0.67f, 1f).forEach { f ->
            drawCircle(ring, radius = r * f, center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
        }
        drawLine(ring, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 1.dp.toPx())
        drawLine(ring, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 1.dp.toPx())
        list.forEach { g ->
            val ang = Math.toRadians(
                NearbyParser.bearing(center.first, center.second, g.lat, g.lng),
            )
            val frac = (g.distanceKm / maxKm).toFloat().coerceIn(0f, 1f)
            val x = cx + (sin(ang) * r * frac).toFloat()
            val y = cy - (cos(ang) * r * frac).toFloat()
            drawCircle(dot, radius = 4.dp.toPx(), center = Offset(x, y))
        }
    }
}

@Composable
private fun ErrCard(msg: String, onRetry: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Pad.card)) {
            Text(msg, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(Gap.s))
            TextButton(onClick = onRetry) { Text("重试") }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(Gap.xl), Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun fmtKm(km: Double): String = when {
    km < 1 -> "${(km * 1000).toInt()} 米"
    km < 100 -> String.format("%.1f 公里", km)
    else -> "${km.toInt()} 公里"
}


/* ---------------- 地图（实验） ---------------- */

@Composable
private fun MapTab(
    center: Pair<Double, Double>,
    zoom: Float,
    onZoom: (Float) -> Unit,
    onCenter: (Pair<Double, Double>) -> Unit,
    pins: List<MapPoint>,
    myPos: Pair<Double, Double>?,
    selected: MapPoint?,
    onSelect: (MapPoint?) -> Unit,
    groupCount: Int,
    clusters: List<CityCluster>,
    mapGroups: List<LmGroup>,
    entered: LmGroup?,
    onEnter: (LmGroup) -> Unit,
    onExit: () -> Unit,
    memStatus: String,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Pad.screen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "OpenStreetMap · WGS-84 · ${pins.size} 个点",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onZoom(2f) }) { Text("世界") }
            TextButton(onClick = { onZoom(4f) }) { Text("国内") }
            TextButton(onClick = { onZoom(11f) }) { Text("看近") }
        }

        Box(
            Modifier.fillMaxWidth().weight(1f)
                .padding(horizontal = Pad.screen)
                .clip(RoundedCornerShape(14.dp)),
        ) {
            TileMapView(
                center = center,
                zoom = zoom,
                markers = pins,
                clusters = clusters,
                myPos = myPos,
                onPan = { dx, dy -> onCenter(panCenter(center, zoom, dx, dy)) },
                onZoom = onZoom,
                onMarkerClick = { onSelect(it) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = Pad.screen)) {
            if (entered == null) {
                if (mapGroups.isNotEmpty()) {
                    Text(
                        "位置共享群组",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    mapGroups.forEach { g ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onEnter(g) }
                                .padding(vertical = 8.dp, horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(g.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${g.memberCount} 人",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        "点进去才加载这个群的点位，和你截图里官方的操作一致。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(entered.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${entered.memberCount} 人 · $memStatus",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onExit) { Text("退出") }
                }
            }
            Spacer(Modifier.height(Gap.xs))
        }
        Column(Modifier.fillMaxWidth().padding(Pad.screen)) {
            val p = selected
            if (p != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        if (p.subtitle.isNotBlank()) {
                            Text(
                                p.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        Text(
                            "%.4f, %.4f".format(p.lat, p.lng),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { onSelect(null) }) { Text("关闭") }
                }
                Spacer(Modifier.height(Gap.xs))
            }
            Text(
                if (clusters.isNotEmpty()) {
                    "绿圈 = 按城市聚合的人数（越大 = 该城市的人越多，${clusters.size} 个城市）；蓝点是公开兽聚；土黄点是你。" +
                        "城市粒度是成员主动选择的共享等级，本来就以城市形式交给服务端，不是解密出来的。"
                } else if (groupCount > 0) {
                    "蓝点 = 公开兽聚；带光晕的是 $groupCount 个带坐标的位置共享群组；土黄点是你。" +
                        "群组成员的实时位置仍是端到端加密，进群才由官方客户端本地解密，本客户端不解。"
                } else {
                    "蓝点是公开兽聚（点越大 = 该城市在公开资料里记录到的兽兽越多）；土黄点是你。" +
                        "位置共享群组只要有坐标就会出现在这里，现在一个都没拿到 —— 去「对照」页跑群组点位探测。"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/* ---------------- 群组（live-map 只读） ---------------- */

@Composable
private fun GroupsTab(
    api: FurApi,
    loggedIn: Boolean,
    onOpenProfile: (String) -> Unit,
    probeRows: List<Triple<String, Int, String>>,
    probeKeys: List<String>,
    cityRows: List<Triple<String, String, Int>>,
    members: List<LmLoc>,
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<LmGroup>?>(null) }
    var groupsErr by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var users by remember { mutableStateOf<List<LmUser>?>(null) }
    var userLoading by remember { mutableStateOf(false) }

    fun loadGroups() {
        if (!loggedIn || loading) return
        loading = true
        groupsErr = null
        scope.launch {
            runCatching { api.liveProbe("/api/live-map/groups") }
                .onSuccess { (code, body) ->
                    if (code in 200..299) {
                        groups = LiveMapList.groups(body)
                    } else {
                        groupsErr = "HTTP $code"
                    }
                }
                .onFailure { groupsErr = it.message ?: "请求失败" }
            loading = false
        }
    }

    fun searchUsers() {
        if (!loggedIn || userLoading || query.isBlank()) return
        userLoading = true
        scope.launch {
            runCatching { api.liveProbe("/api/live-map/users/search?q=" + query.trim()) }
                .onSuccess { (code, body) ->
                    users = if (code in 200..299) LiveMapList.users(body) else emptyList()
                }
                .onFailure { users = emptyList() }
            userLoading = false
        }
    }

    LaunchedEffect(loggedIn) { if (groups == null) loadGroups() }

    LazyColumn(
        contentPadding = PaddingValues(
            start = Pad.screen, end = Pad.screen, top = Gap.m, bottom = Gap.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(Gap.m),
    ) {
        item("note") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(Modifier.padding(Pad.card)) {
                    Text("为什么地图上没有别人的点", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(Gap.xs))
                    Text(
                        "群组接口返回的每个群组都带一组 e2ee 字段（算法 aes-256-gcm-bootstrap-v1、" +
                            "key_id、key_fingerprint），成员位置是群内端到端加密上报的：服务端存的是密文，" +
                            "只有持群密钥的成员客户端能解。所以这里能拿到的是名单和成员数，不是坐标。" +
                            "要画点就得自己实现他们的密钥协商与解密 —— 那属于拆别人的隐私保护，本客户端不做。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item("probe") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(Modifier.padding(Pad.card)) {
                    Text("群组点位自动探测", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(Gap.xs))
                    Text(
                        if (probeRows.isEmpty()) "进这一页就会自动发，等一下。"
                        else "七个 /groups 变体的返回，坐标列是解析出来的群组坐标数。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    probeRows.forEach { (path, code, note) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(path, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                Text(
                                    note,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                if (code < 0) "失败" else "HTTP $code",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (code in 200..299) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    if (probeKeys.isNotEmpty()) {
                        Spacer(Modifier.height(Gap.s))
                        Text(
                            "群组对象实际字段：",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            probeKeys.joinToString(" / "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(Gap.s))
                    Text(
                        "成员位置接口：${members.size} 条",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    if (members.isEmpty()) {
                        Text(
                            "/live-map/locations 目前没回任何条目（或条目里连城市都没有）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        members.take(10).forEach { m ->
                            Text(
                                m.name + " · " + m.city.ifBlank { "无城市" } +
                                    (" " + m.granularity).takeIf { m.granularity.isNotBlank() }.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    val topCities = remember(members) {
                        members.filter { it.city.isNotBlank() }
                            .groupBy { it.city.trim() }
                            .map { it.key to it.value.size }
                            .sortedByDescending { it.second }
                            .take(5)
                    }
                    if (topCities.isNotEmpty()) {
                        Text(
                            "城市聚合：" + topCities.joinToString("，") { "${it.first} ${it.second}" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (cityRows.isNotEmpty()) {
                        Spacer(Modifier.height(Gap.s))
                        Text("带城市字段的群组 ${cityRows.size} 个（已按兽聚城市锚点画到地图上）",
                            style = MaterialTheme.typography.labelMedium)
                        cityRows.take(8).forEach { (name, city, m) ->
                            Text(
                                "$name → $city" + if (m > 0) " · $m 人" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (!loggedIn) {
            item("login") { EmptyHint("登录后可以读取你加入的位置共享群组（只读）") }
        } else if (loading) {
            item("loading") {
                Box(Modifier.fillMaxWidth().padding(Gap.l), Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                }
            }
        } else if (groupsErr != null) {
            item("err") {
                ErrCard("群组读取失败：${groupsErr}") { groupsErr = null; loadGroups() }
            }
        } else {
            val gs = groups.orEmpty()
            item("count") { SectionLabel("我加入的群组 ${gs.size} 个") }
            items(gs, key = { it.uuid.ifBlank { it.id } }) { g ->
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(Pad.card)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                g.name,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${g.memberCount} 人",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(Gap.xs))
                        Text(
                            listOfNotNull(
                                g.code.takeIf { it.isNotBlank() }?.let { "群号 $it" },
                                LiveMapList.roleLabel(g.myRole).takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Gap.s))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "我的共享粒度：${LiveMapList.granularityLabel(g.myGranularity)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (g.e2eeAlgorithm.isNotBlank()) {
                                Text(
                                    "端到端加密",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                        if (g.previews.isNotEmpty()) {
                            Spacer(Modifier.height(Gap.s))
                            Row(horizontalArrangement = Arrangement.spacedBy(Gap.xs)) {
                                g.previews.take(4).forEach { url ->
                                    AsyncImage(
                                        model = url,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(AvatarSize.row)
                                            .clip(CircleShape),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item("search") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(Pad.card)) {
                        Text("按昵称找用户", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(Gap.xs))
                        Text(
                            "这是搜索接口，不是「附近的人」：返回 username / nickname / avatar_url，" +
                                "没有任何坐标字段，所以不会出现在地图上。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Gap.s))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                placeholder = { Text("昵称关键词") },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(Gap.s))
                            FilledTonalButton(onClick = { searchUsers() }, enabled = !userLoading) {
                                Text(if (userLoading) "…" else "搜索")
                            }
                        }
                        users?.let { list ->
                            if (list.isEmpty()) {
                                Spacer(Modifier.height(Gap.s))
                                Text(
                                    "没有结果",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Spacer(Modifier.height(Gap.s))
                                list.take(20).forEach { u ->
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clickable { onOpenProfile(u.username) }
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (u.avatar.isNotBlank()) {
                                            AsyncImage(
                                                model = u.avatar,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .size(AvatarSize.row)
                                                    .clip(CircleShape),
                                            )
                                        } else {
                                            Box(
                                                Modifier.size(AvatarSize.row).clip(CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text("兽", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        Spacer(Modifier.width(Gap.m))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                u.nickname.ifBlank { u.username },
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                            Text(
                                                "@${u.username}",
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
        }
    }
}
