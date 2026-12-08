package com.example.data.repository

import com.example.data.SupabaseClient
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.PrivacyOption
import com.example.data.model.StatusFeedGroup
import com.example.data.model.StatusView
import com.example.data.model.StatusViewerEntry
import com.example.data.model.UserStatus
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class StatusRepository(
    private val client: SupabaseClient,
    private val authRepo: AuthAndProfileRepository,
    private val friendsRepo: FriendsAndSafetyRepository,
    private val chatRepo: ChatRepository
) {
    private val json get() = client.json

    suspend fun loadStatusFeed(): Pair<StatusFeedGroup?, List<StatusFeedGroup>> {
        val session = client.ensureValidToken()
        val myId = session.userId
        val nowIso = nowIsoUtc()

        val raw = client.restGet(
            "statuses",
            "expires_at=gt.${client.encode(nowIso)}&order=created_at.asc"
        )
        val allStatuses = json.decodeFromString<List<UserStatus>>(raw)
        if (allStatuses.isEmpty()) return null to emptyList()

        val statusIds = allStatuses.map { it.id }
        val inClause = statusIds.joinToString(",") { client.encode(it) }
        val viewsRaw = client.restGet("status_views", "status_id=in.($inClause)")
        val views = json.decodeFromString<List<StatusView>>(viewsRaw)
        val viewsByStatus = views.groupBy { it.statusId }

        val ownerIds = allStatuses.map { it.userId }.distinct()
        val profiles = authRepo.getProfilesByIds(ownerIds)
        val presences = authRepo.getPresencesByIds(ownerIds)
        val friendIds = runCatching { friendsRepo.getFriends().map { it.profile.id }.toSet() }
            .getOrDefault(emptySet())

        val grouped = allStatuses.groupBy { it.userId }.mapNotNull { (ownerId, list) ->
            val owner = profiles[ownerId] ?: return@mapNotNull null
            val totalViews = list.sumOf { st ->
                viewsByStatus[st.id]?.count { it.viewerId != ownerId } ?: 0
            }
            val hasUnviewed = list.any { st ->
                viewsByStatus[st.id]?.none { it.viewerId == myId } ?: true
            }
            StatusFeedGroup(
                owner = owner,
                ownerPresence = presences[ownerId],
                isOwnerFriend = friendIds.contains(ownerId),
                statuses = list,
                totalViews = totalViews,
                hasUnviewed = hasUnviewed
            )
        }

        val mine = grouped.firstOrNull { it.owner.id == myId }
        val others = grouped.filter { it.owner.id != myId }
            .sortedByDescending { group ->
                TimeAndPrivacyUtils.parseIsoTimestampMs(group.statuses.lastOrNull()?.createdAt)
            }
        return mine to others
    }

    suspend fun createTextStatus(
        text: String,
        backgroundColorHex: String,
        privacy: PrivacyOption
    ): UserStatus {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("user_id", session.userId)
            put("type", "text")
            put("text_content", text.trim())
            put("background_color", backgroundColorHex)
            put("privacy", privacy.apiValue)
        }.toString()
        val raw = client.restPost("statuses", payload)
        return json.decodeFromString<List<UserStatus>>(raw).first()
    }

    suspend fun createMediaStatus(
        type: String, // image or video
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        caption: String,
        privacy: PrivacyOption
    ): UserStatus {
        val session = client.ensureValidToken()
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val path = "${session.userId}/${System.currentTimeMillis()}_$safeName"
        val publicUrl = client.uploadStorageObject("statuses", path, bytes, mimeType)

        val payload = buildJsonObject {
            put("user_id", session.userId)
            put("type", type)
            put("media_url", publicUrl)
            put("caption", caption.trim())
            put("privacy", privacy.apiValue)
        }.toString()
        val raw = client.restPost("statuses", payload)
        return json.decodeFromString<List<UserStatus>>(raw).first()
    }

    suspend fun markStatusViewed(statusId: String) {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("status_id", statusId)
            put("viewer_id", session.userId)
            put("viewed_at", nowIsoUtc())
        }.toString()
        runCatching {
            client.restPost("status_views", payload, upsert = true, onConflict = "status_id,viewer_id")
        }
    }

    suspend fun reactToStatus(status: UserStatus, emoji: String, myDisplayName: String) {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("status_id", status.id)
            put("viewer_id", session.userId)
            put("reaction_emoji", emoji)
            put("viewed_at", nowIsoUtc())
        }.toString()
        client.restPost("status_views", payload, upsert = true, onConflict = "status_id,viewer_id")

        if (status.userId != session.userId) {
            val notif = buildJsonObject {
                put("user_id", status.userId)
                put("actor_id", session.userId)
                put("type", "status_reply")
                put("title", "Status Reaction")
                put("body", "$myDisplayName reacted $emoji to your status")
                put("reference_id", status.id)
            }.toString()
            runCatching { client.restPost("notifications", notif) }
        }
    }

    suspend fun replyToStatus(status: UserStatus, replyText: String, myDisplayName: String) {
        val session = client.ensureValidToken()
        val convId = chatRepo.getOrCreateDirectConversation(status.userId)
        val statusLabel = when (status.type) {
            "text" -> "Status: \"${status.textContent.take(40)}\""
            "video" -> "Video status"
            else -> "Photo status"
        }
        val payload = buildJsonObject {
            put("conversation_id", convId)
            put("sender_id", session.userId)
            put("type", "status_reply")
            put("content", replyText.trim())
            put("reply_preview", statusLabel)
            status.mediaUrl?.let { put("media_url", it) }
        }.toString()
        client.restPost("messages", payload)

        val notif = buildJsonObject {
            put("user_id", status.userId)
            put("actor_id", session.userId)
            put("type", "status_reply")
            put("title", "Status Reply")
            put("body", "$myDisplayName replied: ${replyText.trim().take(70)}")
            put("reference_id", convId)
        }.toString()
        runCatching { client.restPost("notifications", notif) }
    }

    suspend fun getStatusViewers(statusId: String): List<StatusViewerEntry> {
        val session = client.ensureValidToken()
        val raw = client.restGet(
            "status_views",
            "status_id=eq.${client.encode(statusId)}&viewer_id=neq.${client.encode(session.userId)}&order=viewed_at.desc"
        )
        val views = json.decodeFromString<List<StatusView>>(raw)
        val profiles = authRepo.getProfilesByIds(views.map { it.viewerId })
        return views.mapNotNull { view ->
            profiles[view.viewerId]?.let { StatusViewerEntry(view, it) }
        }
    }

    suspend fun deleteStatus(statusId: String) {
        client.restDelete("statuses", "id=eq.${client.encode(statusId)}")
    }

    private fun nowIsoUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
