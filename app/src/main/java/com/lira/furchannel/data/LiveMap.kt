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
