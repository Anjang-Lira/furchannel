package com.lira.furchannel.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class FurApi(private val ctx: Context) {

    private val prefs = ctx.getSharedPreferences("furcard", Context.MODE_PRIVATE)

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            // 服务端对非浏览器 UA 会限流，必须伪装
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", UA)
                    .header("Accept", "application/json")
                    .header("Accept-Language", "zh-CN,zh;q=0.9")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    var token: String?
        get() = prefs.getString("token", null)
        set(v) = prefs.edit().putString("token", v).apply()

    val loggedIn: Boolean get() = !token.isNullOrBlank()

    private suspend fun get(
        path: String,
        auth: Boolean = false,
        bearer: String? = null,
    ): JsonObject =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(BASE + path).get()
            val t = bearer ?: token
            if (auth && !t.isNullOrBlank()) b.header("Authorization", "Bearer $t")
            http.newCall(b.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val hint = when (resp.code) {
                        401 -> "未登录或登录已失效"
                        404 -> "内容不存在"
                        429 -> "请求太频繁，稍后再试"
                        else -> "服务返回 ${resp.code}"
                    }
                    throw ApiException(hint)
                }
                runCatching { Json.parseToJsonElement(body).jsonObject }
                    .getOrElse { throw ApiException("返回内容无法解析") }
            }
        }

    /**
     * 匿名搜索只返回首页。
     * next_cursor 是服务端签名的游标，但翻页参数名（cursor / next_cursor / offset）实测均被忽略或报 400，
     * 因此这里不拼接游标，UI 侧明确提示"仅显示首页结果"。
     */
    suspend fun search(q: String): Pair<List<Profile>, String?> {
        val enc = java.net.URLEncoder.encode(q, "UTF-8")
        return Parser.searchUsers(get("/api/search?q=$enc&type=user&limit=20"))
    }

    suspend fun user(idOrName: String): Profile {
        val key = java.net.URLEncoder.encode(idOrName, "UTF-8")
        val root = get("/api/users/$key")
        val u = root["user"]?.let { (it as? JsonObject) }
            ?: throw ApiException("没有找到这只兽兽")
        return Parser.profile(u)
    }

    suspend fun today(id: String): List<TodayItem> =
        Parser.todayItems(get("/api/today/users/$id?platform=web&limit=30"))

    /** 全局「今天」流，匿名可用。游标格式未公开，只取第一页。 */
    suspend fun todayFeed(limit: Int = 12): List<TodayPost> =
        Parser.feedPosts(get("/api/today/feed?platform=web&limit=$limit"))

    suspend fun relationships(id: String): List<Profile> =
        Parser.relationships(get("/api/relationships/user/$id"))

    /** 用指定 token 校验并返回当前账号；失败抛异常。用于登录页判定"真的登上了" */
    suspend fun me(tokenOverride: String? = null): Profile {
        val root = get("/api/auth/me", auth = true, bearer = tokenOverride)
        val u = root["user"]?.let { it as? JsonObject } ?: root
        return Parser.profile(u)
    }

    suspend fun ping(): Boolean = runCatching { get("/api/health") }.isSuccess

    companion object {
        const val BASE = "https://api.fursuit.tv"
        const val SITE = "https://fursuit.tv"
        const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}

class ApiException(message: String) : Exception(message)
