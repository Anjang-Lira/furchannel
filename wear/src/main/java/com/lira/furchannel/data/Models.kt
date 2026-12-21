package com.lira.furchannel.data

import kotlinx.serialization.json.*

/** 宽松取值工具：API 的字段类型不稳定（同一字段时而字符串时而数字），全部走这里。 */
fun JsonElement?.str(): String? {
    val p = this as? JsonPrimitive ?: return null
    val s = p.content
    return s.takeIf { it.isNotBlank() && it != "null" && it != "None" }
}

fun JsonElement?.int(): Int = str()?.toDoubleOrNull()?.toInt() ?: 0

fun JsonElement?.dbl(): Double = str()?.toDoubleOrNull() ?: 0.0

fun JsonElement?.bool(): Boolean {
    val p = this as? JsonPrimitive ?: return false
    p.booleanOrNull?.let { return it }
    return str()?.lowercase() in setOf("true", "1", "yes")
}

/**
 * 图片字段：补全相对路径 + 过滤空值。
 *
 * 接口里头像/封面既可能是 `https://...`，也可能是 `/uploads/xx.png`，
 * 甚至直接给个 `null` / `None` 字符串。相对路径直接丢给 Coil 会被当成非法 URL
 * 静默失败 —— 表现就是「头像一直是空的渐变底」，所以统一在这里兜住。
 */
fun JsonElement?.media(): String? {
    val v = str()?.trim().orEmpty()
    if (v.isBlank()) return null
    return when {
        v.startsWith("http://") || v.startsWith("https://") -> v
        v.startsWith("//") -> "https:" + v
        v.startsWith("/") -> "https://fursuit.tv" + v
        else -> "https://fursuit.tv/" + v
    }
}

fun JsonElement?.obj(): JsonObject? = this as? JsonObject

fun JsonElement?.arr(): List<JsonElement> = (this as? JsonArray)?.toList() ?: emptyList()

/** 数组里可能是纯字符串，也可能是 {url:...} / {src:...} 对象 */
fun JsonElement?.strList(): List<String> = arr().mapNotNull { e ->
    when (e) {
        is JsonPrimitive -> e.str()
        is JsonObject -> e["url"].str() ?: e["src"].str() ?: e["image_url"].str()
        else -> null
    }
}

data class Character(
    val id: String,
    val name: String,
    val gender: String?,
    val species: String? = null,
    val images: List<String> = emptyList(),
    val worldview: String? = null,
)

data class SocialLink(val name: String, val url: String)

data class Profile(
    val id: String = "",
    val username: String = "",
    val nickname: String = "",
    val avatar: String? = null,
    val banner: String? = null,
    val species: String? = null,
    val maker: String? = null,
    val birthday: String? = null,
    val location: String? = null,
    val intro: String? = null,
    val interests: List<String> = emptyList(),
    val images: List<String> = emptyList(),
    val characters: List<Character> = emptyList(),
    val socials: List<SocialLink> = emptyList(),
    val destinations: List<String> = emptyList(),
    val views: Int = 0,
    val likes: Int = 0,
    val level: Int = 0,
    val verified: Boolean = false,
    val createdAt: String? = null,
    /** 扩列信誉等级（官方主页的「扩列」区块） */
    val contactLevel: Int = 0,
    /** 扩列按钮状态文案，例如「登录后才能扩列」「已扩列」 */
    val contactState: String = "",
    val contactCanRequest: Boolean = false,
    val hasContacted: Boolean = false,
) {
    val displayName: String get() = nickname.ifBlank { username }
}

data class TodayItem(
    val id: String,
    val text: String,
    val images: List<String>,
    val time: String?,
    val likes: Int,
)

/** 话题圈（官方详情页的「@绘画 3个话题圈」） */
data class Topic(val name: String, val count: Int)

/* ---------- @ 提及（搜人 / 话题圈 / 聚会） ---------- */

data class MentionUser(
    val id: String = "",
    val username: String = "",
    val name: String = "",
    val avatar: String? = null,
)

data class MentionTopic(val name: String, val slug: String = "", val count: Int = 0)

data class MentionGathering(
    val id: String = "",
    val title: String = "",
    val date: String? = null,
    val city: String? = null,
)

