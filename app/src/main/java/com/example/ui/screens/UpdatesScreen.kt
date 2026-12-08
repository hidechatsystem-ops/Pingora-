package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.TimeAndPrivacyUtils
import com.example.data.model.PrivacyOption
import com.example.media.UriFileReader
import com.example.ui.components.CircleGlassIconButton
import com.example.ui.components.PingoraAvatar
import com.example.ui.components.PingoraGlassCard
import com.example.ui.components.PingoraSegmentedPills
import com.example.ui.components.PingoraTopBrandBar
import com.example.ui.components.SegmentedPillItem
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.PingoraUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    uiState: PingoraUiState,
    onOpenStatusViewer: (ownerId: String) -> Unit,
    onCreateTextStatus: (text: String, bgHex: String, privacy: PrivacyOption) -> Unit,
    onCreateMediaStatus: (Context, Uri, String, String, PrivacyOption) -> Unit,
    onNavigateToChats: () -> Unit,
    onNavigateToCalls: () -> Unit,
    onNavigateToFriends: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = PingoraTheme.colors

    var showAllRecent by remember { mutableStateOf(false) }
    var showMediaSourceSheet by remember { mutableStateOf(false) }
    var showTextStatusSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val defaultPrivacy = remember(uiState.myProfile) {
        PrivacyOption.fromApi(uiState.myProfile?.privacyStatus)
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { onCreateMediaStatus(context, it, "image", "", defaultPrivacy) }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { onCreateMediaStatus(context, it, "video", "", defaultPrivacy) }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        if (ok) {
            pendingCameraUri?.let { onCreateMediaStatus(context, it, "image", "", defaultPrivacy) }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, _) = UriFileReader.createCameraTempUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }
    }

    val launchCamera: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (uri, _) = UriFileReader.createCameraTempUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val pillItems = remember {
        listOf(
            SegmentedPillItem("chats", "Chats", Icons.Default.ChatBubble),
            SegmentedPillItem("updates", "Updates", Icons.Default.RadioButtonChecked),
            SegmentedPillItem("calls", "Calls", Icons.Default.Call),
            SegmentedPillItem("friends", "Friends", Icons.Default.Group)
        )
    }

    val displayedGroups = remember(uiState.otherStatusGroups, showAllRecent) {
        if (showAllRecent) uiState.otherStatusGroups else uiState.otherStatusGroups.take(10)
    }

    Column(modifier = modifier.fillMaxSize()) {
        PingoraTopBrandBar(
            unreadNotifications = uiState.unreadNotificationCount,
            onSearchClick = onNavigateToFriends,
            onNotificationsClick = onNavigateToNotifications,
            onMenuClick = onOpenPrivacySettings
        )

        PingoraSegmentedPills(
            items = pillItems,
            selectedId = "updates",
            onSelect = { id ->
                when (id) {
                    "chats" -> onNavigateToChats()
                    "calls" -> onNavigateToCalls()
                    "friends" -> onNavigateToFriends()
                }
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // My Status Hero Row (Faithfully matching Reference Image 1)
            item {
                val myStatusCount = uiState.myStatusGroup?.statuses?.size ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            if (myStatusCount > 0 && uiState.myProfile != null) {
                                onOpenStatusViewer(uiState.myProfile.id)
                            } else {
                                showMediaSourceSheet = true
                            }
                        }
                        .padding(vertical = 4.dp)
                        .testTag("my_status_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PingoraAvatar(
                        imageUrl = uiState.myProfile?.avatarUrl,
                        displayName = uiState.myProfile?.displayName ?: "My Status",
                        size = 58.dp,
                        ringSegments = myStatusCount,
                        hasUnviewedRing = myStatusCount > 0,
                        showAddBadge = myStatusCount == 0
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "My Status",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (myStatusCount > 0) {
                                "$myStatusCount active update${if (myStatusCount > 1) "s" else ""} • Tap to view"
                            } else {
                                "Tap to add status update"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    CircleGlassIconButton(
                        icon = Icons.Default.CameraAlt,
                        contentDescription = "Camera status",
                        onClick = { showMediaSourceSheet = true },
                        testTag = "status_camera_button"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    CircleGlassIconButton(
                        icon = Icons.Default.Edit,
                        contentDescription = "Text status",
                        onClick = { showTextStatusSheet = true },
                        testTag = "status_text_button"
                    )
                }
            }

            // Horizontal Story Rings Carousel (Reference Image 1)
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "story_mine") {
                        val myCount = uiState.myStatusGroup?.statuses?.size ?: 0
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(68.dp)
                                .clickable {
                                    if (myCount > 0 && uiState.myProfile != null) {
                                        onOpenStatusViewer(uiState.myProfile.id)
                                    } else {
                                        showMediaSourceSheet = true
                                    }
                                }
                        ) {
                            PingoraAvatar(
                                imageUrl = uiState.myProfile?.avatarUrl,
                                displayName = uiState.myProfile?.displayName ?: "Me",
                                size = 56.dp,
                                ringSegments = myCount,
                                hasUnviewedRing = myCount > 0,
                                showAddBadge = true
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = "My Status",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    items(uiState.otherStatusGroups, key = { "ring_${it.owner.id}" }) { group ->
                        val isOnline = TimeAndPrivacyUtils.isPeerOnlineVisible(
                            uiState.myProfile,
                            group.owner,
                            group.ownerPresence,
                            group.isOwnerFriend
                        )
                        val avatar = TimeAndPrivacyUtils.visibleAvatarUrl(
                            group.owner,
                            false,
                            group.isOwnerFriend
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
                                hasUnviewedRing = group.hasUnviewed,
                                isOnline = isOnline
                            )
                            Spacer(modifier = Modifier.height(5.dp))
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

            // Recent Updates Section Header + "See All >" Purple Pill (Reference Image 1)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Updates",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.neonPurple,
                        onClick = { showAllRecent = !showAllRecent }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showAllRecent) "Collapse" else "See All",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (displayedGroups.isEmpty()) {
                item {
                    PingoraGlassCard(onClick = { showMediaSourceSheet = true }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No recent status updates",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Post a photo, video, or text status — updates expire after 24 hours.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(displayedGroups, key = { "recent_${it.owner.id}" }) { group ->
                    val latest = group.statuses.lastOrNull()
                    val avatar = TimeAndPrivacyUtils.visibleAvatarUrl(
                        group.owner,
                        false,
                        group.isOwnerFriend
                    )
                    var itemMenuExpanded by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenStatusViewer(group.owner.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PingoraAvatar(
                            imageUrl = latest?.mediaUrl ?: avatar,
                            displayName = group.owner.displayName,
                            size = 56.dp,
                            ringSegments = group.statuses.size,
                            hasUnviewedRing = group.hasUnviewed
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.owner.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = TimeAndPrivacyUtils.formatRelativeAgo(latest?.createdAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = "Views",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = group.totalViews.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Box {
                                IconButton(onClick = { itemMenuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Status options",
                                        tint = colors.textPrimary
                                    )
                                }
                                DropdownMenu(
                                    expanded = itemMenuExpanded,
                                    onDismissRequest = { itemMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("View Status") },
                                        onClick = {
                                            itemMenuExpanded = false
                                            onOpenStatusViewer(group.owner.id)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Status Privacy") },
                                        onClick = {
                                            itemMenuExpanded = false
                                            onOpenPrivacySettings()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // End-to-End Encrypted Security Banner (Reference Image 1)
            item {
                PingoraGlassCard(cornerRadius = 18.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = colors.textSecondary)) {
                                    append("Your status updates are ")
                                }
                                withStyle(SpanStyle(color = colors.electricMagenta, fontWeight = FontWeight.SemiBold)) {
                                    append("end-to-end encrypted")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    // Media Status Picker Sheet (Camera, Gallery Photo, Video)
    if (showMediaSourceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMediaSourceSheet = false },
            containerColor = colors.surfaceCard
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Add Status Update", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Text(
                    text = "Visible for 24 hours based on your status privacy (${defaultPrivacy.label})",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatusActionTile(Icons.Default.CameraAlt, "Camera") {
                        showMediaSourceSheet = false
                        launchCamera()
                    }
                    StatusActionTile(Icons.Default.PhotoLibrary, "Photo") {
                        showMediaSourceSheet = false
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    StatusActionTile(Icons.Default.VideoLibrary, "Video") {
                        showMediaSourceSheet = false
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                    StatusActionTile(Icons.Default.Edit, "Text") {
                        showMediaSourceSheet = false
                        showTextStatusSheet = true
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Text Status Studio Sheet
    if (showTextStatusSheet) {
        var textStatusInput by remember { mutableStateOf("") }
        var selectedBg by remember { mutableStateOf("#6C2BD9") }
        var selectedPrivacy by remember { mutableStateOf(defaultPrivacy) }
        val bgPalette = listOf("#6C2BD9", "#C04BFF", "#1E1B4B", "#0F766E", "#BE123C", "#111827")

        ModalBottomSheet(
            onDismissRequest = { showTextStatusSheet = false },
            containerColor = colors.surfaceCard
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Create Text Status", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                OutlinedTextField(
                    value = textStatusInput,
                    onValueChange = { textStatusInput = it },
                    placeholder = { Text("Share what's on your mind...") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.neonPurple,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("text_status_input")
                )

                Text("Background Color", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    bgPalette.forEach { hex ->
                        val parsed = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parsed)
                                .border(
                                    width = if (selectedBg == hex) 3.dp else 1.dp,
                                    color = if (selectedBg == hex) Color.White else colors.glassBorder,
                                    shape = CircleShape
                                )
                                .clickable { selectedBg = hex }
                        )
                    }
                }

                Text("Who can see this", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrivacyOption.entries.forEach { opt ->
                        FilterChip(
                            selected = selectedPrivacy == opt,
                            onClick = { selectedPrivacy = opt },
                            label = { Text(opt.label) }
                        )
                    }
                }

                Button(
                    onClick = {
                        if (textStatusInput.isNotBlank()) {
                            onCreateTextStatus(textStatusInput, selectedBg, selectedPrivacy)
                            showTextStatusSheet = false
                        }
                    },
                    enabled = textStatusInput.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.neonPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("post_text_status_button")
                ) {
                    Text("Post Status (24h)", color = Color.White)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun StatusActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = PingoraTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = colors.neonPurple.copy(alpha = 0.2f),
            border = BorderStroke(1.dp, colors.neonPurple),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = colors.electricMagenta)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
    }
}
