package com.example.data

import com.example.data.model.PrivacyOption
import com.example.data.model.UserPresence
import com.example.data.model.UserProfile
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object TimeAndPrivacyUtils {

    private val json = Json { ignoreUnknownKeys = true }

    fun parseIsoTimestampMs(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        val normalized = iso
            .replace("Z", "+0000")
            .replace(Regex("([+-]\\d{2}):(\\d{2})$"), "$1$2")
            .replace(Regex("\\.(\\d{3})\\d+"), ".$1")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val date = sdf.parse(normalized)
                if (date != null) return date.time
            }
        }
        return 0L
    }

    fun formatMessageTime(iso: String?): String {
        val ms = parseIsoTimestampMs(iso)
        if (ms <= 0L) return ""
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ms))
    }

    fun formatChatListTime(iso: String?): String {
        val ms = parseIsoTimestampMs(iso)
        if (ms <= 0L) return ""
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        val today = Calendar.getInstance()
        return when {
            isSameDay(cal, today) -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ms))
            isYesterday(cal, today) -> "Yesterday"
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(ms))
        }
    }

    fun formatDateDivider(iso: String?): String {
        val ms = parseIsoTimestampMs(iso)
        if (ms <= 0L) return "Today"
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        val today = Calendar.getInstance()
        return when {
            isSameDay(cal, today) -> "Today"
            isYesterday(cal, today) -> "Yesterday"
            else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ms))
        }
    }

    fun formatRelativeAgo(iso: String?): String {
        val ms = parseIsoTimestampMs(iso)
        if (ms <= 0L) return "Just now"
        val diffSec = maxOf(0L, (System.currentTimeMillis() - ms) / 1000L)
        return when {
            diffSec < 60 -> "Just now"
            diffSec < 3600 -> {
                val m = diffSec / 60
                if (m == 1L) "1 minute ago" else "$m minutes ago"
            }
            diffSec < 86_400 -> {
                val h = diffSec / 3600
                if (h == 1L) "1 hour ago" else "$h hours ago"
            }
            else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(ms))
        }
    }

    fun formatDuration(seconds: Int): String {
        val safe = maxOf(0, seconds)
        val mins = safe / 60
        val secs = safe % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun formatJoinDate(iso: String?): String {
        val ms = parseIsoTimestampMs(iso)
        if (ms <= 0L) return "Member"
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ms))
    }

    fun isSameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    private fun isYesterday(target: Calendar, today: Calendar): Boolean {
        val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        return isSameDay(target, yesterday)
    }

    fun canViewByRule(privacyValue: String, isFriend: Boolean): Boolean {
        return when (PrivacyOption.fromApi(privacyValue)) {
            PrivacyOption.EVERYONE -> true
            PrivacyOption.CONTACTS -> isFriend
            PrivacyOption.NOBODY -> false
        }
    }

    fun visibleAvatarUrl(profile: UserProfile, isSelf: Boolean, isFriend: Boolean): String? {
        if (isSelf) return profile.avatarUrl
        return if (canViewByRule(profile.privacyPhoto, isFriend)) profile.avatarUrl else null
    }

    fun isPeerOnlineVisible(
        viewerProfile: UserProfile?,
        peerProfile: UserProfile,
        peerPresence: UserPresence?,
        isFriend: Boolean
    ): Boolean {
        if (peerPresence == null || !peerPresence.isOnline) return false
        if (viewerProfile != null && PrivacyOption.fromApi(viewerProfile.privacyOnline) == PrivacyOption.NOBODY) {
            return false
        }
        return canViewByRule(peerProfile.privacyOnline, isFriend)
    }

    fun formatPeerSubtitle(
        isTyping: Boolean,
        viewerProfile: UserProfile?,
        peerProfile: UserProfile,
        peerPresence: UserPresence?,
        isFriend: Boolean
    ): String {
        // STRICT REQUIREMENT: Show ONLY "Typing..." when typing
        if (isTyping) return "Typing..."

        if (isPeerOnlineVisible(viewerProfile, peerProfile, peerPresence, isFriend)) {
            return "Online • Now"
        }

        val viewerAllowsLastSeen = viewerProfile == null ||
            PrivacyOption.fromApi(viewerProfile.privacyLastSeen) != PrivacyOption.NOBODY
        val peerAllowsLastSeen = canViewByRule(peerProfile.privacyLastSeen, isFriend)

        if (!viewerAllowsLastSeen || !peerAllowsLastSeen || peerPresence == null) {
            return peerProfile.availability.replaceFirstChar { it.uppercase() }
        }

        val lastMs = parseIsoTimestampMs(peerPresence.lastSeenAt)
        if (lastMs <= 0L) return "Offline"

        val cal = Calendar.getInstance().apply { timeInMillis = lastMs }
        val today = Calendar.getInstance()
        val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(lastMs))

        return when {
            isSameDay(cal, today) -> "Last seen today at $timeStr"
            isYesterday(cal, today) -> "Last seen yesterday at $timeStr"
            else -> "Last seen ${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(lastMs))}"
        }
    }

    fun parseReactions(reactionsJson: String?): Map<String, List<String>> {
        if (reactionsJson.isNullOrBlank() || reactionsJson == "{}") return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, List<String>>>(reactionsJson)
        }.getOrDefault(emptyMap())
    }

    fun encodeReactions(map: Map<String, List<String>>): String {
        val cleaned = map.filterValues { it.isNotEmpty() }
        return json.encodeToString(kotlinx.serialization.serializer(), cleaned)
    }

    fun parseWaveform(waveformJson: String?): List<Float> {
        if (waveformJson.isNullOrBlank() || waveformJson == "[]") {
            return listOf(0.3f, 0.5f, 0.8f, 0.4f, 0.9f, 0.6f, 0.7f, 0.4f, 0.85f, 0.5f, 0.65f, 0.35f, 0.75f, 0.45f)
        }
        return runCatching {
            val list = json.decodeFromString<List<Float>>(waveformJson)
            if (list.isEmpty()) listOf(0.4f, 0.7f, 0.5f, 0.8f, 0.6f) else list
        }.getOrDefault(listOf(0.4f, 0.7f, 0.5f, 0.8f, 0.6f))
    }

    fun encodeWaveform(samples: List<Float>): String {
        val clamped = samples.map { abs(it).coerceIn(0.12f, 1.0f) }
        return json.encodeToString(kotlinx.serialization.serializer(), clamped)
    }
}
