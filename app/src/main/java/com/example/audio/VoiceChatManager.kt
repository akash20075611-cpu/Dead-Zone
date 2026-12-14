package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import com.example.model.VoicePacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class VoiceChatManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _micActive = MutableStateFlow(false)
    val micActive: StateFlow<Boolean> = _micActive.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private var recordJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private val lastPlayedSeq = mutableMapOf<String, Long>()
    private var seqCounter = 0L

    @SuppressLint("MissingPermission")
    fun startCapture(
        onPacketReady: suspend (seq: Long, base64Audio: String) -> Unit
    ) {
        if (recordJob?.isActive == true) return
        _micActive.value = true

        recordJob = scope.launch {
            val sampleRate = 8000
            val chunkSamples = 2000 // 250ms per packet -> 4000 bytes PCM -> ~5.3KB base64
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(chunkSamples * 2)

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    Log.w("VoiceChat", "AudioRecord not initialized")
                    _micActive.value = false
                    return@launch
                }
                recorder.startRecording()

                val pcmBuffer = ByteArray(chunkSamples * 2)
                while (isActive && _micActive.value) {
                    val readBytes = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                    if (readBytes > 0) {
                        val rms = computeRms(pcmBuffer, readBytes)
                        val normalized = (rms / 2400f).coerceIn(0f, 1f)
                        _micLevel.value = normalized
                        val speakingNow = rms > 280f
                        _isSpeaking.value = speakingNow
                        if (speakingNow) {
                            seqCounter++
                            val encoded = Base64.encodeToString(pcmBuffer.copyOf(readBytes), Base64.NO_WRAP)
                            try {
                                onPacketReady(seqCounter, encoded)
                            } catch (e: Exception) {
                                Log.w("VoiceChat", "Voice upload skipped: ${e.message}")
                            }
                        }
                    }
                }
            } catch (se: SecurityException) {
                Log.w("VoiceChat", "RECORD_AUDIO permission missing: ${se.message}")
            } catch (e: Exception) {
                Log.w("VoiceChat", "Voice capture error: ${e.message}")
            } finally {
                _isSpeaking.value = false
                _micLevel.value = 0f
                _micActive.value = false
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                recorder?.release()
            }
        }
    }

    fun stopCapture() {
        _micActive.value = false
        _isSpeaking.value = false
        _micLevel.value = 0f
        recordJob?.cancel()
        recordJob = null
    }

    fun playIncomingPackets(selfUid: String, packets: List<VoicePacket>) {
        for (pkt in packets) {
            if (pkt.userId == selfUid || pkt.audioBase64.isBlank()) continue
            val prevSeq = lastPlayedSeq[pkt.userId] ?: -1L
            if (pkt.seq <= prevSeq) continue
            lastPlayedSeq[pkt.userId] = pkt.seq

            scope.launch {
                try {
                    val bytes = Base64.decode(pkt.audioBase64, Base64.DEFAULT)
                    ensureAudioTrack().write(bytes, 0, bytes.size)
                } catch (e: Exception) {
                    Log.w("VoiceChat", "Voice playback error: ${e.message}")
                }
            }
        }
    }

    private fun ensureAudioTrack(): AudioTrack {
        val existing = audioTrack
        if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) return existing

        val sampleRate = 8000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()
        audioTrack = track
        return track
    }

    private fun computeRms(bytes: ByteArray, length: Int): Float {
        var sumSq = 0.0
        val samples = length / 2
        if (samples == 0) return 0f
        var i = 0
        while (i + 1 < length) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt()
            val sample = (hi shl 8) or lo
            sumSq += sample * sample.toDouble()
            i += 2
        }
        return sqrt(sumSq / samples).toFloat()
    }

    fun release() {
        stopCapture()
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }
}
