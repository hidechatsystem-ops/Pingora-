package com.example.data.repository

import com.example.data.SupabaseClient
import com.example.data.SupabaseRealtimeClient
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.ConversationSummary
import com.example.data.model.MessageReceipt
import com.example.data.model.TypingStatus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ChatRepository(
    private val client: SupabaseClient,
    private val realtimeClient: SupabaseRealtimeClient,
    private val authRepo: AuthAndProfileRepository,
    private val friendsRepo: FriendsAndSafetyRepository
) {
    private val json get() = client.json

    suspend fun getOrCreateDirectConversation(peerUserId: String): String {
        val payload = buildJsonObject {
            put("other_user_id", peerUserId)
        }.toString()
        val raw = client.rpc("create_direct_conversation", payload)
        return raw.trim().trim('"')
    }

    suspend fun loadConversations(): List<ConversationSummary> {
        val session = client.ensureValidToken()
        val myId = session.userId

        val myMembershipsRaw = client.restGet(
            "conversation_members",
            "user_id=eq.${client.encode(myId)}"
        )
        val myMemberships = json.decodeFromString<List<ConversationMember>>(myMembershipsRaw)
        if (myMemberships.isEmpty()) return emptyList()

        val convIds = myMemberships.map { it.conversationId }.distinct()
        val inConvClause = convIds.joinToString(",") { client.encode(it) }

        val convsRaw = client.restGet(
            "conversations",
            "id=in.($inConvClause)&order=last_message_at.desc.nullslast"
        )
        val conversations = json.decodeFromString<List<Conversation>>(convsRaw)

        val allMembersRaw = client.restGet(
            "conversation_members",
            "conversation_id=in.($inConvClause)"
        )
        val allMembers = json.decodeFromString<List<ConversationMember>>(allMembersRaw)

        val peerByConvId = mutableMapOf<String, String>()
        allMembers.forEach { member ->
            if (member.userId != myId) {
                peerByConvId[member.conversationId] = member.userId
            }
        }

        val peerIds = peerByConvId.values.distinct()
        val profiles = authRepo.getProfilesByIds(peerIds)
        val presences = authRepo.getPresencesByIds(peerIds)
        val friendIds = runCatching { friendsRepo.getFriends().map { it.profile.id }.toSet() }
            .getOrDefault(emptySet())

        val typingRaw = client.restGet(
            "typing_status",
            "conversation_id=in.($inConvClause)&is_typing=eq.true"
        )
        val typingList = json.decodeFromString<List<TypingStatus>>(typingRaw)
        val nowMs = System.currentTimeMillis()
        val typingByConv = typingList
            .filter { it.userId != myId && (nowMs - TimeAndPrivacyUtils.parseIsoTimestampMs(it.updatedAt)) < 12_000L }
            .associateBy { it.conversationId }

        // Fetch recent messages in these conversations to compute unread count & last receipt
        val recentMessagesRaw = client.restGet(
            "messages",
            "conversation_id=in.($inConvClause)&order=created_at.desc&limit=150"
        )
        val recentMessages = json.decodeFromString<List<ChatMessage>>(recentMessagesRaw)
        val msgIds = recentMessages.map { it.id }
        val receiptsByMsg = if (msgIds.isNotEmpty()) {
            val inMsg = msgIds.take(100).joinToString(",") { client.encode(it) }
            val rRaw = client.restGet("message_receipts", "message_id=in.($inMsg)")
            json.decodeFromString<List<MessageReceipt>>(rRaw).groupBy { it.messageId }
        } else {
            emptyMap()
        }

        val myMembershipMap = myMemberships.associateBy { it.conversationId }

        return conversations.mapNotNull { conv ->
            val peerId = peerByConvId[conv.id] ?: return@mapNotNull null
            val peerProfile = profiles[peerId] ?: return@mapNotNull null
            val convMsgs = recentMessages.filter { it.conversationId == conv.id }
            val myLastReadMs = TimeAndPrivacyUtils.parseIsoTimestampMs(myMembershipMap[conv.id]?.lastReadAt)
            val unread = convMsgs.count { msg ->
                msg.senderId != myId && TimeAndPrivacyUtils.parseIsoTimestampMs(msg.createdAt) > myLastReadMs
            }

            val lastSentByMe = convMsgs.firstOrNull { it.senderId == myId && it.id == convMsgs.firstOrNull()?.id }
            val lastReceiptStatus = if (lastSentByMe != null) {
                val peerReceipt = receiptsByMsg[lastSentByMe.id]?.firstOrNull { it.userId == peerId }
                peerReceipt?.status ?: "sent"
            } else null

            ConversationSummary(
                conversation = conv,
                peerProfile = peerProfile,
                peerPresence = presences[peerId],
                isPeerFriend = friendIds.contains(peerId),
                isPeerTyping = typingByConv.containsKey(conv.id),
                unreadCount = unread,
                lastMessageReceiptStatus = lastReceiptStatus
            )
        }
    }

    suspend fun loadMessages(conversationId: String): Pair<List<ChatMessage>, Map<String, MessageReceipt>> {
        val raw = client.restGet(
            "messages",
            "conversation_id=eq.${client.encode(conversationId)}&order=created_at.asc&limit=200"
        )
        val messages = json.decodeFromString<List<ChatMessage>>(raw)
        if (messages.isEmpty()) return emptyList<ChatMessage>() to emptyMap()

        val session = client.ensureValidToken()
        val myId = session.userId
        val msgIds = messages.map { it.id }
        val inClause = msgIds.takeLast(120).joinToString(",") { client.encode(it) }
        val receiptsRaw = client.restGet("message_receipts", "message_id=in.($inClause)")
        val allReceipts = json.decodeFromString<List<MessageReceipt>>(receiptsRaw)

        // Map peer's receipt for outgoing messages
        val peerReceipts = allReceipts
            .filter { it.userId != myId }
            .associateBy { it.messageId }

        return messages to peerReceipts
    }

    suspend fun sendTextMessage(
        conversationId: String,
        peerUserId: String,
        senderName: String,
        text: String,
        replyTo: ChatMessage? = null,
        isForwarded: Boolean = false
    ): ChatMessage {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("conversation_id", conversationId)
            put("sender_id", session.userId)
            put("type", "text")
            put("content", text)
            if (replyTo != null) {
                put("reply_to_id", replyTo.id)
                put("reply_preview", buildReplyPreview(replyTo))
            }
            put("is_forwarded", isForwarded)
        }.toString()
        val raw = client.restPost("messages", payload)
        val created = json.decodeFromString<List<ChatMessage>>(raw).first()
        createInitialReceiptAndNotify(created, peerUserId, senderName, text.take(80))
        setTyping(conversationId, false)
        return created
    }

    suspend fun sendMediaMessage(
        conversationId: String,
        peerUserId: String,
        senderName: String,
        type: String, // image, video, document, voice
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        caption: String = "",
        audioDurationSec: Int = 0,
        waveform: List<Float> = emptyList(),
        replyTo: ChatMessage? = null
    ): ChatMessage {
        val session = client.ensureValidToken()
        val bucket = if (type == "voice") "voice-messages" else "chat-media"
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val path = "$conversationId/${System.currentTimeMillis()}_$safeName"
        val publicUrl = client.uploadStorageObject(bucket, path, bytes, mimeType)

        val payload = buildJsonObject {
            put("conversation_id", conversationId)
            put("sender_id", session.userId)
            put("type", type)
            put("content", caption)
            put("media_url", publicUrl)
            put("media_name", fileName)
            put("media_size", bytes.size.toLong())
            put("audio_duration_sec", audioDurationSec)
            put("waveform_json", TimeAndPrivacyUtils.encodeWaveform(waveform))
            if (replyTo != null) {
                put("reply_to_id", replyTo.id)
                put("reply_preview", buildReplyPreview(replyTo))
            }
        }.toString()
        val raw = client.restPost("messages", payload)
        val created = json.decodeFromString<List<ChatMessage>>(raw).first()
        val notifPreview = when (type) {
            "voice" -> "Sent a voice message (${TimeAndPrivacyUtils.formatDuration(audioDurationSec)})"
            "image" -> "Sent a photo"
            "video" -> "Sent a video"
            else -> "Sent $fileName"
        }
        createInitialReceiptAndNotify(created, peerUserId, senderName, notifPreview)
        return created
    }

    suspend fun forwardMessage(
        source: ChatMessage,
        targetConversationId: String,
        targetPeerId: String,
        senderName: String
    ): ChatMessage {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("conversation_id", targetConversationId)
            put("sender_id", session.userId)
            put("type", source.type)
            put("content", source.content)
            source.mediaUrl?.let { put("media_url", it) }
            source.mediaName?.let { put("media_name", it) }
            put("media_size", source.mediaSize)
            put("audio_duration_sec", source.audioDurationSec)
            put("waveform_json", source.waveformJson)
            put("forwarded_from_id", source.id)
            put("is_forwarded", true)
        }.toString()
        val raw = client.restPost("messages", payload)
        val created = json.decodeFromString<List<ChatMessage>>(raw).first()
        createInitialReceiptAndNotify(created, targetPeerId, senderName, source.content.ifBlank { "Forwarded media" })
        return created
    }

    suspend fun toggleReaction(message: ChatMessage, emoji: String, peerUserId: String, myName: String) {
        val session = client.ensureValidToken()
        val myId = session.userId
        val current = TimeAndPrivacyUtils.parseReactions(message.reactionsJson)
        val wasAdded = !(current[emoji]?.contains(myId) == true)

        val rpcBody = buildJsonObject {
            put("msg_id", message.id)
            put("emoji", emoji)
        }.toString()
        client.rpc("toggle_message_reaction", rpcBody)

        if (wasAdded && message.senderId != myId) {
            val notif = buildJsonObject {
                put("user_id", peerUserId)
                put("actor_id", myId)
                put("type", "message_reaction")
                put("title", "New Reaction")
                put("body", "$myName reacted $emoji to your message")
                put("reference_id", message.conversationId)
            }.toString()
            runCatching { client.restPost("notifications", notif) }
        }
    }

    suspend fun deleteMessageForEveryone(messageId: String) {
        val body = buildJsonObject {
            put("deleted_for_everyone", true)
            put("content", "")
        }.toString()
        client.restPatch("messages", "id=eq.${client.encode(messageId)}", body)
    }

    suspend fun deleteMessageForMe(message: ChatMessage) {
        val rpcBody = buildJsonObject {
            put("msg_id", message.id)
        }.toString()
        client.rpc("delete_message_for_me", rpcBody)
    }

    suspend fun markConversationRead(
        conversationId: String,
        messagesFromPeer: List<ChatMessage>,
        myReadReceiptsEnabled: Boolean
    ) {
        val session = client.ensureValidToken()
        val now = nowIsoUtc()
        // Update member last_read_at
        val memberPatch = buildJsonObject { put("last_read_at", now) }.toString()
        runCatching {
            client.restPatch(
                "conversation_members",
                "conversation_id=eq.${client.encode(conversationId)}&user_id=eq.${client.encode(session.userId)}",
                memberPatch
            )
        }
        if (messagesFromPeer.isEmpty()) return

        val receiptStatus = if (myReadReceiptsEnabled) "seen" else "delivered"
        val receiptsArray = JsonArray(
            messagesFromPeer.takeLast(50).map { msg ->
                buildJsonObject {
                    put("message_id", msg.id)
                    put("user_id", session.userId)
                    put("status", receiptStatus)
                    put("delivered_at", now)
                    if (myReadReceiptsEnabled) put("seen_at", now)
                }
            }
        ).toString()

        runCatching {
            client.restPost(
                "message_receipts",
                receiptsArray,
                upsert = true,
                onConflict = "message_id,user_id"
            )
        }
    }

    suspend fun setTyping(conversationId: String, isTyping: Boolean) {
        val session = client.ensureValidToken()
        val now = nowIsoUtc()
        val payload = buildJsonObject {
            put("conversation_id", conversationId)
            put("user_id", session.userId)
            put("is_typing", isTyping)
            put("updated_at", now)
        }.toString()
        runCatching {
            client.restPost("typing_status", payload, upsert = true, onConflict = "conversation_id,user_id")
        }
        val broadcastPayload = buildJsonObject {
            put("conversation_id", conversationId)
            put("user_id", session.userId)
            put("is_typing", isTyping)
        }.toString()
        realtimeClient.joinBroadcastTopic("realtime:typing_$conversationId")
        realtimeClient.sendBroadcast("realtime:typing_$conversationId", "typing", broadcastPayload)
    }

    private suspend fun createInitialReceiptAndNotify(
        message: ChatMessage,
        peerUserId: String,
        senderName: String,
        preview: String
    ) {
        val receipt = buildJsonObject {
            put("message_id", message.id)
            put("user_id", peerUserId)
            put("status", "delivered")
            put("delivered_at", nowIsoUtc())
        }.toString()
        runCatching {
            client.restPost("message_receipts", receipt, upsert = true, onConflict = "message_id,user_id")
        }

        val notif = buildJsonObject {
            put("user_id", peerUserId)
            put("actor_id", message.senderId)
            put("type", "message")
            put("title", senderName)
            put("body", preview)
            put("reference_id", message.conversationId)
        }.toString()
        runCatching { client.restPost("notifications", notif) }
    }

    private fun buildReplyPreview(msg: ChatMessage): String = when {
        msg.deletedForEveryone -> "Message deleted"
        msg.type == "voice" -> "Voice message"
        msg.type == "image" -> "Photo"
        msg.type == "video" -> "Video"
        msg.type == "document" -> msg.mediaName ?: "Document"
        else -> msg.content.take(70)
    }

    private fun nowIsoUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
