package com.lira.furchannel.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** 页面种类。地图页已按需求移除。 */
enum class PageKind(val label: String) {
    HOME("首页"),
    GATHERING("聚会"),
    EXPLORE("探索"),
    MINE("我的"),
    POST("今天详情"),
}

val PageKind.icon: ImageVector
    get() = when (this) {
        PageKind.HOME -> Icons.Filled.Tv
        PageKind.GATHERING -> Icons.Filled.Groups
        PageKind.EXPLORE -> Icons.Filled.Search
        PageKind.MINE -> Icons.Filled.Person
        PageKind.POST -> Icons.Filled.Image
    }

data class PageTab(
    val id: String,
    val kind: PageKind,
    val title: String,
    /** POST 页：帖子 uuid */
    val arg: String = "",
    /** 标签页组名；null 表示不在任何组 */
    val group: String? = null,
) {
    val icon: ImageVector get() = kind.icon
}

/** 组色：只取 M3 色板角色，深浅色主题下都成立 */
@Composable
fun groupColor(name: String): Color {
    val s = MaterialTheme.colorScheme
    val palette = listOf(s.primary, s.tertiary, s.secondary, s.error, s.onSurfaceVariant)
    return palette[abs(name.hashCode()) % palette.size]
}

object TabStore {
    private const val KEY_TABS = "tabs_v2"
    private const val KEY_ACTIVE = "tabs_active_v2"
    private const val SEP = "\u0001"
    private const val ROW = "\u0002"

    fun save(prefs: SharedPreferences, tabs: List<PageTab>, activeId: String) {
        val raw = tabs.joinToString(ROW) {
            listOf(it.id, it.kind.name, it.title, it.arg, it.group ?: "").joinToString(SEP)
        }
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
            PageTab(p[0], kind, p[2], p[3], p.getOrNull(4)?.takeIf { it.isNotBlank() })
        }
        if (tabs.isEmpty()) return null
        val active = prefs.getString(KEY_ACTIVE, null)?.takeIf { id -> tabs.any { it.id == id } }
            ?: tabs.first().id
        return tabs to active
    }
}

/**
 * 标签条（大屏专用）。视觉参照 Chrome 桌面版的实际形态：
 * 相邻标签 2dp 缝、选中的抬成 surface 底、悬停才露关闭钮、右侧固定新建。
 * 分组不用文字标签，只用一枚「色点 + 数量」的小胶囊，避免标签条被碎屑塞满。
 */
@Composable
fun TabStrip(
    tabs: List<PageTab>,
    activeId: String,
    autoGroup: Boolean,
    collapsed: Set<String>,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onNewTab: () -> Unit,
    onMove: (String, Int) -> Unit,
    onSetGroup: (String, String?) -> Unit,
    onToggleGroup: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = tabs.filter { t -> t.group == null || t.group !in collapsed }

    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            Modifier.height(52.dp).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                var lastGroup: String? = null
                visible.forEachIndexed { index, t ->
                    val g = t.group
                    val firstOfGroup = g != null && g != lastGroup
                    if (firstOfGroup && index > 0) Spacer(Modifier.width(10.dp))
                    if (firstOfGroup && g != null) {
                        GroupDot(
                            name = g,
                            count = tabs.count { it.group == g },
                            onClick = { onToggleGroup(g) },
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    lastGroup = g

                    TabChip(
                        tab = t,
                        active = t.id == activeId,
                        grouped = g != null,
                        onClick = { onSelect(t.id) },
                        onClose = { onClose(t.id) },
                        onMove = onMove,
                        onSetGroup = onSetGroup,
                    )
                    if (index != visible.lastIndex) Spacer(Modifier.width(2.dp))
                }
            }

            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNewTab),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Add,
                    "新建标签页",
                    Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 组标识：只有色点 + 数量，点一下折叠/展开 */
@Composable
private fun GroupDot(name: String, count: Int, onClick: () -> Unit) {
    val color = groupColor(name)
    Row(
        Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(
            "$count",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TabChip(
    tab: PageTab,
    active: Boolean,
    grouped: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onMove: (String, Int) -> Unit,
    onSetGroup: (String, String?) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val color = tab.group?.let { groupColor(it) } ?: Color.Transparent

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = MaterialTheme.shapes.small,
        color = when {
            active -> MaterialTheme.colorScheme.surface
            hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> Color.Transparent
        },
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 132.dp, max = 224.dp)
            .pointerInput(tab.id) {
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDrag = { change, amt ->
                        change.consume()
                        dx += amt.x
                        dy += amt.y
                    },
                    onDragEnd = {
                        when {
                            abs(dy) > 48f && abs(dy) > abs(dx) -> onSetGroup(tab.id, null)
                            dx > 40f -> onMove(tab.id, 1)
                            dx < -40f -> onMove(tab.id, -1)
                        }
                    },
                )
            },
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (grouped) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(7.dp))
            }
            Icon(
                tab.icon,
                null,
                Modifier.size(14.dp),
                tint = if (active) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                tab.title,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                color = if (active) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            )
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                if (hovered || active) {
                    Icon(
                        Icons.Filled.Close,
                        "关闭标签页",
                        Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 新建标签页：入口列表（地图已移除） */
@Composable
fun NewTabSheet(onPick: (PageKind) -> Unit) {
    val entries = listOf(
        Triple(PageKind.HOME, "首页", "今天的时间线"),
        Triple(PageKind.GATHERING, "聚会", "本年场次与日历"),
        Triple(PageKind.EXPLORE, "探索", "搜索兽兽与地区"),
        Triple(PageKind.MINE, "我的", "个人主页与设置"),
    )
    Column(Modifier.padding(20.dp)) {
        Text("新建标签页", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        entries.forEach { (kind, label, desc) ->
            Surface(
                onClick = { onPick(kind) },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(kind.icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
