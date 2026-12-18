package com.example.data

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class VoicePlaybackState(
    val playingMsgId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class VoiceRecorderController {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    fun start(context: Context): Result<Unit> = runCatching {
        cancel()
        val file = File(context.cacheDir, "voice_note_${System.currentTimeMillis()}.m4a")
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
            setAudioSamplingRate(16000)
            setAudioEncodingBitRate(24000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        outputFile = file
        startedAtMs = System.currentTimeMillis()
    }.onFailure {
        cancel()
    }

    fun currentDurationSeconds(): Long {
        if (startedAtMs <= 0L) return 0L
        return ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(0L)
    }

    fun currentAmplitudeNormalized(): Float {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (amp / 22000f).coerceIn(0.08f, 1f)
    }

    fun stopAndBuildAttachment(): Result<ChatAttachment> = runCatching {
        val mr = recorder ?: error("Recorder active nahi hai")
        val file = outputFile ?: error("Voice file nahi mili")
        val durationSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
        recorder = null
        outputFile = null
        startedAtMs = 0L

        runCatching { mr.stop() }
        runCatching { mr.release() }

        if (!file.exists() || file.length() <= 0L) {
            runCatching { file.delete() }
            error("Voice record nahi ho saki")
        }
        val bytes = file.readBytes()
        runCatching { file.delete() }
        if (bytes.size > 4 * 1024 * 1024) {
            error("Voice message 4MB se chhota rakhein")
        }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        ChatAttachment(
            kind = "voice",
            name = "Voice ${PlannerFormatting.formatCallDuration(durationSec)}",
            size = bytes.size.toLong(),
            dataUrl = "data:audio/mp4;base64,$b64"
        )
    }

    fun cancel() {
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        startedAtMs = 0L
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        if (file != null) {
            runCatching { file.delete() }
        }
    }
}

class VoicePlayerController {
    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    private var player: MediaPlayer? = null
    private var tickerJob: Job? = null

    fun togglePlay(context: Context, scope: CoroutineScope, msgId: String, dataUrl: String) {
        val cur = _playbackState.value
        val activePlayer = player
        if (cur.playingMsgId == msgId && activePlayer != null) {
            if (cur.isPlaying) {
                runCatching { activePlayer.pause() }
                tickerJob?.cancel()
                _playbackState.value = cur.copy(
                    isPlaying = false,
                    positionMs = runCatching { activePlayer.currentPosition.toLong() }.getOrDefault(cur.positionMs)
                )
            } else {
                runCatching { activePlayer.start() }
                _playbackState.value = cur.copy(isPlaying = true)
                startProgressTicker(scope, msgId)
            }
            return
        }

        stop()

        scope.launch(Dispatchers.IO) {
            val fileResult = runCatching {
                val cacheDir = File(context.cacheDir, "voice_cache").apply { mkdirs() }
                val safeName = msgId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val targetFile = File(cacheDir, "$safeName.m4a")
                if (!targetFile.exists() || targetFile.length() == 0L) {
                    val b64 = if (dataUrl.contains(",")) dataUrl.substringAfter(",") else dataUrl
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    targetFile.writeBytes(bytes)
                }
                targetFile
            }
            val audioFile = fileResult.getOrNull() ?: return@launch

            launch(Dispatchers.Main) {
                runCatching {
                    val mp = MediaPlayer().apply {
                        setDataSource(audioFile.absolutePath)
                        prepare()
                    }
                    player = mp
                    val totalDur = mp.duration.toLong().coerceAtLeast(0L)
                    mp.setOnCompletionListener {
                        tickerJob?.cancel()
                        _playbackState.value = VoicePlaybackState()
                        runCatching { mp.release() }
                        if (player === mp) player = null
                    }
                    mp.start()
                    _playbackState.value = VoicePlaybackState(
                        playingMsgId = msgId,
                        isPlaying = true,
                        positionMs = 0L,
                        durationMs = totalDur
                    )
                    startProgressTicker(scope, msgId)
                }.onFailure {
                    stop()
                }
            }
        }
    }

    private fun startProgressTicker(scope: CoroutineScope, msgId: String) {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val mp = player ?: break
                val curState = _playbackState.value
                if (curState.playingMsgId != msgId || !curState.isPlaying) break
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(curState.positionMs)
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(curState.durationMs)
                _playbackState.value = curState.copy(positionMs = pos, durationMs = dur)
                delay(150L)
            }
        }
    }

    fun stop() {
        tickerJob?.cancel()
        tickerJob = null
        val mp = player
        player = null
        if (mp != null) {
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        _playbackState.value = VoicePlaybackState()
    }
}
