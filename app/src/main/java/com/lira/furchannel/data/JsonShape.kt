package com.lira.furchannel.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 把一段 JSON 摊平成「字段路径 = 示例值」的清单。
 *
 * 用途很具体：服务端字段名不公开，界面全靠猜字段既不可靠也拖时间。
 * 摊平之后一屏就能看完结构，照着截图即可，不需要复制几 KB 原文。
 */
object JsonShape {

    fun lines(raw: String, maxLines: Int = 120): List<String> {
        if (raw.isBlank()) return listOf("(空响应)")
        val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
            ?: return listOf("(不是 JSON，前 80 字：" + raw.take(80).replace("\n", " ") + ")")
        val out = ArrayList<String>()
        walk("", root, out, maxLines, 0)
        return out
    }

    private fun walk(path: String, el: JsonElement, out: MutableList<String>, max: Int, depth: Int) {
        if (out.size >= max) return
        when (el) {
            is JsonObject -> {
                if (el.isEmpty()) {
                    out += "$path = {}"
                    return
                }
                el.entries.take(60).forEach { (k, v) ->
                    val child = if (path.isEmpty()) k else "$path.$k"
                    walk(child, v, out, max, depth + 1)
                }
            }
            is JsonArray -> {
                out += "$path[]  数组 ${el.size} 项"
                el.firstOrNull()?.let { walk("$path[0]", it, out, max, depth + 1) }
            }
            is JsonPrimitive -> {
                val v = el.content
                out += "$path = " + (if (v.length > 56) v.take(56) + "…" else v)
            }
            else -> out += "$path = ?"
        }
    }
}
