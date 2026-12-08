package com.example.data.repository

import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.data.model.AppNotification
import com.example.data.model.CallHistoryItem
import com.example.data.model.CallRecord
import com.example.data.model.CallSignal
import com.example.data.model.IceServerConfig
import com.example.data.model.TurnCredentialsResponse
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class CallAndNotificationRepository(
    private val client: SupabaseClient,
    private val authRepo: AuthAndProfileRepository
) {
    private val json get() = client.json

    suspend fun getNotifications(): List<AppNotification> {
        val session = client.ensureValidToken()
        val raw = client.restGet(
            "notifications",
            "user_id=eq.${client.encode(session.userId)}&order=created_at.desc&limit=60"
        )
        return json.decodeFromString(raw)
    }

    suspend fun markAllNotificationsRead() {
        val session = client.ensureValidToken()
        val body = buildJsonObject { put("is_read", true) }.toString()
        client.restPatch(
            "notifications",
            "user_id=eq.${client.encode(session.userId)}&is_read=eq.false",
            body
        )
    }

    suspend fun registerDeviceToken(token: String, platform: String = "android") {
        if (token.isBlank()) return
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("user_id", session.userId)
            put("token", token.trim())
            put("platform", platform)
            put("updated_at", nowIsoUtc())
        }.toString()
        runCatching {
            client.restPost("device_tokens", payload, upsert = true, onConflict = "user_id,token")
        }
    }

    suspend fun fetchTurnIceServers(): List<IceServerConfig> {
        val remote = runCatching {
            val raw = client.invokeEdgeFunction("turn-credentials")
            json.decodeFromString<TurnCredentialsResponse>(raw).iceServers
        }.getOrNull()

        if (!remote.isNullOrEmpty()) {
            return remote
        }

        // Graceful fallback to public STUN/configured ICE URLs without any bundled credentials
        val configuredStun = SupabaseConfig.configuredIceUrls
            .filter { it.startsWith("stun:") }
        val fallbackUrls = (configuredStun + listOf(
            "stun:stun.l.google.com:19302",
            "stun:stun1.l.google.com:19302"
        )).distinct()
        return listOf(IceServerConfig(urls = fallbackUrls))
    }

    suspend fun createCallRecord(
        calleeId: String,
        callType: String, // voice or video
        callerName: String
    ): CallRecord {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("caller_id", session.userId)
            put("callee_id", calleeId)
            put("call_type", callType)
            put("status", "ringing")
        }.toString()
        val raw = client.restPost("calls", payload)
        val created = json.decodeFromString<List<CallRecord>>(raw).first()

        val notif = buildJsonObject {
            put("user_id", calleeId)
            put("actor_id", session.userId)
            put("type", "incoming_call")
            put("title", "Incoming ${if (callType == "video") "Video" else "Voice"} Call")
            put("body", "$callerName is calling you")
            put("reference_id", created.id)
        }.toString()
        runCatching { client.restPost("notifications", notif) }
        return created
    }

    suspend fun updateCallStatus(
        callId: String,
        status: String,
        durationSec: Int = 0
    ) {
        val payload = buildJsonObject {
            put("status", status)
            put("duration_sec", durationSec)
            if (status in listOf("ended", "missed", "rejected")) {
                put("ended_at", nowIsoUtc())
            }
        }.toString()
        runCatching {
            client.restPatch("calls", "id=eq.${client.encode(callId)}", payload)
        }
    }

    suspend fun sendMissedCallNotification(calleeId: String, callerName: String, callId: String) {
        val session = client.ensureValidToken()
        val notif = buildJsonObject {
            put("user_id", calleeId)
            put("actor_id", session.userId)
            put("type", "missed_call")
            put("title", "Missed Call")
            put("body", "You missed a call from $callerName")
            put("reference_id", callId)
        }.toString()
        runCatching { client.restPost("notifications", notif) }
    }

    suspend fun sendCallSignal(
        callId: String,
        receiverId: String,
        signalType: String,
        payloadJson: String
    ) {
        val session = client.ensureValidToken()
        val body = buildJsonObject {
            put("call_id", callId)
            put("sender_id", session.userId)
            put("receiver_id", receiverId)
            put("signal_type", signalType)
            put("payload", payloadJson)
        }.toString()
        client.restPost("call_signals", body)
    }

    suspend fun getSignalsForCall(callId: String): List<CallSignal> {
        val raw = client.restGet(
            "call_signals",
            "call_id=eq.${client.encode(callId)}&order=created_at.asc"
        )
        return json.decodeFromString(raw)
    }

    suspend fun getCallHistory(): List<CallHistoryItem> {
        val session = client.ensureValidToken()
        val myId = session.userId
        val raw = client.restGet(
            "calls",
            "or=(caller_id.eq.${client.encode(myId)},callee_id.eq.${client.encode(myId)})&order=started_at.desc&limit=50"
        )
        val records = json.decodeFromString<List<CallRecord>>(raw)
        val peerIds = records.map { if (it.callerId == myId) it.calleeId else it.callerId }.distinct()
        val profiles = authRepo.getProfilesByIds(peerIds)
        return records.mapNotNull { rec ->
            val isOutgoing = rec.callerId == myId
            val peerId = if (isOutgoing) rec.calleeId else rec.callerId
            profiles[peerId]?.let { CallHistoryItem(rec, it, isOutgoing) }
        }
    }

    private fun nowIsoUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
