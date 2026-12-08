package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.ChatMessage
import com.example.data.model.UserProfile
import com.example.media.AudioRecorderPlayer
import com.example.media.PlaybackState
import com.example.media.RecordingState
import com.example.media.UriFileReader
import com.example.ui.components.ChatMessageBubbleRow
import com.example.ui.components.CircleGlassIconButton
import com.example.ui.components.PingoraAvatar
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.PingoraUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    uiState: PingoraUiState,
    recordingState: RecordingState,
    playbackState: PlaybackState,
    audioRecorderPlayer: AudioRecorderPlayer,
    onBack: () -> Unit,
    onOpenPeerProfile: (String) -> Unit,
    onStartVoiceCall: (UserProfile) -> Unit,
    onStartVideoCall: (UserProfile) -> Unit,
    onTextChanged: (String) -> Unit,
    onSendText: (String) -> Unit,
    onSendUriAttachment: (Context, Uri, String) -> Unit,
    onFinishVoiceRecording: () -> Unit,
    onSetReplyTarget: (ChatMessage?) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onDeleteMessage: (ChatMessage, Boolean) -> Unit,
    onForwardMessage: (ChatMessage, String) -> Unit,
    onDownloadMedia: (String, String, String) -> Unit,
    onGetMediaAuthHeaders: suspend () -> Map<String, String> = { emptyMap() },
    onBlockUser: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val colors = PingoraTheme.colors
    val peer = uiState.activePeerProfile
    val myId = uiState.session?.userId.orEmpty()
    val messages = uiState.activeMessages
    val listState = rememberLazyListState()

    var messageText by remember { mutableStateOf("") }
    var showEmojiTray by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }
    var selectedMessageForMenu by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var previewMediaMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showMicHint by remember { mutableStateOf(true) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    // Launchers
    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { onSendUriAttachment(context, it, "image") }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { onSendUriAttachment(context, it, "video") }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { onSendUriAttachment(context, it, "document") }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            pendingCameraUri?.let { onSendUriAttachment(context, it, "image") }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(context, "Mic ready — hold the mic button to record", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Microphone permission is needed for voice messages", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, _) = UriFileReader.createCameraTempUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    val launchCamera: () -> Unit = {
        val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (hasCamera) {
            val (uri, _) = UriFileReader.createCameraTempUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            Surface(
                color = colors.surfaceGlass,
                border = BorderStroke(0.5.dp, colors.glassBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary
                        )
                    }

                    val peerOnline = peer != null && TimeAndPrivacyUtils.isPeerOnlineVisible(
                        uiState.myProfile,
                        peer,
                        uiState.activePeerPresence,
                        uiState.activePeerIsFriend
                    )
                    val peerAvatar = peer?.let {
                        TimeAndPrivacyUtils.visibleAvatarUrl(it, false, uiState.activePeerIsFriend)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = peer != null) {
                                peer?.id?.let(onOpenPeerProfile)
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PingoraAvatar(
                            imageUrl = peerAvatar,
                            displayName = peer?.displayName ?: "Chat",
                            size = 44.dp,
                            isOnline = peerOnline
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = peer?.displayName ?: "Loading...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (peer?.isVerified == true) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = "Verified",
                                        tint = colors.neonPurple,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            val subtitle = if (peer != null) {
                                TimeAndPrivacyUtils.formatPeerSubtitle(
                                    isTyping = uiState.activePeerTyping,
                                    viewerProfile = uiState.myProfile,
                                    peerProfile = peer,
                                    peerPresence = uiState.activePeerPresence,
                                    isFriend = uiState.activePeerIsFriend
                                )
                            } else ""

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!uiState.activePeerTyping && peerOnline) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.onlineGreen)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (uiState.activePeerTyping) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = when {
                                        uiState.activePeerTyping -> colors.electricMagenta
                                        peerOnline -> colors.onlineGreen
                                        else -> colors.textSecondary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    CircleGlassIconButton(
                        icon = Icons.Default.Call,
                        contentDescription = "Voice Call",
                        onClick = { peer?.let(onStartVoiceCall) },
                        testTag = "chat_voice_call_button"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    CircleGlassIconButton(
                        icon = Icons.Default.Videocam,
                        contentDescription = "Video Call",
                        onClick = { peer?.let(onStartVideoCall) },
                        testTag = "chat_video_call_button"
                    )
                    Box {
                        IconButton(
                            onClick = { showHeaderMenu = true },
                            modifier = Modifier.testTag("chat_menu_button")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu", tint = colors.textPrimary)
                        }
                        DropdownMenu(
                            expanded = showHeaderMenu,
                            onDismissRequest = { showHeaderMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("View Profile") },
                                onClick = {
                                    showHeaderMenu = false
                                    peer?.id?.let(onOpenPeerProfile)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Block User") },
                                onClick = {
                                    showHeaderMenu = false
                                    peer?.id?.let { onBlockUser(it, false) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Block & Report", color = colors.unreadBadge) },
                                onClick = {
                                    showHeaderMenu = false
                                    peer?.id?.let { onBlockUser(it, true) }
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
                .navigationBarsPadding()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(messages, key = { _, m -> m.id }) { idx, msg ->
                    val currentDay = TimeAndPrivacyUtils.formatDateDivider(msg.createdAt)
                    val prevDay = if (idx > 0) TimeAndPrivacyUtils.formatDateDivider(messages[idx - 1].createdAt) else null
                    if (idx == 0 || currentDay != prevDay) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.surfaceCard,
                                border = BorderStroke(1.dp, colors.glassBorder)
                            ) {
                                Text(
                                    text = currentDay,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    val isOutgoing = msg.senderId == myId
                    val avatarUrl = if (isOutgoing) {
                        uiState.myProfile?.avatarUrl
                    } else {
                        peer?.let { TimeAndPrivacyUtils.visibleAvatarUrl(it, false, uiState.activePeerIsFriend) }
                    }
                    val senderName = if (isOutgoing) {
                        uiState.myProfile?.displayName ?: "Me"
                    } else {
                        peer?.displayName ?: "Friend"
                    }

                    ChatMessageBubbleRow(
                        message = msg,
                        isOutgoing = isOutgoing,
                        senderAvatarUrl = avatarUrl,
                        senderName = senderName,
                        receipt = uiState.activeReceipts[msg.id],
                        showReadReceipts = (uiState.myProfile?.readReceiptsEnabled != false) &&
                            (peer?.readReceiptsEnabled != false),
                        playbackState = playbackState,
                        onLongPress = { selectedMessageForMenu = msg },
                        onForwardClick = { forwardingMessage = msg },
                        onPlayVoice = {
                            msg.mediaUrl?.let { url ->
                                audioRecorderPlayer.togglePlayPause(msg.id, url, msg.audioDurationSec)
                            }
                        },
                        onCycleSpeed = { audioRecorderPlayer.cyclePlaybackSpeed() },
                        onDownloadMedia = {
                            msg.mediaUrl?.let { url ->
                                onDownloadMedia(
                                    url,
                                    msg.mediaName ?: "pingora_${msg.id}",
                                    if (msg.type == "voice") "audio/mp4" else "application/octet-stream"
                                )
                            }
                        },
                        onOpenMedia = { previewMediaMessage = msg },
                        onReactionClick = { emoji -> onToggleReaction(msg, emoji) }
                    )
                }
            }

            // Hold to record voice message floating pill hint (matching Reference Image 2)
            AnimatedVisibility(visible = showMicHint && !recordingState.isRecording && messageText.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceCard,
                        border = BorderStroke(1.dp, colors.glassBorder),
                        onClick = { showMicHint = false }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = colors.electricMagenta,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Hold to record voice message",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Reply Target Banner
            AnimatedVisibility(visible = uiState.replyToMessage != null) {
                val reply = uiState.replyToMessage
                Surface(
                    color = colors.surfaceCard,
                    border = BorderStroke(1.dp, colors.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Reply, contentDescription = null, tint = colors.electricMagenta)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (reply?.senderId == myId) "Replying to yourself" else "Replying to ${peer?.displayName ?: "message"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.electricMagenta
                            )
                            Text(
                                text = reply?.content?.ifBlank { reply.type.replaceFirstChar { it.uppercase() } } ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onSetReplyTarget(null) }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel reply", tint = colors.textSecondary)
                        }
                    }
                }
            }

            // Quick Emoji Picker Tray
            AnimatedVisibility(visible = showEmojiTray) {
                Surface(
                    color = colors.surfaceCard,
                    border = BorderStroke(1.dp, colors.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        listOf("😀", "😍", "🔥", "❤️", "😂", "😎", "👍", "🙏", "🎉", "😢").forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 24.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        messageText += emoji
                                        onTextChanged(messageText)
                                    }
                                    .padding(4.dp)
                            )
                        }
                    }
                }
            }

            // Live Voice Recording Overlay Bar
            if (recordingState.isRecording) {
                Surface(
                    color = colors.surfaceCard,
                    border = BorderStroke(1.dp, colors.neonPurple),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors.unreadBadge)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = TimeAndPrivacyUtils.formatDuration(recordingState.elapsedSec),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            recordingState.liveWaveform.forEach { amp ->
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height((6 + amp * 18).dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(colors.electricMagenta)
                                )
                            }
                        }
                        IconButton(onClick = { audioRecorderPlayer.cancelRecording() }) {
                            Icon(Icons.Default.Delete, contentDescription = "Cancel recording", tint = colors.unreadBadge)
                        }
                        Surface(
                            shape = CircleShape,
                            color = colors.neonPurple,
                            onClick = onFinishVoiceRecording,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send voice message",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                // Bottom Composer (Faithfully matching Reference Image 2)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.neonPurple,
                            onClick = { showAttachmentSheet = true },
                            modifier = Modifier
                                .size(46.dp)
                                .testTag("chat_attach_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, contentDescription = "Attachments", tint = Color.White)
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = colors.surfaceCard,
                            border = BorderStroke(1.dp, colors.glassBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (messageText.isEmpty()) {
                                        Text(
                                            text = "Type a message...",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = colors.textSecondary
                                        )
                                    }
                                    BasicTextField(
                                        value = messageText,
                                        onValueChange = {
                                            messageText = it
                                            showMicHint = false
                                            onTextChanged(it)
                                        },
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                                        cursorBrush = SolidColor(colors.electricMagenta),
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("chat_message_input")
                                    )
                                }
                                IconButton(
                                    onClick = { showEmojiTray = !showEmojiTray },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEmotions,
                                        contentDescription = "Emoji",
                                        tint = if (showEmojiTray) colors.electricMagenta else colors.textSecondary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Hold-to-record Mic button
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.neonPurple)
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            val hasMic = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (!hasMic) {
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                return@detectTapGestures
                                            }
                                            showMicHint = false
                                            if (audioRecorderPlayer.startRecording()) {
                                                val released = tryAwaitRelease()
                                                if (released && audioRecorderPlayer.recordingState.value.isRecording) {
                                                    onFinishVoiceRecording()
                                                }
                                            }
                                        }
                                    )
                                }
                                .testTag("chat_mic_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Hold to record voice message",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Bottom Quick Media & Send Strip (Image 2 signature bar)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                imagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = "Pick image", tint = colors.textSecondary)
                        }
                        IconButton(
                            onClick = launchCamera,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "Camera", tint = colors.textSecondary)
                        }
                        IconButton(
                            onClick = { showEmojiTray = !showEmojiTray },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.EmojiEmotions, contentDescription = "Stickers & Emojis", tint = colors.textSecondary)
                        }
                        IconButton(
                            onClick = { docPickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Document", tint = colors.textSecondary)
                        }
                        VerticalDivider(
                            modifier = Modifier.height(22.dp),
                            color = colors.glassBorder
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.neonPurple,
                            onClick = {
                                if (messageText.isNotBlank()) {
                                    onSendText(messageText)
                                    messageText = ""
                                }
                            },
                            modifier = Modifier
                                .size(width = 52.dp, height = 38.dp)
                                .testTag("chat_send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Attachments Bottom Sheet
    if (showAttachmentSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachmentSheet = false },
            containerColor = colors.surfaceCard
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Share Media & Files", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    AttachmentOptionTile(Icons.Default.Image, "Photo") {
                        showAttachmentSheet = false
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    AttachmentOptionTile(Icons.Default.VideoLibrary, "Video") {
                        showAttachmentSheet = false
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                    AttachmentOptionTile(Icons.Default.CameraAlt, "Camera") {
                        showAttachmentSheet = false
                        launchCamera()
                    }
                    AttachmentOptionTile(Icons.Default.AttachFile, "Document") {
                        showAttachmentSheet = false
                        docPickerLauncher.launch(arrayOf("*/*"))
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Message Long-Press Action Sheet (React, Reply, Forward, Copy, Delete)
    selectedMessageForMenu?.let { msg ->
        ModalBottomSheet(
            onDismissRequest = { selectedMessageForMenu = null },
            containerColor = colors.surfaceCard
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("❤️", "😂", "😮", "😢", "🙏", "👍").forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 28.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onToggleReaction(msg, emoji)
                                    selectedMessageForMenu = null
                                }
                                .padding(6.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = colors.glassBorder)
                MessageMenuRow("Reply") {
                    onSetReplyTarget(msg)
                    selectedMessageForMenu = null
                }
                MessageMenuRow("Forward") {
                    forwardingMessage = msg
                    selectedMessageForMenu = null
                }
                if (msg.content.isNotBlank()) {
                    MessageMenuRow("Copy Text") {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("PINGORA message", msg.content))
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        selectedMessageForMenu = null
                    }
                }
                MessageMenuRow("Delete for me") {
                    onDeleteMessage(msg, false)
                    selectedMessageForMenu = null
                }
                if (msg.senderId == myId && !msg.deletedForEveryone) {
                    MessageMenuRow("Delete for everyone", isDestructive = true) {
                        onDeleteMessage(msg, true)
                        selectedMessageForMenu = null
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Forward Message Target Picker
    forwardingMessage?.let { msg ->
        ModalBottomSheet(
            onDismissRequest = { forwardingMessage = null },
            containerColor = colors.surfaceCard
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Forward to Friend", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(12.dp))
                if (uiState.friends.isEmpty()) {
                    Text(
                        text = "Add friends first to forward messages.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                } else {
                    uiState.friends.forEach { friend ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onForwardMessage(msg, friend.profile.id)
                                    forwardingMessage = null
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PingoraAvatar(
                                imageUrl = friend.profile.avatarUrl,
                                displayName = friend.profile.displayName,
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = friend.profile.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Full-Screen Image / Video Preview Dialog
    previewMediaMessage?.let { mediaMsg ->
        Dialog(
            onDismissRequest = { previewMediaMessage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                if (mediaMsg.type == "video" && !mediaMsg.mediaUrl.isNullOrBlank()) {
                    var authHeaders by remember(mediaMsg.mediaUrl) { mutableStateOf<Map<String, String>?>(null) }
                    LaunchedEffect(mediaMsg.mediaUrl) {
                        authHeaders = onGetMediaAuthHeaders()
                    }
                    val headers = authHeaders
                    if (headers != null) {
                        val exoPlayer = remember(mediaMsg.mediaUrl, headers) {
                            val httpFactory = DefaultHttpDataSource.Factory()
                                .setDefaultRequestProperties(headers)
                            val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
                            ExoPlayer.Builder(context)
                                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                                .build()
                                .apply {
                                    setMediaItem(MediaItem.fromUri(mediaMsg.mediaUrl))
                                    prepare()
                                    playWhenReady = true
                                }
                        }
                        DisposableEffect(exoPlayer) {
                            onDispose { exoPlayer.release() }
                        }
                        AndroidView(
                            factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer } },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else if (!mediaMsg.mediaUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = mediaMsg.mediaUrl,
                        contentDescription = "Media preview",
                        modifier = Modifier.fillMaxSize()
                    )
                }

                IconButton(
                    onClick = { previewMediaMessage = null },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(12.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun AttachmentOptionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = PingoraTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = colors.neonPurple.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, colors.neonPurple),
            modifier = Modifier.size(54.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = colors.electricMagenta)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
    }
}

@Composable
private fun MessageMenuRow(
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = PingoraTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (isDestructive) colors.unreadBadge else colors.textPrimary
        )
    }
}
