package com.example.data.repository

import com.example.data.AuthSession
import com.example.data.SessionManager
import com.example.data.SupabaseClient
import com.example.data.SupabaseRealtimeClient
import com.example.data.model.AvailabilityStatus
import com.example.data.model.PrivacyOption
import com.example.data.model.UserPresence
import com.example.data.model.UserProfile
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class AuthAndProfileRepository(
    private val client: SupabaseClient,
    private val sessionManager: SessionManager,
    private val realtimeClient: SupabaseRealtimeClient
) {
    private val json get() = client.json

    suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
        desiredUserCode: String
    ): AuthSession {
        val normalizedCode = desiredUserCode.trim().uppercase().ifBlank {
            "PNG-${UUID.randomUUID().toString().take(6).uppercase()}"
        }
        val session = client.signUp(email.trim(), password, displayName.trim(), normalizedCode)
        realtimeClient.connect(session.accessToken)
        setOnline(true)
        return session
    }

    suspend fun signIn(email: String, password: String): AuthSession {
        val session = client.signIn(email.trim(), password)
        realtimeClient.connect(session.accessToken)
        setOnline(true)
        return session
    }

    suspend fun signInWithGoogle(idToken: String): AuthSession {
        val session = client.signInWithGoogleIdToken(idToken)
        realtimeClient.connect(session.accessToken)
        runCatching {
            val existing = getProfile(session.userId)
            if (existing == null) {
                val emailPrefix = session.email.substringBefore("@").take(12).ifBlank { "User" }
                val code = "PNG-${emailPrefix.uppercase()}${(100..999).random()}"
                val name = session.email.substringBefore("@").replaceFirstChar { it.uppercase() }.ifBlank { "Pingora User" }
                val payload = buildJsonObject {
                    put("id", session.userId)
                    put("user_code", code)
                    put("display_name", name)
                    put("bio", "Hey there! I am using PINGORA.")
                }.toString()
                client.restPost("profiles", payload, upsert = true)
            }
        }
        setOnline(true)
        return session
    }

    suspend fun signOut() {
        runCatching { setOnline(false) }
        realtimeClient.disconnect()
        client.signOut()
    }

    suspend fun getMyProfile(): UserProfile? {
        val session = sessionManager.currentSession() ?: return null
        return getProfile(session.userId)
    }

    suspend fun getProfile(userId: String): UserProfile? {
        val raw = client.restGet("profiles", "id=eq.${client.encode(userId)}&limit=1")
        val list = json.decodeFromString<List<UserProfile>>(raw)
        return list.firstOrNull()
    }

    suspend fun getProfilesByIds(ids: List<String>): Map<String, UserProfile> {
        if (ids.isEmpty()) return emptyMap()
        val distinct = ids.distinct()
        val inClause = distinct.joinToString(",") { client.encode(it) }
        val raw = client.restGet("profiles", "id=in.($inClause)")
        return json.decodeFromString<List<UserProfile>>(raw).associateBy { it.id }
    }

    suspend fun getPresencesByIds(ids: List<String>): Map<String, UserPresence> {
        if (ids.isEmpty()) return emptyMap()
        val distinct = ids.distinct()
        val inClause = distinct.joinToString(",") { client.encode(it) }
        val raw = client.restGet("user_presence", "user_id=in.($inClause)")
        return json.decodeFromString<List<UserPresence>>(raw).associateBy { it.userId }
    }

    suspend fun updateProfile(
        displayName: String,
        userCode: String,
        bio: String,
        availability: AvailabilityStatus
    ): UserProfile {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("display_name", displayName.trim())
            put("user_code", userCode.trim().uppercase())
            put("bio", bio.trim())
            put("availability", availability.apiValue)
            put("updated_at", nowIsoUtc())
        }.toString()
        val raw = client.restPatch("profiles", "id=eq.${client.encode(session.userId)}", payload)
        return json.decodeFromString<List<UserProfile>>(raw).first()
    }

    suspend fun uploadAvatar(bytes: ByteArray, mimeType: String): UserProfile {
        val session = client.ensureValidToken()
        val ext = if (mimeType.contains("png")) "png" else "jpg"
        val path = "${session.userId}/avatar_${System.currentTimeMillis()}.$ext"
        val publicUrl = client.uploadStorageObject("avatars", path, bytes, mimeType)
        val payload = buildJsonObject {
            put("avatar_url", publicUrl)
            put("updated_at", nowIsoUtc())
        }.toString()
        val raw = client.restPatch("profiles", "id=eq.${client.encode(session.userId)}", payload)
        return json.decodeFromString<List<UserProfile>>(raw).first()
    }

    suspend fun updatePrivacySettings(
        lastSeen: PrivacyOption,
        onlineStatus: PrivacyOption,
        profilePhoto: PrivacyOption,
        statusUpdates: PrivacyOption,
        readReceiptsEnabled: Boolean
    ): UserProfile {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("privacy_last_seen", lastSeen.apiValue)
            put("privacy_online", onlineStatus.apiValue)
            put("privacy_photo", profilePhoto.apiValue)
            put("privacy_status", statusUpdates.apiValue)
            put("read_receipts_enabled", readReceiptsEnabled)
            put("updated_at", nowIsoUtc())
        }.toString()
        val raw = client.restPatch("profiles", "id=eq.${client.encode(session.userId)}", payload)
        return json.decodeFromString<List<UserProfile>>(raw).first()
    }

    suspend fun setOnline(online: Boolean) {
        val session = sessionManager.currentSession() ?: return
        val now = nowIsoUtc()
        val payload = buildJsonObject {
            put("user_id", session.userId)
            put("is_online", online)
            put("last_seen_at", now)
            put("updated_at", now)
        }.toString()
        runCatching {
            client.restPost("user_presence", payload, upsert = true, onConflict = "user_id")
        }
    }

    suspend fun searchUsers(query: String): List<UserProfile> {
        val session = client.ensureValidToken()
        val clean = query.trim()
        if (clean.isEmpty()) {
            val raw = client.restGet(
                "profiles",
                "id=neq.${client.encode(session.userId)}&order=created_at.desc&limit=30"
            )
            return json.decodeFromString(raw)
        }
        val encoded = client.encode("*$clean*")
        val raw = client.restGet(
            "profiles",
            "id=neq.${client.encode(session.userId)}&or=(user_code.ilike.$encoded,display_name.ilike.$encoded)&limit=30"
        )
        return json.decodeFromString(raw)
    }

    private fun nowIsoUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
