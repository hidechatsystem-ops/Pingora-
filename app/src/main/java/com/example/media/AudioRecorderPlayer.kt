package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import kotlin.math.min

data class RecordingState(
    val isRecording: Boolean = false,
    val elapsedSec: Int = 0,
    val liveWaveform: List<Float> = emptyList()
)

data class PlaybackState(
    val playingMessageId: String? = null,
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val currentSec: Int = 0,
    val totalSec: Int = 0,
    val speed: Float = 1.0f
)

data class RecordedVoice(
    val bytes: ByteArray,
    val durationSec: Int,
    val waveform: List<Float>,
    val fileName: String
)

class AudioRecorderPlayer(
    private val context: Context,
    private val supabaseClient: SupabaseClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var recordStartMs: Long = 0L
    private var recordJob: Job? = null
    private val collectedSamples = mutableListOf<Float>()

    private val _recordingState = MutableStateFlow(RecordingState())
    val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private var player: MediaPlayer? = null
    private var playbackJob: Job? = null

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    fun startRecording(): Boolean {
        stopPlayback()
        cancelRecording()
        return runCatching {
            val file = File(context.cacheDir, "pingora_voice_${System.currentTimeMillis()}.m4a")
            outputFile = file
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(22_050)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            recordStartMs = System.currentTimeMillis()
            collectedSamples.clear()
            _recordingState.value = RecordingState(isRecording = true, elapsedSec = 0, liveWaveform = emptyList())

            recordJob = scope.launch {
                while (_recordingState.value.isRecording) {
                    val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val normalized = (amp / 24_000f).coerceIn(0.14f, 1.0f)
                    collectedSamples.add(normalized)
                    val elapsed = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt()
                    _recordingState.value = RecordingState(
                        isRecording = true,
                        elapsedSec = elapsed,
                        liveWaveform = collectedSamples.takeLast(28)
                    )
                    delay(120L)
                }
            }
            true
        }.getOrElse {
            cancelRecording()
            false
        }
    }

    fun finishRecording(): RecordedVoice? {
        val file = outputFile
        val mr = recorder
        val elapsedSec = maxOf(1, ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt())
        recordJob?.cancel()
        _recordingState.value = RecordingState()
        recorder = null
        outputFile = null

        if (mr == null || file == null) return null
        return runCatching {
            mr.stop()
            mr.release()
            val bytes = file.readBytes()
            file.delete()
            if (bytes.isEmpty()) return null
            val condensed = condenseWaveform(collectedSamples, 22)
            RecordedVoice(
                bytes = bytes,
                durationSec = elapsedSec,
                waveform = condensed,
                fileName = "voice_${System.currentTimeMillis()}.m4a"
            )
        }.getOrElse {
            runCatching { mr.release() }
            runCatching { file.delete() }
            null
        }
    }

    fun cancelRecording() {
        recordJob?.cancel()
        _recordingState.value = RecordingState()
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { outputFile?.delete() }
        outputFile = null
    }

    fun togglePlayPause(messageId: String, audioUrl: String, durationHintSec: Int) {
        val current = _playbackState.value
        if (current.playingMessageId == messageId && player != null) {
            val mp = player ?: return
            if (mp.isPlaying) {
                mp.pause()
                playbackJob?.cancel()
                _playbackState.value = current.copy(isPlaying = false)
            } else {
                mp.start()
                _playbackState.value = current.copy(isPlaying = true)
                startProgressLoop()
            }
            return
        }

        stopPlayback()
        _playbackState.value = PlaybackState(
            playingMessageId = messageId,
            isPlaying = true,
            progress = 0f,
            currentSec = 0,
            totalSec = durationHintSec,
            speed = current.speed
        )

        scope.launch {
            val authHeaders = if (SupabaseConfig.isConfigured && audioUrl.startsWith(SupabaseConfig.supabaseUrl)) {
                supabaseClient.currentAuthHeaders()
            } else {
                emptyMap()
            }
            val prepared = withContext(Dispatchers.IO) {
                runCatching {
                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .build()
                        )
                        if (authHeaders.isNotEmpty()) {
                            setDataSource(context, Uri.parse(audioUrl), authHeaders)
                        } else {
                            setDataSource(audioUrl)
                        }
                        prepare()
                    }
                    mp
                }.getOrNull()
            }
            if (prepared == null) {
                stopPlayback()
                return@launch
            }
            player = prepared
            val totalMs = maxOf(1, prepared.duration)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching {
                    prepared.playbackParams = prepared.playbackParams.setSpeed(_playbackState.value.speed)
                }
            }
            prepared.setOnCompletionListener {
                stopPlayback()
            }
            prepared.start()
            _playbackState.value = _playbackState.value.copy(
                totalSec = maxOf(durationHintSec, totalMs / 1000),
                isPlaying = true
            )
            startProgressLoop()
        }
    }

    fun cyclePlaybackSpeed() {
        val next = when (_playbackState.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _playbackState.value = _playbackState.value.copy(speed = next)
        val mp = player ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val wasPlaying = mp.isPlaying
                mp.playbackParams = mp.playbackParams.setSpeed(next)
                if (!wasPlaying) mp.pause()
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _playbackState.value = PlaybackState(speed = _playbackState.value.speed)
    }

    suspend fun downloadFileToDevice(url: String, fileName: String, mimeType: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).get().build()
                val resp = supabaseClient.mediaHttpClient.newCall(req).execute()
                val bytes = resp.body?.bytes() ?: return@withContext false
                if (!resp.isSuccessful || bytes.isEmpty()) return@withContext false

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PINGORA")
                    }
                    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext false
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "PINGORA")
                    dir.mkdirs()
                    File(dir, fileName).writeBytes(bytes)
                }
                true
            }.getOrDefault(false)
        }

    private fun startProgressLoop() {
        playbackJob?.cancel()
        playbackJob = scope.launch {
            while (player?.isPlaying == true) {
                val mp = player ?: break
                val dur = maxOf(1, mp.duration)
                val pos = mp.currentPosition
                _playbackState.value = _playbackState.value.copy(
                    progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                    currentSec = pos / 1000,
                    totalSec = dur / 1000,
                    isPlaying = true
                )
                delay(120L)
            }
        }
    }

    private fun condenseWaveform(raw: List<Float>, targetCount: Int): List<Float> {
        if (raw.isEmpty()) return List(targetCount) { 0.35f }
        if (raw.size <= targetCount) return raw
        val step = raw.size.toFloat() / targetCount
        return (0 until targetCount).map { idx ->
            val start = (idx * step).toInt()
            val end = min(raw.size, ((idx + 1) * step).toInt().coerceAtLeast(start + 1))
            raw.subList(start, end).maxOrNull() ?: 0.3f
        }
    }
}
