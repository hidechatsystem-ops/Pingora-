package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.UserProfile
import com.example.ui.components.PingoraAvatar
import com.example.ui.components.PingoraGlassCard
import com.example.ui.components.PingoraTopBrandBar
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.PingoraUiState

@Composable
fun CallsScreen(
    uiState: PingoraUiState,
    onStartCall: (peer: UserProfile, isVideo: Boolean) -> Unit,
    onOpenPeerProfile: (String) -> Unit,
    onOpenFriends: () -> Unit,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PingoraTheme.colors

    Column(modifier = modifier.fillMaxSize()) {
        PingoraTopBrandBar(
            unreadNotifications = uiState.unreadNotificationCount,
            onSearchClick = onOpenFriends,
            onNotificationsClick = onOpenNotifications,
            onMenuClick = onOpenFriends
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Calls",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            }

            if (uiState.friends.isNotEmpty()) {
                item {
                    Text(
                        text = "Quick Call Friends",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(uiState.friends, key = { "qcall_${it.profile.id}" }) { friend ->
                            PingoraGlassCard(
                                modifier = Modifier.width(142.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    PingoraAvatar(
                                        imageUrl = TimeAndPrivacyUtils.visibleAvatarUrl(
                                            friend.profile,
                                            false,
                                            true
                                        ),
                                        displayName = friend.profile.displayName,
                                        size = 48.dp,
                                        isOnline = TimeAndPrivacyUtils.isPeerOnlineVisible(
                                            uiState.myProfile,
                                            friend.profile,
                                            friend.presence,
                                            true
                                        ),
                                        onClick = { onOpenPeerProfile(friend.profile.id) }
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = friend.profile.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(
                                            onClick = { onStartCall(friend.profile, false) },
                                            modifier = Modifier.testTag("quick_voice_${friend.profile.id}")
                                        ) {
                                            Icon(Icons.Default.Call, contentDescription = "Voice call", tint = colors.electricMagenta)
                                        }
                                        IconButton(
                                            onClick = { onStartCall(friend.profile, true) },
                                            modifier = Modifier.testTag("quick_video_${friend.profile.id}")
                                        ) {
                                            Icon(Icons.Default.Videocam, contentDescription = "Video call", tint = colors.neonPurple)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Call History",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
            }

            if (uiState.callHistory.isEmpty()) {
                item {
                    PingoraGlassCard(onClick = onOpenFriends) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = null,
                                tint = colors.electricMagenta,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No recent calls",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Start an encrypted WebRTC voice or video call from any friend or chat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(uiState.callHistory, key = { it.record.id }) { item ->
                    val isMissedOrRejected = item.record.status in listOf("missed", "rejected")
                    val directionIcon = when {
                        isMissedOrRejected && !item.isOutgoing -> Icons.Default.CallMissed
                        item.isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                        else -> Icons.AutoMirrored.Filled.CallReceived
                    }
                    val statusTint = when {
                        isMissedOrRejected -> colors.unreadBadge
                        else -> colors.onlineGreen
                    }

                    PingoraGlassCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PingoraAvatar(
                                imageUrl = item.peerProfile.avatarUrl,
                                displayName = item.peerProfile.displayName,
                                size = 48.dp,
                                onClick = { onOpenPeerProfile(item.peerProfile.id) }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.peerProfile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = directionIcon,
                                        contentDescription = null,
                                        tint = statusTint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    val dur = if (item.record.durationSec > 0) {
                                        " • ${TimeAndPrivacyUtils.formatDuration(item.record.durationSec)}"
                                    } else {
                                        " • ${item.record.status.replaceFirstChar { it.uppercase() }}"
                                    }
                                    Text(
                                        text = "${TimeAndPrivacyUtils.formatRelativeAgo(item.record.startedAt)}$dur",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    onStartCall(item.peerProfile, item.record.callType == "video")
                                }
                            ) {
                                Icon(
                                    imageVector = if (item.record.callType == "video") Icons.Default.Videocam else Icons.Default.Call,
                                    contentDescription = "Call back",
                                    tint = colors.electricMagenta
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
