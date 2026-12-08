package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuthSession
import com.example.data.RealtimeEvent
import com.example.data.SessionManager
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.data.SupabaseRealtimeClient
import com.example.data.model.AppNotification
import com.example.data.model.AvailabilityStatus
import com.example.data.model.CallHistoryItem
import com.example.data.model.CallSignal
import com.example.data.model.ChatMessage
import com.example.data.model.ConversationSummary
import com.example.data.model.FriendRequestWithProfile
import com.example.data.model.MessageReceipt
import com.example.data.model.PrivacyOption
import com.example.data.model.StatusFeedGroup
import com.example.data.model.StatusViewerEntry
import com.example.data.model.ThemeMode
import com.example.data.model.UserPresence
import com.example.data.model.UserProfile
import com.example.data.model.UserStatus
import com.example.data.repository.AuthAndProfileRepository
import com.example.data.repository.BlockedUserWithProfile
import com.example.data.repository.CallAndNotificationRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.FriendWithPresence
import com.example.data.repository.FriendsAndSafetyRepository
import com.example.data.repository.StatusRepository
import com.example.media.AudioRecorderPlayer
import com.example.media.NotificationHelper
import com.example.media.PlaybackState
import com.example.media.RecordingState
import com.example.media.UriFileReader
import com.example.media.WebRtcCallManager
import com.example.media.WebRtcUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonPrimitive

enum class CallScreenPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTED
}

data class ActiveCallUiState(
    val phase: CallScreenPhase = CallScreenPhase.IDLE,
    val callId: String = "",
    val peer: UserProfile? = null,
    val isVideo: Boolean = false,
    val isOutgoing: Boolean = true,
    val durationSec: Int = 0
)

data class PingoraUiState(
    val isBootstrapping: Boolean = true,
    val isBackendConfigured: Boolean = SupabaseConfig.isConfigured,
    val session: AuthSession? = null,
    val myProfile: UserProfile? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val notificationsEnabled: Boolean = true,
    val isLoading: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null,

    // Chats & Active Chat
    val conversations: List<ConversationSummary> = emptyList(),
    val activeConversationId: String? = null,
    val activePeerProfile: UserProfile? = null,
    val activePeerPresence: UserPresence? = null,
    val activePeerIsFriend: Boolean = false,
    val activePeerTyping: Boolean = false,
    val activeMessages: List<ChatMessage> = emptyList(),
    val activeReceipts: Map<String, MessageReceipt> = emptyMap(),
    val replyToMessage: ChatMessage? = null,

    // Statuses / Updates
    val myStatusGroup: StatusFeedGroup? = null,
    val otherStatusGroups: List<StatusFeedGroup> = emptyList(),
    val statusViewers: List<StatusViewerEntry> = emptyList(),

    // Friends & Safety
    val friends: List<FriendWithPresence> = emptyList(),
    val incomingRequests: List<FriendRequestWithProfile> = emptyList(),
    val outgoingRequests: List<FriendRequestWithProfile> = emptyList(),
    val searchResults: List<UserProfile> = emptyList(),
    val blockedUsers: List<BlockedUserWithProfile> = emptyList(),

    // Profile Inspection
    val inspectedProfile: UserProfile? = null,
    val inspectedPresence: UserPresence? = null,
    val inspectedIsFriend: Boolean = false,

    // Calls & Notifications
    val callHistory: List<CallHistoryItem> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val activeCall: ActiveCallUiState = ActiveCallUiState()
) {
    val totalUnreadMessages: Int
        get() = conversations.sumOf { it.unreadCount }

    val unreadNotificationCount: Int
        get() = notifications.count { !it.isRead }
}

class PingoraAppViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = SessionManager(application)
    private val supabaseClient = SupabaseClient(sessionManager)
    val realtimeClient = SupabaseRealtimeClient(supabaseClient.httpClient, supabaseClient.json)
    private val authRepo = AuthAndProfileRepository(supabaseClient, sessionManager, realtimeClient)
    private val friendsRepo = FriendsAndSafetyRepository(supabaseClient, authRepo)
    private val chatRepo = ChatRepository(supabaseClient, realtimeClient, authRepo, friendsRepo)
    private val statusRepo = StatusRepository(supabaseClient, authRepo, friendsRepo, chatRepo)
    private val callNotifRepo = CallAndNotificationRepository(supabaseClient, authRepo)

    val audioRecorderPlayer = AudioRecorderPlayer(application, supabaseClient)
    val webRtcCallManager = WebRtcCallManager(application, supabaseClient.json)
    private val notificationHelper = NotificationHelper(application)

    val mediaHttpClient get() = supabaseClient.mediaHttpClient
    suspend fun getMediaAuthHeaders(): Map<String, String> = supabaseClient.currentAuthHeaders()

    private val _uiState = MutableStateFlow(PingoraUiState())
    val uiState: StateFlow<PingoraUiState> = _uiState.asStateFlow()

    val recordingState: StateFlow<RecordingState> = audioRecorderPlayer.recordingState
    val playbackState: StateFlow<PlaybackState> = audioRecorderPlayer.playbackState
    val webRtcState: StateFlow<WebRtcUiState> = webRtcCallManager.state

    private var typingDebounceJob: Job? = null
    private var peerTypingExpiryJob: Job? = null
    private var callTimerJob: Job? = null
    private var pendingIncomingOfferSignal: CallSignal? = null

    init {
        observePreferences()
        observeSession()
        observeRealtimeEvents()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            sessionManager.themeModeFlow.collect { mode ->
                _uiState.value = _uiState.value.copy(themeMode = mode)
            }
        }
        viewModelScope.launch {
            sessionManager.notificationsEnabledFlow.collect { enabled ->
                _uiState.value = _uiState.value.copy(notificationsEnabled = enabled)
            }
        }
    }

    private fun observeSession() {
        viewModelScope.launch {
            sessionManager.sessionFlow.collect { session ->
                if (session == null) {
                    _uiState.value = _uiState.value.copy(
                        isBootstrapping = false,
                        session = null,
                        myProfile = null,
                        conversations = emptyList(),
                        friends = emptyList(),
                        notifications = emptyList(),
                        callHistory = emptyList(),
                        myStatusGroup = null,
                        otherStatusGroups = emptyList()
                    )
                } else {
                    _uiState.value = _uiState.value.copy(session = session, isBootstrapping = false)
                    if (SupabaseConfig.isConfigured) {
                        realtimeClient.connect(session.accessToken)
                        authRepo.setOnline(true)
                        refreshAllData()
                    }
                }
            }
        }
    }

    private fun observeRealtimeEvents() {
        viewModelScope.launch {
            realtimeClient.events.collect { event ->
                when (event) {
                    is RealtimeEvent.PostgresChange -> handlePostgresEvent(event)
                    is RealtimeEvent.Broadcast -> handleBroadcastEvent(event)
                }
            }
        }
    }

    private suspend fun handlePostgresEvent(event: RealtimeEvent.PostgresChange) {
        val myId = _uiState.value.session?.userId ?: return
        when (event.table) {
            "messages" -> {
                val convId = event.record?.get("conversation_id")?.jsonPrimitive?.content
                if (convId != null && convId == _uiState.value.activeConversationId) {
                    reloadActiveConversationMessages()
                }
                refreshConversations()
            }
            "message_receipts" -> {
                if (_uiState.value.activeConversationId != null) {
                    reloadActiveConversationMessages()
                }
                refreshConversations()
            }
            "typing_status" -> {
                val convId = event.record?.get("conversation_id")?.jsonPrimitive?.content
                val uid = event.record?.get("user_id")?.jsonPrimitive?.content
                val isTyping = event.record?.get("is_typing")?.jsonPrimitive?.content == "true"
                if (uid != null && uid != myId && convId != null) {
                    applyTypingUpdate(convId, isTyping)
                }
            }
            "user_presence" -> {
                val uid = event.record?.get("user_id")?.jsonPrimitive?.content
                refreshConversations()
                refreshFriends()
                if (uid != null && uid == _uiState.value.activePeerProfile?.id) {
                    val presence = authRepo.getPresencesByIds(listOf(uid))[uid]
                    _uiState.value = _uiState.value.copy(activePeerPresence = presence)
                }
            }
            "friend_requests", "friendships" -> {
                refreshFriends()
                refreshConversations()
            }
            "statuses", "status_views" -> {
                refreshStatuses()
            }
            "notifications" -> {
                val targetId = event.record?.get("user_id")?.jsonPrimitive?.content
                if (event.eventType == "INSERT" && targetId == myId) {
                    val type = event.record?.get("type")?.jsonPrimitive?.content ?: "message"
                    val title = event.record?.get("title")?.jsonPrimitive?.content ?: "PINGORA"
                    val body = event.record?.get("body")?.jsonPrimitive?.content ?: ""
                    if (_uiState.value.notificationsEnabled) {
                        notificationHelper.showNotification(
                            id = System.currentTimeMillis().toInt(),
                            type = type,
                            title = title,
                            body = body
                        )
                    }
                    refreshNotifications()
                }
            }
            "user_blocks" -> {
                refreshFriends()
                refreshConversations()
            }
            "calls" -> {
                val status = event.record?.get("status")?.jsonPrimitive?.content
                val callId = event.record?.get("id")?.jsonPrimitive?.content
                if (callId != null && callId == _uiState.value.activeCall.callId &&
                    status in listOf("ended", "rejected", "missed")
                ) {
                    cleanupCallLocally()
                }
                refreshCallHistory()
            }
            "call_signals" -> {
                if (event.eventType == "INSERT" && event.record != null) {
                    val signal = runCatching {
                        supabaseClient.json.decodeFromJsonElement(CallSignal.serializer(), event.record)
                    }.getOrNull() ?: return
                    if (signal.receiverId == myId) {
                        handleIncomingCallSignal(signal)
                    }
                }
            }
            "profiles" -> {
                val pid = event.record?.get("id")?.jsonPrimitive?.content
                if (pid == myId) {
                    runCatching { authRepo.getMyProfile() }.getOrNull()?.let {
                        _uiState.value = _uiState.value.copy(myProfile = it)
                    }
                } else {
                    refreshConversations()
                    refreshFriends()
                }
            }
        }
    }

    private fun handleBroadcastEvent(event: RealtimeEvent.Broadcast) {
        if (event.event == "typing") {
            val myId = _uiState.value.session?.userId ?: return
            val convId = event.payload["conversation_id"]?.jsonPrimitive?.content ?: return
            val uid = event.payload["user_id"]?.jsonPrimitive?.content ?: return
            val isTyping = event.payload["is_typing"]?.jsonPrimitive?.content == "true"
            if (uid != myId) {
                applyTypingUpdate(convId, isTyping)
            }
        }
    }

    private fun applyTypingUpdate(conversationId: String, isTyping: Boolean) {
        val updatedConvs = _uiState.value.conversations.map {
            if (it.conversation.id == conversationId) it.copy(isPeerTyping = isTyping) else it
        }
        val activeTyping = if (_uiState.value.activeConversationId == conversationId) {
            isTyping
        } else {
            _uiState.value.activePeerTyping
        }
        _uiState.value = _uiState.value.copy(
            conversations = updatedConvs,
            activePeerTyping = activeTyping
        )
        if (isTyping && _uiState.value.activeConversationId == conversationId) {
            peerTypingExpiryJob?.cancel()
            peerTypingExpiryJob = viewModelScope.launch {
                delay(7_000L)
                _uiState.value = _uiState.value.copy(activePeerTyping = false)
            }
        }
    }

    fun onAppForeground() {
        viewModelScope.launch {
            if (_uiState.value.session != null && SupabaseConfig.isConfigured) {
                authRepo.setOnline(true)
            }
        }
    }

    fun onAppBackground() {
        viewModelScope.launch {
            if (_uiState.value.session != null && SupabaseConfig.isConfigured) {
                _uiState.value.activeConversationId?.let { chatRepo.setTyping(it, false) }
                authRepo.setOnline(false)
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null, bannerMessage = null)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { sessionManager.setThemeMode(mode) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { sessionManager.setNotificationsEnabled(enabled) }
    }

    // AUTH
    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching { authRepo.signIn(email, password) }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
                }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
        }
    }

    fun signInWithGoogle(idToken: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching { authRepo.signInWithGoogle(idToken) }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Google sign-in failed. Please ensure Google OAuth is configured in Supabase."
                    )
                }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
        }
    }

    fun signUp(email: String, password: String, displayName: String, userCode: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            runCatching { authRepo.signUp(email, password, displayName, userCode) }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
                }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            audioRecorderPlayer.stopPlayback()
            cleanupCallLocally()
            authRepo.signOut()
        }
    }

    // GLOBAL REFRESH
    fun refreshAllData() {
        viewModelScope.launch {
            runCatching {
                val profile = authRepo.getMyProfile()
                _uiState.value = _uiState.value.copy(myProfile = profile)
            }
            refreshConversations()
            refreshFriends()
            refreshStatuses()
            refreshNotifications()
            refreshCallHistory()
        }
    }

    fun refreshConversations() {
        viewModelScope.launch {
            runCatching { chatRepo.loadConversations() }
                .onSuccess { list -> _uiState.value = _uiState.value.copy(conversations = list) }
        }
    }

    fun refreshFriends() {
        viewModelScope.launch {
            runCatching {
                val friends = friendsRepo.getFriends()
                val incoming = friendsRepo.getIncomingRequests()
                val outgoing = friendsRepo.getOutgoingRequests()
                val blocked = friendsRepo.getBlockedUsers()
                _uiState.value = _uiState.value.copy(
                    friends = friends,
                    incomingRequests = incoming,
                    outgoingRequests = outgoing,
                    blockedUsers = blocked
                )
            }
        }
    }

    fun refreshStatuses() {
        viewModelScope.launch {
            runCatching { statusRepo.loadStatusFeed() }
                .onSuccess { (mine, others) ->
                    _uiState.value = _uiState.value.copy(myStatusGroup = mine, otherStatusGroups = others)
                }
        }
    }

    fun refreshNotifications() {
        viewModelScope.launch {
            runCatching { callNotifRepo.getNotifications() }
                .onSuccess { list -> _uiState.value = _uiState.value.copy(notifications = list) }
        }
    }

    fun refreshCallHistory() {
        viewModelScope.launch {
            runCatching { callNotifRepo.getCallHistory() }
                .onSuccess { list -> _uiState.value = _uiState.value.copy(callHistory = list) }
        }
    }

    // CHATS & MESSAGING
    fun openConversationWithPeer(peerId: String, onOpened: (conversationId: String, peerId: String) -> Unit) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            runCatching { chatRepo.getOrCreateDirectConversation(peerId) }
                .onSuccess { convId ->
                    _uiState.value = _uiState.value.copy(isLoading = false)
                    onOpened(convId, peerId)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
                }
        }
    }

    fun loadActiveChat(conversationId: String, peerId: String) {
        realtimeClient.joinBroadcastTopic("realtime:typing_$conversationId")
        _uiState.value = _uiState.value.copy(
            activeConversationId = conversationId,
            activePeerTyping = false,
            replyToMessage = null
        )
        viewModelScope.launch {
            runCatching {
                val peer = authRepo.getProfile(peerId)
                val presence = authRepo.getPresencesByIds(listOf(peerId))[peerId]
                val isFriend = _uiState.value.friends.any { it.profile.id == peerId }
                _uiState.value = _uiState.value.copy(
                    activePeerProfile = peer,
                    activePeerPresence = presence,
                    activePeerIsFriend = isFriend
                )
            }
            reloadActiveConversationMessages()
        }
    }

    fun closeActiveChat() {
        val convId = _uiState.value.activeConversationId
        if (convId != null) {
            viewModelScope.launch { chatRepo.setTyping(convId, false) }
        }
        audioRecorderPlayer.stopPlayback()
        _uiState.value = _uiState.value.copy(
            activeConversationId = null,
            activeMessages = emptyList(),
            activeReceipts = emptyMap(),
            activePeerTyping = false,
            replyToMessage = null
        )
    }

    private suspend fun reloadActiveConversationMessages() {
        val convId = _uiState.value.activeConversationId ?: return
        val myId = _uiState.value.session?.userId ?: return
        val myReadReceipts = _uiState.value.myProfile?.readReceiptsEnabled ?: true
        runCatching { chatRepo.loadMessages(convId) }
            .onSuccess { (msgs, receipts) ->
                _uiState.value = _uiState.value.copy(
                    activeMessages = msgs,
                    activeReceipts = receipts
                )
                val peerMsgs = msgs.filter { it.senderId != myId }
                if (peerMsgs.isNotEmpty()) {
                    chatRepo.markConversationRead(convId, peerMsgs, myReadReceipts)
                }
            }
    }

    fun onComposerTextChanged(text: String) {
        val convId = _uiState.value.activeConversationId ?: return
        typingDebounceJob?.cancel()
        if (text.isNotBlank()) {
            viewModelScope.launch { chatRepo.setTyping(convId, true) }
            typingDebounceJob = viewModelScope.launch {
                delay(2_200L)
                chatRepo.setTyping(convId, false)
            }
        } else {
            viewModelScope.launch { chatRepo.setTyping(convId, false) }
        }
    }

    fun setReplyTarget(message: ChatMessage?) {
        _uiState.value = _uiState.value.copy(replyToMessage = message)
    }

    fun sendTextMessage(text: String) {
        val clean = text.trim()
        val convId = _uiState.value.activeConversationId ?: return
        val peerId = _uiState.value.activePeerProfile?.id ?: return
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        val reply = _uiState.value.replyToMessage
        if (clean.isEmpty()) return

        _uiState.value = _uiState.value.copy(replyToMessage = null)
        viewModelScope.launch {
            runCatching { chatRepo.sendTextMessage(convId, peerId, myName, clean, reply) }
                .onSuccess {
                    reloadActiveConversationMessages()
                    refreshConversations()
                }
                .onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun sendUriAttachment(context: Context, uri: Uri, type: String) {
        val convId = _uiState.value.activeConversationId ?: return
        val peerId = _uiState.value.activePeerProfile?.id ?: return
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        val reply = _uiState.value.replyToMessage

        _uiState.value = _uiState.value.copy(replyToMessage = null)
        viewModelScope.launch {
            val defaultMime = when (type) {
                "image" -> "image/jpeg"
                "video" -> "video/mp4"
                else -> "application/octet-stream"
            }
            val fileData = UriFileReader.readUri(context, uri, defaultMime)
            if (fileData == null) {
                _uiState.value = _uiState.value.copy(errorMessage = "Could not read selected file")
                return@launch
            }
            runCatching {
                chatRepo.sendMediaMessage(
                    conversationId = convId,
                    peerUserId = peerId,
                    senderName = myName,
                    type = type,
                    bytes = fileData.bytes,
                    fileName = fileData.fileName,
                    mimeType = fileData.mimeType,
                    replyTo = reply
                )
            }.onSuccess {
                reloadActiveConversationMessages()
                refreshConversations()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(errorMessage = e.message)
            }
        }
    }

    fun stopAndSendVoiceMessage() {
        val recorded = audioRecorderPlayer.finishRecording() ?: return
        val convId = _uiState.value.activeConversationId ?: return
        val peerId = _uiState.value.activePeerProfile?.id ?: return
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        val reply = _uiState.value.replyToMessage

        _uiState.value = _uiState.value.copy(replyToMessage = null)
        viewModelScope.launch {
            runCatching {
                chatRepo.sendMediaMessage(
                    conversationId = convId,
                    peerUserId = peerId,
                    senderName = myName,
                    type = "voice",
                    bytes = recorded.bytes,
                    fileName = recorded.fileName,
                    mimeType = "audio/mp4",
                    audioDurationSec = recorded.durationSec,
                    waveform = recorded.waveform,
                    replyTo = reply
                )
            }.onSuccess {
                reloadActiveConversationMessages()
                refreshConversations()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(errorMessage = e.message)
            }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        val peerId = _uiState.value.activePeerProfile?.id ?: return
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        viewModelScope.launch {
            runCatching { chatRepo.toggleReaction(message, emoji, peerId, myName) }
                .onSuccess { reloadActiveConversationMessages() }
                .onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun deleteMessage(message: ChatMessage, forEveryone: Boolean) {
        viewModelScope.launch {
            runCatching {
                if (forEveryone) {
                    chatRepo.deleteMessageForEveryone(message.id)
                } else {
                    chatRepo.deleteMessageForMe(message)
                }
            }.onSuccess {
                reloadActiveConversationMessages()
                refreshConversations()
            }.onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun forwardMessageToPeer(message: ChatMessage, targetPeerId: String) {
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        viewModelScope.launch {
            runCatching {
                val convId = chatRepo.getOrCreateDirectConversation(targetPeerId)
                chatRepo.forwardMessage(message, convId, targetPeerId, myName)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(bannerMessage = "Message forwarded")
                refreshConversations()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(errorMessage = e.message)
            }
        }
    }

    fun downloadMediaMessage(url: String, fileName: String, mimeType: String) {
        viewModelScope.launch {
            val ok = audioRecorderPlayer.downloadFileToDevice(url, fileName, mimeType)
            _uiState.value = _uiState.value.copy(
                bannerMessage = if (ok) "Saved to Downloads/PINGORA" else "Download failed"
            )
        }
    }

    // STATUSES
    fun createTextStatus(text: String, bgColorHex: String, privacy: PrivacyOption) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            runCatching { statusRepo.createTextStatus(text, bgColorHex, privacy) }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(isLoading = false, bannerMessage = "Status posted")
                    refreshStatuses()
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
                }
        }
    }

    fun createMediaStatus(context: Context, uri: Uri, type: String, caption: String, privacy: PrivacyOption) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val fileData = UriFileReader.readUri(
                context,
                uri,
                if (type == "video") "video/mp4" else "image/jpeg"
            )
            if (fileData == null) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Unable to read media")
                return@launch
            }
            runCatching {
                statusRepo.createMediaStatus(type, fileData.bytes, fileData.fileName, fileData.mimeType, caption, privacy)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(isLoading = false, bannerMessage = "Status posted")
                refreshStatuses()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
            }
        }
    }

    fun markStatusViewed(statusId: String) {
        viewModelScope.launch {
            runCatching { statusRepo.markStatusViewed(statusId) }
        }
    }

    fun loadStatusViewers(statusId: String) {
        viewModelScope.launch {
            runCatching { statusRepo.getStatusViewers(statusId) }
                .onSuccess { viewers -> _uiState.value = _uiState.value.copy(statusViewers = viewers) }
        }
    }

    fun reactToStatus(status: UserStatus, emoji: String) {
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        viewModelScope.launch {
            runCatching { statusRepo.reactToStatus(status, emoji, myName) }
                .onSuccess { _uiState.value = _uiState.value.copy(bannerMessage = "Reacted $emoji") }
        }
    }

    fun replyToStatus(status: UserStatus, replyText: String) {
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        if (replyText.isBlank()) return
        viewModelScope.launch {
            runCatching { statusRepo.replyToStatus(status, replyText, myName) }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(bannerMessage = "Reply sent")
                    refreshConversations()
                }
                .onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            runCatching { statusRepo.deleteStatus(statusId) }
                .onSuccess { refreshStatuses() }
        }
    }

    // PROFILE & FRIENDS
    fun updateProfile(displayName: String, userCode: String, bio: String, availability: AvailabilityStatus) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            runCatching { authRepo.updateProfile(displayName, userCode, bio, availability) }
                .onSuccess { updated ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        myProfile = updated,
                        bannerMessage = "Profile saved"
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
                }
        }
    }

    fun uploadAvatar(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val fileData = UriFileReader.readUri(context, uri, "image/jpeg")
            if (fileData == null) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Unable to read image")
                return@launch
            }
            runCatching { authRepo.uploadAvatar(fileData.bytes, fileData.mimeType) }
                .onSuccess { updated ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        myProfile = updated,
                        bannerMessage = "Profile photo updated"
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
                }
        }
    }

    fun updatePrivacy(
        lastSeen: PrivacyOption,
        online: PrivacyOption,
        photo: PrivacyOption,
        status: PrivacyOption,
        readReceipts: Boolean
    ) {
        viewModelScope.launch {
            runCatching { authRepo.updatePrivacySettings(lastSeen, online, photo, status, readReceipts) }
                .onSuccess { updated ->
                    _uiState.value = _uiState.value.copy(
                        myProfile = updated,
                        bannerMessage = "Privacy settings updated"
                    )
                }
                .onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            runCatching { authRepo.searchUsers(query) }
                .onSuccess { list -> _uiState.value = _uiState.value.copy(searchResults = list) }
                .onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun loadInspectedProfile(userId: String) {
        viewModelScope.launch {
            runCatching {
                val profile = authRepo.getProfile(userId)
                val presence = authRepo.getPresencesByIds(listOf(userId))[userId]
                val isFriend = _uiState.value.friends.any { it.profile.id == userId }
                _uiState.value = _uiState.value.copy(
                    inspectedProfile = profile,
                    inspectedPresence = presence,
                    inspectedIsFriend = isFriend
                )
            }
        }
    }

    fun sendFriendRequest(targetUserId: String) {
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        viewModelScope.launch {
            runCatching { friendsRepo.sendFriendRequest(targetUserId, myName) }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(bannerMessage = "Friend request sent")
                    refreshFriends()
                }
                .onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun acceptFriendRequest(requestId: String) {
        viewModelScope.launch {
            runCatching { friendsRepo.acceptFriendRequest(requestId) }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(bannerMessage = "Friend request accepted")
                    refreshFriends()
                    refreshStatuses()
                }
                .onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun rejectOrCancelFriendRequest(requestId: String) {
        viewModelScope.launch {
            runCatching { friendsRepo.rejectOrCancelRequest(requestId) }
                .onSuccess { refreshFriends() }
        }
    }

    fun removeFriend(friendId: String) {
        viewModelScope.launch {
            runCatching { friendsRepo.removeFriend(friendId) }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        bannerMessage = "Friend removed",
                        inspectedIsFriend = false
                    )
                    refreshFriends()
                }
        }
    }

    fun blockUser(targetId: String, reason: String = "", report: Boolean = false) {
        viewModelScope.launch {
            runCatching { friendsRepo.blockAndOptionallyReport(targetId, reason, report) }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        bannerMessage = if (report) "User blocked and reported" else "User blocked"
                    )
                    refreshFriends()
                    refreshConversations()
                }
                .onFailure { e -> _uiState.value = _uiState.value.copy(errorMessage = e.message) }
        }
    }

    fun unblockUser(targetId: String) {
        viewModelScope.launch {
            runCatching { friendsRepo.unblockUser(targetId) }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(bannerMessage = "User unblocked")
                    refreshFriends()
                }
        }
    }

    fun markNotificationsRead() {
        viewModelScope.launch {
            runCatching { callNotifRepo.markAllNotificationsRead() }
                .onSuccess { refreshNotifications() }
        }
    }

    // WEBRTC CALLING
    fun startOutgoingCall(peer: UserProfile, isVideo: Boolean) {
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        viewModelScope.launch {
            runCatching { callNotifRepo.createCallRecord(peer.id, if (isVideo) "video" else "voice", myName) }
                .onSuccess { record ->
                    _uiState.value = _uiState.value.copy(
                        activeCall = ActiveCallUiState(
                            phase = CallScreenPhase.OUTGOING_RINGING,
                            callId = record.id,
                            peer = peer,
                            isVideo = isVideo,
                            isOutgoing = true,
                            durationSec = 0
                        )
                    )
                    val iceServers = callNotifRepo.fetchTurnIceServers()
                    webRtcCallManager.startSession(
                        isVideoCall = isVideo,
                        isCaller = true,
                        iceServers = iceServers,
                        onLocalSdp = { type, sdpJson ->
                            viewModelScope.launch {
                                callNotifRepo.sendCallSignal(record.id, peer.id, type, sdpJson)
                            }
                        },
                        onIceCandidate = { iceJson ->
                            viewModelScope.launch {
                                callNotifRepo.sendCallSignal(record.id, peer.id, "ice", iceJson)
                            }
                        },
                        onConnected = {
                            onWebRtcConnected(record.id)
                        },
                        onDisconnected = {
                            endActiveCall()
                        }
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(errorMessage = e.message)
                }
        }
    }

    private suspend fun handleIncomingCallSignal(signal: CallSignal) {
        val currentCall = _uiState.value.activeCall
        when (signal.signalType) {
            "offer" -> {
                if (currentCall.phase == CallScreenPhase.IDLE) {
                    pendingIncomingOfferSignal = signal
                    val caller = authRepo.getProfile(signal.senderId)
                    val records = callNotifRepo.getCallHistory()
                    val matchingRecord = records.firstOrNull { it.record.id == signal.callId }?.record
                    val isVideo = matchingRecord?.callType == "video" || signal.payload.contains("m=video")
                    _uiState.value = _uiState.value.copy(
                        activeCall = ActiveCallUiState(
                            phase = CallScreenPhase.INCOMING_RINGING,
                            callId = signal.callId,
                            peer = caller,
                            isVideo = isVideo,
                            isOutgoing = false,
                            durationSec = 0
                        )
                    )
                    if (_uiState.value.notificationsEnabled) {
                        notificationHelper.showNotification(
                            id = signal.callId.hashCode(),
                            type = "incoming_call",
                            title = "Incoming ${if (isVideo) "Video" else "Voice"} Call",
                            body = "${caller?.displayName ?: "Someone"} is calling..."
                        )
                    }
                }
            }
            "answer", "ice" -> {
                if (currentCall.callId == signal.callId) {
                    webRtcCallManager.handleRemoteSignal(signal)
                }
            }
            "hangup", "reject" -> {
                if (currentCall.callId == signal.callId) {
                    cleanupCallLocally()
                    refreshCallHistory()
                }
            }
        }
    }

    fun acceptIncomingCall() {
        val call = _uiState.value.activeCall
        val peer = call.peer ?: return
        val offerSignal = pendingIncomingOfferSignal
        viewModelScope.launch {
            callNotifRepo.updateCallStatus(call.callId, "connected")
            _uiState.value = _uiState.value.copy(
                activeCall = call.copy(phase = CallScreenPhase.CONNECTED)
            )
            startCallTimer()
            val iceServers = callNotifRepo.fetchTurnIceServers()
            webRtcCallManager.startSession(
                isVideoCall = call.isVideo,
                isCaller = false,
                iceServers = iceServers,
                onLocalSdp = { type, sdpJson ->
                    viewModelScope.launch {
                        callNotifRepo.sendCallSignal(call.callId, peer.id, type, sdpJson)
                    }
                },
                onIceCandidate = { iceJson ->
                    viewModelScope.launch {
                        callNotifRepo.sendCallSignal(call.callId, peer.id, "ice", iceJson)
                    }
                },
                onConnected = { onWebRtcConnected(call.callId) },
                onDisconnected = { endActiveCall() }
            )
            val allSignals = callNotifRepo.getSignalsForCall(call.callId)
            val offer = offerSignal ?: allSignals.firstOrNull { it.signalType == "offer" }
            if (offer != null) {
                webRtcCallManager.handleRemoteSignal(offer)
            }
            allSignals.filter { it.signalType == "ice" && it.senderId == peer.id }
                .forEach { webRtcCallManager.handleRemoteSignal(it) }
        }
    }

    fun rejectIncomingCall() {
        val call = _uiState.value.activeCall
        val peer = call.peer
        viewModelScope.launch {
            if (call.callId.isNotBlank()) {
                callNotifRepo.updateCallStatus(call.callId, "rejected")
                if (peer != null) {
                    runCatching { callNotifRepo.sendCallSignal(call.callId, peer.id, "reject", "{}") }
                }
            }
            cleanupCallLocally()
            refreshCallHistory()
        }
    }

    fun endActiveCall() {
        val call = _uiState.value.activeCall
        val peer = call.peer
        val myName = _uiState.value.myProfile?.displayName ?: "Someone"
        viewModelScope.launch {
            if (call.callId.isNotBlank()) {
                val finalStatus = if (call.phase == CallScreenPhase.CONNECTED) "ended" else "missed"
                callNotifRepo.updateCallStatus(call.callId, finalStatus, call.durationSec)
                if (peer != null) {
                    runCatching { callNotifRepo.sendCallSignal(call.callId, peer.id, "hangup", "{}") }
                    if (finalStatus == "missed" && call.isOutgoing) {
                        callNotifRepo.sendMissedCallNotification(peer.id, myName, call.callId)
                    }
                }
            }
            cleanupCallLocally()
            refreshCallHistory()
        }
    }

    private fun onWebRtcConnected(callId: String) {
        if (_uiState.value.activeCall.callId != callId) return
        viewModelScope.launch {
            callNotifRepo.updateCallStatus(callId, "connected")
            _uiState.value = _uiState.value.copy(
                activeCall = _uiState.value.activeCall.copy(phase = CallScreenPhase.CONNECTED)
            )
            startCallTimer()
        }
    }

    private fun startCallTimer() {
        if (callTimerJob?.isActive == true) return
        callTimerJob = viewModelScope.launch {
            while (_uiState.value.activeCall.phase == CallScreenPhase.CONNECTED) {
                delay(1000L)
                val curr = _uiState.value.activeCall
                _uiState.value = _uiState.value.copy(
                    activeCall = curr.copy(durationSec = curr.durationSec + 1)
                )
            }
        }
    }

    private fun cleanupCallLocally() {
        callTimerJob?.cancel()
        callTimerJob = null
        pendingIncomingOfferSignal = null
        webRtcCallManager.release()
        _uiState.value = _uiState.value.copy(activeCall = ActiveCallUiState())
    }

    override fun onCleared() {
        super.onCleared()
        audioRecorderPlayer.cancelRecording()
        audioRecorderPlayer.stopPlayback()
        webRtcCallManager.release()
        realtimeClient.disconnect()
    }
}
