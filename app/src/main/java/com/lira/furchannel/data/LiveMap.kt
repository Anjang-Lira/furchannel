package com.lira.furchannel.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * /api/live-map 只读数据。
 *
 * 实测（带本人令牌）：/groups、/locations、/users/search、/direct/shares、/settings 全部 200，
 * 也就是说读这些数据不需要官方那套 x-api-sign 签名，普通 Bearer 就够。
 * 字段名从官方 libapp.so 里核对过：latitude / longitude / location_lat / location_lng /
 * accuracy / expires_at / member_count / map_enabled。
 *
 * 这里刻意写成「容忍式解析」：服务端给什么字段就认什么，认不出的部分原样留着给界面展示，
 * 免得因为一个字段改名整个功能挂掉。
 */
data class MapPoint(
    val lat: Double,
    val lng: Double,
    val title: String,
    val subtitle: String,
    val accurate: Double? = null,
    /** 聚合权重：同一城市记录到的兽兽数，0 表示不聚合 */
    val weight: Int = 0,
    /** true = 位置共享群组点位（不是兽聚） */
    val isGroup: Boolean = false,
    /** 头像点用：群组成员标记 */
    val avatar: String? = null,
)

object LiveMapParser {

    private val LAT_KEYS = listOf("latitude", "lat", "location_lat")
    private val LNG_KEYS = listOf("longitude", "lng", "lon", "location_lng")
    private val TITLE_KEYS = listOf("group_name", "group_title", "title", "name", "nickname", "username")
    private val SUB_KEYS = listOf("city", "address", "member_count", "distance_km", "username", "nickname")

    private fun JsonObject.num(keys: List<String>): Double? {
        keys.forEach { k ->
            val v = this[k] as? JsonPrimitive ?: return@forEach
            val d = v.content.toDoubleOrNull()
            if (d != null) return d
        }
        return null
    }

    private fun JsonObject.text(keys: List<String>): String {
        keys.forEach { k ->
            val v = this[k] as? JsonPrimitive ?: return@forEach
            if (v.content.isNotBlank()) return v.content
        }
        return ""
    }

    /** 供群组点位复用：从对象里刨出 (lat, lng) */
    fun pointOf(o: JsonObject): Pair<Double, Double>? = dig(o)

    /** 从任意层级里刨出 latitude/longitude，最多下潜 3 层 */
    private fun dig(obj: JsonObject, depth: Int = 0): Pair<Double, Double>? {
        obj.num(LAT_KEYS)?.let { lat ->
            obj.num(LNG_KEYS)?.let { lng -> return lat to lng }
        }
        if (depth >= 3) return null
        obj.values.forEach { v ->
            if (v is JsonObject) dig(v, depth + 1)?.let { return it }
        }
        return null
    }

    private fun toPoint(o: JsonObject): MapPoint? {
        val pos = dig(o) ?: return null
        if (pos.first == 0.0 && pos.second == 0.0) return null
        val title = o.text(TITLE_KEYS).ifBlank { "未命名" }
        val sub = o.text(SUB_KEYS)
        val acc = (o["accuracy"] as? JsonPrimitive)?.content?.toDoubleOrNull()
        return MapPoint(pos.first, pos.second, title, sub, acc)
    }

    private fun objectsUnder(root: JsonObject, keys: List<String>): List<JsonObject> {
        val arrays = ArrayList<JsonArray>()
        keys.forEach { k -> (root[k] as? JsonArray)?.let { arrays += it } }
        if (arrays.isEmpty()) {
            root.values.filterIsInstance<JsonArray>().forEach { arrays += it }
        }
        return arrays.flatMap { arr -> arr.filterIsInstance<JsonObject>() }
    }

    fun groups(raw: String): List<MapPoint> {
        val root = parseRoot(raw) ?: return emptyList()
        return objectsUnder(root, listOf("groups", "data", "items"))
            .mapNotNull { toPoint(it) }
    }

    fun users(raw: String): List<MapPoint> {
        val root = parseRoot(raw) ?: return emptyList()
        return objectsUnder(root, listOf("users", "data", "items"))
            .mapNotNull { toPoint(it) }
    }