data class Mentions(
    val users: List<MentionUser> = emptyList(),
    val topics: List<MentionTopic> = emptyList(),
    val gatherings: List<MentionGathering> = emptyList(),
    val recent: List<MentionGathering> = emptyList(),
)

/* ---------- 云端档案：足迹 / 名片夹 / 权益 ----------
 * 三块数据全部来自服务端（浏览器同一套接口），只存本地一份原始 JSON 做缓存。
 */

/** 一条浏览足迹（GET /api/user/footprints 的 data.footprints） */
data class Footprint(
    val id: String = "",
    val userId: String = "",
    val username: String = "",
    val nickname: String = "",
    val avatar: String? = null,
    /** 服务端按天分组用的日期串 */
    val day: String = "",
    val visitedAt: String = "",
    val visitCount: Int = 0,
) {
    val displayName: String get() = nickname.ifBlank { username }
}

data class FootprintStats(
    val total: Int = 0,
    val today: Int = 0,
    val most: List<Footprint> = emptyList(),
)

/** 名片夹里的一张名片（GET /api/cards 的 data.cards[]） */
data class CardItem(
    val id: String = "",
    val userId: String = "",
    val username: String = "",
    val nickname: String = "",
    val avatar: String? = null,
    val notes: String = "",
    val group: String = "",
) {
    val displayName: String get() = nickname.ifBlank { username }
}

data class BenefitTask(
    val key: String = "",
    val title: String = "",
    val desc: String = "",
    val completed: Boolean = false,
    val claimed: Boolean = false,
)

/** 权益中心（GET /api/users/me/benefits 的 data.level） */
data class Benefits(
    val level: Int = 0,
    val title: String = "",
    val exp: Int = 0,
    val nextExp: Int = 0,
    val progress: Float = 0f,
    val current: List<String> = emptyList(),
    val next: List<String> = emptyList(),
    val tasks: List<BenefitTask> = emptyList(),
)

/** 把服务端原始响应串转成 JsonObject（缓存里存的就是这份原文） */
fun parseRoot(raw: String): JsonObject? =
    runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()

/** 全局「今天」流的一条动态 */
data class TodayPost(
    val id: String,
    val text: String,
    val images: List<String>,
    val user: Profile,
    val likes: Int,
    val comments: Int,
    val views: Int,
    val date: String?,
    /** 首图宽高比，用于瀑布流排布；接口没给就退回 1:1 */
    val aspect: Float = 1f,
    /** 只从开放平台拿到，匿名接口没有 */
    val topics: List<Topic> = emptyList(),
    /** 网页版卡片的 data-today-id 用的是 uuid，接口 today_id 是数字，合并时靠它对齐 */
    val uuid: String = "",
    /** 我自己有没有击过爪 */
    val pawed: Boolean = false,
    /** 这条 @ 了谁 / 哪个聚会（编辑回填用，服务端详情里带 links） */
    val mentionUsers: List<MentionUser> = emptyList(),
    val mentionGathering: MentionGathering? = null,
)

/**
 * 头像取值。
 *
 * 开放平台是别人的代理，同一个「头像」在不同接口里叫过 avatar_url / avatar / head_url，
 * 有时还塞在 user / profile 里。列表页常年空着就是字段名对不上，
 * 所以这里按可能性从高到低挨个试，最后一个 `image` 是兜底（总有接口只给这个）。
 */
private val AvatarFields = listOf(
    "avatar_url", "avatar", "head_url", "avatar_thumb", "avatar_small",
    "portrait", "profile_picture", "head_image", "head", "icon", "image",
)

private val AvatarWrappers = listOf("user", "profile", "data", "member", "author")

fun avatarOf(e: JsonObject): String? {
    AvatarFields.forEach { k -> e[k].media()?.let { return it } }
    AvatarWrappers.forEach { w ->
        val inner = e[w].obj() ?: return@forEach
        AvatarFields.forEach { k -> inner[k].media()?.let { return it } }
    }
    return null
}

object Parser {

