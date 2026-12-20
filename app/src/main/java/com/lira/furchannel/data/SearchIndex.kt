package com.lira.furchannel.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 兽频道本地索引：把网页版渲染出来的卡片落进 SQLite，换来回官方没有的「全局搜索」。
 *
 * 官方只给前缀筛选，没有全文检索；网页版自己也没有搜索框。
 * 我们能这么做，是因为隐藏 WebView 已经在渲染 /today —— 顺手把卡片存下来即可。
 *
 * 只存公开可见字段（正文、作者、图片地址、浏览与击爪数），不发任何数据出去。
 */
class SearchIndex(ctx: Context) : SQLiteOpenHelper(ctx, "today_index.db", null, 1) {

    data class Doc(
        val uuid: String,
        val username: String,
        val nickname: String,
        val text: String,
        val image: String?,
        val views: Int,
        val paws: Int,
        val ts: Long,
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS docs (
                uuid TEXT PRIMARY KEY,
                username TEXT,
                nickname TEXT,
                text TEXT,
                image TEXT,
                views INTEGER,
                paws INTEGER,
                ts INTEGER
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_docs_ts ON docs(ts)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** 写入一批卡片，返回新增条数（已存在的忽略） */
    fun upsert(cards: List<WebFeed.Card>): Int {
        if (cards.isEmpty()) return 0
        val db = writableDatabase
        var added = 0
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            cards.forEachIndexed { i, c ->
                val cv = ContentValues().apply {
                    put("uuid", c.id)
                    put("username", c.username)
                    put("nickname", c.nickname)
                    put("text", c.text)
                    put("image", c.image)
                    put("views", c.views)
                    put("paws", c.paws)
                    // 同一批里越靠前越新，用 now - i 保住网页版的相对顺序
                    put("ts", now - i)
                }
                val row = db.insertWithOnConflict("docs", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                if (row != -1L) added++
                else {
                    // 老记录只更新计数，不动 ts，避免每次抓取都把顺序打乱
                    val upd = ContentValues().apply {
                        put("views", c.views)
                        put("paws", c.paws)
                        if (!c.image.isNullOrBlank()) put("image", c.image)
                        if (c.text.isNotBlank()) put("text", c.text)
                    }
                    db.update("docs", upd, "uuid = ?", arrayOf(c.id))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return added
    }

    fun count(): Int = readableDatabase
        .rawQuery("SELECT COUNT(*) FROM docs", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** 正文 / 作者 / 昵称任一命中即可，按时间倒序 */
    fun search(q: String, limit: Int = 60): List<Doc> {
        val key = "%" + q.trim().replace("%", "").replace("_", "") + "%"
        val sql = """
            SELECT uuid, username, nickname, text, image, views, paws, ts
            FROM docs
            WHERE text LIKE ? OR username LIKE ? OR nickname LIKE ?
            ORDER BY ts DESC LIMIT $limit
        """.trimIndent()
        return readableDatabase.rawQuery(sql, arrayOf(key, key, key)).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Doc(
                            uuid = c.getString(0).orEmpty(),
                            username = c.getString(1).orEmpty(),
                            nickname = c.getString(2).orEmpty(),
                            text = c.getString(3).orEmpty(),
                            image = c.getString(4),
                            views = c.getInt(5),
                            paws = c.getInt(6),
                            ts = c.getLong(7),
                        ),
                    )
                }
            }
        }
    }

    fun clear() {
        writableDatabase.execSQL("DELETE FROM docs")
    }
}

/** 索引里的一行 → 统一的帖子模型（详情页可直接用 uuid 查） */
fun SearchIndex.Doc.toPost(): TodayPost = TodayPost(
    id = uuid,
    uuid = uuid,
    text = text,
    images = listOfNotNull(image?.takeIf { it.isNotBlank() }),
    user = Profile(username = username, nickname = nickname.ifBlank { username }),
    likes = paws,
    comments = 0,
    views = views,
    date = null,
    aspect = 1f,
    topics = emptyList(),
)
