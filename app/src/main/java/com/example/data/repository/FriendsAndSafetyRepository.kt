package com.example.data.repository

import com.example.data.SupabaseClient
import com.example.data.model.BlockedUser
import com.example.data.model.FriendRequest
import com.example.data.model.FriendRequestWithProfile
import com.example.data.model.Friendship
import com.example.data.model.UserPresence
import com.example.data.model.UserProfile
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class FriendWithPresence(
    val profile: UserProfile,
    val presence: UserPresence?
)

data class BlockedUserWithProfile(
    val block: BlockedUser,
    val profile: UserProfile?
)

class FriendsAndSafetyRepository(
    private val client: SupabaseClient,
    private val authRepo: AuthAndProfileRepository
) {
    private val json get() = client.json

    suspend fun getFriends(): List<FriendWithPresence> {
        val session = client.ensureValidToken()
        val myId = session.userId
        val raw = client.restGet(
            "friendships",
            "or=(user_a.eq.${client.encode(myId)},user_b.eq.${client.encode(myId)})"
        )
        val friendships = json.decodeFromString<List<Friendship>>(raw)
        val peerIds = friendships.map { if (it.userA == myId) it.userB else it.userA }.distinct()
        if (peerIds.isEmpty()) return emptyList()

        val profiles = authRepo.getProfilesByIds(peerIds)
        val presences = authRepo.getPresencesByIds(peerIds)
        return peerIds.mapNotNull { pid ->
            profiles[pid]?.let { profile ->
                FriendWithPresence(profile = profile, presence = presences[pid])
            }
        }.sortedBy { it.profile.displayName.lowercase() }
    }

    suspend fun getIncomingRequests(): List<FriendRequestWithProfile> {
        val session = client.ensureValidToken()
        val raw = client.restGet(
            "friend_requests",
            "receiver_id=eq.${client.encode(session.userId)}&status=eq.pending&order=created_at.desc"
        )
        val requests = json.decodeFromString<List<FriendRequest>>(raw)
        val profiles = authRepo.getProfilesByIds(requests.map { it.senderId })
        return requests.mapNotNull { req ->
            profiles[req.senderId]?.let { FriendRequestWithProfile(req, it) }
        }
    }

    suspend fun getOutgoingRequests(): List<FriendRequestWithProfile> {
        val session = client.ensureValidToken()
        val raw = client.restGet(
            "friend_requests",
            "sender_id=eq.${client.encode(session.userId)}&status=eq.pending&order=created_at.desc"
        )
        val requests = json.decodeFromString<List<FriendRequest>>(raw)
        val profiles = authRepo.getProfilesByIds(requests.map { it.receiverId })
        return requests.mapNotNull { req ->
            profiles[req.receiverId]?.let { FriendRequestWithProfile(req, it) }
        }
    }

    suspend fun sendFriendRequest(targetUserId: String, myDisplayName: String) {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("sender_id", session.userId)
            put("receiver_id", targetUserId)
            put("status", "pending")
        }.toString()
        client.restPost("friend_requests", payload, upsert = true, onConflict = "sender_id,receiver_id")

        // Notify target user
        val notif = buildJsonObject {
            put("user_id", targetUserId)
            put("actor_id", session.userId)
            put("type", "friend_request")
            put("title", "New Friend Request")
            put("body", "$myDisplayName sent you a friend request")
            put("reference_id", session.userId)
        }.toString()
        runCatching { client.restPost("notifications", notif) }
    }

    suspend fun acceptFriendRequest(requestId: String) {
        val payload = buildJsonObject { put("req_id", requestId) }.toString()
        client.rpc("accept_friend_request", payload)
    }

    suspend fun rejectOrCancelRequest(requestId: String) {
        client.restDelete("friend_requests", "id=eq.${client.encode(requestId)}")
    }

    suspend fun removeFriend(friendId: String) {
        val session = client.ensureValidToken()
        val a = minOf(session.userId, friendId)
        val b = maxOf(session.userId, friendId)
        client.restDelete(
            "friendships",
            "user_a=eq.${client.encode(a)}&user_b=eq.${client.encode(b)}"
        )
    }

    suspend fun blockAndOptionallyReport(targetUserId: String, reason: String = "", report: Boolean = false) {
        val payload = buildJsonObject {
            put("target_id", targetUserId)
            put("block_reason", reason)
            put("should_report", report)
        }.toString()
        client.rpc("block_user_action", payload)
    }

    suspend fun unblockUser(targetUserId: String) {
        val session = client.ensureValidToken()
        client.restDelete(
            "user_blocks",
            "blocker_id=eq.${client.encode(session.userId)}&blocked_id=eq.${client.encode(targetUserId)}"
        )
    }

    suspend fun getBlockedUsers(): List<BlockedUserWithProfile> {
        val session = client.ensureValidToken()
        val raw = client.restGet(
            "user_blocks",
            "blocker_id=eq.${client.encode(session.userId)}&order=created_at.desc"
        )
        val list = json.decodeFromString<List<BlockedUser>>(raw)
        val profiles = authRepo.getProfilesByIds(list.map { it.blockedId })
        return list.map { BlockedUserWithProfile(it, profiles[it.blockedId]) }
    }

    suspend fun submitReport(targetUserId: String, reason: String, details: String = "") {
        val session = client.ensureValidToken()
        val payload = buildJsonObject {
            put("reporter_id", session.userId)
            put("reported_user_id", targetUserId)
            put("reason", reason.ifBlank { "abusive_behavior" })
            put("details", details)
        }.toString()
        client.restPost("reports", payload)
    }
}