    /** GET /api/today/mentions 的 data：{users, topics, gatherings, recent_gatherings} */
    fun mentions(root: JsonObject): Mentions {
        val d = root["data"].obj() ?: root
        fun g(e: JsonObject) = MentionGathering(
            id = e["id"].str().orEmpty(),
            title = e["title"].str() ?: e["name"].str().orEmpty(),
            date = e["event_date"].str() ?: e["date"].str(),
            city = e["location_city"].str() ?: e["city"].str(),
        )
        return Mentions(
            users = d["users"].arr().mapNotNull { it.obj() }.map { e ->
                MentionUser(
                    id = e["id"].str().orEmpty(),
                    username = e["username"].str().orEmpty(),
                    name = e["display_name"].str() ?: e["nickname"].str()
                        ?: e["username"].str().orEmpty(),
                    avatar = avatarOf(e),
                )
            }.filter { it.username.isNotBlank() },
            topics = d["topics"].arr().mapNotNull { it.obj() }.map { e ->
                MentionTopic(
                    name = e["name"].str() ?: e["title"].str().orEmpty(),
                    slug = e["slug"].str() ?: e["topic_slug"].str().orEmpty(),
                    count = e["today_count"].int(),
                )
            }.filter { it.name.isNotBlank() },
            gatherings = d["gatherings"].arr().mapNotNull { it.obj() }.map(::g),
            recent = d["recent_gatherings"].arr().mapNotNull { it.obj() }.map(::g),
        )
    }

    fun profile(e: JsonObject): Profile {
        val socials = buildList {
            val sl = e["social_links"].obj()
            if (sl != null) {
                sl.forEach { (k, v) ->
                    when (v) {
                        is JsonPrimitive -> v.str()?.let { if (it.startsWith("http")) add(SocialLink(k, it)) }
                        is JsonArray -> v.forEach { item ->
                            val o = item.obj() ?: return@forEach
                            val url = o["url"].str() ?: o["link"].str() ?: return@forEach
                            add(SocialLink(o["name"].str() ?: o["platform"].str() ?: k, url))
                        }
                        else -> {}
                    }
                }
            }
            e["contact_info"].obj()?.forEach { (k, v) ->
                v.str()?.takeIf { it.startsWith("http") }?.let { add(SocialLink(k, it)) }
            }
        }

        return Profile(
            id = e["id"].str() ?: "",
            username = e["username"].str() ?: "",
            nickname = e["nickname"].str() ?: "",
            avatar = avatarOf(e),
            banner = e["page_banner"].media()
                ?: e["showcase_landscape"].media()
                ?: e["showcase_portrait"].media(),
            species = e["fursuit_species"].str(),
            maker = e["fursuit_maker"].str(),
            birthday = e["fursuit_birthday"].str(),
            location = e["location"].str(),
            intro = e["introduction"].str(),
            interests = e["interests"].strList().ifEmpty {
                e["interests"].arr().mapNotNull { it.str() }
            },
            images = e["fursuit_images"].strList(),
            characters = e["characters"].arr().mapNotNull { it.obj() }.map {
                Character(
                    id = it["id"].str() ?: "",
                    name = it["name"].str() ?: "未命名",
                    gender = it["gender"].str(),
                    species = it["species"].str(),
                    images = it["images"].strList(),
                    worldview = it["worldview"].str(),
                )
            },
            socials = socials,
            destinations = e["destinations"].arr().mapNotNull { d ->
                d.str() ?: d.obj()?.let { o ->
                    o["name"].str() ?: o["city"].str() ?: o["title"].str()
                }
            },
            views = e["view_count"].int(),
            likes = e["like_count"].int(),
            level = e["platform_level"].int(),
            verified = e["is_verified"].bool(),
            createdAt = e["created_at"].str(),
            contactLevel = e["contact_reputation_level"].int(),
            contactState = e["contact_request"].obj()?.get("message").str()
                ?: e["contact_request"].obj()?.get("button_text").str()
                ?: "",
            contactCanRequest = e["contact_request"].obj()?.get("can_request").bool() == true,
            hasContacted = e["has_completed_contact"].bool(),
        )
    }

    fun searchUsers(root: JsonObject): Pair<List<Profile>, String?> {
        val users = root["users"].arr().mapNotNull { it.obj() }.map { profile(it) }
        val cursor = root["next_cursor"].str()
        return users to cursor
    }

