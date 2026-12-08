package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.UserStatus
import com.example.ui.components.PingoraAvatar
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.PingoraUiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusViewerScreen(
    ownerId: String,
    uiState: PingoraUiState,
    onBack: () -> Unit,
    onMarkViewed: (statusId: String) -> Unit,
    onLoadViewers: (statusId: String) -> Unit,
    onReactToStatus: (UserStatus, String) -> Unit,
    onReplyToStatus: (UserStatus, String) -> Unit,
    onDeleteStatus: (statusId: String) -> Unit,
    onGetMediaAuthHeaders: suspend () -> Map<String, String> = { emptyMap() }
) {
    val context = LocalContext.current
    val colors = PingoraTheme.colors
    val myId = uiState.session?.userId.orEmpty()

    val group = remember(ownerId, uiState.myStatusGroup, uiState.otherStatusGroups) {
        if (uiState.myStatusGroup?.owner?.id == ownerId) uiState.myStatusGroup
        else uiState.otherStatusGroups.firstOrNull { it.owner.id == ownerId }
    }

    val statuses = group?.statuses.orEmpty()
    var currentIndex by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var showViewersSheet by remember { mutableStateOf(false) }

    if (group == null || statuses.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val safeIndex = currentIndex.coerceIn(0, statuses.lastIndex)
    val currentStatus = statuses[safeIndex]
    val isMine = group.owner.id == myId

    LaunchedEffect(currentStatus.id) {
        progress = 0f
        if (!isMine) {
            onMarkViewed(currentStatus.id)
        } else {
            onLoadViewers(currentStatus.id)
        }
    }

    // Auto-advance timer for image & text statuses
    LaunchedEffect(currentStatus.id, isPaused) {
        if (currentStatus.type == "video") return@LaunchedEffect
        val totalMs = 6_000L
        val tickMs = 50L
        while (progress < 1f) {
            if (!isPaused) {
                progress += tickMs.toFloat() / totalMs.toFloat()
            }
            delay(tickMs)
        }
        if (safeIndex < statuses.lastIndex) {
            currentIndex = safeIndex + 1
        } else {
            onBack()
        }
    }

    val bgColor = remember(currentStatus.backgroundColor) {
        runCatching { Color(android.graphics.Color.parseColor(currentStatus.backgroundColor)) }
            .getOrDefault(Color(0xFF6C2BD9))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (currentStatus.type == "text") bgColor else Color.Black)
    ) {
        // Content Layer
        when (currentStatus.type) {
            "text" -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = currentStatus.textContent,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 28.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }
            "video" -> {
                val url = currentStatus.mediaUrl.orEmpty()
                var authHeaders by remember(url) { mutableStateOf<Map<String, String>?>(null) }
                LaunchedEffect(url) {
                    authHeaders = onGetMediaAuthHeaders()
                }
                val headers = authHeaders
                if (headers != null && url.isNotBlank()) {
                    val exoPlayer = remember(url, headers) {
                        val httpFactory = DefaultHttpDataSource.Factory()
                            .setDefaultRequestProperties(headers)
                        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
                        ExoPlayer.Builder(context)
                            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                            .build()
                            .apply {
                                setMediaItem(MediaItem.fromUri(url))
                                prepare()
                                playWhenReady = true
                            }
                    }
                    DisposableEffect(exoPlayer) {
                        onDispose { exoPlayer.release() }
                    }
                    AndroidView(
                        factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer; useController = false } },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            else -> {
                AsyncImage(
                    model = currentStatus.mediaUrl,
                    contentDescription = "Status media",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Left / Right Tap Navigation Zones + Long-press Pause
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .pointerInput(safeIndex) {
                        detectTapGestures(
                            onPress = {
                                isPaused = true
                                tryAwaitRelease()
                                isPaused = false
                            },
                            onTap = {
                                if (safeIndex > 0) currentIndex = safeIndex - 1 else progress = 0f
                            }
                        )
                    }
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .pointerInput(safeIndex, statuses.size) {
                        detectTapGestures(
                            onPress = {
                                isPaused = true
                                tryAwaitRelease()
                                isPaused = false
                            },
                            onTap = {
                                if (safeIndex < statuses.lastIndex) {
                                    currentIndex = safeIndex + 1
                                } else {
                                    onBack()
                                }
                            }
                        )
                    }
            )
        }

        // Top Progress Segments & Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                statuses.forEachIndexed { idx, _ ->
                    val segProgress = when {
                        idx < safeIndex -> 1f
                        idx == safeIndex -> progress.coerceIn(0f, 1f)
                        else -> 0f
                    }
                    LinearProgressIndicator(
                        progress = { segProgress },
                        color = colors.electricMagenta,
                        trackColor = Color.White.copy(alpha = 0.3f),
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PingoraAvatar(
                    imageUrl = group.owner.avatarUrl,
                    displayName = group.owner.displayName,
                    size = 40.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isMine) "My Status" else group.owner.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = TimeAndPrivacyUtils.formatRelativeAgo(currentStatus.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
                if (isMine) {
                    IconButton(onClick = {
                        onDeleteStatus(currentStatus.id)
                        onBack()
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete status", tint = Color.White)
                    }
                }
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }

        // Bottom Controls: Viewers List (Own Status) OR Emoji Reactions + Reply (Friend Status)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (currentStatus.caption.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Text(
                        text = currentStatus.caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            if (isMine) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, colors.glassBorder),
                    onClick = {
                        onLoadViewers(currentStatus.id)
                        showViewersSheet = true
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = "Seen by", tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${uiState.statusViewers.size} Views",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            } else {
                // Quick Emoji Reactions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("❤️", "🔥", "😍", "😂", "👏", "😮").forEach { emoji ->
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            onClick = { onReactToStatus(currentStatus, emoji) }
                        ) {
                            Text(
                                text = emoji,
                                fontSize = 22.sp,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }

                // Reply to status bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (replyText.isEmpty()) {
                                Text(
                                    text = "Reply to status...",
                                    color = Color.White.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            BasicTextField(
                                value = replyText,
                                onValueChange = {
                                    replyText = it
                                    isPaused = it.isNotEmpty()
                                },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                cursorBrush = SolidColor(colors.electricMagenta),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = colors.neonPurple,
                        onClick = {
                            if (replyText.isNotBlank()) {
                                onReplyToStatus(currentStatus, replyText)
                                replyText = ""
                                isPaused = false
                            }
                        },
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send status reply",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    if (showViewersSheet) {
        ModalBottomSheet(
            onDismissRequest = { showViewersSheet = false },
            containerColor = colors.surfaceCard
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Viewed by ${uiState.statusViewers.size}",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (uiState.statusViewers.isEmpty()) {
                    Text(
                        text = "No one has viewed this status yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                } else {
                    uiState.statusViewers.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PingoraAvatar(
                                imageUrl = entry.viewerProfile.avatarUrl,
                                displayName = entry.viewerProfile.displayName,
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.viewerProfile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = TimeAndPrivacyUtils.formatRelativeAgo(entry.view.viewedAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            if (!entry.view.reactionEmoji.isNullOrBlank()) {
                                Text(text = entry.view.reactionEmoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
