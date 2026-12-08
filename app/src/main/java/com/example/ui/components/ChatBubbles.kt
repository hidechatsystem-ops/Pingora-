package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.ChatMessage
import com.example.data.model.MessageReceipt
import com.example.media.PlaybackState
import com.example.ui.theme.PingoraTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatMessageBubbleRow(
    message: ChatMessage,
    isOutgoing: Boolean,
    senderAvatarUrl: String?,
    senderName: String,
    receipt: MessageReceipt?,
    showReadReceipts: Boolean,
    playbackState: PlaybackState,
    onLongPress: () -> Unit,
    onForwardClick: () -> Unit,
    onPlayVoice: () -> Unit,
    onCycleSpeed: () -> Unit,
    onDownloadMedia: () -> Unit,
    onOpenMedia: () -> Unit,
    onReactionClick: (String) -> Unit
) {
    val colors = PingoraTheme.colors
    val reactions = TimeAndPrivacyUtils.parseReactions(message.reactionsJson)
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isOutgoing) 20.dp else 6.dp,
        bottomEnd = if (isOutgoing) 6.dp else 20.dp
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            if (!isOutgoing) {
                PingoraAvatar(
                    imageUrl = senderAvatarUrl,
                    displayName = senderName,
                    size = 30.dp,
                    hasGlowBorder = false
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            if (isOutgoing && (message.type == "image" || message.type == "video")) {
                ForwardCircleButton(onClick = onForwardClick)
                Spacer(modifier = Modifier.width(8.dp))
            }

            Box(
                modifier = Modifier
                    .widthIn(max = 278.dp)
                    .clip(bubbleShape)
                    .let { mod ->
                        if (isOutgoing) {
                            mod.background(colors.outgoingBubbleBrush)
                        } else {
                            mod.background(colors.incomingBubble)
                        }
                    }
                    .combinedClickable(
                        onClick = {
                            if (message.type == "image" || message.type == "video" || message.type == "document") {
                                onOpenMedia()
                            }
                        },
                        onLongClick = onLongPress
                    )
                    .padding(
                        horizontal = if (message.type == "image" || message.type == "video") 6.dp else 14.dp,
                        vertical = if (message.type == "image" || message.type == "video") 6.dp else 10.dp
                    )
            ) {
                Column {
                    if (message.isForwarded) {
                        Text(
                            text = "Forwarded",
                            style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                            color = if (isOutgoing) Color.White.copy(alpha = 0.78f) else colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    if (!message.replyPreview.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.24f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(26.dp)
                                        .background(colors.electricMagenta, RoundedCornerShape(2.dp))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = message.replyPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    when {
                        message.deletedForEveryone -> {
                            Text(
                                text = "This message was deleted",
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = if (isOutgoing) Color.White.copy(alpha = 0.72f) else colors.textSecondary
                            )
                            TimestampAndTicksRow(
                                createdAt = message.createdAt,
                                isOutgoing = isOutgoing,
                                receipt = receipt,
                                showReadReceipts = showReadReceipts,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }

                        message.type == "voice" -> {
                            VoiceBubbleContent(
                                message = message,
                                isOutgoing = isOutgoing,
                                playbackState = playbackState,
                                receipt = receipt,
                                showReadReceipts = showReadReceipts,
                                onPlayPause = onPlayVoice,
                                onCycleSpeed = onCycleSpeed,
                                onDownload = onDownloadMedia
                            )
                        }

                        message.type == "image" -> {
                            Box {
                                AsyncImage(
                                    model = message.mediaUrl,
                                    contentDescription = "Shared photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.Black.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                ) {
                                    TimestampAndTicksRow(
                                        createdAt = message.createdAt,
                                        isOutgoing = isOutgoing,
                                        receipt = receipt,
                                        showReadReceipts = showReadReceipts,
                                        forceWhite = true,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        message.type == "video" -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF100B1C)),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.neonPurple.copy(alpha = 0.9f),
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Play video",
                                            tint = Color.White,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = message.mediaName ?: "Video",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp)
                                )
                                TimestampAndTicksRow(
                                    createdAt = message.createdAt,
                                    isOutgoing = isOutgoing,
                                    receipt = receipt,
                                    showReadReceipts = showReadReceipts,
                                    forceWhite = true,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                )
                            }
                        }

                        message.type == "document" -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.25f),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Description,
                                            contentDescription = "Document",
                                            tint = Color.White
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = message.mediaName ?: "Document",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isOutgoing) Color.White else colors.incomingBubbleText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatBytes(message.mediaSize),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOutgoing) Color.White.copy(alpha = 0.72f) else colors.textSecondary
                                    )
                                }
                                IconButton(onClick = onDownloadMedia) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = "Download document",
                                        tint = Color.White
                                    )
                                }
                            }
                            TimestampAndTicksRow(
                                createdAt = message.createdAt,
                                isOutgoing = isOutgoing,
                                receipt = receipt,
                                showReadReceipts = showReadReceipts,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }

                        else -> {
                            Text(
                                text = message.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isOutgoing) Color.White else colors.incomingBubbleText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            TimestampAndTicksRow(
                                createdAt = message.createdAt,
                                isOutgoing = isOutgoing,
                                receipt = receipt,
                                showReadReceipts = showReadReceipts,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }

            if (!isOutgoing && (message.type == "image" || message.type == "video")) {
                Spacer(modifier = Modifier.width(8.dp))
                ForwardCircleButton(onClick = onForwardClick)
            }

            if (isOutgoing) {
                Spacer(modifier = Modifier.width(8.dp))
                PingoraAvatar(
                    imageUrl = senderAvatarUrl,
                    displayName = senderName,
                    size = 30.dp,
                    hasGlowBorder = false
                )
            }
        }

        if (reactions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.padding(
                    start = if (isOutgoing) 0.dp else 40.dp,
                    end = if (isOutgoing) 40.dp else 0.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                reactions.forEach { (emoji, users) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceCard,
                        border = BorderStroke(1.dp, colors.glassBorder),
                        onClick = { onReactionClick(emoji) }
                    ) {
                        Text(
                            text = if (users.size > 1) "$emoji ${users.size}" else emoji,
                            fontSize = 12.sp,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceBubbleContent(
    message: ChatMessage,
    isOutgoing: Boolean,
    playbackState: PlaybackState,
    receipt: MessageReceipt?,
    showReadReceipts: Boolean,
    onPlayPause: () -> Unit,
    onCycleSpeed: () -> Unit,
    onDownload: () -> Unit
) {
    val colors = PingoraTheme.colors
    val isThisPlaying = playbackState.playingMessageId == message.id && playbackState.isPlaying
    val isThisLoaded = playbackState.playingMessageId == message.id
    val waveform = TimeAndPrivacyUtils.parseWaveform(message.waveformJson)
    val progress = if (isThisLoaded) playbackState.progress else 0f
    val displaySec = if (isThisLoaded && playbackState.currentSec > 0) {
        playbackState.currentSec
    } else {
        message.audioDurationSec
    }

    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (isOutgoing) Color.White else colors.neonPurple,
                onClick = onPlayPause,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isThisPlaying) "Pause voice" else "Play voice",
                        tint = if (isOutgoing) colors.neonPurple else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Audio Waveform Bars
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                modifier = Modifier.height(28.dp)
            ) {
                waveform.take(18).forEachIndexed { idx, amp ->
                    val barFraction = (idx + 1).toFloat() / waveform.take(18).size.toFloat()
                    val active = barFraction <= progress
                    val barColor = when {
                        active && isOutgoing -> Color.White
                        active && !isOutgoing -> colors.electricMagenta
                        isOutgoing -> Color.White.copy(alpha = 0.45f)
                        else -> colors.textSecondary.copy(alpha = 0.55f)
                    }
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height((8 + (amp * 18)).dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(barColor)
                    )
                }
            }

            Text(
                text = TimeAndPrivacyUtils.formatDuration(displaySec),
                style = MaterialTheme.typography.labelSmall,
                color = if (isOutgoing) Color.White else colors.incomingBubbleText
            )

            if (!isOutgoing) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.neonPurple,
                    onClick = onCycleSpeed
                ) {
                    val speedText = when (playbackState.speed) {
                        1.5f -> "1.5x"
                        2.0f -> "2x"
                        else -> "1x"
                    }
                    Text(
                        text = speedText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Save",
                style = MaterialTheme.typography.labelSmall,
                color = if (isOutgoing) Color.White.copy(alpha = 0.78f) else colors.electricMagenta,
                modifier = Modifier.clickable(onClick = onDownload)
            )
            TimestampAndTicksRow(
                createdAt = message.createdAt,
                isOutgoing = isOutgoing,
                receipt = receipt,
                showReadReceipts = showReadReceipts
            )
        }
    }
}

