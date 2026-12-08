package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.PrivacyOption
import com.example.data.model.UserProfile
import com.example.ui.components.PingoraAvatar
import com.example.ui.components.PingoraGlassCard
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.PingoraUiState

@Composable
private fun SubScreenTopBar(
    title: String,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = PingoraTheme.colors
    Surface(
        color = colors.surfaceGlass,
        border = BorderStroke(0.5.dp, colors.glassBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("subscreen_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) trailing()
        }
    }
}

@Composable
fun UserProfileScreen(
    userId: String,
    uiState: PingoraUiState,
    onBack: () -> Unit,
    onLoadProfile: (String) -> Unit,
    onStartChat: (String) -> Unit,
    onStartCall: (UserProfile, Boolean) -> Unit,
    onSendFriendRequest: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onBlockUser: (String, Boolean) -> Unit
) {
    val colors = PingoraTheme.colors
    LaunchedEffect(userId) { onLoadProfile(userId) }

    val profile = uiState.inspectedProfile
    val isFriend = uiState.inspectedIsFriend
    val hasOutgoingPending = uiState.outgoingRequests.any { it.profile.id == userId }

    Scaffold(
        containerColor = colors.background,
        topBar = { SubScreenTopBar(title = "User Profile", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (profile != null) {
                val isOnline = TimeAndPrivacyUtils.isPeerOnlineVisible(
                    uiState.myProfile,
                    profile,
                    uiState.inspectedPresence,
                    isFriend
                )
                val subtitle = TimeAndPrivacyUtils.formatPeerSubtitle(
                    isTyping = false,
                    viewerProfile = uiState.myProfile,
                    peerProfile = profile,
                    peerPresence = uiState.inspectedPresence,
                    isFriend = isFriend
                )
                val avatar = TimeAndPrivacyUtils.visibleAvatarUrl(profile, false, isFriend)

                item {
                    PingoraGlassCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PingoraAvatar(
                                imageUrl = avatar,
                                displayName = profile.displayName,
                                size = 92.dp,
                                isOnline = isOnline
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(profile.displayName, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Text("ID: ${profile.userCode}", style = MaterialTheme.typography.labelLarge, color = colors.electricMagenta)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (isOnline) colors.onlineGreen else colors.textSecondary)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(profile.bio, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Joined ${TimeAndPrivacyUtils.formatJoinDate(profile.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onStartChat(profile.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.neonPurple),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ChatBubble, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Message", color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = { onStartCall(profile, false) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = colors.electricMagenta)
                                }
                                OutlinedButton(
                                    onClick = { onStartCall(profile, true) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = colors.neonPurple)
                                }
                            }
                        }
                    }
                }

                item {
                    PingoraGlassCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isFriend) {
                                OutlinedButton(
                                    onClick = { onRemoveFriend(profile.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PersonRemove, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Remove Friend")
                                }
                            } else {
                                Button(
                                    onClick = { onSendFriendRequest(profile.id) },
                                    enabled = !hasOutgoingPending,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.neonPurple),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (hasOutgoingPending) "Friend Request Sent" else "Add Friend", color = Color.White)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    onBlockUser(profile.id, false)
                                    onBack()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, tint = colors.unreadBadge)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Block User", color = colors.unreadBadge)
                            }

                            OutlinedButton(
                                onClick = {
                                    onBlockUser(profile.id, true)
                                    onBack()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Report, contentDescription = null, tint = colors.unreadBadge)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Block & Report User", color = colors.unreadBadge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FriendsDirectoryScreen(
    uiState: PingoraUiState,
    onBack: () -> Unit,
    onSearchUsers: (String) -> Unit,
    onSendRequest: (String) -> Unit,
    onAcceptRequest: (String) -> Unit,
    onRejectRequest: (String) -> Unit,
    onStartChat: (String) -> Unit,
    onOpenPeerProfile: (String) -> Unit
) {
    val colors = PingoraTheme.colors
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { onSearchUsers("") }

    val friendIds = remember(uiState.friends) { uiState.friends.map { it.profile.id }.toSet() }
    val outgoingIds = remember(uiState.outgoingRequests) { uiState.outgoingRequests.map { it.profile.id }.toSet() }

    Scaffold(
        containerColor = colors.background,
        topBar = { SubScreenTopBar(title = "Find Friends", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearchUsers(it)
                },
                placeholder = { Text("Search by Unique User ID (PNG-...) or Name") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.neonPurple,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_user_id_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.incomingRequests.isNotEmpty()) {
                    item {
                        Text("Incoming Friend Requests", style = MaterialTheme.typography.titleMedium, color = colors.electricMagenta)
                    }
                    items(uiState.incomingRequests, key = { "in_${it.request.id}" }) { req ->
                        PingoraGlassCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PingoraAvatar(
                                    imageUrl = req.profile.avatarUrl,
                                    displayName = req.profile.displayName,
                                    size = 46.dp,
                                    onClick = { onOpenPeerProfile(req.profile.id) }
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(req.profile.displayName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text(req.profile.userCode, style = MaterialTheme.typography.labelSmall, color = colors.electricMagenta)
                                }
                                IconButton(onClick = { onRejectRequest(req.request.id) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Reject", tint = colors.unreadBadge)
                                }
                                IconButton(onClick = { onAcceptRequest(req.request.id) }) {
                                    Icon(Icons.Default.Check, contentDescription = "Accept", tint = colors.onlineGreen)
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = if (query.isBlank()) "Discover People" else "Search Results",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                }

                items(uiState.searchResults, key = { it.id }) { user ->
                    val isFriend = friendIds.contains(user.id)
                    val isPending = outgoingIds.contains(user.id)

                    PingoraGlassCard(onClick = { onOpenPeerProfile(user.id) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PingoraAvatar(
                                imageUrl = user.avatarUrl,
                                displayName = user.displayName,
                                size = 48.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(user.userCode, style = MaterialTheme.typography.labelSmall, color = colors.electricMagenta)
                            }
                            if (isFriend) {
                                Button(
                                    onClick = { onStartChat(user.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.neonPurple)
                                ) {
                                    Text("Chat", color = Color.White)
                                }
                            } else if (isPending) {
                                Text("Requested", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                            } else {
                                Button(
                                    onClick = { onSendRequest(user.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.neonPurple)
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacySettingsScreen(
    uiState: PingoraUiState,
    onBack: () -> Unit,
    onSavePrivacy: (
        lastSeen: PrivacyOption,
        online: PrivacyOption,
        photo: PrivacyOption,
        status: PrivacyOption,
        readReceipts: Boolean
    ) -> Unit
) {
    val colors = PingoraTheme.colors
    val profile = uiState.myProfile
    var lastSeen by remember(profile) { mutableStateOf(PrivacyOption.fromApi(profile?.privacyLastSeen)) }
    var online by remember(profile) { mutableStateOf(PrivacyOption.fromApi(profile?.privacyOnline)) }
    var photo by remember(profile) { mutableStateOf(PrivacyOption.fromApi(profile?.privacyPhoto)) }
    var status by remember(profile) { mutableStateOf(PrivacyOption.fromApi(profile?.privacyStatus)) }
    var readReceipts by remember(profile) { mutableStateOf(profile?.readReceiptsEnabled ?: true) }

    Scaffold(
        containerColor = colors.background,
        topBar = { SubScreenTopBar(title = "Privacy Settings", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PrivacySelectorCard("Who can see my Last Seen", lastSeen) {
                    lastSeen = it
                    onSavePrivacy(lastSeen, online, photo, status, readReceipts)
                }
            }
            item {
                PrivacySelectorCard("Who can see my Online Status", online) {
                    online = it
                    onSavePrivacy(lastSeen, online, photo, status, readReceipts)
                }
            }
            item {
                PrivacySelectorCard("Who can see my Profile Photo", photo) {
                    photo = it
                    onSavePrivacy(lastSeen, online, photo, status, readReceipts)
                }
            }
            item {
                PrivacySelectorCard("Who can see my Status Updates", status) {
                    status = it
                    onSavePrivacy(lastSeen, online, photo, status, readReceipts)
                }
            }
            item {
                PingoraGlassCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Read Receipts", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text(
                                text = "When turned off, you won't send or see blue/purple seen ticks.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Switch(
                            checked = readReceipts,
                            onCheckedChange = {
                                readReceipts = it
                                onSavePrivacy(lastSeen, online, photo, status, readReceipts)
                            },
                            modifier = Modifier.testTag("read_receipts_switch")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacySelectorCard(
    title: String,
    selected: PrivacyOption,
    onSelect: (PrivacyOption) -> Unit
) {
    val colors = PingoraTheme.colors
    PingoraGlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrivacyOption.entries.forEach { option ->
                    FilterChip(
                        selected = selected == option,
                        onClick = { onSelect(option) },
                        label = { Text(option.label) }
                    )
                }
            }
        }
    }
}

@Composable
fun BlockedUsersScreen(
    uiState: PingoraUiState,
    onBack: () -> Unit,
    onUnblock: (String) -> Unit
) {
    val colors = PingoraTheme.colors
    Scaffold(
        containerColor = colors.background,
        topBar = { SubScreenTopBar(title = "Blocked Users", onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.blockedUsers.isEmpty()) {
                item {
                    PingoraGlassCard {
                        Text(
                            text = "No blocked accounts",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(uiState.blockedUsers, key = { it.block.blockedId }) { item ->
                    PingoraGlassCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PingoraAvatar(
                                imageUrl = item.profile?.avatarUrl,
                                displayName = item.profile?.displayName ?: "Blocked",
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.profile?.displayName ?: "Blocked User",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                if (!item.block.reason.isNullOrBlank()) {
                                    Text(
                                        text = item.block.reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.unreadBadge
                                    )
                                }
                            }
                            OutlinedButton(onClick = { onUnblock(item.block.blockedId) }) {
                                Text("Unblock")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    uiState: PingoraUiState,
    onBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenFriends: () -> Unit
) {
    val colors = PingoraTheme.colors
    Scaffold(
        containerColor = colors.background,
        topBar = {
            SubScreenTopBar(
                title = "Notifications",
                onBack = onBack,
                trailing = {
                    if (uiState.unreadNotificationCount > 0) {
                        IconButton(onClick = onMarkAllRead) {
                            Icon(Icons.Default.DoneAll, contentDescription = "Mark all read", tint = colors.electricMagenta)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.notifications.isEmpty()) {
                item {
                    PingoraGlassCard {
                        Text(
                            text = "You're all caught up!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(uiState.notifications, key = { it.id }) { notif ->
                    PingoraGlassCard(
                        onClick = {
                            if (notif.type == "friend_request") onOpenFriends()
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = notif.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = if (!notif.isRead) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (!notif.isRead) colors.electricMagenta else colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(notif.body, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = TimeAndPrivacyUtils.formatRelativeAgo(notif.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
