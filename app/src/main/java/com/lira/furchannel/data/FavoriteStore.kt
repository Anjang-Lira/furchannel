package com.lira.furchannel.data

import android.content.Context

/** 极简收藏夹：把展示所需字段序列化进 SharedPreferences，避免额外引入数据库。 */
class FavoriteStore(ctx: Context) {

    private val prefs = ctx.getSharedPreferences("furcard_fav", Context.MODE_PRIVATE)
    private val KEY = "items"
    private val SEP = "\u0001"

    fun all(): List<Profile> {
        val raw = prefs.getStringSet(KEY, emptySet()).orEmpty()
        return raw.mapNotNull { line ->
            val p = line.split(SEP)
            if (p.size < 2) null else Profile(
                username = p[0],
                nickname = p[1],
                avatar = p.getOrNull(2)?.takeIf { it.isNotBlank() && it != "null" },
                species = p.getOrNull(3)?.takeIf { it.isNotBlank() },
                location = p.getOrNull(4)?.takeIf { it.isNotBlank() },
            )
        }.sortedBy { it.displayName }
    }

    fun contains(username: String): Boolean =
        prefs.getStringSet(KEY, emptySet()).orEmpty().any { it.startsWith("$username$SEP") }

    fun toggle(p: Profile) {
        val cur = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()
        val existing = cur.firstOrNull { it.startsWith("${p.username}$SEP") }
        if (existing != null) {
            cur.remove(existing)
        } else {
            cur.add(
                listOf(p.username, p.displayName, p.avatar.orEmpty(), p.species.orEmpty(), p.location.orEmpty())
                    .joinToString(SEP) { it.replace(SEP, " ") }
            )
        }
        prefs.edit().putStringSet(KEY, cur).apply()
    }

    fun count(): Int = prefs.getStringSet(KEY, emptySet()).orEmpty().size
}
