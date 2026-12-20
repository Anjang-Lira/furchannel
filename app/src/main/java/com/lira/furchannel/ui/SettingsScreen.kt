package com.lira.furchannel.ui

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lira.furchannel.BuildConfig
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.data.Vdp
import java.io.File

/** 设置内部的小页面（一级设置 → 细分） */
private enum class SettingPage { ROOT, PERSONAL, CACHE, EXTRAS, ABOUT }

/**
 * 设置：个性化 / 缓存 / 扩展 / 关于 四个细分页。
 * 扩展页现在只有占位 —— 先把入口和开关的样子定下来，之后往里塞真正的可选功能。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    api: FurApi,
    vdp: Vdp?,
    dynamicColor: Boolean,
    onToggleDynamic: (Boolean) -> Unit,
    themeMode: String,
    onThemeMode: (String) -> Unit,
    favCount: Int,
    onBack: () -> Unit,
    onOpenFavs: () -> Unit,
    onOpenRandom: () -> Unit,
    onOpenHeat: () -> Unit,
    onOpenWeb: (String) -> Unit,
    onMessage: (String) -> Unit,
    webPostEnabled: Boolean = false,
    searchEnabled: Boolean = false,
    onToggleSearch: (Boolean) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    cloudEnabled: Boolean = false,
    onToggleCloud: (Boolean) -> Unit = {},
    socialEnabled: Boolean = false,
    onToggleSocial: (Boolean) -> Unit = {},
    onOpenSocial: () -> Unit = {},
    paletteEnabled: Boolean = false,
    palette: Palette = Palette.Amber,
    onPickPalette: (Palette) -> Unit = {},
    onTogglePalette: (Boolean) -> Unit = {},
    pawEnabled: Boolean = true,
    onTogglePaw: (Boolean) -> Unit = {},
    onToggleWebPost: (Boolean) -> Unit = {},
    onOpenWebPost: () -> Unit = {},
    motionEnabled: Boolean = true,
    onToggleMotion: (Boolean) -> Unit = {},
    meterEnabled: Boolean = false,
    onToggleMeter: (Boolean) -> Unit = {},
) {
    var page by remember { mutableStateOf(SettingPage.ROOT) }
    val ctx = LocalContext.current

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        OverlayTopBar(
            title = when (page) {
                SettingPage.ROOT -> "设置"
                SettingPage.PERSONAL -> "个性化"
                SettingPage.CACHE -> "缓存"
                SettingPage.EXTRAS -> "扩展"
                SettingPage.ABOUT -> "关于"
            },
            onBack = { if (page == SettingPage.ROOT) onBack() else page = SettingPage.ROOT },
        )

        when (page) {
            SettingPage.ROOT -> RootPage(
                dynamicColor = dynamicColor,
                themeMode = themeMode,
                favCount = favCount,
                cacheSize = remember { cacheSizeText(ctx) },
                onNavigate = { page = it },
                onOpenFavs = onOpenFavs,
                onOpenRandom = onOpenRandom,
                onOpenHeat = onOpenHeat,
            )

            SettingPage.PERSONAL -> PersonalPage(
                dynamicColor = dynamicColor,
                onToggleDynamic = onToggleDynamic,
                paletteEnabled = paletteEnabled,
                palette = palette,
                onPickPalette = onPickPalette,
                themeMode = themeMode,
                onThemeMode = onThemeMode,
            )

            SettingPage.CACHE -> CachePage(
                cacheSize = cacheSizeText(ctx),
                onClearOffline = {
                    api.clearCache()
                    onMessage("离线缓存已清除")
                },
                onClearImages = {
                    runCatching { coil.Coil.imageLoader(ctx).diskCache?.clear() }
                    onMessage("图片缓存已清除")
                },
            )

            SettingPage.EXTRAS -> ExtrasPage(
                webPostEnabled = webPostEnabled,
                pawEnabled = pawEnabled,
                paletteEnabled = paletteEnabled,
                onTogglePalette = onTogglePalette,
                searchEnabled = searchEnabled,
                onToggleSearch = onToggleSearch,
                onOpenSearch = onOpenSearch,
                cloudEnabled = cloudEnabled,
                onToggleCloud = onToggleCloud,
                socialEnabled = socialEnabled,
                onToggleSocial = onToggleSocial,
                onOpenSocial = onOpenSocial,
                onTogglePaw = onTogglePaw,
                onToggleWebPost = onToggleWebPost,
                onOpenWebPost = onOpenWebPost,
                motionEnabled = motionEnabled,
                onToggleMotion = onToggleMotion,
                meterEnabled = meterEnabled,
                onToggleMeter = onToggleMeter,
            )

            SettingPage.ABOUT -> AboutPage(
                vdp = vdp,
                onOpenWeb = onOpenWeb,
                signingHash = remember { signingHash(ctx) },
            )
        }
    }
}

@Composable
private fun RootPage(
    dynamicColor: Boolean,
    themeMode: String,
    favCount: Int,
    cacheSize: String,
    onNavigate: (SettingPage) -> Unit,
    onOpenFavs: () -> Unit,
    onOpenRandom: () -> Unit,
    onOpenHeat: () -> Unit,
) {
    val groupColor = MaterialTheme.colorScheme.surfaceContainerLow
    LazyListScaffold {
        item {
            SectionCard("内容", groupColor) {
                ListItem(
                    headlineContent = { Text("收藏的兽兽") },
                    supportingContent = { Text("$favCount 只") },
                    leadingContent = { Icon(Icons.Filled.Bookmark, null) },
                    trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                    modifier = Modifier.clickable(onClick = onOpenFavs),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("随机吸兽") },
                    supportingContent = { Text("从今天流与探索图墙里随机抽一条") },
                    leadingContent = { Icon(Icons.Filled.Shuffle, null) },
                    trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                    modifier = Modifier.clickable(onClick = onOpenRandom),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("发帖热力图") },
                    supportingContent = { Text("最近 52 周的产粮节奏") },
                    leadingContent = { Icon(Icons.Filled.Timeline, null) },
                    trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                    modifier = Modifier.clickable(onClick = onOpenHeat),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("扩展") },
                    supportingContent = { Text("可开关的 Beta 扩展：发帖与编辑、互动、配色、搜索、云端档案、社交") },
                    leadingContent = { Icon(Icons.Filled.Extension, null) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Badge(containerColor = MaterialTheme.colorScheme.tertiaryContainer) {
                                Text("Beta", modifier = Modifier.padding(horizontal = 6.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Filled.ChevronRight, null)
                        }
                    },
                    modifier = Modifier.clickable { onNavigate(SettingPage.EXTRAS) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }

        item {
            SectionCard("外观与存储", groupColor) {
                ListItem(
                    headlineContent = { Text("个性化") },
                    supportingContent = {
                        Text(
                            buildString {
                                append("动态取色 ")
                                append(if (dynamicColor) "开" else "关")
                                append(" · ")
                                append(
                                    when (themeMode) {
                                        "light" -> "浅色"
                                        "dark" -> "深色"
                                        else -> "跟随系统"
                                    }
                                )
                            },
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Palette, null) },
                    trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                    modifier = Modifier.clickable { onNavigate(SettingPage.PERSONAL) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("缓存") },
                    supportingContent = { Text("离线数据 $cacheSize") },
                    leadingContent = { Icon(Icons.Filled.Cached, null) },
                    trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                    modifier = Modifier.clickable { onNavigate(SettingPage.CACHE) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("关于") },
                    supportingContent = { Text("版本 ${BuildConfig.VERSION_NAME} · 只读客户端") },
                    leadingContent = { Icon(Icons.Filled.Info, null) },
                    trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                    modifier = Modifier.clickable { onNavigate(SettingPage.ABOUT) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun PersonalPage(
    dynamicColor: Boolean,
    onToggleDynamic: (Boolean) -> Unit,
    themeMode: String,
    onThemeMode: (String) -> Unit,
    paletteEnabled: Boolean = false,
    palette: Palette = Palette.Amber,
    onPickPalette: (Palette) -> Unit = {},
) {
    val groupColor = MaterialTheme.colorScheme.surfaceContainerLow
    LazyListScaffold {
        item {
            SectionCard("配色", groupColor) {
                ListItem(
                    headlineContent = { Text("动态取色") },
                    supportingContent = { Text("跟随系统壁纸生成配色，Android 12 及以上") },
                    leadingContent = { Icon(Icons.Filled.Brush, null) },
                    trailingContent = {
                        Switch(checked = dynamicColor, onCheckedChange = onToggleDynamic)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        if (paletteEnabled) {
            item {
                SectionCard("配色方案", groupColor) {
                    Palette.entries.forEachIndexed { i, p ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        PaletteRow(
                            palette = p,
                            selected = palette == p,
                            onPick = { onPickPalette(p) },
                        )
                    }
                }
            }
            item {
                Text(
                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                        "选了具体方案后不再跟随壁纸取色；Android 12 以下本来就没有动态取色，这里就是唯一的配色来源。"
                    } else {
                        "当前系统没有动态取色（需要 Android 12 及以上），配色只能来自这里。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = groupColor),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text(
                        "主题模式",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                    )
                    listOf(
                        "system" to "跟随系统",
                        "light" to "浅色",
                        "dark" to "深色",
                    ).forEach { (key, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onThemeMode(key) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = themeMode == key, onClick = { onThemeMode(key) })
                            Spacer(Modifier.width(10.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
        item {
            Text(
                "关掉动态取色后用内置的琥珀色兜底配色；图标配色由 monochrome 图层跟随取色。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun CachePage(
    cacheSize: String,
    onClearOffline: () -> Unit,
    onClearImages: () -> Unit,
) {
    val groupColor = MaterialTheme.colorScheme.surfaceContainerLow
    LazyListScaffold {
        item {
            SectionCard("离线数据", groupColor) {
                ListItem(
                    headlineContent = { Text("已占用") },
                    supportingContent = { Text("$cacheSize · 今天流、时间线、详情的响应体") },
                    leadingContent = { Icon(Icons.Filled.Cached, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("清除离线缓存") },
                    supportingContent = { Text("清掉后断网时就没有上次的内容可看") },
                    leadingContent = { Icon(Icons.Filled.DeleteOutline, null) },
                    modifier = Modifier.clickable(onClick = onClearOffline),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        item {
            SectionCard("图片", groupColor) {
                ListItem(
                    headlineContent = { Text("清除图片缓存") },
                    supportingContent = { Text("Coil 落盘的缩略图与原图") },
                    leadingContent = { Icon(Icons.Filled.DeleteOutline, null) },
                    modifier = Modifier.clickable(onClick = onClearImages),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

/**
 * 扩展：模块 + 开关。关掉的模块不注册界面、不发请求。
 * 目前上线一个：网页版发帖（走官方 /today 页面，不是原生编辑器）。
 */
