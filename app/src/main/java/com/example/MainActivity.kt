package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import coil.Coil
import coil.ImageLoader
import com.example.data.model.UserProfile
import com.example.ui.components.PingoraBottomNavBar
import com.example.ui.components.PingoraBottomTab
import com.example.ui.navigation.AuthRoute
import com.example.ui.navigation.BlockedUsersRoute
import com.example.ui.navigation.CallsRoute
import com.example.ui.navigation.ChatDetailRoute
import com.example.ui.navigation.ChatsRoute
import com.example.ui.navigation.FriendsDirectoryRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.NotificationsRoute
import com.example.ui.navigation.PrivacySettingsRoute
import com.example.ui.navigation.ProfileRoute
import com.example.ui.navigation.StatusViewerRoute
import com.example.ui.navigation.UpdatesRoute
import com.example.ui.navigation.UserProfileRoute
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BlockedUsersScreen
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.FriendsDirectoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StatusViewerScreen
import com.example.ui.screens.UpdatesScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.CallScreenPhase
import com.example.viewmodel.PingoraAppViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PingoraRoot()
        }
    }
}

@Composable
fun PingoraRoot(viewModel: PingoraAppViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val webRtcState by viewModel.webRtcState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Configure global Coil ImageLoader with authenticated OkHttp client for private Supabase buckets
    LaunchedEffect(viewModel) {
        Coil.setImageLoader(
            ImageLoader.Builder(context.applicationContext)
                .okHttpClient(viewModel.mediaHttpClient)
                .crossfade(true)
                .build()
        )
    }

    // Lifecycle Online/Last-Seen Presence Hook
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForeground()
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Request Notification Permission on Android 13+ when signed in
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(uiState.session?.userId) {
        if (uiState.session != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Pending call action waiting for audio/camera runtime permissions
    var pendingCallTarget by remember { mutableStateOf<Pair<UserProfile, Boolean>?>(null) }
    var pendingAcceptIncoming by remember { mutableStateOf(false) }

    val callPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            pendingCallTarget?.let { (peer, isVideo) ->
                viewModel.startOutgoingCall(peer, isVideo)
            }
            if (pendingAcceptIncoming) {
                viewModel.acceptIncomingCall()
            }
        }
        pendingCallTarget = null
        pendingAcceptIncoming = false
    }

    val startCallWithPerms: (UserProfile, Boolean) -> Unit = { peer, isVideo ->
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            viewModel.startOutgoingCall(peer, isVideo)
        } else {
            pendingCallTarget = peer to isVideo
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    val acceptCallWithPerms: () -> Unit = {
        val isVideo = uiState.activeCall.isVideo
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            viewModel.acceptIncomingCall()
        } else {
            pendingAcceptIncoming = true
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    // Show Snackbar on banner/error messages
    LaunchedEffect(uiState.bannerMessage, uiState.errorMessage) {
        val msg = uiState.bannerMessage ?: uiState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    PingoraTheme(themeMode = uiState.themeMode) {
        val colors = PingoraTheme.colors

        if (uiState.isBootstrapping) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.neonPurple)
            }
            return@PingoraTheme
        }

        if (uiState.session == null) {
            AuthScreen(
                isBackendConfigured = uiState.isBackendConfigured,
                isLoading = uiState.isLoading,
                errorMessage = uiState.errorMessage,
                onSignIn = { e, p -> viewModel.signIn(e, p) },
                onSignUp = { e, p, n, c -> viewModel.signUp(e, p, n, c) },
                onGoogleSignIn = { idToken -> viewModel.signInWithGoogle(idToken) },
                onClearError = { viewModel.clearError() }
            )
            return@PingoraTheme
        }

        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val destination = navBackStackEntry?.destination

        val currentBottomTab = when {
            destination?.hasRoute<HomeRoute>() == true -> PingoraBottomTab.HOME
            destination?.hasRoute<UpdatesRoute>() == true -> PingoraBottomTab.UPDATES
            destination?.hasRoute<ChatsRoute>() == true -> PingoraBottomTab.CHAT
            destination?.hasRoute<CallsRoute>() == true -> PingoraBottomTab.CALLS
            destination?.hasRoute<ProfileRoute>() == true -> PingoraBottomTab.PROFILE
            else -> null
        }

        val openChatWithPeer: (String) -> Unit = { peerId ->
            viewModel.openConversationWithPeer(peerId) { convId, pid ->
                navController.navigate(ChatDetailRoute(convId, pid))
            }
        }

        val navigateTopTab: (PingoraBottomTab) -> Unit = { tab ->
            val targetRoute: Any = when (tab) {
                PingoraBottomTab.HOME -> HomeRoute
                PingoraBottomTab.UPDATES -> UpdatesRoute
                PingoraBottomTab.CHAT -> ChatsRoute
                PingoraBottomTab.CALLS -> CallsRoute
                PingoraBottomTab.PROFILE -> ProfileRoute
            }
            navController.navigate(targetRoute) {
                popUpTo(HomeRoute) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            Scaffold(
                containerColor = colors.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (currentBottomTab != null) {
                        PingoraBottomNavBar(
                            currentTab = currentBottomTab,
                            unreadChatCount = uiState.totalUnreadMessages,
                            onSelectTab = navigateTopTab
                        )
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            uiState = uiState,
                            onOpenChat = { convId, peerId ->
                                navController.navigate(ChatDetailRoute(convId, peerId))
                            },
                            onOpenPeerProfile = { uid -> navController.navigate(UserProfileRoute(uid)) },
                            onStartChatWithUser = openChatWithPeer,
                            onOpenNotifications = { navController.navigate(NotificationsRoute) },
                            onOpenFriends = { navController.navigate(FriendsDirectoryRoute) },
                            onOpenStatusViewer = { ownerId -> navController.navigate(StatusViewerRoute(ownerId)) },
                            onOpenUpdatesTab = { navigateTopTab(PingoraBottomTab.UPDATES) },
                            onAcceptRequest = { viewModel.acceptFriendRequest(it) },
                            onRejectRequest = { viewModel.rejectOrCancelFriendRequest(it) },
                            onStartCall = startCallWithPerms,
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        )
                    }

                    composable<UpdatesRoute> {
                        UpdatesScreen(
                            uiState = uiState,
                            onOpenStatusViewer = { ownerId -> navController.navigate(StatusViewerRoute(ownerId)) },
                            onCreateTextStatus = { text, hex, priv -> viewModel.createTextStatus(text, hex, priv) },
                            onCreateMediaStatus = { ctx, uri, type, cap, priv ->
                                viewModel.createMediaStatus(ctx, uri, type, cap, priv)
                            },
                            onNavigateToChats = { navigateTopTab(PingoraBottomTab.CHAT) },
                            onNavigateToCalls = { navigateTopTab(PingoraBottomTab.CALLS) },
                            onNavigateToFriends = { navController.navigate(FriendsDirectoryRoute) },
                            onNavigateToNotifications = { navController.navigate(NotificationsRoute) },
                            onOpenPrivacySettings = { navController.navigate(PrivacySettingsRoute) },
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        )
                    }

                    composable<ChatsRoute> {
                        ChatsListScreen(
                            uiState = uiState,
                            onOpenChat = { convId, peerId ->
                                navController.navigate(ChatDetailRoute(convId, peerId))
                            },
                            onOpenPeerProfile = { uid -> navController.navigate(UserProfileRoute(uid)) },
                            onOpenFriends = { navController.navigate(FriendsDirectoryRoute) },
                            onOpenNotifications = { navController.navigate(NotificationsRoute) },
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        )
                    }

                    composable<CallsRoute> {
                        CallsScreen(
                            uiState = uiState,
                            onStartCall = startCallWithPerms,
                            onOpenPeerProfile = { uid -> navController.navigate(UserProfileRoute(uid)) },
                            onOpenFriends = { navController.navigate(FriendsDirectoryRoute) },
                            onOpenNotifications = { navController.navigate(NotificationsRoute) },
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        )
                    }

                    composable<ProfileRoute> {
                        ProfileScreen(
                            uiState = uiState,
                            onUploadAvatar = { ctx, uri -> viewModel.uploadAvatar(ctx, uri) },
                            onSaveProfile = { name, code, bio, avail ->
                                viewModel.updateProfile(name, code, bio, avail)
                            },
                            onSetThemeMode = { viewModel.setThemeMode(it) },
                            onSetNotificationsEnabled = { viewModel.setNotificationsEnabled(it) },
                            onOpenFriends = { navController.navigate(FriendsDirectoryRoute) },
                            onOpenPrivacySettings = { navController.navigate(PrivacySettingsRoute) },
                            onOpenBlockedUsers = { navController.navigate(BlockedUsersRoute) },
                            onOpenNotifications = { navController.navigate(NotificationsRoute) },
                            onSignOut = { viewModel.signOut() },
                            modifier = Modifier
                                .statusBarsPadding()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        )
                    }

                    composable<ChatDetailRoute> { entry ->
                        val route = entry.toRoute<ChatDetailRoute>()
                        LaunchedEffect(route.conversationId, route.peerId) {
                            viewModel.loadActiveChat(route.conversationId, route.peerId)
                        }
                        DisposableEffect(route.conversationId) {
                            onDispose { viewModel.closeActiveChat() }
                        }
                        ChatDetailScreen(
                            uiState = uiState,
                            recordingState = recordingState,
                            playbackState = playbackState,
                            audioRecorderPlayer = viewModel.audioRecorderPlayer,
                            onBack = { navController.popBackStack() },
                            onOpenPeerProfile = { uid -> navController.navigate(UserProfileRoute(uid)) },
                            onStartVoiceCall = { peer -> startCallWithPerms(peer, false) },
                            onStartVideoCall = { peer -> startCallWithPerms(peer, true) },
                            onTextChanged = { viewModel.onComposerTextChanged(it) },
                            onSendText = { viewModel.sendTextMessage(it) },
                            onSendUriAttachment = { ctx, uri, type -> viewModel.sendUriAttachment(ctx, uri, type) },
                            onFinishVoiceRecording = { viewModel.stopAndSendVoiceMessage() },
                            onSetReplyTarget = { viewModel.setReplyTarget(it) },
                            onToggleReaction = { msg, emoji -> viewModel.toggleReaction(msg, emoji) },
                            onDeleteMessage = { msg, everyone -> viewModel.deleteMessage(msg, everyone) },
                            onForwardMessage = { msg, targetId -> viewModel.forwardMessageToPeer(msg, targetId) },
                            onDownloadMedia = { url, name, mime -> viewModel.downloadMediaMessage(url, name, mime) },
                            onGetMediaAuthHeaders = { viewModel.getMediaAuthHeaders() },
                            onBlockUser = { targetId, report ->
                                viewModel.blockUser(targetId, report = report)
                                navController.popBackStack()
                            }
                        )
                    }

                    composable<UserProfileRoute> { entry ->
                        val route = entry.toRoute<UserProfileRoute>()
                        UserProfileScreen(
                            userId = route.userId,
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onLoadProfile = { viewModel.loadInspectedProfile(it) },
                            onStartChat = openChatWithPeer,
                            onStartCall = startCallWithPerms,
                            onSendFriendRequest = { viewModel.sendFriendRequest(it) },
                            onRemoveFriend = { viewModel.removeFriend(it) },
                            onBlockUser = { id, report -> viewModel.blockUser(id, report = report) }
                        )
                    }

                    composable<StatusViewerRoute> { entry ->
                        val route = entry.toRoute<StatusViewerRoute>()
                        StatusViewerScreen(
                            ownerId = route.ownerId,
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onMarkViewed = { viewModel.markStatusViewed(it) },
                            onLoadViewers = { viewModel.loadStatusViewers(it) },
                            onReactToStatus = { st, emoji -> viewModel.reactToStatus(st, emoji) },
                            onReplyToStatus = { st, text -> viewModel.replyToStatus(st, text) },
                            onDeleteStatus = { viewModel.deleteStatus(it) },
                            onGetMediaAuthHeaders = { viewModel.getMediaAuthHeaders() }
                        )
                    }

                    composable<FriendsDirectoryRoute> {
                        FriendsDirectoryScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onSearchUsers = { viewModel.searchUsers(it) },
                            onSendRequest = { viewModel.sendFriendRequest(it) },
                            onAcceptRequest = { viewModel.acceptFriendRequest(it) },
                            onRejectRequest = { viewModel.rejectOrCancelFriendRequest(it) },
                            onStartChat = openChatWithPeer,
                            onOpenPeerProfile = { uid -> navController.navigate(UserProfileRoute(uid)) }
                        )
                    }

                    composable<PrivacySettingsRoute> {
                        PrivacySettingsScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onSavePrivacy = { ls, on, ph, st, rr ->
                                viewModel.updatePrivacy(ls, on, ph, st, rr)
                            }
                        )
                    }

                    composable<BlockedUsersRoute> {
                        BlockedUsersScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onUnblock = { viewModel.unblockUser(it) }
                        )
                    }

                    composable<NotificationsRoute> {
                        NotificationsScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onMarkAllRead = { viewModel.markNotificationsRead() },
                            onOpenFriends = { navController.navigate(FriendsDirectoryRoute) }
                        )
                    }
                }
            }

            // Full-Screen Active / Incoming WebRTC Call Overlay
            if (uiState.activeCall.phase != CallScreenPhase.IDLE) {
                ActiveCallScreen(
                    callState = uiState.activeCall,
                    webRtcState = webRtcState,
                    webRtcCallManager = viewModel.webRtcCallManager,
                    onAccept = acceptCallWithPerms,
                    onReject = { viewModel.rejectIncomingCall() },
                    onEndCall = { viewModel.endActiveCall() },
                    onToggleMic = { viewModel.webRtcCallManager.toggleMicMute() },
                    onToggleSpeaker = { viewModel.webRtcCallManager.toggleSpeaker() },
                    onToggleCamera = { viewModel.webRtcCallManager.toggleCamera() },
                    onSwitchCamera = { viewModel.webRtcCallManager.switchCamera() }
                )
            }
        }
    }
}
