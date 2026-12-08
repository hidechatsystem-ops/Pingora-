package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.AvailabilityStatus
import com.example.data.model.ThemeMode
import com.example.ui.components.PingoraAvatar
import com.example.ui.components.PingoraGlassCard
import com.example.ui.components.PingoraTopBrandBar
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.PingoraUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    uiState: PingoraUiState,
    onUploadAvatar: (Context, Uri) -> Unit,
    onSaveProfile: (displayName: String, userCode: String, bio: String, availability: AvailabilityStatus) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onOpenFriends: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onOpenNotifications: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = PingoraTheme.colors
    val profile = uiState.myProfile
    var showEditSheet by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { onUploadAvatar(context, it) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        PingoraTopBrandBar(
            unreadNotifications = uiState.unreadNotificationCount,
            onSearchClick = onOpenFriends,
            onNotificationsClick = onOpenNotifications,
            onMenuClick = onOpenPrivacySettings
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PingoraGlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PingoraAvatar(
                            imageUrl = profile?.avatarUrl,
                            displayName = profile?.displayName ?: "PINGORA",
                            size = 86.dp,
                            hasGlowBorder = true,
                            isOnline = true,
                            onClick = {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = colors.electricMagenta,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Change Photo",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.electricMagenta
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = profile?.displayName ?: "Loading...",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "ID: ${profile?.userCode ?: "---"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.electricMagenta
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = profile?.bio ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Joined ${TimeAndPrivacyUtils.formatJoinDate(profile?.createdAt)} • ${AvailabilityStatus.fromApi(profile?.availability).label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { showEditSheet = true },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.neonPurple),
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Edit Profile", color = Color.White)
                        }
                    }
                }
            }

            item {
                PingoraGlassCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DarkMode, contentDescription = null, tint = colors.electricMagenta)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Appearance",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = uiState.themeMode == mode,
                                    onClick = { onSetThemeMode(mode) },
                                    label = { Text(mode.label.replace(" Mode", "")) },
                                    modifier = Modifier.testTag("theme_${mode.key}")
                                )
                            }
                        }
                    }
                }
            }

            item {
                PingoraGlassCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = colors.electricMagenta)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Real-time Notifications", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("Messages, friend requests, calls & reactions", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                        }
                        Switch(
                            checked = uiState.notificationsEnabled,
                            onCheckedChange = onSetNotificationsEnabled
                        )
                    }
                }
            }

            item {
                ProfileNavRow(
                    icon = Icons.Default.Group,
                    title = "Friends & Requests",
                    subtitle = "${uiState.friends.size} friends • ${uiState.incomingRequests.size} pending requests",
                    onClick = onOpenFriends,
                    testTag = "profile_friends_button"
                )
            }
            item {
                ProfileNavRow(
                    icon = Icons.Default.Lock,
                    title = "Privacy Settings",
                    subtitle = "Last seen, online status, photo, status & read receipts",
                    onClick = onOpenPrivacySettings,
                    testTag = "profile_privacy_button"
                )
            }
            item {
                ProfileNavRow(
                    icon = Icons.Default.Block,
                    title = "Blocked Users",
                    subtitle = "${uiState.blockedUsers.size} blocked accounts",
                    onClick = onOpenBlockedUsers,
                    testTag = "profile_blocked_button"
                )
            }

            item {
                Button(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.unreadBadge.copy(alpha = 0.16f),
                        contentColor = colors.unreadBadge
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }
    }

    if (showEditSheet && profile != null) {
        var nameInput by remember(profile) { mutableStateOf(profile.displayName) }
        var codeInput by remember(profile) { mutableStateOf(profile.userCode) }
        var bioInput by remember(profile) { mutableStateOf(profile.bio) }
        var availability by remember(profile) { mutableStateOf(AvailabilityStatus.fromApi(profile.availability)) }

        ModalBottomSheet(
            onDismissRequest = { showEditSheet = false },
            containerColor = colors.surfaceCard
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Edit Profile", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.neonPurple,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.uppercase().replace(" ", "") },
                    label = { Text("Unique User ID") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bioInput,
                    onValueChange = { bioInput = it },
                    label = { Text("About / Bio") },
                    maxLines = 3,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Availability", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AvailabilityStatus.entries.forEach { st ->
                        FilterChip(
                            selected = availability == st,
                            onClick = { availability = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                Button(
                    onClick = {
                        onSaveProfile(nameInput, codeInput, bioInput, availability)
                        showEditSheet = false
                    },
                    enabled = nameInput.isNotBlank() && codeInput.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.neonPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Save Changes", color = Color.White)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun ProfileNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = PingoraTheme.colors
    PingoraGlassCard(modifier = Modifier.testTag(testTag), onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = colors.electricMagenta)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary)
        }
    }
}
