package com.lira.furchannel.data

import kotlinx.serialization.json.JsonObject

/**
 * 「社交」扩展的数据模型：通知中心 + 扩列。
 *
 * 两套接口都是从网页版 bundle 里逐字核对出来的（不是猜的）：
 *   GET  /api/notifications?page=&limit=&unread_only=
 *   PUT  /api/notifications/{id}/read
 *   PUT  /api/notifications/read-all
 *   GET  /api/users/me/contact-request-records?limit=
 *   POST /api/users/{username}/contact-request          → 成功即互换 QQ，回 data.qq
 *   POST /api/users/contact-requests/{request_uuid}/approve
 *   POST /api/users/contact-requests/{request_uuid}/reject
 */

data class Notice(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    /** 服务端 type，用于图标与分类标签 */
    val type: String = "",
    val isRead: Boolean = false,
    val createdAt: String = "",
    /** 点进去要打开的 Today（只有 today_* 类通知带） */
    val todayUuid: String = "",
    /** 关系类通知里的请求人头像 */
    val actorAvatar: String? = null,
) {
    /** 类型标签，照抄网页版的映射 */
    val typeLabel: String
        get() = when {
            type == "contact_feedback" -> "扩列反馈"
            type == "contact_request_risk_alert" -> "扩列提醒"
            type.startsWith("today_") -> "Today"
            type == "like_summary" -> "获赞"
            type == "visit_summary" -> "来访"
            type == "collection_summary" -> "收藏"
            type == "system_notice" -> "系统"
            type == "relationship_request" -> "关注"
            type == "contact_request" -> "扩列"
            type.startsWith("contact_request_") -> "扩列"
            else -> "通知"
        }
}

data class NoticePage(
    val items: List<Notice> = emptyList(),
    val unread: Int = 0,
    val hasMore: Boolean = false,
    val categories: List<String> = emptyList(),
)

/** 一条扩列申请记录（我收到的） */
data class ContactRecord(
    val uuid: String = "",
    val username: String = "",
    val nickname: String = "",
    val avatar: String? = null,
    val qq: String = "",
    /** pending / approved / rejected … */
    val status: String = "",
    val requestedAt: String = "",
    val canApprove: Boolean = false,
    val canReject: Boolean = false,
    val flags: List<String> = emptyList(),
) {
    val displayName: String get() = nickname.ifBlank { username.ifBlank { "扩列用户" } }

    val statusLabel: String
        get() = when {
            status == "pending" -> "待你同意"
            status == "approved" -> if (qq.isNotBlank()) "已同意" else "已同意"
            status == "rejected" -> "已拒绝"
            qq.isNotBlank() -> "已同意"
            else -> status.ifBlank { "待处理" }
        }
}

/** 主动扩列的结果：成功时 qq 一定有值（官方就是拿到 QQ 才算扩上） */
data class ContactResult(
    val qq: String = "",
    val message: String = "",
    val canRequest: Boolean = true,
)

object SocialParser {

    private fun summary(node: JsonObject): JsonObject =
        node["summary_data"].obj() ?: node["content"].obj() ?: JsonObject(emptyMap())

    fun notice(e: JsonObject): Notice {
        val s = summary(e)
        val actor = s["requester_avatar"].str()
            ?: s["actor_avatar"].str()
            ?: s["avatar_url"].str() ?: s["avatar"].str()
        return Notice(
            id = e["id"].str() ?: e["notification_id"].str() ?: "",
            title = e["title"].str() ?: "",
            body = e["content"].str().orEmpty().takeIf { !it.trimStart().startsWith("{") }
                ?: s["message"].str() ?: "",
            type = e["type"].str() ?: "",
            isRead = e["is_read"].bool(),
            createdAt = e["created_at"].str() ?: e["createdAt"].str() ?: "",
            todayUuid = s["today_uuid"].str() ?: s["today_id"].str() ?: "",
            actorAvatar = actor,
        )
    }

    fun noticePage(root: JsonObject): NoticePage {
        val list = root["notifications"].arr().mapNotNull { it.obj() }.map { notice(it) }
        val pg = root["pagination"].obj()
        return NoticePage(
            items = list,
            unread = root["unread_count"].int(),
            hasMore = pg?.get("has_more").bool() == true,
            categories = root["categories"].arr().mapNotNull { it.str() },
        )
    }

    fun contactRecords(root: JsonObject): List<ContactRecord> {
        val list = root["data"].obj()?.get("records").arr()
            .ifEmpty { root["records"].arr() }
        return list.mapNotNull { it.obj() }.map { e ->
            val r = e["requester"].obj()
            ContactRecord(
                uuid = e["request_uuid"].str() ?: e["uuid"].str() ?: e["id"].str() ?: "",
                username = r?.get("username").str() ?: e["username"].str() ?: "",
                nickname = r?.get("nickname").str() ?: e["nickname"].str() ?: "",
                avatar = r?.get("avatar_url").str() ?: e["avatar_url"].str(),
                qq = r?.get("qq").str() ?: e["qq"].str() ?: "",
                status = e["request_status"].str() ?: e["status"].str() ?: "",
                requestedAt = e["requested_at"].str() ?: e["created_at"].str() ?: "",
                canApprove = e["actions"].obj()?.get("can_approve").bool() == true,
                canReject = e["actions"].obj()?.get("can_reject").bool() == true,
                flags = e["requester_profile_flags"].arr()
                    .mapNotNull { f -> f.obj()?.get("title").str() ?: f.str() },
            )
        }
    }

    fun contactResult(root: JsonObject): ContactResult {
        val d = root["data"].obj() ?: root
        val req = d["contact_request"].obj()
        val qq = d["qq"].str().orEmpty()
        return ContactResult(
            qq = qq,
            message = req?.get("message").str()
                ?: root["message"].str()
                ?: if (qq.isNotBlank()) "已互换联系方式" else "",
            canRequest = req?.get("can_request").bool() != false,
        )
    }
}
