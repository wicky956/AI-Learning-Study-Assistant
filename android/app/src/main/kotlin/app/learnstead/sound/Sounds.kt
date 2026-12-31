package app.learnstead.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import androidx.annotation.RawRes
import app.learnstead.R
import kotlin.math.pow
import kotlin.random.Random

/** The moments that have a sound, from quiet and often to a little louder and rare. tools/make_sounds.py makes the files. */
enum class Sound(@RawRes val file: Int) {
    /** A button. */
    TAP(R.raw.sound_tap),
    /** Something was chosen or has landed. */
    POP(R.raw.sound_pop),
    FLIP(R.raw.sound_flip),
    SWIPE(R.raw.sound_swipe),
    /** Chalk writes on the board. */
    CHALK(R.raw.sound_chalk),
    /** The board is wiped for the next idea. */
    WIPE(R.raw.sound_wipe),
    /** The grade lands on the board. */
    STAMP(R.raw.sound_stamp),
    /** Pace hops. */
    JUMP(R.raw.sound_jump),
    /** Points are counted. */
    COUNT(R.raw.sound_count),
    RIGHT(R.raw.sound_right),
    WRONG(R.raw.sound_wrong),
    READY(R.raw.sound_ready),
    FINISH(R.raw.sound_finish),
    BADGE(R.raw.sound_badge),
}

fun interface Sounds {
    /** [step] makes the sound higher, for right answers in a row. */
    fun play(sound: Sound, step: Int)

    companion object {
        /** Notes that fit the scale of the other sounds, in half tones. */
        private val STEPS = listOf(0, 2, 4, 7, 9, 12)

        fun speed(step: Int): Float = 2f.pow(STEPS[step.coerceIn(STEPS.indices)] / 12f)

        /** Higher notes seem louder, so they are played more softly. */
        fun volume(step: Int): Float = 1f - 0.07f * step.coerceIn(STEPS.indices)
    }
}

/** Lets the chalk be heard once for a few lines. On every line it would be a noise instead of a sign. */
class Calm(private val sounds: Sounds, private val now: () -> Long = SystemClock::uptimeMillis) : Sounds {
    private var chalk: Long? = null

    override fun play(sound: Sound, step: Int) {
        if (sound == Sound.CHALK) {
            val time = now()
            if (chalk?.let { time - it < CHALK_REST } == true) return
            chalk = time
        }
        sounds.play(sound, step)
    }

    companion object {
        const val CHALK_REST = 2_400L
    }
}

/** What keeps the app's sounds from being heard on this phone right now, or null. */
fun whySilent(audio: AudioManager): String? = when {
    audio.ringerMode == AudioManager.RINGER_MODE_SILENT -> "Your phone is on silent. Turn silent mode off to hear sounds."
    audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 -> "Your phone's media volume is at zero. Turn it up with the volume keys."
    else -> null
}

/**
 * Plays with the media volume, as games do. The volume of system sounds is off or very low on many phones.
 * It stays quiet on silent, but not on vibrate, and never stops the music of another app.
 */
class SoundPlayer(context: Context) : Sounds {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val often = setOf(Sound.TAP, Sound.POP, Sound.CHALK, Sound.SWIPE, Sound.FLIP)
    private val loaded = Sound.entries.associateWith { pool.load(context, it.file, 1) }

    override fun play(sound: Sound, step: Int) {
        if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        // A sound that is not loaded yet is skipped, because it would come too late.
        val volume = Sounds.volume(step)
        // Nothing in nature sounds exactly the same twice. This keeps the sounds that come often from getting on the nerves.
        val vary = if (sound in often) 0.98f + Random.nextFloat() * 0.04f else 1f
        pool.play(loaded.getValue(sound), volume, volume, 0, 0, Sounds.speed(step) * vary)
    }
}
