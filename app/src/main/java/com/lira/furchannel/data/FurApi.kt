package com.lira.furchannel.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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

    private val cache = ResponseCache(ctx)

    /** 最近一次数据是不是从离线缓存里读出来的 */
    @Volatile
    var servedFromCache: Boolean = false
        private set

    fun clearCache() = cache.clear()

    var token: String?
        get() = prefs.getString("token", null)
        set(v) = prefs.edit().putString("token", v).apply()

    val loggedIn: Boolean get() = !token.isNullOrBlank()

    private fun parseObject(raw: String): JsonObject =
        runCatching { Json.parseToJsonElement(raw).jsonObject }
            .getOrElse { throw ApiException("返回内容无法解析") }

    /**
     * 云端档案（足迹 / 名片夹 / 权益）统一走这里：直接用服务端原文，
     * 由调用方决定怎么解析、怎么落地本地缓存 —— 这样「云端同步 + 本地缓存」是同一份数据。
     */
    suspend fun raw(path: String, auth: Boolean = true): String =
        getRaw(path, auth = auth, bearer = null, noCache = true)

    private suspend fun getRaw(
        path: String,
        auth: Boolean = false,
        bearer: String? = null,
        noCache: Boolean = false,
    ): String {
        val raw = try {
            withContext(Dispatchers.IO) {
                val b = Request.Builder().url(BASE + path).get()
                // 手动刷新时明确要求不走缓存：中间层/CDN 的缓存会让「刷新」看起来无效
                if (noCache) {
                    b.header("Cache-Control", "no-cache")
                    b.header("Pragma", "no-cache")
                }
                val t = bearer ?: token
                if (auth && !t.isNullOrBlank()) b.header("Authorization", "Bearer $t")
                http.newCall(b.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val hint = when (resp.code) {
                            401 -> "未登录或登录已失效"
                            403 -> "当前登录没有这项权限"
                            404 -> "内容不存在"
                            429 -> "请求太频繁，稍后再试"
                            else -> "服务返回 ${resp.code}"
                        }
                        throw ApiException(hint)
                    }
                    body
                }
            }
        } catch (e: java.io.IOException) {
            // 断网 / 超时：退回离线缓存，界面标注「离线缓存」
            val cached = cache.get(path)
            if (cached != null) {
                servedFromCache = true
                return cached
            }
            throw ApiException("网络不可用，且没有离线缓存")
        }
        cache.put(path, raw)
        servedFromCache = false
        return raw
    }

    private suspend fun get(
        path: String,
        auth: Boolean = false,
        bearer: String? = null,
        noCache: Boolean = false,
    ): JsonObject = parseObject(getRaw(path, auth, bearer, noCache))

    private suspend fun post(path: String, body: String): JsonObject =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(BASE + path)
                .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
                if (!resp.isSuccessful || obj?.get("success").bool() == false) {
                    val msg = obj?.get("message").str() ?: "服务返回 ${resp.code}"
                    throw ApiException(msg)
                }
                obj ?: throw ApiException("返回内容无法解析")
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

    /**
     * 用户资料。/api/users/{key} 只认 username，传数字 id 会 404（「用户不存在」）。
     * 所以调用方必须先走 username，这里再兜一层 id → username 的 rescue。
     */
    suspend fun user(idOrName: String): Profile {
        val key = java.net.URLEncoder.encode(idOrName, "UTF-8")
        // 这个接口匿名也能读（已实测），没登录时不必强行带 token，否则直接 401
        val root = get("/api/users/$key", auth = token != null)
        val u = root["user"]?.let { (it as? JsonObject) }
            ?: throw ApiException("没有找到这只兽兽")
        return Parser.profile(u)
    }

    /**
     * 号主的时间线（「今天」的个人汇总）。
     *
     * 关键：必须走 feed 那套解析器 —— /api/today/users/{id} 的一条记录里，
     * 正文在 caption、图片在 image_urls/images、比例在 images[].aspect_ratio、
     * 击爪在 paw_count，用旧的 todayItems 解析会只剩 id，于是「有图没字」。
     */
    suspend fun timeline(key: String, before: String? = null): Pair<List<TodayPost>, String?> {
        val k = java.net.URLEncoder.encode(key, "UTF-8")
        val cur = before?.let {
            "&before_today_id=" + java.net.URLEncoder.encode(it, "UTF-8")
        }.orEmpty()
        val root = get("/api/today/users/$k?platform=web&limit=30$cur", auth = true)
        return Parser.feedPosts(root) to Parser.timelineCursor(root)
    }

    /**
     * 单条详情的权威来源：/api/today/{id} 匿名就返回完整正文、原图与真实比例，
     * 还顺带给出官方「更多探索」（带作者头像与图片）。
     * 信息流里若缺图（比如从开放平台拿到的条目），进详情就用这份补全。
     */
    suspend fun postDetail(id: String): Pair<TodayPost?, List<TodayPost>> {
        val k = java.net.URLEncoder.encode(id, "UTF-8")
        return Parser.detail(get("/api/today/$k?platform=web", auth = true))
    }

    /**
     * 全局「今天」流，匿名可用。游标格式未公开，只取第一页。
     * scope 显式写 timeline（网页版默认值），bust 用时间戳顶掉任何中间层缓存。
     */
    suspend fun todayFeed(limit: Int = 12, bust: Long = 0): List<TodayPost> {
        val tail = if (bust > 0) "&_t=$bust" else ""
        return Parser.feedPosts(
            get("/api/today/feed?platform=web&scope=timeline&limit=$limit$tail", noCache = bust > 0),
        )
    }

    /** 探索页内容流（官方探索页底部的图墙），匿名可用 */
    suspend fun exploreFeed(limit: Int = 20): List<TodayPost> =
        Parser.feedPosts(get("/api/today/explore?platform=web&limit=$limit"))

    suspend fun relationships(id: String): List<Profile> =
        Parser.relationships(get("/api/relationships/user/$id", auth = true))

    /** 依次尝试 username / id / VDP 补全一份尽量完整的资料 */
    suspend fun resolve(seed: Profile): Profile {
        val keys = listOfNotNull(
            seed.username.takeIf { it.isNotBlank() },
            seed.id.takeIf { it.isNotBlank() },
        ).distinct()
        keys.forEach { k ->
            runCatching { user(k) }.getOrNull()?.let {
                return it.copy(
                    // 有些字段个人页接口不给，用种子兜底
                    avatar = it.avatar ?: seed.avatar,
                    banner = it.banner ?: seed.banner,
                )
            }
        }
        return seed
    }

    /** 用指定 token 校验并返回当前账号；失败抛异常。用于登录页判定"真的登上了" */
    suspend fun me(tokenOverride: String? = null): Profile {
        val root = get("/api/auth/me", auth = true, bearer = tokenOverride)
        // 外壳可能是 {user:{}} / {data:{user:{}}} / {data:{}}，三种都认
        val data = root["data"].obj()
        val u = root["user"].obj() ?: data?.get("user").obj() ?: data ?: root
        val p = Parser.profile(u)
        // 头像缺失时用公开用户接口补一次（匿名可读），否则「我的」只能显示占位
        if (p.avatar.isNullOrBlank() && p.username.isNotBlank()) {
            val fixed = runCatching { user(p.username) }.getOrNull()
            if (fixed?.avatar != null) {
                return p.copy(avatar = fixed.avatar, nickname = p.nickname.ifBlank { fixed.nickname })
            }
        }
        return p
    }

    /** 外部浏览器 OAuth 回跳后，用授权码换 token */
    suspend fun exchangeCode(code: String, state: String?): Profile {
        val body = buildJsonObject {
            put("code", code)
            put("redirect_uri", REDIRECT_APP)
            put("client_id", CLIENT_APP)
            put("appid", CLIENT_APP)
            put("response_type", "code")
            put("scope", "read")
            if (!state.isNullOrBlank()) put("state", state)
        }.toString()
        val root = post("/api/auth/app/callback", body)
        val data = root["data"].obj() ?: root
        val t = data["token"].str()
            ?: data["access_token"].str()
            ?: data["accessToken"].str()
            ?: data["jwt"].str()
        if (t.isNullOrBlank()) throw ApiException("登录返回里没有 token")
        token = t
        val u = data["user"].obj() ?: data["account"].obj()
        return u?.let { Parser.profile(it) } ?: me(t)
    }

    /* ---------------- 发帖（写） ----------------
     * 网页版发 Today 的真实链路，从它的前端包里读出来的：
     *   1) POST /upload-image   multipart，字段名 image，回 imageUrl
     *   2) POST /today          JSON，见 publishToday 的字段
     * 两个请求都带 X-Client-Platform: web，并需要登录令牌带写权限。
     */

    /** 单张图上传，返回服务端图片地址 */
    suspend fun uploadImage(bytes: ByteArray, mime: String): String =
        withContext(Dispatchers.IO) {
            val t = token ?: throw ApiException("未登录")
            val media = (mime.takeIf { it.startsWith("image/") } ?: "image/jpeg").toMediaType()
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("image", "today-${System.currentTimeMillis()}.jpg", bytes.toRequestBody(media))
                .build()
            val req = Request.Builder()
                .url(BASE + "/api/upload-image")
                .header("Authorization", "Bearer $t")
                .header("X-Client-Platform", "web")
                .post(body)
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
                val url = obj?.let {
                    it["imageUrl"].str() ?: it["image_url"].str()
                        ?: it["data"].obj()?.let { d -> d["imageUrl"].str() ?: d["url"].str() }
                }
                if (obj == null && raw.trimStart().startsWith("<")) {
                    throw ApiException("被站点风控拦了，过一会儿再试")
                }
                if (!resp.isSuccessful || url.isNullOrBlank() || obj?.get("success").bool() == false) {
                    val msg = obj?.get("message").str()
                    throw ApiException(msg ?: writeHint(resp.code))
                }
                url
            }
        }

    /**
     * 发一条 Today。caption 要带「今天，」前缀，网页版就是这么传的。
     * 注意：登录令牌是 read 作用域，没有写权限时服务端会拒绝，调用方应回落到网页版。
     */
    /**
     * 击爪开关：`POST /api/today/{id}/paw/toggle?platform=web`（网页版同一个接口）。
     * 匿名会被拒（未提供认证令牌），所以只在已登录时调用。
     * 返回 (是否已击爪, 是否真的发生变化)
     */
    suspend fun pawToggle(id: String): Pair<Boolean, Boolean> {
        val t = token ?: throw ApiException("登录后才能击爪")
        val req = Request.Builder()
            .url(BASE + "/api/today/" + java.net.URLEncoder.encode(id, "UTF-8") + "/paw/toggle?platform=web")
            .header("Authorization", "Bearer $t")
            .header("X-Client-Platform", "web")
            .header("Content-Type", "application/json")
            .post("null".toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
                if (!resp.isSuccessful || obj?.get("success").bool() == false) {
                    throw ApiException(obj?.get("message").str() ?: writeHint(resp.code))
                }
                val d = obj?.get("data").obj()
                (d?.get("has_pawed").bool() ?: false) to (d?.get("changed").bool() ?: false)
            }
        }
    }

    /** @ 提及的候选：人 / 话题圈 / 聚会（需要登录令牌，匿名会被拒） */
    suspend fun mentions(q: String = "", limit: Int = 8, recentLimit: Int = 4): Mentions =
        Parser.mentions(
            get(
                "/api/today/mentions?q=" + java.net.URLEncoder.encode(q, "UTF-8") +
                    "&limit=$limit&recent_limit=$recentLimit",
                auth = true,
            ),
        )

    private fun linkedIds(ids: List<String>): kotlinx.serialization.json.JsonArray =
        kotlinx.serialization.json.buildJsonArray {
            ids.filter { it.isNotBlank() }.take(10).forEach { v ->
                // 网页版优先发数字 id，非数字就原样发用户名
                add(
                    if (v.all { it.isDigit() }) kotlinx.serialization.json.JsonPrimitive(v.toLongOrNull() ?: 0L)
                    else kotlinx.serialization.json.JsonPrimitive(v),
                )
            }
        }

    suspend fun publishToday(
        text: String,
        imageUrls: List<String> = emptyList(),
        visibilityDays: Int? = null,
        allowOriginalSave: Boolean = false,
        allowScreenshot: Boolean = true,
        watermark: Boolean = false,
        topics: List<String> = emptyList(),
        userIds: List<String> = emptyList(),
        gatheringId: String? = null,
    ): TodayPost? {
        val t = token ?: throw ApiException("未登录")
        val body = buildJsonObject {
            put("caption", "今天，" + text.trim())
            put("images", kotlinx.serialization.json.buildJsonArray {
                imageUrls.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            })
            put("permanent_public", visibilityDays == null)
            if (visibilityDays != null) put("visibility_days", visibilityDays)
            put(
                "linked_gathering_id",
                gatheringId?.takeIf { it.isNotBlank() }?.let { kotlinx.serialization.json.JsonPrimitive(it) }
                    ?: kotlinx.serialization.json.JsonNull,
            )
            put("linked_user_ids", linkedIds(userIds))
            put(
                "linked_topic_names",
                kotlinx.serialization.json.buildJsonArray {
                    topics.filter { it.isNotBlank() }.take(3)
                        .forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                },
            )
            put("allow_original_image_save", allowOriginalSave)
            put("allow_screenshot", allowScreenshot)
            put("add_visible_watermark", watermark)
        }.toString()
        val req = Request.Builder()
            .url(BASE + "/api/today")
            .header("Authorization", "Bearer $t")
            .header("X-Client-Platform", "web")
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
                if (obj == null && raw.trimStart().startsWith("<")) {
                    throw ApiException("被站点风控拦了，过一会儿再试")
                }
                if (!resp.isSuccessful || obj?.get("success").bool() == false) {
                    val msg = obj?.get("message").str()
                    throw ApiException(msg ?: writeHint(resp.code))
                }
                val node = obj?.get("data").obj()?.get("today").obj()
                    ?: obj?.get("today").obj()
                    ?: obj
                node?.let { Parser.post(it) }
            }
        }
    }

    /**
     * 再编辑一条 Today：`PATCH /api/today/{id}`（从网页版 chunk-4U_LdG1B.js 挖出来的同一接口）。
     * 载荷与发布一致，但不传 permanent_public / visibility_days 时服务端保持原有可见期。
     * 服务端会返回剩余编辑次数（remaining_edit_count），超了就报「Today 修改失败」。
     */
    suspend fun editToday(
        id: String,
        text: String,
        imageUrls: List<String> = emptyList(),
        keepVisibility: Boolean = true,
        visibilityDays: Int? = null,
        allowOriginalSave: Boolean = false,
        allowScreenshot: Boolean = true,
        watermark: Boolean = false,
        topics: List<String> = emptyList(),
        userIds: List<String> = emptyList(),
        gatheringId: String? = null,
    ): TodayPost? {
        val t = token ?: throw ApiException("未登录")
        val body = buildJsonObject {
            put("caption", "今天，" + text.trim())
            put("images", kotlinx.serialization.json.buildJsonArray {
                imageUrls.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            })
            put(
                "linked_gathering_id",
                gatheringId?.takeIf { it.isNotBlank() }?.let { kotlinx.serialization.json.JsonPrimitive(it) }
                    ?: kotlinx.serialization.json.JsonNull,
            )
            put("linked_user_ids", linkedIds(userIds))
            put(
                "linked_topic_names",
                kotlinx.serialization.json.buildJsonArray {
                    topics.filter { it.isNotBlank() }.take(3)
                        .forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                },
            )
            if (!keepVisibility) {
                put("permanent_public", visibilityDays == null)
                if (visibilityDays != null) put("visibility_days", visibilityDays)
            }
            put("allow_original_image_save", allowOriginalSave)
            put("allow_screenshot", allowScreenshot)
            put("add_visible_watermark", watermark)
        }.toString()
        val req = Request.Builder()
            .url(BASE + "/api/today/" + java.net.URLEncoder.encode(id, "UTF-8"))
            .header("Authorization", "Bearer $t")
            .header("X-Client-Platform", "web")
            .patch(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
                if (obj == null && raw.trimStart().startsWith("<")) {
                    throw ApiException("被站点风控拦了，过一会儿再试")
                }
                if (!resp.isSuccessful || obj?.get("success").bool() == false) {
                    val msg = obj?.get("message").str()
                    throw ApiException(msg ?: writeHint(resp.code))
                }
                val node = obj?.get("data").obj()?.get("today").obj()
                    ?: obj?.get("today").obj()
                    ?: obj
                node?.let { Parser.post(it) }
            }
        }
    }

    /* ---------- 附近（实验扩展） ---------- */

    /**
     * 附近的公开兽聚。匿名可读（实测 200），按距离由调用方排序。
     * 注意：服务端会忽略 limit，只认 radius（km），所以这里给大一点再本地裁。
     */
    suspend fun nearbyGatherings(
        lat: Double,
        lng: Double,
        radiusKm: Int = 3000,
        limit: Int = 60,
    ): String = getRaw(
        "/api/gatherings/nearby?lat=$lat&lng=$lng&radius=$radiusKm&limit=$limit",
        auth = false,
        noCache = true,
    )

    /**
     * 兽聚全量/搜索。实测需要登录：匿名请求会回「未提供认证令牌」。
     * 网页版就是这样拉聚会日历的（/destinations/gatherings/search，limit 上限 45）。
     */
    suspend fun destinationGatherings(q: String = "", limit: Int = 45): String = getRaw(
        "/api/destinations/gatherings/search?q=$q&limit=$limit",
        auth = true,
        noCache = true,
    )

    /**
     * live-map 的原始探测：不解析、不缓存、不吞错误，
     * 返回 (HTTP 码, 原文)，让界面如实显示服务端说了什么。
     * 这一族接口在官方 App 里还带 x-api-sign / x-strong-sign 签名，本客户端不复刻。
     */
    suspend fun liveProbe(path: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val b = Request.Builder()
            .url(BASE + path)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
        token?.takeIf { it.isNotBlank() }?.let { b.header("Authorization", "Bearer $it") }
        http.newCall(b.build()).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }
    }

    /**
     * 对任意绝对地址做一次只读探测，返回 (HTTP 码, 字节数, 前 120 字)。
     * 目前只给「底图连通性自检」用：判断这台手机上哪家瓦片源能通。
     */
    suspend fun urlProbe(url: String): Triple<Int, Int, String> = withContext(Dispatchers.IO) {
        val b = Request.Builder()
            .url(url)
            .header("User-Agent", "FurCard/0.28 (Android; third-party client for fursuit.tv)")
            .header("Cache-Control", "no-cache")
        try {
            http.newCall(b.build()).execute().use { resp ->
                val bytes = resp.body?.bytes()
                val head = if (bytes == null || bytes.isEmpty()) "" else {
                    String(bytes, 0, minOf(bytes.size, 120))
                }
                Triple(resp.code, bytes?.size ?: 0, head)
            }
        } catch (t: Throwable) {
            Triple(-1, 0, t.message ?: "网络异常")
        }
    }

    /* ---------- 社交扩展：通知中心 + 扩列 ---------- */

    /**
     * 带鉴权的写入（Bearer + X-Client-Platform: web）。
     * 网页版所有扩列/通知接口都只带 Bearer，没有别的签名头。
     */
    private suspend fun writeJson(
        method: String,
        path: String,
        body: String = "{}",
    ): JsonObject = withContext(Dispatchers.IO) {
        val t = token ?: throw ApiException("登录后才能使用")
        val req = Request.Builder()
            .url(BASE + path)
            .header("Authorization", "Bearer $t")
            .header("X-Client-Platform", "web")
            .header("Content-Type", "application/json")
            .method(method, body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
            if (obj == null && raw.trimStart().startsWith("<")) {
                throw ApiException("被站点风控拦了，过一会儿再试")
            }
            if (!resp.isSuccessful || obj?.get("success").bool() == false) {
                val msg = obj?.get("message").str()
                throw ApiException(msg ?: writeHint(resp.code))
            }
            obj ?: throw ApiException("返回内容无法解析")
        }
    }

    /** 通知列表。page 从 1 开始，服务端 limit 上限未知，网页版用 20。 */
    suspend fun notices(
        page: Int = 1,
        limit: Int = 20,
        unreadOnly: Boolean = false,
    ): NoticePage {
        val unread = if (unreadOnly) "&unread_only=true" else ""
        return SocialParser.noticePage(
            get("/api/notifications?page=$page&limit=$limit$unread", auth = true, noCache = true),
        )
    }

    suspend fun noticeRead(id: String) {
        writeJson("PUT", "/api/notifications/" + java.net.URLEncoder.encode(id, "UTF-8") + "/read")
    }

    suspend fun noticesReadAll() {
        writeJson("PUT", "/api/notifications/read-all")
    }

    /** 我收到的扩列申请（50 条，服务端没有分页参数） */
    suspend fun contactRecords(limit: Int = 50): List<ContactRecord> =
        SocialParser.contactRecords(
            get("/api/users/me/contact-request-records?limit=$limit", auth = true, noCache = true),
        )

    suspend fun contactApprove(uuid: String) {
        writeJson(
            "POST",
            "/api/users/contact-requests/" + java.net.URLEncoder.encode(uuid, "UTF-8") + "/approve",
        )
    }

    suspend fun contactReject(uuid: String) {
        writeJson(
            "POST",
            "/api/users/contact-requests/" + java.net.URLEncoder.encode(uuid, "UTF-8") + "/reject",
        )
    }

    /**
     * 主动扩列：网页版就是一条 POST，成功即互换 QQ，返回里带 qq。
     * 失败时服务端会在 contact_request.reason_code 里给原因（今日次数用完等）。
     */
    suspend fun contactRequest(username: String): ContactResult {
        val k = java.net.URLEncoder.encode(username, "UTF-8")
        val root = runCatching { writeJson("POST", "/api/users/$k/contact-request") }
            .getOrElse { e -> throw e }
        val r = SocialParser.contactResult(root)
        // 官方口径：拿到 QQ 才算扩上。没拿到就是被拒/次数用完，按失败处理
        if (r.qq.isBlank()) {
            throw ApiException(r.message.ifBlank { "服务端没有返回联系方式" })
        }
        return r
    }

    private fun writeHint(code: Int): String = when (code) {
        401 -> "登录已失效，重新登录一次"
        403 -> "当前登录只有读权限，发帖请走网页版"
        413 -> "图片太大，换一张小一点的原图"
        429 -> "发得太快了，等一会儿再试"
        else -> "服务返回 $code"
    }

    suspend fun ping(): Boolean = runCatching { get("/api/health") }.isSuccess

    companion object {
        const val BASE = "https://api.fursuit.tv"
        const val SITE = "https://fursuit.tv"
        const val AUTH_HOST = "https://account.vds.pub"
        const val CLIENT_APP = "FursuitTVApp"
        const val REDIRECT_APP = "https://fursuit.tv/auth/app/callback"
        const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        fun authorizeUrl(state: String): String {
            val ru = java.net.URLEncoder.encode(REDIRECT_APP, "UTF-8")
            val st = java.net.URLEncoder.encode(state, "UTF-8")
            return "$AUTH_HOST/authorize?client_id=$CLIENT_APP&appid=$CLIENT_APP" +
                "&redirect_uri=$ru&response_type=code&scope=read&state=$st"
        }
    }
}

class ApiException(message: String) : Exception(message)
