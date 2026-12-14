package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.game.GameAudioEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SoundEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val soundIds = mutableMapOf<String, Int>()
    private var ready = false

    var sfxEnabled: Boolean = true
    var hapticsEnabled: Boolean = true
    var masterVolume: Float = 0.85f

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(12)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    init {
        scope.launch {
            generateAndLoadClips()
        }
    }

    private fun generateAndLoadClips() {
        val dir = File(appContext.cacheDir, "dz_sfx").apply { mkdirs() }
        val clips = mapOf(
            "shot_m4a1" to synthGunshot(durationMs = 220, punchHz = 155f, tailDecay = 16f, crackGain = 0.9f, suppressed = false),
            "shot_mp5k" to synthGunshot(durationMs = 170, punchHz = 195f, tailDecay = 22f, crackGain = 0.75f, suppressed = false),
            "shot_spas12" to synthGunshot(durationMs = 340, punchHz = 92f, tailDecay = 9.5f, crackGain = 1.0f, suppressed = false),
            "shot_viper50" to synthGunshot(durationMs = 280, punchHz = 125f, tailDecay = 12f, crackGain = 1.0f, suppressed = false),
            "shot_m24" to synthGunshot(durationMs = 400, punchHz = 105f, tailDecay = 7.5f, crackGain = 1.0f, suppressed = false),
            "shot_suppressed" to synthGunshot(durationMs = 130, punchHz = 240f, tailDecay = 28f, crackGain = 0.35f, suppressed = true),
            "dry_fire" to synthClick(durationMs = 45, freq = 1400f, decay = 65f),
            "mag_out" to synthMechanicalSlide(durationMs = 130, startHz = 920f, endHz = 420f),
            "mag_in" to synthMechanicalSlide(durationMs = 145, startHz = 360f, endHz = 880f),
            "bolt_rack" to synthDoubleClick(durationMs = 180, f1 = 1250f, f2 = 1680f),
            "shell_insert" to synthClick(durationMs = 80, freq = 1150f, decay = 40f),
            "hitmarker" to synthClick(durationMs = 55, freq = 2200f, decay = 58f),
            "headshot" to synthDoubleClick(durationMs = 140, f1 = 2600f, f2 = 3400f),
            "player_hurt" to synthImpact(durationMs = 190, freq = 75f),
            "car_impact" to synthImpact(durationMs = 260, freq = 62f),
            "car_horn" to synthHorn(durationMs = 260),
            "pickup" to synthChime(durationMs = 200, f1 = 660f, f2 = 990f),
            "wave_clear" to synthChime(durationMs = 420, f1 = 523.25f, f2 = 783.99f)
        )

        clips.forEach { (key, pcm) ->
            val file = File(dir, "$key.wav")
            writeWav(file, pcm, 22050)
            soundIds[key] = soundPool.load(file.absolutePath, 1)
        }
        ready = true
    }

    fun handleEvent(event: GameAudioEvent) {
        if (!ready || !sfxEnabled) return
        val v = masterVolume.coerceIn(0f, 1f)
        when (event) {
            is GameAudioEvent.Shot -> {
                val key = if (event.suppressed) "shot_suppressed" else "shot_${event.weaponId}"
                play(key, v, rate = 0.96f + Random.nextFloat() * 0.08f)
                pulseHaptic(if (event.weaponId == "spas12" || event.weaponId == "m24") 36L else 16L, 170)
            }
            GameAudioEvent.DryFire -> play("dry_fire", v * 0.7f)
            GameAudioEvent.MagOut -> play("mag_out", v * 0.85f)
            GameAudioEvent.MagIn -> {
                play("mag_in", v * 0.9f)
                pulseHaptic(18L, 120)
            }
            GameAudioEvent.BoltRack -> {
                play("bolt_rack", v * 0.95f)
                pulseHaptic(22L, 150)
            }
            GameAudioEvent.ShellInsert -> play("shell_insert", v * 0.85f, rate = 0.95f + Random.nextFloat() * 0.1f)
            GameAudioEvent.Hitmarker -> play("hitmarker", v * 0.8f)
            GameAudioEvent.Headshot -> {
                play("headshot", v)
                pulseHaptic(24L, 180)
            }
            GameAudioEvent.PlayerHurt -> {
                play("player_hurt", v)
                pulseHaptic(45L, 210)
            }
            GameAudioEvent.CarImpact -> {
                play("car_impact", v)
                pulseHaptic(55L, 230)
            }
            GameAudioEvent.CarHorn -> play("car_horn", v * 0.9f)
            GameAudioEvent.Pickup -> play("pickup", v * 0.85f)
            GameAudioEvent.WaveClear -> play("wave_clear", v)
        }
    }

    fun playUiTick() {
        if (ready && sfxEnabled) play("hitmarker", masterVolume * 0.45f, rate = 0.85f)
    }

    private fun play(key: String, volume: Float, rate: Float = 1.0f) {
        val id = soundIds[key] ?: return
        soundPool.play(id, volume, volume, 1, 0, rate)
    }

    private fun pulseHaptic(millis: Long, amplitude: Int) {
        if (!hapticsEnabled || vibrator == null || !vibrator.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(millis, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(millis)
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        soundPool.release()
    }

    companion object {
        private const val SAMPLE_RATE = 22050

        private fun synthGunshot(
            durationMs: Int,
            punchHz: Float,
            tailDecay: Float,
            crackGain: Float,
            suppressed: Boolean
        ): ShortArray {
            val len = (SAMPLE_RATE * durationMs) / 1000
            val out = ShortArray(len)
            var lp = 0f
            for (i in 0 until len) {
                val t = i.toFloat() / SAMPLE_RATE
                val punchEnv = exp(-t * 32f)
                val sweepFreq = punchHz * exp(-t * 14f) + 45f
                val sub = sin(2.0 * PI * sweepFreq * t).toFloat() * punchEnv * (if (suppressed) 0.45f else 0.95f)

                val noise = (Random.nextFloat() * 2f - 1f) * exp(-t * tailDecay) * crackGain
                // Low-pass filter noise slightly for suppressed vs crisp crack
                val alpha = if (suppressed) 0.14f else 0.62f
                lp += alpha * (noise - lp)

                val metallic = if (!suppressed) {
                    sin(2.0 * PI * 980.0 * t).toFloat() * exp(-t * 48f) * 0.25f
                } else 0f

                val sample = (sub + lp + metallic).coerceIn(-1f, 1f)
                out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        private fun synthClick(durationMs: Int, freq: Float, decay: Float): ShortArray {
            val len = (SAMPLE_RATE * durationMs) / 1000
            val out = ShortArray(len)
            for (i in 0 until len) {
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * decay)
                val sig = (sin(2.0 * PI * freq * t).toFloat() * 0.7f + (Random.nextFloat() * 2f - 1f) * 0.3f) * env
                out[i] = (sig.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        private fun synthDoubleClick(durationMs: Int, f1: Float, f2: Float): ShortArray {
            val len = (SAMPLE_RATE * durationMs) / 1000
            val out = ShortArray(len)
            val split = len / 2
            for (i in 0 until len) {
                val localIdx = if (i < split) i else i - split
                val freq = if (i < split) f1 else f2
                val t = localIdx.toFloat() / SAMPLE_RATE
                val env = exp(-t * 46f)
                val sig = sin(2.0 * PI * freq * t).toFloat() * env * 0.85f
                out[i] = (sig.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        private fun synthMechanicalSlide(durationMs: Int, startHz: Float, endHz: Float): ShortArray {
            val len = (SAMPLE_RATE * durationMs) / 1000
            val out = ShortArray(len)
            for (i in 0 until len) {
                val p = i.toFloat() / len
                val t = i.toFloat() / SAMPLE_RATE
                val freq = startHz + (endHz - startHz) * p
                val env = exp(-t * 18f)
                val click = if (p > 0.78f) exp(-(p - 0.78f) * 50f) * 0.7f else 0f
                val sig = (sin(2.0 * PI * freq * t).toFloat() * 0.45f * env +
                    (Random.nextFloat() * 2f - 1f) * 0.25f * env + click)
                out[i] = (sig.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        private fun synthImpact(durationMs: Int, freq: Float): ShortArray {
            val len = (SAMPLE_RATE * durationMs) / 1000
            val out = ShortArray(len)
            for (i in 0 until len) {
                val t = i.toFloat() / SAMPLE_RATE
                val env = exp(-t * 14f)
                val thump = sin(2.0 * PI * freq * exp(-t * 5f) * t).toFloat() * 0.85f
                val crunch = (Random.nextFloat() * 2f - 1f) * 0.4f * exp(-t * 24f)
                val sig = (thump + crunch) * env
                out[i] = (sig.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        private fun synthHorn(durationMs: Int): ShortArray {
            val len = (SAMPLE_RATE * durationMs) / 1000
            val out = ShortArray(len)
            for (i in 0 until len) {
                val t = i.toFloat() / SAMPLE_RATE
                val env = (1f - (i.toFloat() / len) * 0.3f)
                val sig = (sin(2.0 * PI * 370.0 * t).toFloat() + sin(2.0 * PI * 466.0 * t).toFloat()) * 0.4f * env
                out[i] = (sig.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        private fun synthChime(durationMs: Int, f1: Float, f2: Float): ShortArray {
            val len = (SAMPLE_RATE * durationMs) / 1000
            val out = ShortArray(len)
            for (i in 0 until len) {
                val t = i.toFloat() / SAMPLE_RATE
                val freq = if (i < len / 2) f1 else f2
                val env = exp(-t * 8f)
                val sig = sin(2.0 * PI * freq * t).toFloat() * env * 0.65f
                out[i] = (sig.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
            return out
        }

        private fun writeWav(file: File, pcm: ShortArray, sampleRate: Int) {
            val dataBytes = pcm.size * 2
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + dataBytes)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1) // PCM
                putShort(1) // Mono
                putInt(sampleRate)
                putInt(sampleRate * 2)
                putShort(2)
                putShort(16)
                put("data".toByteArray())
                putInt(dataBytes)
            }
            val dataBuf = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
            pcm.forEach { dataBuf.putShort(it) }
            FileOutputStream(file).use { fos ->
                fos.write(header.array())
                fos.write(dataBuf.array())
            }
        }
    }
}