    /** today / feed_items / explore_items 结构未公开，全部按可能字段兜底 */
    fun todayItems(root: JsonObject): List<TodayItem> {
        val data = root["data"].obj() ?: root
        val buckets = listOf("todays", "feed_items", "explore_items")
        val out = LinkedHashMap<String, TodayItem>()
        buckets.forEach { key ->
            data[key].arr().forEach { el ->
                val o = el.obj() ?: return@forEach
                val id = o["id"].str() ?: o["today_id"].str() ?: o["_id"].str()
                ?: "${out.size}"
                val text = o["content"].str() ?: o["text"].str() ?: o["body"].str()
                ?: o["description"].str() ?: ""
                val imgs = o["images"].strList().ifEmpty { o["pictures"].strList() }
                    .ifEmpty { o["media"].strList() }.ifEmpty { o["photos"].strList() }
                if (text.isBlank() && imgs.isEmpty()) return@forEach
                out[id] = TodayItem(
                    id = id,
                    text = text,
                    images = imgs,
                    time = o["created_at"].str() ?: o["createdAt"].str() ?: o["published_at"].str(),
                    likes = o["like_count"].int().let { if (it == 0) o["likes"].int() else it },
                )
            }
        }
        return out.values.toList()
    }

    fun relationships(root: JsonObject): List<Profile> =
        root["relationships"].arr().mapNotNull { it.obj() }.map { o ->
            val u = o["user"].obj() ?: o
            profile(u)
        }

    /**
     * 一条 Today / feed 条目 → TodayPost。字段名各接口略有差异，全部按可能情况兜底：
     * 正文 caption | content.text | content.body | text，
     * 图片 image_urls | images | pictures，比例 images[].aspect_ratio 或 width/height，
     * 击爪 paw_count | metrics.paw_count | like_count。
     */
    fun post(o: JsonObject): TodayPost? {
        val id = o["id"].str() ?: o["today_id"].str() ?: o["_id"].str() ?: return null
        val content = o["content"].obj()
        val text = o["caption"].str()
            ?: content?.get("text").str()
            ?: content?.get("body").str()
            ?: o["text"].str()
            ?: ""
        val imgs = o["image_urls"].strList()
            .ifEmpty { o["images"].strList() }
            .ifEmpty { o["pictures"].strList() }
            .ifEmpty { o["media"].obj()?.get("images").strList() }
        if (text.isBlank() && imgs.isEmpty()) return null

        val u = o["user"].obj() ?: o["author"].obj()
        val metrics = o["metrics"].obj()
        val firstImg = o["images"].arr().firstOrNull()?.obj()
            ?: o["media"].obj()?.get("images").arr()?.firstOrNull()?.obj()
        val ratio = firstImg?.get("aspect_ratio").str()?.toFloatOrNull()
            ?: run {
                val w = firstImg?.get("width").int() ?: 0
                val h = firstImg?.get("height").int() ?: 0
                if (w > 0 && h > 0) w.toFloat() / h else null
            }
            ?: 1f

        val links = o["links"].obj()
        val linkTopics = links?.get("topics").arr().mapNotNull { it.obj() }.map { e ->
            MentionTopic(
                name = e["name"].str().orEmpty(),
                slug = e["slug"].str().orEmpty(),
                count = e["today_count"].int(),
            )
        }.filter { it.name.isNotBlank() }
        val linkUsers = links?.get("users").arr().mapNotNull { it.obj() }.mapNotNull { e ->
            val un = e["username"].str() ?: return@mapNotNull null
            MentionUser(
                id = e["id"].str().orEmpty(),
                username = un,
                name = e["nickname"].str() ?: e["display_name"].str() ?: un,
                avatar = avatarOf(e),
            )
        }
        val linkGathering = links?.get("gathering").obj()?.let { e ->
            MentionGathering(
                id = e["id"].str().orEmpty(),
                title = e["title"].str() ?: e["name"].str().orEmpty(),
                date = e["event_date"].str(),
                city = e["location_city"].str(),
            )
        }

        return TodayPost(
            id = id,
            // feed 的 todays 分支字段叫 uuid，feed_items 分支叫 today_uuid
            uuid = o["today_uuid"].str() ?: o["uuid"].str().orEmpty(),
            text = text,
            images = imgs,
            user = u?.let { profile(it) } ?: Profile(),
            likes = o["paw_count"].int().takeIf { it > 0 }
                ?: metrics?.get("paw_count").int()
                ?: o["like_count"].int(),
            comments = o["comment_count"].int().takeIf { it > 0 }
                ?: metrics?.get("comment_count").int() ?: 0,
            views = o["view_count"].int().takeIf { it > 0 }
                ?: metrics?.get("view_count").int() ?: 0,
            date = o["publish_date"].str() ?: o["created_at"].str()?.take(10),
            aspect = ratio.coerceIn(0.55f, 1.8f),
            pawed = o["has_pawed"].bool() || metrics?.get("has_pawed").bool(),
            topics = parseTopics(o["links"].obj()),
            mentionUsers = linkUsers,
            mentionGathering = linkGathering,
        )
    }