    fun locations(raw: String): List<MapPoint> {
        val root = parseRoot(raw) ?: return emptyList()
        return objectsUnder(root, listOf("locations", "data", "items"))
            .mapNotNull { toPoint(it) }
    }

    /** 数组长度，用于界面如实显示「拿到了 N 条但都没有坐标」 */
    fun count(raw: String, key: String): Int {
        val root = parseRoot(raw) ?: return 0
        return (root[key] as? JsonArray)?.size ?: 0
    }

    fun success(raw: String): Boolean =
        (parseRoot(raw)?.get("success") as? JsonPrimitive)?.content == "true"

    fun pretty(raw: String): String = raw.ifBlank { "(空响应)" }
}

/* ---------------- 群组 / 用户（实测结构） ---------------- */

/**
 * GET /api/live-map/groups 实测返回：
 * {success, groups:[{id, group_uuid, group_code, name, join_policy, owner_user_id, my_role,
 *   my_share_granularity, my_joined_at, member_count, member_preview_avatars[],
 *   e2ee:{algorithm:"aes-256-gcm-bootstrap-v1", key_id, key_fingerprint}, created_at, updated_at}]}
 *
 * 关键点：这里没有任何坐标字段。成员位置是端到端加密的（e2ee 那组字段），
 * 服务端自己也解不开，所以第三方客户端拿到的是名单，不是点。这不是权限问题。
 */
/** 城市气泡簇：同一城市聚合到的人数，官方地图上那种带数字的绿圈 */
data class CityCluster(
    val name: String,
    val lat: Double,
    val lng: Double,
    val count: Int,
)

/** /api/live-map/locations 的一条：可能是自己的，也可能是同群成员的（按共享粒度只给城市） */
data class LmLoc(
    val name: String,
    val city: String,
    val granularity: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val avatar: String? = null,
    val userId: String = "",
)

data class LmGroup(
    val id: String = "",
    val uuid: String = "",
    val code: String = "",
    val name: String = "未命名群组",
    val joinPolicy: String = "",
    val myRole: String = "",
    val myGranularity: String = "",
    val memberCount: Int = 0,
    val previews: List<String> = emptyList(),
    val e2eeAlgorithm: String = "",
    val createdAt: String = "",
)

/** GET /api/live-map/users/search?q= 实测返回：只有 user_id/username/nickname/avatar_url，没有坐标 */
data class LmUser(
    val userId: String = "",
    val username: String = "",
    val nickname: String = "",
    val avatar: String = "",
)

object LiveMapList {

