package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.TimeAndPrivacyUtils
import com.example.media.WebRtcCallManager
import com.example.media.WebRtcUiState
import com.example.ui.components.PingoraAvatar
import com.example.ui.theme.PingoraTheme
import com.example.viewmodel.ActiveCallUiState
import com.example.viewmodel.CallScreenPhase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun ActiveCallScreen(
    callState: ActiveCallUiState,
    webRtcState: WebRtcUiState,
    webRtcCallManager: WebRtcCallManager,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit
) {
    val colors = PingoraTheme.colors
    val peer = callState.peer
    val pulse = rememberInfiniteTransition(label = "callPulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulseScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A0A35), Color(0xFF07050D), Color(0xFF0D061A))
                )
            )
    ) {
        // Remote WebRTC Video Stream
        if (callState.isVideo && webRtcState.remoteVideoTrack != null) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(webRtcCallManager.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setEnableHardwareScaler(true)
                        webRtcState.remoteVideoTrack.addSink(this)
                    }
                },
                onRelease = { renderer ->
                    runCatching { webRtcState.remoteVideoTrack?.removeSink(renderer) }
                    runCatching { renderer.release() }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Local Picture-in-Picture Video Stream
        if (callState.isVideo && webRtcState.localVideoTrack != null && webRtcState.isCameraEnabled) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(webRtcCallManager.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setZOrderMediaOverlay(true)
                        setMirror(webRtcState.isUsingFrontCamera)
                        webRtcState.localVideoTrack.addSink(this)
                    }
                },
                onRelease = { renderer ->
                    runCatching { webRtcState.localVideoTrack?.removeSink(renderer) }
                    runCatching { renderer.release() }
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(width = 112.dp, height = 160.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.5.dp, colors.electricMagenta, RoundedCornerShape(18.dp))
            )
        }

        // Peer Info Header
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 48.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!callState.isVideo || webRtcState.remoteVideoTrack == null) {
                Box(contentAlignment = Alignment.Center) {
                    if (callState.phase != CallScreenPhase.CONNECTED) {
                        Box(
                            modifier = Modifier
                                .size(134.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(colors.neonPurple.copy(alpha = 0.25f))
                        )
                    }
                    PingoraAvatar(
                        imageUrl = peer?.avatarUrl,
                        displayName = peer?.displayName ?: "PINGORA",
                        size = 114.dp,
                        hasGlowBorder = true
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            Text(
                text = peer?.displayName ?: "Connecting...",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            val statusText = when (callState.phase) {
                CallScreenPhase.OUTGOING_RINGING -> "Ringing (${if (callState.isVideo) "Video" else "Voice"})..."
                CallScreenPhase.INCOMING_RINGING -> "Incoming ${if (callState.isVideo) "Video" else "Voice"} Call"
                CallScreenPhase.CONNECTED -> TimeAndPrivacyUtils.formatDuration(callState.durationSec)
                CallScreenPhase.IDLE -> "Ended"
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = colors.electricMagenta
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "WebRTC • ${webRtcState.iceConnectionState}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f)
            )
        }

        // Bottom Controls
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = Color(0xCC161124),
            border = BorderStroke(1.dp, colors.glassBorder),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .fillMaxWidth()
        ) {
            if (callState.phase == CallScreenPhase.INCOMING_RINGING) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp, horizontal = 32.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = colors.unreadBadge,
                            onClick = onReject,
                            modifier = Modifier
                                .size(66.dp)
                                .testTag("reject_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CallEnd, contentDescription = "Reject call", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Reject", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = colors.onlineGreen,
                            onClick = onAccept,
                            modifier = Modifier
                                .size(66.dp)
                                .testTag("accept_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Call, contentDescription = "Accept call", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Accept", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlButton(
                        icon = if (webRtcState.isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (webRtcState.isMicMuted) "Unmute" else "Mute",
                        active = webRtcState.isMicMuted,
                        onClick = onToggleMic,
                        testTag = "call_mute_button"
                    )
                    CallControlButton(
                        icon = Icons.Default.VolumeUp,
                        label = "Speaker",
                        active = webRtcState.isSpeakerOn,
                        onClick = onToggleSpeaker,
                        testTag = "call_speaker_button"
                    )
                    if (callState.isVideo) {
                        CallControlButton(
                            icon = if (webRtcState.isCameraEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            label = "Camera",
                            active = !webRtcState.isCameraEnabled,
                            onClick = onToggleCamera,
                            testTag = "call_camera_toggle_button"
                        )
                        CallControlButton(
                            icon = Icons.Default.Cameraswitch,
                            label = "Switch",
                            active = false,
                            onClick = onSwitchCamera,
                            testTag = "call_switch_camera_button"
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = colors.unreadBadge,
                            onClick = onEndCall,
                            modifier = Modifier
                                .size(58.dp)
                                .testTag("end_call_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CallEnd, contentDescription = "End call", tint = Color.White)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("End", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = PingoraTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = if (active) colors.neonPurple else Color.White.copy(alpha = 0.14f),
            onClick = onClick,
            modifier = Modifier
                .size(52.dp)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}
