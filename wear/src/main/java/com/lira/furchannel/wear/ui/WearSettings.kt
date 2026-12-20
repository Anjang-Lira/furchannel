package com.lira.furchannel.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.lira.furchannel.data.FurApi
import com.lira.furchannel.wear.BuildConfig
import java.io.File

/** 设置：手表上只留真正用得上的几条，其余一律写清原因 */
@Composable
fun WearSettings(
    api: FurApi,
    favCount: Int,
    onBack: () -> Unit,
    onOpenBadge: () -> Unit,
    onOpenFavs: () -> Unit,
) {
    val ctx = LocalContext.current
    var cacheKb by remember { mutableStateOf(0L) }
    var note by remember { mutableStateOf<String?>(null) }

    fun computeCache() {
        cacheKb = runCatching { ctx.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } / 1024 }
            .getOrDefault(0L)
    }

    LaunchedEffect(Unit) { computeCache() }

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
            item { PageTop("设置", onBack) }

            item { SectionLabel("本机") }
            item {
                RowCard(
                    "清掉缓存",
                    "图片和接口缓存，共 $cacheKb KB。清完页面会重新拉一次。",
                ) {
                    api.clearCache()
                    runCatching {
                        ctx.cacheDir.listFiles()?.forEach { f -> runCatching { File(f.path).deleteRecursively() } }
                    }
                    computeCache()
                    note = "已经清掉了"
                }
            }
            item { RowCard("收藏", "$favCount 只", onClick = onOpenFavs) }
            item { RowCard("我的名片", "二维码 + 主页链接", onClick = onOpenBadge) }

            item { SectionLabel("为什么这里没有那些开关") }
            item {
                Text(
                    "手机版的动态取色、色板、动效开关在手表上不做：表盘是纯深底 + 一套 MD3 token，" +
                        "换色只会让对比度掉下去；动效都交给 ScalingLazyColumn 和 TimeText 的默认行为，" +
                        "自己再加一层等于每帧多画一次。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            item { SectionLabel("关于") }
            item {
                RowCard(
                    "兽名片 手表版",
                    "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                )
            }
            item {
                RowCard("包名", BuildConfig.APPLICATION_ID)
            }
            item {
                RowCard("版本说明", "同一个仓库的 wear 分支，与手机版共用数据层与签名")
            }

            if (note != null) {
                item {
                    Text(
                        note ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}
