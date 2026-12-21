package com.lira.furchannel.data

import android.content.Context
import com.lira.furchannel.wear.AvatarDiag
import com.lira.furchannel.wear.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** 一次聚会的场次 */
data class Gathering(
    val id: String,
    val title: String,
    val type: String?,
    val weekday: String?,
    val eventDate: String?,
    val endDate: String?,
    val time: String?,
    val endTime: String?,
    val location: String?,
    val locationPublic: String?,
    val description: String?,
    val participants: Int,
    val sources: List<Pair<String, String>>,
) {
    val place: String get() = locationPublic?.takeIf { it.isNotBlank() } ?: location.orEmpty()
    val dayOfMonth: String get() = eventDate?.takeLast(2)?.trimStart('0') ?: "--"
    val monthDay: String get() = eventDate?.let { it.substring(5) } ?: ""
}

/** 地图上的一个聚会点位（带坐标） */
data class GatheringPoint(
    val id: String,
    val title: String,
    val address: String,
    val city: String,
    val lat: Double,
    val lng: Double,
    val eventDate: String?,
    val endDate: String?,
)

data class SpeciesStat(val species: String, val count: Int)

data class CityStat(val city: String, val province: String, val count: Int)

/**
 * VDS 开放平台（开发者控制台）客户端。
 *
 * 鉴权：POST /api/auth/token {appId, clientSecret} 换 accessToken（1 小时），
 * 之后所有 proxy 请求带 X-Api-Key。凭据只在内存与本地 prefs 中，
 * 不写进仓库；CI 构建时由 Repository secret 注入 BuildConfig。
 */
class Vdp(private val ctx: Context) {

    private val prefs = ctx.getSharedPreferences("furcard", Context.MODE_PRIVATE)
    private val lock = Mutex()

    @Volatile
    private var tokenCache: String? = null

    @Volatile
    private var tokenExpireAt: Long = 0L

