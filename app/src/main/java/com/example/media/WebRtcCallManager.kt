package com.example.media

import android.content.Context
import android.media.AudioManager
import com.example.data.model.CallSignal
import com.example.data.model.IceServerConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

data class WebRtcUiState(
    val isInitialized: Boolean = false,
    val isMicMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraEnabled: Boolean = true,
    val isUsingFrontCamera: Boolean = true,
    val iceConnectionState: String = "NEW",
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTrack: VideoTrack? = null
)

class WebRtcCallManager(
    private val context: Context,
    private val json: Json
) {
    val eglBase: EglBase by lazy { EglBase.create() }

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var onLocalSdpReady: ((type: String, sdp: String) -> Unit)? = null
    private var onLocalIceCandidate: ((candidateJson: String) -> Unit)? = null
    private var onConnectedCallback: (() -> Unit)? = null
    private var onDisconnectedCallback: (() -> Unit)? = null

    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private var hasRemoteDescription = false

    private val _state = MutableStateFlow(WebRtcUiState())
    val state: StateFlow<WebRtcUiState> = _state.asStateFlow()

    fun startSession(
        isVideoCall: Boolean,
        isCaller: Boolean,
        iceServers: List<IceServerConfig> = emptyList(),
        onLocalSdp: (type: String, sdp: String) -> Unit,
        onIceCandidate: (candidateJson: String) -> Unit,
        onConnected: () -> Unit,
        onDisconnected: () -> Unit
    ) {
        release()
        this.onLocalSdpReady = onLocalSdp
        this.onLocalIceCandidate = onIceCandidate
        this.onConnectedCallback = onConnected
        this.onDisconnectedCallback = onDisconnected
        hasRemoteDescription = false
        pendingRemoteIce.clear()

        configureAudioRouting(speakerOn = isVideoCall)
        ensureFactory()

        val rtcIceServers = buildIceServers(iceServers)
        val rtcConfig = PeerConnection.RTCConfiguration(rtcIceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = factory?.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                _state.value = _state.value.copy(iceConnectionState = newState?.name ?: "UNKNOWN")
                when (newState) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> onConnectedCallback?.invoke()
                    PeerConnection.IceConnectionState.FAILED,
                    PeerConnection.IceConnectionState.CLOSED -> onDisconnectedCallback?.invoke()
                    else -> {}
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                val payload = buildJsonObject {
                    put("sdpMid", candidate.sdpMid ?: "")
                    put("sdpMLineIndex", candidate.sdpMLineIndex)
                    put("candidate", candidate.sdp)
                }.toString()
                onLocalIceCandidate?.invoke(payload)
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) {
                    _state.value = _state.value.copy(remoteVideoTrack = track)
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dc: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track() as? VideoTrack
                if (track != null) {
                    _state.value = _state.value.copy(remoteVideoTrack = track)
                }
            }
        })

        val f = factory ?: return
        val audioConstraints = MediaConstraints()
        audioSource = f.createAudioSource(audioConstraints)
        localAudioTrack = f.createAudioTrack("PINGORA_AUDIO", audioSource).apply { setEnabled(true) }
        peerConnection?.addTrack(localAudioTrack, listOf("PINGORA_STREAM"))

        if (isVideoCall) {
            setupVideoTrack(f)
        }

        _state.value = WebRtcUiState(
            isInitialized = true,
            isMicMuted = false,
            isSpeakerOn = isVideoCall,
            isCameraEnabled = isVideoCall,
            isUsingFrontCamera = true,
            localVideoTrack = localVideoTrack
        )

        if (isCaller) {
            createOffer(isVideoCall)
        }
    }

    private fun createOffer(isVideoCall: Boolean) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        peerConnection?.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                sdp ?: return
                peerConnection?.setLocalDescription(SimpleSdpObserver(), sdp)
                val payload = buildJsonObject {
                    put("type", "offer")
                    put("sdp", sdp.description)
                }.toString()
                onLocalSdpReady?.invoke("offer", payload)
            }
        }, constraints)
    }

    fun handleRemoteSignal(signal: CallSignal) {
        val pc = peerConnection ?: return
        when (signal.signalType) {
            "offer" -> {
                val obj = runCatching { json.parseToJsonElement(signal.payload).jsonObject }.getOrNull() ?: return
                val sdpText = obj["sdp"]?.jsonPrimitive?.content ?: return
                val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdpText)
                pc.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        hasRemoteDescription = true
                        flushPendingIce()
                        val constraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                            mandatory.add(
                                MediaConstraints.KeyValuePair(
                                    "OfferToReceiveVideo",
                                    if (_state.value.isCameraEnabled) "true" else "false"
                                )
                            )
                        }
                        pc.createAnswer(object : SimpleSdpObserver() {
                            override fun onCreateSuccess(answerSdp: SessionDescription?) {
                                answerSdp ?: return
                                pc.setLocalDescription(SimpleSdpObserver(), answerSdp)
                                val payload = buildJsonObject {
                                    put("type", "answer")
                                    put("sdp", answerSdp.description)
                                }.toString()
                                onLocalSdpReady?.invoke("answer", payload)
                            }
                        }, constraints)
                    }
                }, remoteDesc)
            }
            "answer" -> {
                val obj = runCatching { json.parseToJsonElement(signal.payload).jsonObject }.getOrNull() ?: return
                val sdpText = obj["sdp"]?.jsonPrimitive?.content ?: return
                val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sdpText)
                pc.setRemoteDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        hasRemoteDescription = true
                        flushPendingIce()
                    }
                }, remoteDesc)
            }
            "ice" -> {
                val obj = runCatching { json.parseToJsonElement(signal.payload).jsonObject }.getOrNull() ?: return
                val sdpMid = obj["sdpMid"]?.jsonPrimitive?.content ?: ""
                val mLine = obj["sdpMLineIndex"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val cand = obj["candidate"]?.jsonPrimitive?.content ?: return
                val ice = IceCandidate(sdpMid, mLine, cand)
                if (hasRemoteDescription) {
                    pc.addIceCandidate(ice)
                } else {
                    pendingRemoteIce.add(ice)
                }
            }
        }
    }

    fun toggleMicMute(): Boolean {
        val nextMuted = !_state.value.isMicMuted
        localAudioTrack?.setEnabled(!nextMuted)
        _state.value = _state.value.copy(isMicMuted = nextMuted)
        return nextMuted
    }

    fun toggleSpeaker(): Boolean {
        val nextSpeaker = !_state.value.isSpeakerOn
        configureAudioRouting(nextSpeaker)
        _state.value = _state.value.copy(isSpeakerOn = nextSpeaker)
        return nextSpeaker
    }

    fun toggleCamera(): Boolean {
        val nextEnabled = !_state.value.isCameraEnabled
        localVideoTrack?.setEnabled(nextEnabled)
        _state.value = _state.value.copy(isCameraEnabled = nextEnabled)
        return nextEnabled
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                _state.value = _state.value.copy(isUsingFrontCamera = isFrontCamera)
            }

            override fun onCameraSwitchError(errorDescription: String?) {}
        })
    }

    fun release() {
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        hasRemoteDescription = false
        pendingRemoteIce.clear()
        resetAudioRouting()
        _state.value = WebRtcUiState()
    }

    private fun flushPendingIce() {
        val pc = peerConnection ?: return
        pendingRemoteIce.forEach { pc.addIceCandidate(it) }
        pendingRemoteIce.clear()
    }

    private fun ensureFactory() {
        if (factory != null) return
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(context)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)

        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    private fun setupVideoTrack(f: PeerConnectionFactory) {
        val enumerator = Camera2Enumerator(context)
        val frontCamera = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
        val backCamera = enumerator.deviceNames.firstOrNull { enumerator.isBackFacing(it) }
        val chosen = frontCamera ?: backCamera ?: return

        val capturer = enumerator.createCapturer(chosen, null) ?: return
        val textureHelper = SurfaceTextureHelper.create("PingoraCaptureThread", eglBase.eglBaseContext)
        val vSource = f.createVideoSource(capturer.isScreencast)
        capturer.initialize(textureHelper, context, vSource.capturerObserver)
        runCatching { capturer.startCapture(720, 1280, 30) }

        val track = f.createVideoTrack("PINGORA_VIDEO", vSource).apply { setEnabled(true) }
        peerConnection?.addTrack(track, listOf("PINGORA_STREAM"))

        videoCapturer = capturer
        surfaceTextureHelper = textureHelper
        videoSource = vSource
        localVideoTrack = track
    }

    private fun buildIceServers(configs: List<IceServerConfig>): List<PeerConnection.IceServer> {
        val list = mutableListOf<PeerConnection.IceServer>()
        configs.forEach { config ->
            val validUrls = config.urls.map { it.trim() }.filter { it.isNotEmpty() }
            if (validUrls.isNotEmpty()) {
                val builder = PeerConnection.IceServer.builder(validUrls)
                if (!config.username.isNullOrBlank()) {
                    builder.setUsername(config.username)
                }
                if (!config.credential.isNullOrBlank()) {
                    builder.setPassword(config.credential)
                }
                list.add(builder.createIceServer())
            }
        }
        if (list.isEmpty()) {
            list.add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
            list.add(PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer())
        }
        return list
    }

    private fun configureAudioRouting(speakerOn: Boolean) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speakerOn
        }
    }

    private fun resetAudioRouting() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_NORMAL
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = false
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