    /** /api/today/feed 的 data.todays[]，以及 /api/today/explore 的 data.explore_items[] */
    fun feedPosts(root: JsonObject): List<TodayPost> {
        val data = root["data"].obj() ?: root
        val raw = data["todays"].arr()
            .ifEmpty { data["feed_items"].arr() }
            .ifEmpty { data["explore_items"].arr() }
        return raw.mapNotNull { it.obj() }.mapNotNull { post(it) }
    }

    /** /api/today/{id}：单条详情（带完整图片与话题）+ 官方「更多探索」 */
    fun detail(root: JsonObject): Pair<TodayPost?, List<TodayPost>> {
        val data = root["data"].obj() ?: root
        val one = data["today"].obj()?.let { post(it) }
        val more = data["explore_items"].arr().mapNotNull { it.obj() }.mapNotNull { post(it) }
        return one to more
    }

    /**
     * 个人时间线的游标：/api/today/users/{id} 用 data.next_before_today_id 翻页。
     * 返回 null 表示没有更多了。
     */
    fun timelineCursor(root: JsonObject): String? {
        val data = root["data"].obj() ?: root
        val cursor = data["next_before_today_id"].str() ?: root["next_before_today_id"].str()
        val hasMore = data["has_more"].bool() || root["has_more"].bool()
        return if (hasMore && !cursor.isNullOrBlank()) cursor else null
    }

    /* ---------------- 云端档案：足迹 / 名片夹 / 权益 ----------------
     * 这三个接口网页版自己也在用（/user/footprints、/cards、/users/me/benefits），
     * 字段名按网页 bundle 里模板实际读的键写，其余键位再兜一层。
     */

    /** /api/user/footprints 的 data：footprints 可能是数组，也可能是按天分组的对象 */
    fun footprints(root: JsonObject): Pair<List<Footprint>, Int> {
        val d = root["data"].obj() ?: root
        val raw = d["footprints"] ?: d["items"] ?: d["list"]
        val out = ArrayList<Footprint>()

        fun add(e: JsonObject, dayHint: String) {
            val u = e["user"].obj() ?: e
            val un = e["username"].str() ?: u["username"].str() ?: return
            val visited = e["visited_at"].str() ?: e["visitedAt"].str()
                ?: e["created_at"].str().orEmpty()
            // day 只认「日期」：服务端的 time 有时是 08:09 这种时刻，
            // 拿它当分组标题就会出现一条 08:09、一条 22:45 的怪分组
            val dayRaw = e["time"].str() ?: e["day"].str() ?: ""
            val day = when {
                dayRaw.length >= 10 && dayRaw[4] == '-' -> dayRaw.take(10)
                visited.length >= 10 -> visited.take(10)
                else -> dayHint
            }
            out.add(
                Footprint(
                    id = e["id"].str().orEmpty(),
                    userId = e["user_id"].str() ?: e["userId"].str()
                        ?: u["id"].str().orEmpty(),
                    username = un,
                    nickname = e["nickname"].str() ?: u["nickname"].str().orEmpty(),
                    avatar = (e["avatar_url"] ?: e["avatar"] ?: u["avatar_url"] ?: e["head_url"]).media(),
                    day = day,
                    visitedAt = visited,
                    visitCount = e["visit_count"].int().takeIf { it > 0 }
                        ?: e["visitCount"].int(),
                ),
            )
        }

        when (val el = raw) {
            is JsonArray -> el.forEach { it.obj()?.let { o -> add(o, "") } }
            is JsonObject -> el.forEach { (day, v) ->
                v.arr().forEach { it.obj()?.let { o -> add(o, day) } }
            }
            else -> {}
        }
        val total = d["total"].int().takeIf { it > 0 }
            ?: d["pagination"].obj()?.get("total").int()
            ?: out.size
        return out to total
    }

