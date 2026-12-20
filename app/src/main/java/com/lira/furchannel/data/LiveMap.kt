package com.lira.furchannel.data

/**
 * 地图上的一个点。兽聚点、当前设备位置都用它。
 *
 * 位置共享群组的成员点位：官方未开放。服务端只有密文，密钥在成员客户端之间协商，
 * 第三方客户端没有可读取的路径 —— 相关数据模型与解析代码已全部移除。
 */
data class MapPoint(
    val lat: Double,
    val lng: Double,
    val title: String,
    val subtitle: String,
    val accurate: Double? = null,
    /** 聚合权重：同一城市记录到的兽兽数，0 表示不聚合 */
    val weight: Int = 0,
)
