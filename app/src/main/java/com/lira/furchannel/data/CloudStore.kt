package com.lira.furchannel.data

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * 云端档案的本地缓存：存的就是服务端原文（不重新序列化模型），
 * 所以离线时解析出来的东西和在线时一模一样，不会因为模型改造丢掉字段。
 *
 * 结构：filesDir/cloud/<key>.json + <key>.at（毫秒时间戳）
 */
class CloudStore(ctx: Context) {

    private val dir = File(ctx.filesDir, "cloud").apply { mkdirs() }

    fun save(key: String, raw: String) {
        runCatching {
            File(dir, "$key.json").writeText(raw)
            File(dir, "$key.at").writeText(System.currentTimeMillis().toString())
        }
    }

    /** 读缓存：原文 + 同步时间 */
    fun load(key: String): Pair<String, Long>? = runCatching {
        val body = File(dir, "$key.json")
        if (!body.isFile) return null
        val at = File(dir, "$key.at").takeIf { it.isFile }?.readText()?.toLongOrNull()
            ?: body.lastModified()
        body.readText() to at
    }.getOrNull()

    fun syncedAt(key: String): Long? = runCatching {
        val f = File(dir, "$key.at")
        if (f.isFile) f.readText().toLongOrNull() else null
    }.getOrNull()

    /** 足迹条目里服务端常常不给头像，补拉回来的按 username 记一份，下次直接命中 */
    fun putAvatar(username: String, url: String) {
        if (username.isBlank() || url.isBlank()) return
        runCatching {
            val f = File(dir, "avatars.json")
            val cur = if (f.isFile) {
                Json.parseToJsonElement(f.readText()).jsonObject.toMutableMap()
            } else {
                mutableMapOf()
            }
            cur[username] = JsonPrimitive(url)
            f.writeText(kotlinx.serialization.json.JsonObject(cur).toString())
        }
    }

    fun avatars(): Map<String, String> = runCatching {
        val f = File(dir, "avatars.json")
        if (!f.isFile) return emptyMap()
        Json.parseToJsonElement(f.readText()).jsonObject.mapNotNull { (k, v) ->
            (v as? JsonPrimitive)?.content?.takeIf { it.startsWith("http") }?.let { k to it }
        }.toMap()
    }.getOrDefault(emptyMap())

    fun clear() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }
}
