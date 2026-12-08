package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.ConversationSummary
import com.example.data.model.UserProfile
import com.example.ui.components.PingoraAvatar
import com.example.ui.components.PingoraGlassCard
import com.example.ui.components.PingoraSegmentedPills
import com.example.ui.components.PingoraTopBrandBar
import com.example.ui.components.SegmentedPillItem
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.PingoraUiState

@Composable
fun HomeScreen(
    uiState: PingoraUiState,
    onOpenChat: (conversationId: String, peerId: String) -> Unit,
    onOpenPeerProfile: (userId: String) -> Unit,
    onStartChatWithUser: (userId: String) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenFriends: () -> Unit,
    onOpenStatusViewer: (ownerId: String) -> Unit,
    onOpenUpdatesTab: () -> Unit,
    onAcceptRequest: (requestId: String) -> Unit,
    onRejectRequest: (requestId: String) -> Unit,
    onStartCall: (UserProfile, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PingoraTheme.colors
    var selectedFilter by remember { mutableStateOf("all") }

    val filterItems = remember {
        listOf(
            SegmentedPillItem("all", "All", Icons.Default.ChatBubble),
            SegmentedPillItem("online", "Online", Icons.Default.Wifi),
            SegmentedPillItem("unread", "Unread", Icons.Default.MarkChatUnread),
            SegmentedPillItem("friends", "Friends", Icons.Default.Group)
        )
    }

    val onlineFriends = remember(uiState.friends, uiState.myProfile) {
        uiState.friends.filter { friend ->
            TimeAndPrivacyUtils.isPeerOnlineVisible(
                viewerProfile = uiState.myProfile,
                peerProfile = friend.profile,
                peerPresence = friend.presence,
                isFriend = true
            )
        }
    }

    val filteredConversations = remember(uiState.conversations, selectedFilter, uiState.myProfile) {
        when (selectedFilter) {
            "unread" -> uiState.conversations.filter { it.unreadCount > 0 }
            "online" -> uiState.conversations.filter {
                TimeAndPrivacyUtils.isPeerOnlineVisible(
                    uiState.myProfile,
                    it.peerProfile,
                    it.peerPresence,
                    it.isPeerFriend
                )
            }
            else -> uiState.conversations
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        PingoraTopBrandBar(
            unreadNotifications = uiState.unreadNotificationCount,
            onSearchClick = onOpenFriends,
            onNotificationsClick = onOpenNotifications,
            onMenuClick = onOpenFriends
        )

        PingoraSegmentedPills(
            items = filterItems,
            selectedId = selectedFilter,
            onSelect = { selectedFilter = it }
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active Online Friends Carousel
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Active Now (${onlineFriends.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.neonPurple.copy(alpha = 0.2f),
                        onClick = onOpenUpdatesTab
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.RadioButtonChecked,
                                contentDescription = null,
                                tint = colors.electricMagenta,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Statuses",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.electricMagenta
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                if (onlineFriends.isEmpty() && uiState.otherStatusGroups.isEmpty()) {
                    PingoraGlassCard(onClick = onOpenFriends) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = colors.electricMagenta
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Find Friends on PINGORA",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Search by unique User ID to chat, share status & call",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(onlineFriends, key = { it.profile.id }) { friend ->
                            val avatar = TimeAndPrivacyUtils.visibleAvatarUrl(
                                friend.profile,
                                isSelf = false,
                                isFriend = true
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(68.dp)
                                    .clickable { onStartChatWithUser(friend.profile.id) }
                            ) {
                                PingoraAvatar(
                                    imageUrl = avatar,
                                    displayName = friend.profile.displayName,
                                    size = 56.dp,
                                    hasGlowBorder = true,
                                    isOnline = true
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = friend.profile.displayName.split(" ").first(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        items(
                            uiState.otherStatusGroups.filter { grp ->
                                onlineFriends.none { it.profile.id == grp.owner.id }
                            },
                            key = { "st_${it.owner.id}" }
                        ) { group ->
                            val avatar = TimeAndPrivacyUtils.visibleAvatarUrl(
                                group.owner,
                                isSelf = false,
                                isFriend = group.isOwnerFriend
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(68.dp)
                                    .clickable { onOpenStatusViewer(group.owner.id) }
                            ) {
                                PingoraAvatar(
                                    imageUrl = avatar,
                                    displayName = group.owner.displayName,
                                    size = 56.dp,
                                    ringSegments = group.statuses.size,
                                    hasUnviewedRing = group.hasUnviewed
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = group.owner.displayName.split(" ").first(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Pending Friend Requests
            if (uiState.incomingRequests.isNotEmpty()) {
                item {
                    Text(
                        text = "Friend Requests (${uiState.incomingRequests.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }
                items(uiState.incomingRequests, key = { it.request.id }) { reqItem ->
                    PingoraGlassCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PingoraAvatar(
                                imageUrl = reqItem.profile.avatarUrl,
                                displayName = reqItem.profile.displayName,
                                size = 46.dp,
                                onClick = { onOpenPeerProfile(reqItem.profile.id) }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reqItem.profile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = reqItem.profile.userCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.electricMagenta
                                )
                            }
                            IconButton(onClick = { onRejectRequest(reqItem.request.id) }) {
                                Icon(Icons.Default.Close, contentDescription = "Reject", tint = colors.unreadBadge)
                            }
                            Button(
                                onClick = { onAcceptRequest(reqItem.request.id) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.neonPurple)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Accept", color = Color.White)
                            }
                        }
                    }
                }
            }

            if (selectedFilter == "friends") {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "My Friends (${uiState.friends.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Add Friends",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.electricMagenta,
                            modifier = Modifier.clickable(onClick = onOpenFriends)
                        )
                    }
                }
                items(uiState.friends, key = { "fr_${it.profile.id}" }) { friend ->
                    val isOnline = TimeAndPrivacyUtils.isPeerOnlineVisible(
                        uiState.myProfile,
                        friend.profile,
                        friend.presence,
                        true
                    )
                    val subtitle = TimeAndPrivacyUtils.formatPeerSubtitle(
                        isTyping = false,
                        viewerProfile = uiState.myProfile,
                        peerProfile = friend.profile,
                        peerPresence = friend.presence,
                        isFriend = true
                    )
                    val avatar = TimeAndPrivacyUtils.visibleAvatarUrl(friend.profile, false, true)
                    PingoraGlassCard(onClick = { onStartChatWithUser(friend.profile.id) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PingoraAvatar(
                                imageUrl = avatar,
                                displayName = friend.profile.displayName,
                                size = 48.dp,
                                isOnline = isOnline,
                                onClick = { onOpenPeerProfile(friend.profile.id) }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = friend.profile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isOnline) colors.onlineGreen else colors.textSecondary
                                )
                            }
                            IconButton(onClick = { onStartCall(friend.profile, false) }) {
                                Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = colors.electricMagenta)
                            }
                        }
                    }
                }
            } else {
                item {
                    Text(
                        text = "Recent Conversations",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }

                if (filteredConversations.isEmpty()) {
                    item {
                        PingoraGlassCard(onClick = onOpenFriends) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChatBubble,
                                    contentDescription = null,
                                    tint = colors.electricMagenta,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "No conversations yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Tap to find friends by User ID and start messaging.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(filteredConversations, key = { it.conversation.id }) { summary ->
                        ConversationRowCard(
                            summary = summary,
                            myProfile = uiState.myProfile,
                            onClick = { onOpenChat(summary.conversation.id, summary.peerProfile.id) },
                            onAvatarClick = { onOpenPeerProfile(summary.peerProfile.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConversationRowCard(
    summary: ConversationSummary,
    myProfile: UserProfile?,
    onClick: () -> Unit,
    onAvatarClick: () -> Unit
) {
    val colors = PingoraTheme.colors
    val isOnline = TimeAndPrivacyUtils.isPeerOnlineVisible(
        viewerProfile = myProfile,
        peerProfile = summary.peerProfile,
        peerPresence = summary.peerPresence,
        isFriend = summary.isPeerFriend
    )
    val avatar = TimeAndPrivacyUtils.visibleAvatarUrl(
        summary.peerProfile,
        isSelf = false,
        isFriend = summary.isPeerFriend
    )

    PingoraGlassCard(
        modifier = Modifier.testTag("chat_row_${summary.peerProfile.id}"),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PingoraAvatar(
                imageUrl = avatar,
                displayName = summary.peerProfile.displayName,
                size = 52.dp,
                isOnline = isOnline,
                onClick = onAvatarClick
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = summary.peerProfile.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = TimeAndPrivacyUtils.formatChatListTime(summary.conversation.lastMessageAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (summary.unreadCount > 0) colors.electricMagenta else colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // STRICT REQUIREMENT: Show ONLY "Typing..." below user's name when typing!
                    if (summary.isPeerTyping) {
                        Text(
                            text = "Typing...",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.electricMagenta,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        if (summary.conversation.lastMessageSenderId == myProfile?.id &&
                            summary.lastMessageReceiptStatus != null
                        ) {
                            val isSeen = summary.lastMessageReceiptStatus == "seen" &&
                                (myProfile?.readReceiptsEnabled != false)
                            Icon(
                                imageVector = if (summary.lastMessageReceiptStatus == "sent") Icons.Default.Check else Icons.Default.DoneAll,
                                contentDescription = summary.lastMessageReceiptStatus,
                                tint = if (isSeen) colors.seenTick else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = summary.conversation.lastMessagePreview ?: "Tap to start chatting",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (summary.unreadCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.neonPurple
                        ) {
                            Text(
                                text = summary.unreadCount.toString(),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
