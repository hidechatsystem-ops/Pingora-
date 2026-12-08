package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface PingoraRoute

@Serializable
data object AuthRoute : PingoraRoute

@Serializable
data object HomeRoute : PingoraRoute

@Serializable
data object UpdatesRoute : PingoraRoute

@Serializable
data object ChatsRoute : PingoraRoute

@Serializable
data object CallsRoute : PingoraRoute

@Serializable
data object ProfileRoute : PingoraRoute

@Serializable
data class ChatDetailRoute(
    val conversationId: String,
    val peerId: String
) : PingoraRoute

@Serializable
data class UserProfileRoute(
    val userId: String
) : PingoraRoute

@Serializable
data class StatusViewerRoute(
    val ownerId: String
) : PingoraRoute

@Serializable
data object NotificationsRoute : PingoraRoute

@Serializable
data object PrivacySettingsRoute : PingoraRoute

@Serializable
data object FriendsDirectoryRoute : PingoraRoute

@Serializable
data object BlockedUsersRoute : PingoraRoute

@Serializable
data object ActiveCallRoute : PingoraRoute