    fun groups(raw: String): List<LmGroup> {
        val root = parseRoot(raw) ?: return emptyList()
        val arr = (root["groups"] as? JsonArray) ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val e2ee = o["e2ee"] as? JsonObject
            LmGroup(
                id = (o["id"] as? JsonPrimitive)?.content.orEmpty(),
                uuid = (o["group_uuid"] as? JsonPrimitive)?.content.orEmpty(),
                code = (o["group_code"] as? JsonPrimitive)?.content.orEmpty(),
                name = (o["name"] as? JsonPrimitive)?.content?.ifBlank { null } ?: "未命名群组",
                joinPolicy = (o["join_policy"] as? JsonPrimitive)?.content.orEmpty(),
                myRole = (o["my_role"] as? JsonPrimitive)?.content.orEmpty(),
                myGranularity = (o["my_share_granularity"] as? JsonPrimitive)?.content.orEmpty(),
                memberCount = (o["member_count"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0,
                previews = (o["member_preview_avatars"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.content }?.take(4) ?: emptyList(),
                e2eeAlgorithm = (e2ee?.get("algorithm") as? JsonPrimitive)?.content.orEmpty(),
                createdAt = (o["created_at"] as? JsonPrimitive)?.content.orEmpty(),
            )
        }
    }

    fun users(raw: String): List<LmUser> {
        val root = parseRoot(raw) ?: return emptyList()
        val arr = (root["users"] as? JsonArray) ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            LmUser(
                userId = (o["user_id"] as? JsonPrimitive)?.content.orEmpty(),
                username = (o["username"] as? JsonPrimitive)?.content.orEmpty(),
                nickname = (o["nickname"] as? JsonPrimitive)?.content.orEmpty(),
                avatar = (o["avatar_url"] as? JsonPrimitive)?.content.orEmpty(),
            )
        }
    }

    /**
     * 只取「带坐标的群组」。某个带 bbox 参数的变体如果给了 location_lat/location_lng，
     * 这里就能捞出点位；一个都没有就返回空表，界面如实显示没点。
     */
    fun groupPoints(raw: String): List<MapPoint> {
        val root = parseRoot(raw) ?: return emptyList()
        val arr = (root["groups"] as? JsonArray) ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val p = LiveMapParser.pointOf(o) ?: return@mapNotNull null
            val name = (o["name"] as? JsonPrimitive)?.content?.ifBlank { null } ?: "位置共享群组"
            val members = (o["member_count"] as? JsonPrimitive)?.content?.toIntOrNull()
            val city = (o["location_city"] as? JsonPrimitive)?.content.orEmpty()
            MapPoint(
                lat = p.first,
                lng = p.second,
                title = name,
                subtitle = listOfNotNull(
                    members?.let { "$it 人" },
                    city.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                isGroup = true,
            )
        }
    }

    /** 群组自带的城市类字段（name, 城市串, 成员数）。有城市就能挂到城市锚点上画点。 */
    fun groupCities(raw: String): List<Triple<String, String, Int>> {
        val root = parseRoot(raw) ?: return emptyList()
        val arr = (root["groups"] as? JsonArray) ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val name = (o["name"] as? JsonPrimitive)?.content?.ifBlank { null } ?: return@mapNotNull null
            val city = listOf("location_city", "location_district", "location_text", "location_detail")
                .mapNotNull { k -> (o[k] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } }
                .firstOrNull() ?: return@mapNotNull null
            val members = (o["member_count"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
            Triple(name, city, members)
        }
    }

    /** /api/live-map/locations 解析：字段名各版本不一致，全部容忍着翻 */
    fun locations(raw: String): List<LmLoc> {
        val root = parseRoot(raw) ?: return emptyList()
        val arr = (root["locations"] as? JsonArray)
            ?: (root["items"] as? JsonArray)
            ?: (root["data"] as? JsonArray)
            ?: root.values.filterIsInstance<JsonArray>().firstOrNull()
            ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            fun str(vararg ks: String) = ks.firstNotNullOfOrNull { k ->
                (o[k] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
            }
            val name = str("nickname", "username", "display_name") ?: str("user_id") ?: "成员"
            val city = str(
                "location_city", "city", "location_text", "location_district",
                "province", "location",
            ) ?: ""
            val gran = str("granularity", "share_granularity", "location_visibility", "visibility") ?: ""
            val avatar = str("avatar_url", "avatar", "avatarUrl")
            val uid = str("user_id", "username", "id") ?: ""
            val p = LiveMapParser.pointOf(o)
            LmLoc(name, city, gran, p?.first, p?.second, avatar, uid)
        }
    }

    /** 诊断用：returns groups[0] 的键名，确认接口到底下发哪些字段 */
    fun groupKeys(raw: String): List<String> {
        val root = parseRoot(raw) ?: return emptyList()
        val arr = (root["groups"] as? JsonArray) ?: return emptyList()
        val o = arr.firstOrNull() as? JsonObject ?: return emptyList()
        return o.keys.toList()
    }

    fun granularityLabel(v: String): String = when (v) {
        "city" -> "只共享城市"
        "district" -> "共享到区县"
        "detail" -> "共享到详细位置"
        "hidden", "none" -> "不共享位置"
        "" -> "未设置"
        else -> v
    }

    fun roleLabel(v: String): String = when (v) {
        "owner" -> "群主"
        "admin" -> "管理员"
        "member" -> "成员"
        else -> v
    }
}
