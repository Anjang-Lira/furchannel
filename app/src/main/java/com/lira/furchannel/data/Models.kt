package com.lira.furchannel.data

import kotlinx.serialization.json.*

/** 宽松取值工具：API 的字段类型不稳定（同一字段时而字符串时而数字），全部走这里。 */
fun JsonElement?.str(): String? {
    val p = this as? JsonPrimitive ?: return null
    val s = p.content
    return s.takeIf { it.isNotBlank() && it != "null" && it != "None" }
}

fun JsonElement?.int(): Int = str()?.toDoubleOrNull()?.toInt() ?: 0

fun JsonElement?.bool(): Boolean {
    val p = this as? JsonPrimitive ?: return false
    p.booleanOrNull?.let { return it }
    return str()?.lowercase() in setOf("true", "1", "yes")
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
)

object Parser {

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
            avatar = e["avatar_url"].str(),
            banner = e["page_banner"].str()
                ?: e["showcase_landscape"].str()
                ?: e["showcase_portrait"].str(),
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

    /** /api/today/feed 的 data.todays[]，以及 /api/today/explore 的 data.explore_items[] */
    fun feedPosts(root: JsonObject): List<TodayPost> {
        val data = root["data"].obj() ?: root
        val raw = data["todays"].arr()
            .ifEmpty { data["feed_items"].arr() }
            .ifEmpty { data["explore_items"].arr() }
        return raw.mapNotNull { it.obj() }.mapNotNull lit@{ o ->
            val id = o["id"].str() ?: o["today_id"].str() ?: return@lit null
            val text = o["caption"].str()
                ?: o["content"].obj()?.get("text").str()
                ?: o["content"].obj()?.get("body").str()
                ?: ""
            val imgs = o["image_urls"].strList().ifEmpty { o["images"].strList() }
            if (text.isBlank() && imgs.isEmpty()) return@lit null
            val u = o["user"].obj() ?: o["author"].obj()
            val metrics = o["metrics"].obj()
            val firstImg = o["images"].arr().firstOrNull()?.obj()
            val ratio = firstImg?.get("aspect_ratio").str()?.toFloatOrNull()
                ?: run {
                    val w = firstImg?.get("width").int() ?: 0
                    val hh = firstImg?.get("height").int() ?: 0
                    if (w > 0 && hh > 0) w.toFloat() / hh else null
                }
                ?: 1f
            TodayPost(
                id = id,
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
            )
        }
    }
}
