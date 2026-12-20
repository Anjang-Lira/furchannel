package com.lira.furchannel.data

import kotlinx.serialization.json.JsonObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 「附近」实验扩展的数据。
 *
 * 只有一个接口是确证对第三方可用的：
 *   GET /api/gatherings/nearby?lat=&lng=&radius=&limit=   匿名可读，返回公开兽聚点位
 *
 * 位置共享群组的成员点位：官方未开放，本客户端不请求、不实现。
 */
data class NearbyGathering(
    val id: String = "",
    val title: String = "",
    val address: String = "",
    val city: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val eventDate: String = "",
    val endDate: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val coop: Boolean = false,
    val distanceKm: Double = 0.0,
)

object NearbyParser {

    fun gatherings(root: JsonObject): List<JsonObject> =
        root["data"].arr().mapNotNull { it.obj() }
            .ifEmpty { root["gatherings"].arr().mapNotNull { it.obj() } }

    fun gathering(o: JsonObject): NearbyGathering? {
        val lat = o["lat"].str()?.toDoubleOrNull() ?: return null
        val lng = o["lng"].str()?.toDoubleOrNull() ?: return null
        return NearbyGathering(
            id = o["id"].str() ?: "",
            title = o["title"].str() ?: "未命名聚会",
            address = o["address"].str() ?: "",
            city = o["city"].str() ?: "",
            lat = lat,
            lng = lng,
            eventDate = o["event_date"].str() ?: "",
            endDate = o["end_date"].str() ?: "",
            startTime = o["start_time"].str() ?: "",
            endTime = o["end_time"].str() ?: "",
            coop = o["is_furtv_coop_driven"].bool(),
        )
    }

    /** 方位角（度，正北为 0，顺时针） */
    fun bearing(fromLat: Double, fromLng: Double, toLat: Double, toLng: Double): Double {
        val p1 = Math.toRadians(fromLat)
        val p2 = Math.toRadians(toLat)
        val dl = Math.toRadians(toLng - fromLng)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    /** 两点球面距离（km） */
    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2).let { it * it }
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}