@Composable
private fun ExtrasPage(
    webPostEnabled: Boolean,
    pawEnabled: Boolean = true,
    onTogglePaw: (Boolean) -> Unit = {},
    paletteEnabled: Boolean = false,
    onTogglePalette: (Boolean) -> Unit = {},
    searchEnabled: Boolean = false,
    onToggleSearch: (Boolean) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    cloudEnabled: Boolean = false,
    onToggleCloud: (Boolean) -> Unit = {},
    socialEnabled: Boolean = false,
    onToggleSocial: (Boolean) -> Unit = {},
    onOpenSocial: () -> Unit = {},
    onToggleWebPost: (Boolean) -> Unit,
    onOpenWebPost: () -> Unit,
    motionEnabled: Boolean = true,
    onToggleMotion: (Boolean) -> Unit = {},
    meterEnabled: Boolean = false,
    onToggleMeter: (Boolean) -> Unit = {},
) {
    val planned = listOf(
        Triple("离线全量包裹", "把收藏、时间线与原图打包成可导出的 zip", Icons.Filled.Cached),
        Triple("数据看板", "聚会场次、物种分布、热门城市与活跃作者", Icons.Filled.Timeline),
        Triple("扩展关系视图", "从扩列关系推导的关系网", Icons.Filled.Extension),
        Triple("长按保存原图", "直取 image_urls 原图存进相册", Icons.Filled.Bookmark),
    )
    val groupColor = MaterialTheme.colorScheme.surfaceContainerLow
    LazyListScaffold {
        item {
            SectionCard("Beta 扩展", groupColor) {
                ListItem(
                    headlineContent = { Text("界面动效") },
                    supportingContent = {
                        Text(
                            if (motionEnabled) {
                                "卡片错峰进场、骨架屏收成内容、击爪回弹、页面滑动位移都在。关掉只撤动画，布局间距一个不差"
                            } else {
                                "已关闭：所有过渡瞬间完成，回到纯静态。打开后卡片按 22ms 错峰上浮、骨架屏收成真实内容"
                            },
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Animation, null) },
                    trailingContent = {
                        Switch(checked = motionEnabled, onCheckedChange = onToggleMotion)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("帧耗时浮层") },
                    supportingContent = {
                        Text(
                            if (meterEnabled) "右上角显示最近 40 帧的平均 / 峰值 / 卡顿次数（>32ms 记一次）"
                            else "打开后右上角浮一个小条：平均帧耗时、峰值、卡顿次数，自己看滑起来稳不稳",
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Speed, null) },
                    trailingContent = {
                        Switch(checked = meterEnabled, onCheckedChange = onToggleMeter)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("Today 编辑及发布") },
                    supportingContent = {
                        Text(
                            if (webPostEnabled) {
                                "今天页顶栏可发帖；自己的帖子在详情页右上角可再编辑（PATCH 同一接口，可见期不变）"
                            } else {
                                "原生发帖 + 再编辑：20 字正文、最多 3 图、可见期与安全开关，全程不显示网页"
                            },
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Brush, null) },
                    trailingContent = {
                        Switch(checked = webPostEnabled, onCheckedChange = onToggleWebPost)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("全局配色") },
                    supportingContent = {
                        Text(
                            if (paletteEnabled) "个性化里会多出预设配色方案，Android 12 以下也有一套完整 M3 配色"
                            else "打开后个性化里出现配色方案列表（蓝/青/绿/紫/粉/橙/中性灰）",
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Palette, null) },
                    trailingContent = {
                        Switch(checked = paletteEnabled, onCheckedChange = onTogglePalette)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("Today 互动") },
                    supportingContent = {
                        Text(
                            if (pawEnabled) "详情页可原生击爪（POST /today/{id}/paw/toggle），订阅系统分享面板把 Today 发出去"
                            else "击爪与分享入口会收起来。打开后详情页的爪印可直接击，分享按钮出现在计数行右侧",
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Pets, null) },
                    trailingContent = {
                        Switch(checked = pawEnabled, onCheckedChange = onTogglePaw)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("全文搜索") },
                    supportingContent = {
                        Text(
                            if (searchEnabled) "已开启：入口在「我的」页。本地索引，按正文/作者/昵称检索"
                            else "打开后「我的」页出现全文搜索入口：抓网页版今天存成本地索引",
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Search, null) },
                    trailingContent = {
                        Switch(checked = searchEnabled, onCheckedChange = onToggleSearch)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("云端档案") },
                    supportingContent = {
                        Text(
                            if (cloudEnabled) "已开启：「我的」页出现入口。足迹、名片夹、权益每次打开先读本地缓存，再与服务端对一次"
                            else "打开后「我的」页出现入口：浏览足迹、名片夹、权益中心，全部来自服务端，本地只留缓存",
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.CloudSync, null) },
                    trailingContent = {
                        Switch(checked = cloudEnabled, onCheckedChange = onToggleCloud)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("社交") },
                    supportingContent = {
                        Text(
                            if (socialEnabled) {
                                "已开启：通知中心与扩列。「我的」页会出现入口，别的兽兽主页的扩列也能直接发"
                            } else {
                                "打开后「我的」页出现入口：通知中心（未读、点开即已读、全部已读）与扩列申请（同意 / 拒绝）"
                            },
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Forum, null) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (socialEnabled) {
                                TextButton(onClick = onOpenSocial) { Text("打开") }
                            }
                            Switch(checked = socialEnabled, onCheckedChange = onToggleSocial)
                        }
                    },
                    modifier = Modifier.clickable { onOpenSocial() },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("评论") },
                    supportingContent = {
                        Text("官方 Today 没有评论：接口 /today/{id}/comments、/comment、/comments 全部 404，comment_count 恒为 0。所以本扩展不提供评论，也不造假按钮")
                    },
                    leadingContent = { Icon(Icons.Filled.Info, null) },
                    trailingContent = {
                        Badge(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest) {
                            Text("官方未开放", modifier = Modifier.padding(horizontal = 6.dp))
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                if (webPostEnabled) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ListItem(
                        headlineContent = { Text("令牌没写权限时用网页版") },
                        supportingContent = {
                            Text("打开官方 /today 页，登录状态存在本机")
                        },
                        leadingContent = { Icon(Icons.Filled.OpenInNew, null) },
                        modifier = Modifier.clickable(onClick = onOpenWebPost),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
        item {
            Text(
                "发帖、编辑、击爪都走网页版自己的接口，不经过任何第三方服务器；不保存你的密码，令牌只存在本机。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        item {
            SectionCard("Beta 排期中的扩展", groupColor) {
                planned.forEachIndexed { i, (title, desc, icon) ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    ListItem(
                        headlineContent = { Text(title) },
                        supportingContent = { Text(desc) },
                        leadingContent = { Icon(icon, null) },
                        trailingContent = {
                            Switch(checked = false, onCheckedChange = null, enabled = false)
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
        item {
            Text(
                "扩展框架是「模块 + 开关」：关掉的模块不注册界面、不发请求。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

/** 一行一个预设方案：左侧三色圆点，右侧选中勾 */
@Composable
private fun PaletteRow(palette: Palette, selected: Boolean, onPick: () -> Unit) {
    val scheme = remember(palette) { schemeFromSeed(palette.seed, dark = false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onPick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(scheme.primary, scheme.primaryContainer, scheme.secondary).forEach { c ->
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(c),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(palette.label, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.weight(1f))
        if (selected) {
            Icon(
                Icons.Filled.Check, "已选",
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun AboutPage(
    vdp: Vdp?,
    onOpenWeb: (String) -> Unit,
    signingHash: String,
) {
    val groupColor = MaterialTheme.colorScheme.surfaceContainerLow
    LazyListScaffold {
        item {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Extension, null,
                        Modifier.size(30.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("兽名片", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）· 第三方只读客户端",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionCard("构建", groupColor) {
                InfoRow("包名", BuildConfig.APPLICATION_ID)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                InfoRow("签名证书", signingHash)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                InfoRow("目标平台", "minSdk 26 / targetSdk 36")
            }
        }
        item {
            SectionCard("数据与许可", groupColor) {
                ListItem(
                    headlineContent = { Text("数据来自兽频道 fursuit.tv") },
                    supportingContent = {
                        Text("本应用只读：不代发内容、不代点、不代填表。授权来自网站条款与 VDS 开放平台。")
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("开放平台密钥") },
                    supportingContent = {
                        Text(if (vdp?.configured == true) "已内置，聚会与热门数据可用" else "未配置")
                    },
                    leadingContent = { Icon(Icons.Filled.Key, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        item {
            SectionCard("权限与数据", groupColor) {
                Text(
                    "本应用申请的权限只有下面这几条，申请时都会先说明用途：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                InfoRow("INTERNET", "读取今天、探索、兽聚、账号等数据；装 App 时自动授予，不弹框")
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                InfoRow("ACCESS_NETWORK_STATE", "判断当前有没有网络，断网时退回本地缓存，不弹框")
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                InfoRow(
                    "ACCESS_FINE / COARSE_LOCATION",
                    "当前版本没有调用定位，也没有其它后台取位置的路径",
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Text(
                    "没有申请后台定位，所以 App 退到后台不会取位置；也没有申请蓝牙、通讯录、相册、读取应用列表和通知权限。" +
                        "定位坐标不落盘，只作为参数发给 api.fursuit.tv。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        item {
            SectionCard("链接", groupColor) {
                ListItem(
                    headlineContent = { Text("兽频道网页版") },
                    leadingContent = { Icon(Icons.Filled.OpenInNew, null) },
                    modifier = Modifier.clickable { onOpenWeb(FurApi.SITE) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text("源码仓库") },
                    leadingContent = { Icon(Icons.Filled.OpenInNew, null) },
                    modifier = Modifier.clickable { onOpenWeb("https://github.com/Anjang-Lira/furchannel") },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        item {
            Text(
                "感谢 Kotlin、Jetpack Compose、Coil、OkHttp。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    color: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = color),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
            )
            content()
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LazyListScaffold(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    ListViewport {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = Gap.s, bottom = Gap.xl),
            verticalArrangement = Arrangement.spacedBy(Gap.m),
            content = content,
        )
    }
}

private fun cacheSizeText(ctx: Context): String {
    val dir = File(ctx.filesDir, "http-cache")
    val bytes = runCatching {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)
    val kb = bytes / 1024.0
    return when {
        bytes <= 0L -> "0 KB"
        kb < 1024 -> "%.0f KB".format(kb)
        else -> "%.1f MB".format(kb / 1024.0)
    }
}

private fun signingHash(ctx: Context): String = runCatching {
    @Suppress("DEPRECATION")
    val info = ctx.packageManager.getPackageInfo(
        ctx.packageName,
        PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
    )
    val sig = info.signingInfo?.apkContentsSigners?.firstOrNull()
        ?: info.signatures?.firstOrNull()
        ?: return@runCatching "未知"
    val md = java.security.MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
    md.take(8).joinToString(":") { "%02X".format(it) } + "…"
}.getOrDefault("未知")
