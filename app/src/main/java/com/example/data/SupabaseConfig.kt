package com.example.data

import com.example.BuildConfig

object SupabaseConfig {
    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    // Supports comma-separated public STUN/ICE URLs; short-lived TURN credentials
    // are fetched dynamically from the authenticated Supabase Edge Function `turn-credentials`.
    val configuredIceUrls: List<String>
        get() = BuildConfig.WEBRTC_TURN_URL
            .split(",")
            .map { it.trim() }
            .filter {
                it.isNotBlank() &&
                    !it.contains("YOUR_TURN_SERVER_URL") &&
                    (it.startsWith("stun:") || it.startsWith("turn:") || it.startsWith("turns:"))
            }

    val isConfigured: Boolean
        get() = supabaseUrl.startsWith("https://") &&
            !supabaseUrl.contains("YOUR_SUPABASE_URL") &&
            supabaseAnonKey.isNotBlank() &&
            !supabaseAnonKey.contains("YOUR_SUPABASE_ANON_KEY")

    val realtimeWebSocketUrl: String
        get() {
            val wssBase = supabaseUrl
                .replaceFirst("https://", "wss://")
                .replaceFirst("http://", "ws://")
            return "$wssBase/realtime/v1/websocket?apikey=$supabaseAnonKey&vsn=1.0.0"
        }
}