    /** /api/user/footprints/stats 的 data：{total, today, mostVisited[]} */
    fun footprintStats(root: JsonObject): FootprintStats {
        val d = root["data"].obj()?.get("data").obj() ?: root["data"].obj() ?: root
        val most = (d["mostVisited"] ?: d["most_visited"]).arr().mapNotNull { it.obj() }.mapNotNull { e ->
            val un = e["username"].str() ?: e["user"].obj()?.get("username").str()
            ?: return@mapNotNull null
            Footprint(
                userId = e["userId"].str() ?: e["user_id"].str().orEmpty(),
                username = un,
                nickname = e["nickname"].str().orEmpty(),
                avatar = avatarOf(e),
                visitCount = e["visitCount"].int().takeIf { it > 0 } ?: e["visit_count"].int(),
            )
        }
        return FootprintStats(
            total = d["total"].int(),
            today = d["today"].int(),
            most = most,
        )
    }

    /** /api/cards 的 data：{cards[], groups[], pagination} */
    fun cards(root: JsonObject): Pair<List<CardItem>, Int> {
        val d = root["data"].obj() ?: root
        val list = d["cards"].arr().mapNotNull { it.obj() }.mapNotNull { e ->
            val u = e["user"].obj() ?: e
            val un = u["username"].str() ?: return@mapNotNull null
            CardItem(
                id = e["id"].str().orEmpty(),
                userId = u["id"].str() ?: e["card_user_id"].str().orEmpty(),
                username = un,
                nickname = u["nickname"].str().orEmpty(),
                avatar = (u["avatar_url"] ?: u["avatar"] ?: u["head_url"]).media(),
                notes = e["notes"].str().orEmpty(),
                group = e["card_group"].str() ?: e["group"].str().orEmpty(),
            )
        }
        val total = d["pagination"].obj()?.get("total").int().takeIf { it > 0 }
            ?: d["total"].int()
            ?: list.size
        return list to total
    }

    /** /api/users/me/benefits 的 data.data.level：等级、经验、当前/下一级权益、升级任务 */
    fun benefits(root: JsonObject): Benefits? {
        val d = root["data"].obj() ?: root
        val inner = d["data"].obj() ?: d
        val lvl = inner["level"].obj() ?: inner
        if (lvl.isEmpty()) return null
        fun names(v: JsonElement?): List<String> = v.arr().mapNotNull { e ->
            e.str() ?: e.obj()?.let { o -> o["title"].str() ?: o["name"].str() ?: o["desc"].str() }
        }
        val tasksRaw = lvl["tasks"] ?: inner["tasks"]
        return Benefits(
            level = lvl["level"].int(),
            title = lvl["level_title"].str().orEmpty(),
            exp = lvl["exp"].int(),
            nextExp = lvl["next_level_exp"].int(),
            progress = lvl["progress"].dbl().toFloat().let { p ->
                if (p > 0.001f) p.coerceIn(0f, 1f)
                else {
                    val e = lvl["exp"].int()
                    val n = lvl["next_level_exp"].int()
                    if (n > 0) (e.toFloat() / n).coerceIn(0f, 1f) else 0f
                }
            },
            current = names(lvl["current_benefits"] ?: lvl["currentBenefits"]),
            next = names(lvl["next_benefits"] ?: inner["next_benefits"]),
            tasks = tasksRaw.arr().mapNotNull { it.obj() }.map { e ->
                BenefitTask(
                    key = e["key"].str().orEmpty(),
                    title = e["title"].str().orEmpty(),
                    desc = e["desc"].str().orEmpty(),
                    completed = e["completed"].bool(),
                    claimed = e["claimed"].bool(),
                )
            },
        )
    }

