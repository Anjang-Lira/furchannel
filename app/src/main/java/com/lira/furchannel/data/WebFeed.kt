package com.lira.furchannel.data

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * 第二个数据源：直接读网页版渲染出来的 Today 卡片。
 *
 * 为什么要它：`/api/today/feed` 与网页版首屏**不是同一份列表** —— 实测同日同一时刻，
 * 网页首屏里「辞忆 / 昀泽 / hyoij / 棱光」这几条在接口返回里完全没有，
 * 接口那边还混着更早的旧帖。所以刷新时两个源并行抓，网页源的顺序优先，
 * 接口源用来补齐详情、翻页和话题。
 *
 * 只读渲染结果，不登录、不点击、不改页面。
 */
class WebFeed(private val ctx: Context) {

    private var view: WebView? = null

    /** 网页版首屏的一条卡片 */
    data class Card(
        val id: String,
        val nickname: String,
        val username: String,
        val text: String,
        val image: String?,
        val views: Int,
        val paws: Int,
    )

    @SuppressLint("SetJavaScriptEnabled")
    fun create(): WebView {
        val w = WebView(ctx)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.userAgentString = FurApi.UA
        // 只要渲染结果，不要滚动条与缩放
        // 我们只要 DOM 里的图片地址，不要真的把图下下来，省流量
        w.settings.blockNetworkImage = true
        w.settings.setSupportZoom(false)
        w.settings.builtInZoomControls = false
        w.webViewClient = WebViewClient()
        view = w
        return w
    }

    fun destroy() {
        view?.destroy()
        view = null
    }

    /**
     * 抓网页版 /today 首屏（顺着滚动多拿几张）。
     * 返回 null 表示没拿到（断网、被风控、结构变了），调用方回落到纯接口。
     */
    suspend fun cards(limit: Int = 18, scrolls: Int = 2): List<Card>? = withContext(Dispatchers.Main) {
        val w = view ?: return@withContext null
        w.loadUrl(FurApi.SITE + "/today")

        // 等首张卡片出现
        val ready = withTimeoutOrNull(14_000) {
            repeat(28) {
                val n = CompletableDeferred<Int>()
                w.evaluateJavascript("document.querySelectorAll('[data-today-id]').length") {
                    n.complete(it?.trim()?.toIntOrNull() ?: 0)
                }
                if (n.await() > 0) return@withTimeoutOrNull true
                kotlinx.coroutines.delay(500)
            }
            false
        }
        if (ready != true) return@withContext null

        // 往下滚若干屏，把懒加载的卡片也带上（索引功能会滚得更深）
        repeat(scrolls.coerceIn(0, 20)) {
            w.evaluateJavascript("window.scrollTo(0, document.body.scrollHeight)", null)
            kotlinx.coroutines.delay(1100)
        }

        val raw = CompletableDeferred<String?>()
        w.evaluateJavascript(EXTRACT_JS, { r -> raw.complete(r) })
        val payload = withTimeoutOrNull(6_000) { raw.await() } ?: return@withContext null
        w.evaluateJavascript("window.scrollTo(0, 0)", null)

        parse(payload).take(limit).ifEmpty { null }
    }

    private fun parse(raw: String?): List<Card> {
        if (raw.isNullOrBlank() || raw == "null") return emptyList()
        // evaluateJavascript 回的是 JSON 字符串字面量，先解一层拿到内层 JSON
        val inner = runCatching {
            Json.parseToJsonElement(raw).let { el ->
                (el as? kotlinx.serialization.json.JsonPrimitive)?.content ?: raw
            }
        }.getOrDefault(raw)
        val arr = runCatching { Json.parseToJsonElement(inner).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o["id"].str() ?: return@mapNotNull null
            Card(
                id = id,
                nickname = o["nick"].str().orEmpty(),
                username = o["user"].str().orEmpty(),
                text = o["text"].str().orEmpty(),
                image = o["img"].str()?.takeIf { it.isNotBlank() && !it.startsWith("data:") },
                views = digits(o["views"].str()),
                paws = digits(o["paws"].str()),
            )
        }
    }

    private fun digits(s: String?): Int =
        s?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0

    private companion object {
        /** 按 DOM 顺序抓卡片；只取渲染出来的文本与图片地址 */
        const val EXTRACT_JS = """(function(){
var out=[],seen={};
var list=document.querySelectorAll('[data-today-id]');
for(var i=0;i<list.length;i++){
  var c=list[i], id=c.getAttribute('data-today-id');
  if(!id||seen[id]) continue; seen[id]=1;
  var img=c.querySelector('img.today-card-image');
  var a=c.querySelector('a.today-author-link');
  var p=c.querySelector('.today-card-copy p');
  var m=c.querySelectorAll('.today-card-meta span');
  out.push({id:id,
    nick:a?a.innerText.trim():'',
    user:a?(a.getAttribute('href')||'').replace(/^.*\/@/,''):'',
    text:p?p.innerText.trim():'',
    img:img?img.getAttribute('src'):'',
    views:m[0]?m[0].innerText:'',
    paws:m[1]?m[1].innerText:''});
}
return JSON.stringify(out);
})()"""
    }
}

/** 网页卡片 → 统一的帖子模型 */
fun WebFeed.Card.toPost(): TodayPost {
    val body = text.removePrefix("今天，").removePrefix("今天,").trim()
    return TodayPost(
        id = id,
        // 卡片 id 就是 uuid；接口的 today_id 是数字，合并时靠 uuid 对齐
        uuid = id,
        text = body,
        images = listOfNotNull(image),
        user = Profile(username = username, nickname = nickname.ifBlank { username }),
        likes = paws,
        comments = 0,
        views = views,
        date = "",
        aspect = 1f,
        topics = emptyList(),
    )
}