    /** 站点本体用：和开放平台不同的域名，单独一份，超时短一点别拖住首屏 */
    private val siteHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(24, TimeUnit.SECONDS)
            .build()
    }

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .callTimeout(50, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", FurApi.UA)
                        .header("Accept", "application/json")
                        .header("Accept-Language", "zh-CN,zh;q=0.9")
                        .build()
                )
            }
            .build()
    }

    /** 手填的凭据优先，其次用构建期注入的 */
    var appId: String
        get() = prefs.getString("vdp_app_id", null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.VDP_APP_ID
        set(value) = prefs.edit().putString("vdp_app_id", value.trim()).apply()

    var secret: String
        get() = prefs.getString("vdp_secret", null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.VDP_APP_SECRET
        set(value) = prefs.edit().putString("vdp_secret", value.trim()).apply()

    val configured: Boolean get() = appId.isNotBlank() && secret.isNotBlank()

    /** true 表示当前用的是打包进 APK 的凭据，而不是用户在设置里手填的 */
    val usingBuiltIn: Boolean
        get() = prefs.getString("vdp_secret", null).isNullOrBlank() &&
            BuildConfig.VDP_APP_SECRET.isNotBlank()

    fun clearCredentials() {
        prefs.edit().remove("vdp_app_id").remove("vdp_secret").apply()
        tokenCache = null
        tokenExpireAt = 0L
    }

    /** 换令牌：1 小时有效，这里缓存 50 分钟 */
    suspend fun rawToken(force: Boolean = false): String = lock.withLock {
        val now = System.currentTimeMillis()
        val cached = tokenCache
        if (!force && !cached.isNullOrBlank() && now < tokenExpireAt) return@withLock cached
        if (!configured) throw ApiException("未配置开放平台凭据")

        val body = buildJsonObject {
            put("appId", appId)
            put("clientSecret", secret)
        }.toString()

        val raw = withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(VDP_BASE + "/api/auth/token")
                .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val hint = when (resp.code) {
                        401, 403 -> "开放平台拒绝了这个密钥（InvalidClient）"
                        else -> "开放平台返回 ${resp.code}"
                    }
                    throw ApiException(hint)
                }
                text
            }
        }

        val obj = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: throw ApiException("开放平台返回无法解析")
        val t = obj["accessToken"].str() ?: obj["apiKey"].str()
        ?: obj["token"].str()
        ?: throw ApiException("开放平台没有返回令牌")
        tokenCache = t
        tokenExpireAt = now + 50 * 60 * 1000L
        t
    }

    /** 调 proxy 接口并返回根对象 */
    suspend fun get(path: String): JsonObject {
        val t = rawToken()
        val text = withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(VDP_BASE + path)
                .header("X-Api-Key", t)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 401 || resp.code == 403) {
                    throw ApiException("UNAUTHORIZED")
                }
                if (!resp.isSuccessful) {
                    val msg = runCatching {
                        Json.parseToJsonElement(raw).jsonObject["message"].str()
                    }.getOrNull()
                    throw ApiException(msg ?: "开放平台返回 ${resp.code}")
                }
                raw
            }
        }
        val obj = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: throw ApiException("返回内容无法解析")
        if (obj["success"].bool() == false && obj["message"].str() != null) {
            throw ApiException(obj["message"].str()!!)
        }
        return obj
    }

    private suspend fun getSafe(path: String): JsonObject = try {
        get(path)
    } catch (e: ApiException) {
        if (e.message == "UNAUTHORIZED" && configured) {
            rawToken(force = true)
            get(path)
        } else throw e
    }

    /* ---------------- Today ---------------- */

    data class Cursor(val date: String?, val offset: Int?)

    suspend fun feed(cursor: Cursor? = null, limit: Int = 20): Pair<List<TodayPost>, Cursor?> =
        withContext(Dispatchers.IO) {
            val q = buildString {
                append("/api/proxy/furtv/today/feed?limit=$limit")
                cursor?.date?.let { append("&cursor_date=").append(it) }
                cursor?.offset?.let { append("&cursor_offset=").append(it) }
            }
            val root = getSafe(q)
            val data = root["data"].obj() ?: root
            val posts = Parser.proxyPosts(data)
            val nc = data["next_cursor"].obj()
            val next = nc?.let {
                val d = it["date"].str()
                val o = it["offset"].int()
                if (data["has_more"].bool() || d != null) Cursor(d, o) else null
            }
            posts to next
        }

    suspend fun explore(limit: Int = 20): List<TodayPost> = withContext(Dispatchers.IO) {
        val root = getSafe("/api/proxy/furtv/today/explore?limit=$limit")
        val data = root["data"].obj() ?: root
        Parser.proxyPosts(data)
    }

    /** 单条详情 + 官方「更多探索内容」 */
    suspend fun todayDetail(id: String): Pair<TodayPost?, List<TodayPost>> =
        withContext(Dispatchers.IO) {
            val root = getSafe("/api/proxy/furtv/today/$id")
            val data = root["data"].obj() ?: root
            val one = data["today"].obj()?.let { Parser.proxyPostsOne(it) }
            val more = data["explore_items"].arr().mapNotNull { it.obj() }
                .mapNotNull { Parser.proxyPostsOne(it) }
            one to more
        }

    /* ---------------- 聚会 ---------------- */

    suspend fun monthly(year: Int, month: Int): List<Gathering> = withContext(Dispatchers.IO) {
        val root = getSafe("/api/proxy/furtv/gatherings/monthly?year=$year&month=$month")
        val list = (root["data"].obj() ?: root)["gatherings"].arr()
        list.mapNotNull { it.obj() }.map { o ->
            Gathering(
                id = o["id"].str() ?: "",
                title = o["title"].str() ?: "未命名聚会",
                type = o["type"].str(),
                weekday = o["weekday"].str(),
                eventDate = o["event_date"].str(),
                endDate = o["end_date"].str(),
                time = o["time"].str(),
                endTime = o["endTime"].str(),
                location = o["location"].str(),
                locationPublic = o["locationPublic"].str(),
                description = o["description"].str(),
                participants = o["participants"].str()?.toIntOrNull() ?: 0,
                sources = o["dataSources"].arr().mapNotNull { d ->
                    d.obj()?.let {
                        (it["name"].str() ?: "来源") to (it["source_url"].str() ?: "")
                    }
                },
            )
        }
    }

    /** 地图点位：带经纬度的场次 */
    suspend fun nearby(): List<GatheringPoint> = withContext(Dispatchers.IO) {
        getSafe("/api/proxy/furtv/gatherings/nearby")["data"].arr()
            .mapNotNull { it.obj() }.mapNotNull { o ->
                val lat = o["lat"].str()?.toDoubleOrNull() ?: return@mapNotNull null
                val lng = o["lng"].str()?.toDoubleOrNull() ?: return@mapNotNull null
                GatheringPoint(
                    id = o["id"].str() ?: "",
                    title = o["title"].str() ?: "未命名聚会",
                    address = o["address"].str() ?: "",
                    city = o["city"].str() ?: "",
                    lat = lat,
                    lng = lng,
                    eventDate = o["event_date"].str(),
                    endDate = o["end_date"].str(),
                )
            }
    }

    /** 本年聚会总场次 */
    suspend fun gatheringsThisYear(): Int = withContext(Dispatchers.IO) {
        val root = getSafe("/api/proxy/furtv/gatherings/stats/this-year")
        root["total"].int().takeIf { it > 0 } ?: root["data"].obj()?.get("total").int() ?: 0
    }

    /* ---------------- 发现 ---------------- */

    suspend fun species(): List<SpeciesStat> = withContext(Dispatchers.IO) {
        getSafe("/api/proxy/furtv/species")["species"].arr().mapNotNull { it.obj() }.map {
            SpeciesStat(it["species"].str() ?: "", it["count"].int())
        }.filter { it.species.isNotBlank() }
    }

    suspend fun popularCities(): List<CityStat> = withContext(Dispatchers.IO) {
        getSafe("/api/proxy/furtv/locations/popular")["popular_cities"].arr()
            .mapNotNull { it.obj() }.map {
                CityStat(
                    city = it["city"].str() ?: "",
                    province = it["province"].str() ?: "",
                    count = it["count"].int(),
                )
            }.filter { it.city.isNotBlank() }
    }

    /**
     * 热门兽兽。
     *
     * 这个列表接口一直不给头像（界面上是一个灰圆），说明它要么字段名不同、要么干脆不返回。
     * 所以取完列表后对**缺头像的前几个人**补一次用户详情，把头像填上；
     * 沿途把真实字段名 / 原值 / 图片 HTTP 状态记进 AvatarDiag，下次还有问题就能直接看证据。
     */
    suspend fun popularUsers(limit: Int = 18): List<Profile> = withContext(Dispatchers.IO) {
        val root = getSafe("/api/proxy/furtv/popular?limit=$limit")
        val raw = root["users"].arr()
        if (raw.isEmpty()) {
            AvatarDiag.add("popular 返回空，根字段 " + root.keys.sorted().joinToString(",").take(200))
        } else {
            AvatarDiag.recordUser("popular#1", raw.firstOrNull()?.obj())
        }
        val list = raw.mapNotNull { it.obj() }.map { Parser.profile(it) }
        val filled = fillAvatars(list, 6)
        AvatarDiag.flush(ctx)
        filled
    }

    /**
     * 首屏那几个人头像为空时，去站点本体补一次。
     *
     * 关键发现（CI 实测）：开放平台的 popular / users 两个接口都**裁掉了所有图片字段** ——
     * 用户对象里只有 nickname、fursuit_species 这些文本，`fursuit_images` 甚至只剩 caption/order。
     * 头像 `avatar_url`、封面 `page_banner`、图集 `fursuit_images[].url` 只存在于站点本体
     * `https://api.fursuit.tv/api/users/{username}`（匿名 200），所以这里绕开代理直连站点。
     */
    private suspend fun fillAvatars(list: List<Profile>, max: Int): List<Profile> {
        val missing = list.filter { it.avatar.isNullOrBlank() && it.username.isNotBlank() }
        if (missing.isEmpty()) return list

        val got = HashMap<String, Profile>()
        var probed = false
        missing.take(max).forEach { p ->
            val full = siteProfile(p.username) ?: return@forEach
            got[p.username] = full
            if (!probed) {
                probed = true
                full.avatar?.let { AvatarDiag.recordProbe(it, probeImage(it)) }
            }
        }
        AvatarDiag.add("补头像 " + got.size + "/" + missing.size + "（站点直连）")
        if (got.isEmpty()) return list
        return list.map { p ->
            val f = got[p.username] ?: return@map p
            p.copy(
                avatar = p.avatar?.takeIf { it.isNotBlank() } ?: f.avatar,
                banner = p.banner ?: f.banner,
                images = if (p.images.isEmpty()) f.images else p.images,
            )
        }
    }

    /** 站点本体资料。代理不给图片，这是唯一能拿到头像的入口 */
    suspend fun siteProfile(username: String): Profile? = withContext(Dispatchers.IO) {
        runCatching {
            val k = java.net.URLEncoder.encode(username, "UTF-8")
            val req = Request.Builder()
                .url("https://api.fursuit.tv/api/users/" + k)
                .header("User-Agent", FurApi.UA)
                .header("Accept", "application/json")
                .header("Referer", "https://fursuit.tv/")
                .get()
                .build()
            siteHttp.newCall(req).execute().use { r ->
                if (!r.isSuccessful) {
                    AvatarDiag.add("站点 " + username + " -> " + r.code)
                    return@runCatching null
                }
                val body = r.body?.string().orEmpty()
                Json.parseToJsonElement(body).jsonObject["user"]?.obj()?.let { Parser.profile(it) }
            }
        }.onFailure {
            AvatarDiag.add("站点 " + username + " 异常 " + (it.message ?: it.javaClass.simpleName))
        }.getOrNull()
    }

    /**
     * 同一张图请求两次：带站点头 / 完全不带。
     * 一边 200 一边 403 就是防盗链，两边都不行就是地址本身不对。
     */
    private fun probeImage(url: String): String {
        fun once(withSiteHeaders: Boolean): String = runCatching {
            val b = Request.Builder().url(url).header("User-Agent", FurApi.UA)
            if (withSiteHeaders) b.header("Referer", "https://fursuit.tv/")
            http.newCall(b.build()).execute().use { r ->
                val ct = r.header("Content-Type")?.substringBefore(';') ?: "-"
                val len = r.body?.contentLength() ?: -1L
                r.code.toString() + " " + ct + " " + len
            }
        }.getOrElse { "异常 " + (it.message ?: it.javaClass.simpleName) }
        return "带头[" + once(true) + "] 裸[" + once(false) + "]"
    }

    suspend fun searchUsers(q: String, cursor: String? = null, limit: Int = 20):
        Pair<List<Profile>, String?> = withContext(Dispatchers.IO) {
        val enc = java.net.URLEncoder.encode(q, "UTF-8")
        val c = cursor?.let { "&cursor=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: ""
        val root = getSafe("/api/proxy/furtv/search?q=$enc&type=user&limit=$limit$c")
        Parser.proxySearch(root)
    }

    suspend fun suggestions(q: String): List<String> = withContext(Dispatchers.IO) {
        val enc = java.net.URLEncoder.encode(q, "UTF-8")
        val root = getSafe("/api/proxy/furtv/search/suggestions?q=$enc")
        (root["suggestions"].arr().ifEmpty { (root["data"].obj() ?: root)["suggestions"].arr() })
            .mapNotNull { e -> e.str() ?: e.obj()?.let { it["text"].str() ?: it["value"].str() } }
    }

    suspend fun searchBySpecies(species: String, limit: Int = 30): List<Profile> =
        withContext(Dispatchers.IO) {
            val enc = java.net.URLEncoder.encode(species, "UTF-8")
            val root = getSafe("/api/proxy/furtv/search/species/$enc?limit=$limit")
            Parser.proxySearch(root).first
        }

    suspend fun ping(): Boolean = runCatching { rawToken() }.isSuccess

    companion object {
        const val VDP_BASE = "https://open-global.vdsentnet.com"
    }
}
