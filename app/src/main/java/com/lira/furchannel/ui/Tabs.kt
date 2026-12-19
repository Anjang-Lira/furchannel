package com.lira.furchannel.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 一个页面标签 */
enum class PageKind { HOME, GATHERING, MAP, EXPLORE, MINE, POST }

data class PageTab(
    val id: String,
    val kind: PageKind,
    val title: String,
    /** POST 页：帖子 uuid */
    val arg: String = "",
) {
    val icon: ImageVector
        get() = when (kind) {
            PageKind.HOME -> Icons.Filled.Tv
            PageKind.GATHERING -> Icons.Filled.Groups
            PageKind.MAP -> Icons.Filled.Map
            PageKind.EXPLORE -> Icons.Filled.Search
            PageKind.MINE -> Icons.Filled.Person
            PageKind.POST -> Icons.Filled.Image
        }
}

object TabStore {
    private const val KEY_TABS = "tabs_v1"
    private const val KEY_ACTIVE = "tabs_active_v1"
    private const val SEP = "\u0001"
    private const val ROW = "\u0002"

    fun save(prefs: SharedPreferences, tabs: List<PageTab>, activeId: String) {
        val raw = tabs.joinToString(ROW) { listOf(it.id, it.kind.name, it.title, it.arg).joinToString(SEP) }
        prefs.edit().putString(KEY_TABS, raw).putString(KEY_ACTIVE, activeId).apply()
    }

    fun clear(prefs: SharedPreferences) {
        prefs.edit().remove(KEY_TABS).remove(KEY_ACTIVE).apply()
    }

    fun restore(prefs: SharedPreferences): Pair<List<PageTab>, String>? {
        val raw = prefs.getString(KEY_TABS, null)?.takeIf { it.isNotBlank() } ?: return null
        val tabs = raw.split(ROW).mapNotNull { row ->
            val p = row.split(SEP)
            if (p.size < 4) return@mapNotNull null
            val kind = runCatching { PageKind.valueOf(p[1]) }.getOrNull() ?: return@mapNotNull null
            PageTab(p[0], kind, p[2], p[3])
        }
        if (tabs.isEmpty()) return null
        val active = prefs.getString(KEY_ACTIVE, null)?.takeIf { id -> tabs.any { it.id == id } } ?: tabs.first().id
        return tabs to active
    }
}

/**
 * Chrome for Android 平板那种标签条：横向可滚动、每个标签带关闭、
 * 右侧固定新建按钮。只在 expanded 宽度下显示，窄屏仍然是底部导航。
 */
@Composable
fun TabStrip(
    tabs: List<PageTab>,
    activeId: String,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(
                modifier = Modifier.weight(1f).padding(start = 6.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(tabs, key = { it.id }) { t ->
                    val active = t.id == activeId
                    Surface(
                        onClick = { onSelect(t.id) },
                        shape = MaterialTheme.shapes.small,
                        color = if (active) MaterialTheme.colorScheme.surfaceContainerHighest
                        else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.height(34.dp).widthIn(min = 120.dp, max = 240.dp),
                    ) {
                        Row(
                            Modifier.padding(start = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                t.icon,
                                null,
                                Modifier.size(14.dp),
                                tint = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                t.title,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                                color = if (active) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(4.dp))
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { onClose(t.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    "关闭标签页",
                                    Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            VerticalDivider(Modifier.height(20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                Modifier
                    .padding(horizontal = 6.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onNewTab),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Add,
                    "新建标签页",
                    Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 新建标签页时选页面：就是 Chrome 的新标签页，只不过选项固定成 5 个入口 */
@Composable
fun NewTabSheet(
    onPick: (PageKind) -> Unit,
) {
    val entries = listOf(
        Triple(PageKind.HOME, "首页", "今天的时间线"),
        Triple(PageKind.GATHERING, "聚会", "本年场次与日历"),
        Triple(PageKind.MAP, "地图", "聚会点位"),
        Triple(PageKind.EXPLORE, "探索", "搜索兽兽与地区"),
        Triple(PageKind.MINE, "我的", "账号与设置"),
    )
    Column(Modifier.padding(20.dp)) {
        Text("新建标签页", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(14.dp))
        entries.forEach { (kind, label, desc) ->
            Surface(
                onClick = { onPick(kind) },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        when (kind) {
                            PageKind.HOME -> Icons.Filled.Tv
                            PageKind.GATHERING -> Icons.Filled.Groups
                            PageKind.MAP -> Icons.Filled.Map
                            PageKind.EXPLORE -> Icons.Filled.Search
                            else -> Icons.Filled.Person
                        },
                        null,
                        Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, fontSize = 14.sp)
                        Text(
                            desc,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
