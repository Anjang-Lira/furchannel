package com.lira.furchannel.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * 极简 HTTP 缓存：按请求路径落盘。
 * 请求成功就写一份，网络不可用时读回来 —— 于是断网 / 限流时今天流不会白屏。
 * 只存响应体，不含 token，按路径哈希分文件，7 天过期。
 */
class ResponseCache(ctx: Context) {

    private val dir = File(ctx.filesDir, "http-cache").apply { mkdirs() }

    private fun fileFor(path: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(path.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(dir, name)
    }

    fun put(path: String, body: String) {
        runCatching { fileFor(path).writeText(body) }
    }

    fun get(path: String, maxAgeMs: Long = 7L * 24 * 3600 * 1000): String? = runCatching {
        val f = fileFor(path)
        if (!f.exists()) return@runCatching null
        if (System.currentTimeMillis() - f.lastModified() > maxAgeMs) return@runCatching null
        f.readText().takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clear() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }
}
