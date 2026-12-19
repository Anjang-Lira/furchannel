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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.VerticalDivider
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

/** 组色：只用 M3 的色板角色，深浅色主题下都成立 */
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
 * 标签条：照 Chrome 桌面版的样子 —— 相邻标签贴着、选中的抬成 surface、
 * 鼠标悬停才露出关闭钮、右侧固定新建。支持左右拖动排序、上下拖动移出分组。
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

    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 6.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                var lastGroup: String? = null
                visible.forEach { t ->
                    val g = t.group
                    if (g != null && g != lastGroup) {
                        GroupChip(
                            name = g,
                            count = tabs.count { it.group == g },
                            onClick = { onToggleGroup(g) },
                        )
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
                }
            }

            VerticalDivider(Modifier.height(22.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                Modifier
                    .padding(horizontal = 6.dp)
                    .size(30.dp)
                    .clip(CircleShape)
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

@Composable
private fun GroupChip(name: String, count: Int, onClick: () -> Unit) {
    val color = groupColor(name)
    Row(
        Modifier
            .padding(end = 4.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(
            "$name $count",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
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
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 2.dp, bottomEnd = 2.dp),
        color = if (active) MaterialTheme.colorScheme.surface
        else if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh
        else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .height(36.dp)
            .widthIn(min = 130.dp, max = 230.dp)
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
                Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                tab.icon,
                null,
                Modifier.size(13.dp),
                tint = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                tab.title,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                color = if (active) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            )
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                if (hovered || active) {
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
                    Icon(kind.icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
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
