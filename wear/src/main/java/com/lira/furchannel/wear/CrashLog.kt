package com.lira.furchannel.wear

import android.content.Context
import java.io.File

/**
 * 崩溃留痕。
 *
 * 手表掉崩溃时 logcat 抓不到（用户手上没有 adb），但「一滑就闪退」这种必现问题
 * 总得有个东西把堆栈带回来。这里只用最便宜的代价：进程死之前把异常类名 +
 * 前几帧写进 filesDir，下次启动在「我的」页把这一行贴出来。
 */
object CrashLog {

    private const val FILE = "last-crash.txt"

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val txt = buildString {
                    appendLine(e.javaClass.name + ": " + (e.message ?: "no message"))
                    e.stackTrace.take(14).forEach { appendLine("  at $it") }
                }
                File(app.filesDir, FILE).writeText(txt)
            }
            prev?.uncaughtException(t, e)
        }
    }

    fun read(ctx: Context): String? = runCatching {
        File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clear(ctx: Context) {
        runCatching { File(ctx.filesDir, FILE).delete() }
    }

    /** 手表上只放得下两行：异常类名 + 我们自己代码里的第一帧 */
    fun brief(txt: String): String {
        val lines = txt.lines().filter { it.isNotBlank() }
        val head = lines.firstOrNull().orEmpty().substringBefore("\n").take(64)
        val mine = lines.drop(1)
            .map { it.trim() }
            .firstOrNull { it.contains("com.lira.furchannel") }
            ?.removePrefix("at ")
            ?.substringBefore("(")
        return listOfNotNull(head, mine).joinToString("\n")
    }
}