    /** links.topics[] → 话题圈 */
    private fun parseTopics(links: JsonObject?): List<Topic> =
        links?.get("topics").arr().mapNotNull { it.obj() }.mapNotNull { t ->
            val name = t["name"].str() ?: t["slug"].str() ?: return@mapNotNull null
            Topic(name, t["today_count"].int())
        }

    private fun aspectOf(o: JsonObject): Float {
        val firstImg = o["images"].arr().firstOrNull()?.obj()
            ?: o["image"].obj()
        val ratio = firstImg?.get("aspect_ratio").str()?.toFloatOrNull()
            ?: run {
                val w = firstImg?.get("width").int() ?: 0
                val h = firstImg?.get("height").int() ?: 0
                if (w > 0 && h > 0) w.toFloat() / h else null
            }
            ?: 1f
        return ratio.coerceIn(0.55f, 1.8f)
    }

    /** 开放平台的单条 Today / feed 条目（图片地址需要「图片返回」能力，未获批时为空） */
    fun proxyPostsOne(o: JsonObject): TodayPost? {
        val id = (o["today_id"] ?: o["id"])?.str() ?: return null
        val author = o["author"].obj() ?: o["user"].obj()
        val metrics = o["metrics"].obj()
        val links = o["links"].obj()
        val linkTopics = links?.get("topics").arr().mapNotNull { it.obj() }.map { e ->
            MentionTopic(
                name = e["name"].str().orEmpty(),
                slug = e["slug"].str().orEmpty(),
                count = e["today_count"].int(),
            )
        }.filter { it.name.isNotBlank() }
        val linkUsers = links?.get("users").arr().mapNotNull { it.obj() }.mapNotNull { e ->
            val un = e["username"].str() ?: return@mapNotNull null
            MentionUser(
                id = e["id"].str().orEmpty(),
                username = un,
                name = e["nickname"].str() ?: e["display_name"].str() ?: un,
                avatar = avatarOf(e),
            )
        }
        val linkGathering = links?.get("gathering").obj()?.let { e ->
            MentionGathering(
                id = e["id"].str().orEmpty(),
                title = e["title"].str() ?: e["name"].str().orEmpty(),
                date = e["event_date"].str(),
                city = e["location_city"].str(),
            )
        }

        return TodayPost(
            id = id,
            text = o["caption"].str() ?: "",
            images = o["images"].arr().mapNotNull { img ->
                img.obj()?.let { it["url"].str() ?: it["src"].str() }
            },
            user = author?.let { profile(it) } ?: Profile(),
            likes = o["paw_count"].int().takeIf { it > 0 } ?: metrics?.get("paw_count").int() ?: 0,
            comments = o["comment_count"].int().takeIf { it > 0 }
                ?: metrics?.get("comment_count").int() ?: 0,
            views = o["view_count"].int().takeIf { it > 0 }
                ?: metrics?.get("view_count").int() ?: 0,
            date = o["publish_date"].str() ?: o["created_at"].str()?.take(10),
            aspect = aspectOf(o),
            pawed = o["has_pawed"].bool() || metrics?.get("has_pawed").bool(),
            topics = parseTopics(o["links"].obj()),
            mentionUsers = linkUsers,
            mentionGathering = linkGathering,
        )
    }

    /** 开放平台 Today 列表（feed_items / explore_items / todays） */
    fun proxyPosts(data: JsonObject): List<TodayPost> {
        val raw = data["feed_items"].arr()
            .ifEmpty { data["explore_items"].arr() }
            .ifEmpty { data["todays"].arr() }
        return raw.mapNotNull { it.obj() }.mapNotNull { proxyPostsOne(it) }
    }

    /** 开放平台搜索返回的 users[] */
    fun proxySearch(root: JsonObject): Pair<List<Profile>, String?> {
        val users = root["users"].arr()
            .ifEmpty { (root["data"].obj() ?: root)["users"].arr() }
            .mapNotNull { it.obj() }.map { profile(it) }
        val cursor = root["next_cursor"].str()
            ?: (root["data"].obj() ?: root)["next_cursor"].str()
        return users to cursor
    }
}
