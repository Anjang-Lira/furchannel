package com.lira.furchannel.ui

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import com.lira.furchannel.data.FurApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

/**
 * 网页兜底读数据：API 没给的字段，就用登录态里的 SPA 页面本身去读。
 *
 * 做法是一个不可见的 WebView，加载 https://fursuit.tv/...，
 * 等 JS 渲染完再取 document.body.innerText。只读取、不点击、不填表，
 * 也不碰账号密码 —— 与 App 内的只读定位一致。
 */
class WebProbe(private val ctx: Context) {

    private var view: WebView? = null
    private var pending: CompletableDeferred<String?>? = null

    /** App 已登录时把 token 写进网页的 localStorage，让兜底读取也是本人视角 */
    private var token: String? = null
    private var injected = false

    fun setToken(t: String?) {
        if (t == token) return
        token = t
        injected = false
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun create(): WebView {
        val w = WebView(ctx)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.userAgentString = FurApi.UA
        // 这里只读 innerText，图一张都不用下 —— 之前整页图片都会解码进内存
        w.settings.blockNetworkImage = true
        w.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, url: String?) {
                val t = token
                if (!injected && !t.isNullOrBlank() && url?.contains("fursuit.tv") == true) {
                    // 先把登录态塞进网页，再重载一次，之后才是真正的个人页
                    injected = true
                    v.evaluateJavascript(INJECT_JS(t), null)
                    v.postDelayed({ v.reload() }, 120)
                    return
                }
                // SPA 首屏渲染比 onPageFinished 晚，轮询 innerText 直到有内容
                poll(v, 0)
            }
        }
        view = w
        return w
    }

    fun destroy() {
        pending?.complete(null)
        pending = null
        view?.destroy()
        view = null
    }

    private fun poll(v: WebView, attempt: Int) {
        if (attempt > 10) {
            finish(null)
            return
        }
        v.evaluateJavascript(
            "(document.body && document.body.innerText) ? document.body.innerText : ''"
        ) { raw ->
            val text = decode(raw)
            if (text.length > 240 || attempt >= 10) {
                finish(text)
            } else {
                v.postDelayed({ poll(v, attempt + 1) }, 400)
            }
        }
    }

    private fun finish(text: String?) {
        val d = pending ?: return
        pending = null
        if (!d.isCompleted) d.complete(text)
    }

    /** evaluateJavascript 回来的是 JSON 字符串字面量，先解一层 */
    private fun decode(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching {
            Json.parseToJsonElement(raw).let { el ->
                (el as? kotlinx.serialization.json.JsonPrimitive)?.content ?: raw
            }
        }.getOrDefault(raw)
    }

    private fun INJECT_JS(t: String): String {
        val safe = t.replace("\\", "\\\\").replace("'", "\\'")
        return "(function(){try{" +
            "localStorage.setItem('fursuit_token','$safe');" +
            "localStorage.setItem('token','$safe');" +
            "localStorage.setItem('access_token','$safe');" +
            "}catch(e){}})()"
    }

    /** 载入页面并返回渲染后的正文文本；超时或失败返回 null */
    suspend fun read(url: String): String? = withContext(Dispatchers.Main) {
        val w = view ?: return@withContext null
        pending?.let { if (!it.isCompleted) it.complete(null) }
        val d = CompletableDeferred<String?>()
        pending = d
        runCatching { w.loadUrl(url) }.onFailure { finish(null) }
        withTimeoutOrNull(22_000) { d.await() }
    }
}
