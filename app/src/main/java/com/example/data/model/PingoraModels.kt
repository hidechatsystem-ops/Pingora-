package com.example.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class PrivacyOption(val apiValue: String, val label: String) {
    EVERYONE("everyone", "Everyone"),
    CONTACTS("contacts", "My Contacts"),
    NOBODY("nobody", "Nobody");

    companion object {
        fun fromApi(value: String?): PrivacyOption =
            entries.firstOrNull { it.apiValue == value } ?: EVERYONE
    }
}

enum class AvailabilityStatus(val apiValue: String, val label: String) {
    AVAILABLE("available", "Available"),
    BUSY("busy", "Busy"),
    AWAY("away", "Away"),
    DND("dnd", "Do Not Disturb");

    companion object {
        fun fromApi(value: String?): AvailabilityStatus =
            entries.firstOrNull { it.apiValue == value } ?: AVAILABLE
    }
}

enum class ThemeMode(val key: String, val label: String) {
    DARK("dark", "Dark Mode"),
    LIGHT("light", "Light Mode"),
    SYSTEM("system", "System Default");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

@Serializable
data class UserProfile(
    val id: String,
    @SerialName("user_code") val userCode: String = "",
    @SerialName("display_name") val displayName: String = "Pingora User",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val bio: String = "Hey there! I am using PINGORA.",
    @SerialName("is_verified") val isVerified: Boolean = false,
    val availability: String = "available",
    @SerialName("privacy_last_seen") val privacyLastSeen: String = "everyone",
    @SerialName("privacy_online") val privacyOnline: String = "everyone",
    @SerialName("privacy_photo") val privacyPhoto: String = "everyone",
    @SerialName("privacy_status") val privacyStatus: String = "contacts",
    @SerialName("read_receipts_enabled") val readReceiptsEnabled: Boolean = true,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class UserPresence(
    @SerialName("user_id") val userId: String,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class Conversation(
    val id: String,
    @SerialName("is_group") val isGroup: Boolean = false,
    @SerialName("last_message_preview") val lastMessagePreview: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
    @SerialName("last_message_sender_id") val lastMessageSenderId: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class ConversationMember(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("joined_at") val joinedAt: String = "",
    @SerialName("last_read_at") val lastReadAt: String? = null,
    val muted: Boolean = false
)

@Serializable
data class ChatMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val type: String = "text", // text, image, video, document, voice, status_reply, system
    val content: String = "",
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("media_name") val mediaName: String? = null,
    @SerialName("media_size") val mediaSize: Long = 0L,
    @SerialName("audio_duration_sec") val audioDurationSec: Int = 0,
    @SerialName("waveform_json") val waveformJson: String = "[]",
    @SerialName("reply_to_id") val replyToId: String? = null,
    @SerialName("reply_preview") val replyPreview: String? = null,
    @SerialName("forwarded_from_id") val forwardedFromId: String? = null,
    @SerialName("is_forwarded") val isForwarded: Boolean = false,
    @SerialName("reactions_json") val reactionsJson: String = "{}",
    @SerialName("deleted_for_everyone") val deletedForEveryone: Boolean = false,
    @SerialName("deleted_for_user_ids") val deletedForUserIds: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("edited_at") val editedAt: String? = null
)

@Serializable
data class MessageReceipt(
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
    val status: String = "sent", // sent, delivered, seen
    @SerialName("delivered_at") val deliveredAt: String? = null,
    @SerialName("seen_at") val seenAt: String? = null
)

@Serializable
data class TypingStatus(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("is_typing") val isTyping: Boolean = false,
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class Friendship(
    val id: String,
    @SerialName("user_a") val userA: String,
    @SerialName("user_b") val userB: String,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class FriendRequest(
    val id: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("receiver_id") val receiverId: String,
    val status: String = "pending",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class UserStatus(
    val id: String,
    @SerialName("user_id") val userId: String,
    val type: String = "image", // image, video, text
    @SerialName("media_url") val mediaUrl: String? = null,
    @SerialName("text_content") val textContent: String = "",
    val caption: String = "",
    @SerialName("background_color") val backgroundColor: String = "#6C2BD9",
    val privacy: String = "contacts",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("expires_at") val expiresAt: String = ""
)

@Serializable
data class StatusView(
    @SerialName("status_id") val statusId: String,
    @SerialName("viewer_id") val viewerId: String,
    @SerialName("reaction_emoji") val reactionEmoji: String? = null,
    @SerialName("viewed_at") val viewedAt: String = ""
)

@Serializable
data class AppNotification(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("actor_id") val actorId: String? = null,
    val type: String, // message, friend_request, incoming_call, missed_call, status_reply, message_reaction
    val title: String,
    val body: String,
    @SerialName("reference_id") val referenceId: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class CallRecord(
    val id: String,
    @SerialName("caller_id") val callerId: String,
    @SerialName("callee_id") val calleeId: String,
    @SerialName("call_type") val callType: String = "voice", // voice, video
    val status: String = "ringing", // ringing, connected, ended, missed, rejected
    @SerialName("started_at") val startedAt: String = "",
    @SerialName("ended_at") val endedAt: String? = null,
    @SerialName("duration_sec") val durationSec: Int = 0
)

@Serializable
data class CallSignal(
    val id: String,
    @SerialName("call_id") val callId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("receiver_id") val receiverId: String,
    @SerialName("signal_type") val signalType: String, // offer, answer, ice, hangup, reject, ringing
    val payload: String = "{}",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class BlockedUser(
    val id: String = "",
    @SerialName("blocker_id") val blockerId: String,
    @SerialName("blocked_id") val blockedId: String,
    val reason: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class UserReport(
    val id: String = "",
    @SerialName("reporter_id") val reporterId: String,
    @SerialName("reported_user_id") val reportedUserId: String,
    val reason: String = "abusive_behavior",
    val details: String = "",
    val status: String = "pending",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class DeviceToken(
    val id: String = "",
    @SerialName("user_id") val userId: String,
    val token: String,
    val platform: String = "android",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class IceServerConfig(
    val urls: List<String> = emptyList(),
    val username: String? = null,
    val credential: String? = null
)

@Serializable
data class TurnCredentialsResponse(
    val iceServers: List<IceServerConfig> = emptyList(),
    val ttl: Int = 600
)

// Rich UI aggregated models
data class ConversationSummary(
    val conversation: Conversation,
    val peerProfile: UserProfile,
    val peerPresence: UserPresence?,
    val isPeerFriend: Boolean,
    val isPeerTyping: Boolean,
    val unreadCount: Int,
    val lastMessageReceiptStatus: String? // sent, delivered, seen
)

data class StatusFeedGroup(
    val owner: UserProfile,
    val ownerPresence: UserPresence?,
    val isOwnerFriend: Boolean,
    val statuses: List<UserStatus>,
    val totalViews: Int,
    val hasUnviewed: Boolean
)

data class FriendRequestWithProfile(
    val request: FriendRequest,
    val profile: UserProfile
)

data class CallHistoryItem(
    val record: CallRecord,
    val peerProfile: UserProfile,
    val isOutgoing: Boolean
)

data class StatusViewerEntry(
    val view: StatusView,
    val viewerProfile: UserProfile
)