@Composable
private fun ForwardCircleButton(onClick: () -> Unit) {
    val colors = PingoraTheme.colors
    Surface(
        shape = CircleShape,
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.glassBorder),
        onClick = onClick,
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Forward,
                contentDescription = "Forward",
                tint = colors.textPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun TimestampAndTicksRow(
    createdAt: String,
    isOutgoing: Boolean,
    receipt: MessageReceipt?,
    showReadReceipts: Boolean,
    modifier: Modifier = Modifier,
    forceWhite: Boolean = false
) {
    val colors = PingoraTheme.colors
    val textColor = when {
        forceWhite -> Color.White.copy(alpha = 0.9f)
        isOutgoing -> Color.White.copy(alpha = 0.78f)
        else -> colors.textSecondary
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = TimeAndPrivacyUtils.formatMessageTime(createdAt),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = textColor
        )
        if (isOutgoing) {
            val status = receipt?.status ?: "sent"
            val isSeen = status == "seen" && showReadReceipts
            Icon(
                imageVector = if (status == "sent") Icons.Default.Check else Icons.Default.DoneAll,
                contentDescription = status,
                tint = if (isSeen) colors.seenTick else Color.White.copy(alpha = 0.8f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "File"
    val kb = bytes / 1024.0
    return if (kb < 1024) "${kb.toInt()} KB" else String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
}
