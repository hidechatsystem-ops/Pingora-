package com.example.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicInteger

sealed class RealtimeEvent {
    data class PostgresChange(
        val table: String,
        val eventType: String, // INSERT, UPDATE, DELETE
        val record: JsonObject?,
        val oldRecord: JsonObject?
    ) : RealtimeEvent()

    data class Broadcast(
        val topic: String,
        val event: String,
        val payload: JsonObject
    ) : RealtimeEvent()
}

class SupabaseRealtimeClient(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCounter = AtomicInteger(1)

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var currentToken: String? = null
    private var shouldStayConnected = false

    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 256)
    val events: SharedFlow<RealtimeEvent> = _events.asSharedFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val joinedBroadcastTopics = mutableSetOf<String>()

    fun connect(accessToken: String) {
        if (!SupabaseConfig.isConfigured) return
        currentToken = accessToken
        shouldStayConnected = true
        openSocket()
    }

    fun disconnect() {
        shouldStayConnected = false
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        webSocket?.close(1000, "User signed out")
        webSocket = null
        _isConnected.value = false
    }

    fun updateToken(accessToken: String) {
        currentToken = accessToken
        val ws = webSocket ?: return
        val ref = refCounter.getAndIncrement()
        ws.send("""{"topic":"realtime:pingora_db","event":"access_token","payload":{"access_token":"$accessToken"},"ref":"$ref"}""")
    }

    fun joinBroadcastTopic(topic: String) {
        if (joinedBroadcastTopics.add(topic)) {
            val ws = webSocket ?: return
            val token = currentToken ?: return
            sendJoinBroadcast(ws, topic, token)
        }
    }

    fun sendBroadcast(topic: String, event: String, payloadJson: String) {
        val ws = webSocket ?: return
        val ref = refCounter.getAndIncrement()
        val msg = """{"topic":"$topic","event":"broadcast","payload":{"type":"broadcast","event":"$event","payload":$payloadJson},"ref":"$ref"}"""
        ws.send(msg)
    }

    private fun openSocket() {
        webSocket?.cancel()
        val token = currentToken ?: return
        val request = Request.Builder()
            .url(SupabaseConfig.realtimeWebSocketUrl)
            .build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _isConnected.value = true
                joinDatabaseChangesChannel(webSocket, token)
                joinedBroadcastTopics.forEach { topic ->
                    sendJoinBroadcast(webSocket, topic, token)
                }
                startHeartbeat(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingFrame(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                _isConnected.value = false
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _isConnected.value = false
                scheduleReconnect()
            }
        })
    }

    private fun joinDatabaseChangesChannel(ws: WebSocket, token: String) {
        val tables = listOf(
            "messages",
            "message_receipts",
            "typing_status",
            "user_presence",
            "friend_requests",
            "friendships",
            "statuses",
            "status_views",
            "notifications",
            "calls",
            "call_signals",
            "profiles",
            "user_blocks"
        )
        val postgresChangesArray = tables.joinToString(",") { table ->
            """{"event":"*","schema":"public","table":"$table"}"""
        }
        val ref = refCounter.getAndIncrement()
        val joinMsg = """
            {
              "topic": "realtime:pingora_db",
              "event": "phx_join",
              "payload": {
                "config": {
                  "broadcast": {"self": false},
                  "presence": {"key": ""},
                  "postgres_changes": [$postgresChangesArray]
                },
                "access_token": "$token"
              },
              "ref": "$ref"
            }
        """.trimIndent()
        ws.send(joinMsg)
    }

    private fun sendJoinBroadcast(ws: WebSocket, topic: String, token: String) {
        val ref = refCounter.getAndIncrement()
        val joinMsg = """
            {
              "topic": "$topic",
              "event": "phx_join",
              "payload": {
                "config": {
                  "broadcast": {"self": false}
                },
                "access_token": "$token"
              },
              "ref": "$ref"
            }
        """.trimIndent()
        ws.send(joinMsg)
    }

    private fun startHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (shouldStayConnected) {
                delay(25_000L)
                val ref = refCounter.getAndIncrement()
                val sent = ws.send("""{"topic":"phoenix","event":"heartbeat","payload":{},"ref":"$ref"}""")
                if (!sent) break
            }
        }
    }

    private fun scheduleReconnect() {
        if (!shouldStayConnected) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            delay(3_000L)
            if (shouldStayConnected) {
                openSocket()
            }
        }
    }

    private fun handleIncomingFrame(text: String) {
        runCatching {
            val root = json.parseToJsonElement(text).jsonObject
            val topic = root["topic"]?.jsonPrimitive?.content.orEmpty()
            val event = root["event"]?.jsonPrimitive?.content.orEmpty()
            val payload = root["payload"]?.jsonObject ?: return

            when (event) {
                "postgres_changes" -> {
                    val data = payload["data"]?.jsonObject ?: return
                    val table = data["table"]?.jsonPrimitive?.content.orEmpty()
                    val type = data["type"]?.jsonPrimitive?.content.orEmpty()
                    val record = data["record"] as? JsonObject
                    val oldRecord = data["old_record"] as? JsonObject
                    _events.tryEmit(RealtimeEvent.PostgresChange(table, type, record, oldRecord))
                }
                "broadcast" -> {
                    val broadcastEvent = payload["event"]?.jsonPrimitive?.content.orEmpty()
                    val innerPayload = payload["payload"]?.jsonObject ?: JsonObject(emptyMap())
                    _events.tryEmit(RealtimeEvent.Broadcast(topic, broadcastEvent, innerPayload))
                }
            }
        }
    }
}
