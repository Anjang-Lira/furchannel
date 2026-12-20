package com.lira.furchannel.data

/**
 * 云端档案的汇总：给「我的」页置顶栏目用（足迹数 / 名片数 / 等级）。
 * 只拉三个轻量接口，原文落 CloudStore，和档案页共用同一份缓存，
 * 所以在「我的」看到的总足迹和点进档案页看到的完全一致。
 */
data class CloudSummary(
    val stats: FootprintStats = FootprintStats(),
    val cardCount: Int = 0,
    val benefit: Benefits? = null,
    val syncedAt: Long? = null,
) {
    val hasAnything: Boolean
        get() = stats.total > 0 || cardCount > 0 || (benefit?.level ?: 0) > 0
}

class CloudRepo(private val api: FurApi, private val store: CloudStore) {

    fun cached(): CloudSummary {
        val stats = store.load("stats")
            ?.let { (raw, _) -> parseRoot(raw)?.let { Parser.footprintStats(it) } }
            ?: FootprintStats()
        val cards = store.load("cards")
            ?.let { (raw, _) -> parseRoot(raw)?.let { Parser.cards(it).second } }
            ?: 0
        val benefit = store.load("benefits")
            ?.let { (raw, _) -> parseRoot(raw)?.let { Parser.benefits(it) } }
        return CloudSummary(stats, cards, benefit, store.syncedAt("stats"))
    }

    suspend fun refresh(): CloudSummary {
        runCatching {
            val raw = api.raw("/api/user/footprints/stats")
            store.save("stats", raw)
        }
        runCatching {
            val raw = api.raw("/api/cards?page=1&limit=24")
            store.save("cards", raw)
        }
        runCatching {
            val raw = api.raw("/api/users/me/benefits")
            store.save("benefits", raw)
        }
        return cached()
    }
}
