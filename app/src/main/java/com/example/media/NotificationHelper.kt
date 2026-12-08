package com.example.media

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_MESSAGES = "pingora_messages"
        const val CHANNEL_CALLS = "pingora_calls"
        const val CHANNEL_SOCIAL = "pingora_social"
    }

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_MESSAGES,
                    "Messages & Status Replies",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Real-time chats, reactions, and status replies" },
                NotificationChannel(
                    CHANNEL_CALLS,
                    "Voice & Video Calls",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Incoming and missed voice or video calls" },
                NotificationChannel(
                    CHANNEL_SOCIAL,
                    "Friend Requests",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Friend requests and acceptances" }
            )
            channels.forEach { manager.createNotificationChannel(it) }
        }
    }

    fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNotification(
        id: Int,
        type: String,
        title: String,
        body: String
    ) {
        if (!canPostNotifications()) return

        val channelId = when (type) {
            "incoming_call", "missed_call" -> CHANNEL_CALLS
            "friend_request" -> CHANNEL_SOCIAL
            else -> CHANNEL_MESSAGES
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = if (type == "incoming_call" || type == "message") {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
