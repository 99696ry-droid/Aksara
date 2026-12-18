package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

class CallMediaEngine(
    private val context: Context,
    private val rtdb: FirebaseRtdbClient
) {
    companion object {
        private const val SAMPLE_RATE = 8000
        private const val SAMPLES_PER_PACKET = 1600 // 200ms per packet (~1.6KB mu-law)
    }

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _remoteVideoJpeg = MutableStateFlow<ByteArray?>(null)
    val remoteVideoJpeg: StateFlow<ByteArray?> = _remoteVideoJpeg.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    @Volatile
    private var activeCallId: String? = null
    @Volatile
    private var myStreamSlug: String = ""
    @Volatile
    private var partnerStreamSlug: String = ""
    @Volatile
    private var mutedFlag: Boolean = false
    @Volatile
    private var camOffFlag: Boolean = false
    @Volatile
    private var videoModeFlag: Boolean = false

    private var audioSendJob: Job? = null
    private var audioRecvJob: Job? = null
    private var videoRecvJob: Job? = null
    private var videoSendJob: Job? = null
    private var lastFrameSentAt: Long = 0L

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    fun start(
        scope: CoroutineScope,
        callId: String,
        myUser: String,
        partnerUser: String,
        isVideo: Boolean,
        initialMuted: Boolean,
        initialCamOff: Boolean
    ) {
        if (activeCallId == callId) return
        stop(cleanupRemote = false)

        activeCallId = callId
        myStreamSlug = AuthCredentials.slugOf(myUser)
        partnerStreamSlug = AuthCredentials.slugOf(partnerUser)
        mutedFlag = initialMuted
        camOffFlag = initialCamOff
        videoModeFlag = isVideo
        _remoteVideoJpeg.value = null
        _micLevel.value = 0f

        configureAudioRouting(speakerOn = isVideo)

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startAudioCaptureLoop(scope, callId)
        }
        startAudioPlaybackLoop(scope, callId)

        if (isVideo) {
            startVideoReceiveLoop(scope, callId)
        }
    }

    fun setMuted(muted: Boolean) {
        mutedFlag = muted
        if (muted) _micLevel.value = 0f
    }

    fun setCameraOff(off: Boolean, scope: CoroutineScope? = null) {
        camOffFlag = off
        val cid = activeCallId ?: return
        if (off && scope != null) {
            scope.launch(Dispatchers.IO) {
                val payload = JSONObject().apply {
                    put("camOff", true)
                    put("ts", System.currentTimeMillis())
                }
                rtdb.putCallMediaPacket(cid, "video_$myStreamSlug", payload)
            }
        }
    }

    fun toggleSpeaker(): Boolean {
        val next = !_isSpeakerOn.value
        configureAudioRouting(next)
        return next
    }

    private fun configureAudioRouting(speakerOn: Boolean) {
        _isSpeakerOn.value = speakerOn
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (speakerOn) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = am.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) {
                    am.setCommunicationDevice(device)
                } else {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = speakerOn
                }
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = speakerOn
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudioCaptureLoop(scope: CoroutineScope, callId: String) {
        audioSendJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(SAMPLES_PER_PACKET * 2)

            val record = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull() ?: return@launch

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { record.release() }
                return@launch
            }
            audioRecord = record

            runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                        enabled = true
                    }
                }
                if (NoiseSuppressor.isAvailable()) {
                    noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply {
                        enabled = true
                    }
                }
            }

            runCatching { record.startRecording() }
            val pcmBuf = ShortArray(SAMPLES_PER_PACKET)
            val ulawBuf = ByteArray(SAMPLES_PER_PACKET)
            var seq = 0L

            try {
                while (isActive && activeCallId == callId) {
                    val read = record.read(pcmBuf, 0, pcmBuf.size)
                    if (read <= 0) {
                        delay(20L)
                        continue
                    }
                    if (mutedFlag) {
                        _micLevel.value = 0f
                        continue
                    }

                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = pcmBuf[i].toDouble()
                        sumSq += s * s
                        ulawBuf[i] = linearToUlaw(pcmBuf[i].toInt())
                    }
                    val rms = sqrt(sumSq / read) / 10000.0
                    _micLevel.value = rms.toFloat().coerceIn(0f, 1f)

                    seq += 1L
                    val b64 = Base64.encodeToString(ulawBuf, 0, read, Base64.NO_WRAP)
                    val payload = JSONObject().apply {
                        put("seq", seq)
                        put("ts", System.currentTimeMillis())
                        put("data", b64)
                    }
                    rtdb.putCallMediaPacket(callId, "audio_$myStreamSlug", payload)
                }
            } finally {
                runCatching { record.stop() }
                runCatching { record.release() }
                runCatching { echoCanceler?.release() }
                runCatching { noiseSuppressor?.release() }
                echoCanceler = null
                noiseSuppressor = null
                audioRecord = null
            }
        }
    }

    private fun startAudioPlaybackLoop(scope: CoroutineScope, callId: String) {
        audioRecvJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(SAMPLES_PER_PACKET * 2)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBuf * 2)
                    .build()
            }.getOrNull() ?: return@launch

            audioTrack = track
            runCatching { track.play() }
            var lastPlayedSeq = -1L

            try {
                while (isActive && activeCallId == callId) {
                    val pkt = rtdb.fetchCallMediaPacket(callId, "audio_$partnerStreamSlug").getOrNull()
                    if (pkt != null) {
                        val seq = pkt.optLong("seq", -1L)
                        val b64 = pkt.optString("data", "")
                        if (seq > lastPlayedSeq && b64.isNotBlank()) {
                            lastPlayedSeq = seq
                            val ulaw = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                            if (ulaw != null && ulaw.isNotEmpty()) {
                                val pcm = ShortArray(ulaw.size) { idx -> ulawToLinear(ulaw[idx]) }
                                track.write(pcm, 0, pcm.size)
                            }
                        }
                    }
                    delay(140L)
                }
            } finally {
                runCatching { track.pause() }
                runCatching { track.flush() }
                runCatching { track.release() }
                audioTrack = null
            }
        }
    }

    fun pushVideoFrame(scope: CoroutineScope, jpegBytes: ByteArray) {
        val cid = activeCallId ?: return
        if (!videoModeFlag || camOffFlag) return
        val now = System.currentTimeMillis()
        if (now - lastFrameSentAt < 280L) return
        if (videoSendJob?.isActive == true) return
        lastFrameSentAt = now

        videoSendJob = scope.launch(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("camOff", false)
                put("ts", System.currentTimeMillis())
                put("frame", Base64.encodeToString(jpegBytes, Base64.NO_WRAP))
            }
            rtdb.putCallMediaPacket(cid, "video_$myStreamSlug", payload)
        }
    }

    private fun startVideoReceiveLoop(scope: CoroutineScope, callId: String) {
        videoRecvJob = scope.launch(Dispatchers.IO) {
            var lastTs = -1L
            while (isActive && activeCallId == callId) {
                val pkt = rtdb.fetchCallMediaPacket(callId, "video_$partnerStreamSlug").getOrNull()
                if (pkt != null) {
                    val ts = pkt.optLong("ts", 0L)
                    val partnerCamOff = pkt.optBoolean("camOff", false)
                    if (partnerCamOff) {
                        _remoteVideoJpeg.value = null
                    } else if (ts > lastTs) {
                        lastTs = ts
                        val b64 = pkt.optString("frame", "")
                        if (b64.isNotBlank()) {
                            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                            if (bytes != null && bytes.isNotEmpty()) {
                                _remoteVideoJpeg.value = bytes
                            }
                        }
                    }
                }
                delay(240L)
            }
        }
    }

    fun stop(cleanupRemote: Boolean = true, cleanupScope: CoroutineScope? = null) {
        val oldCallId = activeCallId
        activeCallId = null
        audioSendJob?.cancel()
        audioRecvJob?.cancel()
        videoRecvJob?.cancel()
        videoSendJob?.cancel()
        audioSendJob = null
        audioRecvJob = null
        videoRecvJob = null
        videoSendJob = null

        _micLevel.value = 0f
        _remoteVideoJpeg.value = null
        _isSpeakerOn.value = false

        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = false
                }
                am.mode = AudioManager.MODE_NORMAL
            }
        }

        if (cleanupRemote && !oldCallId.isNullOrBlank() && cleanupScope != null) {
            cleanupScope.launch(Dispatchers.IO) {
                rtdb.clearCallMedia(oldCallId)
            }
        }
    }

    // Standard ITU-T G.711 mu-law compression & expansion
    private fun linearToUlaw(sampleInput: Int): Byte {
        var sample = sampleInput
        var sign = (sample shr 8) and 0x80
        if (sign != 0) sample = -sample
        if (sample > 32635) sample = 32635
        sample += 0x84

        var exponent = 7
        var expMask = 0x4000
        while (exponent > 0 && (sample and expMask) == 0) {
            exponent--
            expMask = expMask shr 1
        }
        val mantissa = (sample shr (exponent + 3)) and 0x0F
        return ((sign or (exponent shl 4) or mantissa).inv() and 0xFF).toByte()
    }

    private fun ulawToLinear(ulawByte: Byte): Short {
        val u = ulawByte.toInt().inv() and 0xFF
        val sign = u and 0x80
        val exponent = (u shr 4) and 0x07
        val mantissa = u and 0x0F
        var sample = ((mantissa shl 3) + 0x84) shl exponent
        sample -= 0x84
        return (if (sign != 0) -sample else sample).toShort()
    }
}
