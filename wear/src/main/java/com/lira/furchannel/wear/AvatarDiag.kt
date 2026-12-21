package com.lira.furchannel.wear

import android.content.Context
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/**
 * 头像为什么是空的 —— 把判断依据带回来。
 *
 * 开放平台是代理别人的站点，字段名没有公开文档；头像到底是 `avatar_url`、
 * `avatar` 还是嵌在 `user` 里，本地 curl 又被反爬挡住（返回 JS 挑战页），
 * 只能让 App 自己把真实响应记下来：
 *  - 列表里第一条的**全部字段名**
 *  - 所有可能装头像的字段**原值**
 *  - 拿到的头像 URL **实际请求一次的 HTTP 状态**
 *
 * 三样东西一起看就能定案（字段名不对 / 字段是空的 / URL 被 403）。
 * 「我的」页会把这份内容贴出来，点一下清掉。
 */
object AvatarDiag {

    private const val FILE = "avatar-diag.txt"

    /** 按暴露顺序试的头像字段，和 Parser.profile 里的兜底保持一致 */
    private val AVATAR_KEYS = listOf(
        "avatar_url", "avatar", "head_url", "avatar_thumb", "avatar_small",
        "portrait", "profile_picture", "head_image", "head", "icon", "image",
    )

    /** 可能是容器的嵌套对象，头像藏在里面 */
    private val WRAPPER_KEYS = listOf("user", "profile", "data", "member", "author")

    private val lines = mutableListOf<String>()

    @Synchronized
    fun add(line: String) {
        lines += line
        while (lines.size > 30) lines.removeAt(0)
    }

    @Synchronized
    fun clear() {
        lines.clear()
    }

    /** 记一条用户对象：字段名 + 头像候选原值 */
    fun recordUser(tag: String, e: JsonObject?) {
        if (e == null) {
            add("$tag 空对象")
            return
        }
        add("$tag 字段 " + e.keys.sorted().joinToString(",").take(260))

        val flat = StringBuilder()
        AVATAR_KEYS.forEach { k ->
            e[k]?.let { flat.append(k).append('=').append(preview(it)).append(' ') }
        }
        if (flat.isNotEmpty()) add("$tag 直取 " + flat.toString().take(240))

        WRAPPER_KEYS.forEach { w ->
            val inner = e[w] as? JsonObject ?: return@forEach
            val s = StringBuilder()
            AVATAR_KEYS.forEach { k ->
                inner[k]?.let { s.append(k).append('=').append(preview(it)).append(' ') }
            }
            if (s.isNotEmpty()) add("$tag $w. " + s.toString().take(220))
        }
    }

    /** 图片地址实测结果，例如 `200 image/png 20481` 或 `403 text/html` */
    fun recordProbe(url: String?, result: String) {
        val u = url?.take(80) ?: "无URL"
        add("探测 " + u + " -> " + result)
    }

    private fun preview(v: JsonElement): String = when (v) {
        is JsonPrimitive -> v.content.take(90).ifBlank { "空" }
        is JsonObject -> "{" + v.keys.joinToString(",").take(60) + "}"
        else -> "[" + v.toString().take(50) + "]"
    }

    /** 落盘，进程被杀也不丢 */
    fun flush(ctx: Context) {
        runCatching {
            val txt = synchronized(this) { lines.joinToString("\n") }
            if (txt.isNotBlank()) File(ctx.filesDir, FILE).writeText(txt)
        }
    }

    fun read(ctx: Context): String? = runCatching {
        File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    /** 手表上只放得下两行：列表字段名 + 图片实测结果 */
    fun brief(txt: String): String {
        val keys = txt.lines().firstOrNull { it.contains(" 字段 ") }
            ?.substringAfter(" 字段 ")?.take(44)
        val probe = txt.lines().firstOrNull { it.startsWith("探测 ") }
            ?.substringAfter(" -> ")?.take(44)
        val n = txt.lines().count { it.startsWith("popular#") || it.startsWith("探测") }
        return listOfNotNull(
            keys?.let { "字段 " + it },
            probe?.let { "图 " + it },
            if (keys == null && probe == null) "记录 " + n + " 条" else null,
        ).joinToString("\n").ifBlank { "暂无记录" }
    }

    fun delete(ctx: Context) {
        runCatching { File(ctx.filesDir, FILE).delete() }
        clear()
    }
}
