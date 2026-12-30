package app.learnstead.focus

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class Ambience(val label: String) { OFF("Silent"), RAIN("Rain"), WAVES("Waves"), HUM("Deep hum") }

/** Calm noise worked out on the phone, so it needs no files, no license and no internet. */
object Noise {
    const val RATE = 22_050
    private const val SECONDS = 12
    private const val FADE = RATE

    fun samples(kind: Ambience, random: Random = Random(7)): ShortArray {
        val n = RATE * SECONDS
        val raw = FloatArray(n + FADE)
        var low = 0f
        var lower = 0f
        var slow = 0f
        for (i in raw.indices) {
            val white = random.nextFloat() * 2 - 1
            low += (white - low) * 0.35f
            slow += (white - slow) * 0.05f
            lower += (slow - lower) * 0.05f
            raw[i] = when (kind) {
                Ambience.RAIN -> (low - slow) * 0.5f + slow * 0.4f
                // Two waves in one round, so that the end meets the start.
                Ambience.WAVES -> {
                    val at = (i.toFloat() / n * 2) % 1f
                    val swell = 0.5f - 0.5f * cos(2 * PI.toFloat() * at)
                    slow * (0.35f + 1.3f * swell * swell) + (low - slow) * 0.35f * swell * swell * swell
                }
                Ambience.HUM -> lower * 3f
                Ambience.OFF -> 0f
            }
        }
        if (kind == Ambience.RAIN) repeat(SECONDS * 14) {
            // Single drops on a window.
            val at = random.nextInt(n - 900)
            val pitch = 900 + random.nextInt(1_600)
            val loud = 0.03f + random.nextFloat() * 0.09f
            for (k in 0 until 900) raw[at + k] += loud * exp(-k / 130f) * sin(2 * PI.toFloat() * pitch * k / RATE)
        }
        // The first second is mixed with what follows the last one, so the loop has no click.
        for (i in 0 until FADE) {
            val t = i.toFloat() / FADE * PI.toFloat() / 2
            raw[i] = raw[i] * sin(t) + raw[n + i] * cos(t)
        }
        val peak = (0 until n).maxOf { kotlin.math.abs(raw[it]) }.coerceAtLeast(1e-6f)
        return ShortArray(n) { (raw[it] / peak * 0.5f * Short.MAX_VALUE).toInt().toShort() }
    }
}

/** Plays over the media volume. Music of another app pauses, and gets the speaker back afterwards. */
class AmbiencePlayer(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val about = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(about)
        .setOnAudioFocusChangeListener { change -> if (change <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) quiet() else if (change == AudioManager.AUDIOFOCUS_GAIN) runCatching { track?.play() } }
        .build()
    private var track: AudioTrack? = null

    /** [samples] were made in the background, because that takes a moment. */
    fun play(samples: ShortArray) {
        stop()
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        val format = AudioFormat.Builder().setSampleRate(Noise.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        track = runCatching {
            AudioTrack.Builder().setAudioAttributes(about).setAudioFormat(format).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size * 2).build().apply {
                write(samples, 0, samples.size)
                setLoopPoints(0, samples.size, -1)
                play()
            }
        }.getOrNull()
    }

    private fun quiet() { runCatching { track?.pause() } }

    fun stop() {
        track?.let { runCatching { it.pause() }; it.release() }
        track = null
        audio.abandonAudioFocusRequest(request)
    }
}
