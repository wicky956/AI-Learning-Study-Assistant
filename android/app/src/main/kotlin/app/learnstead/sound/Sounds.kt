package app.learnstead.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.annotation.RawRes
import app.learnstead.R
import kotlin.math.pow

/** The moments that have a sound, from quiet and often to loud and rare. tools/make_sounds.py makes the files. */
enum class Sound(@RawRes val file: Int) {
    /** A button. */
    TAP(R.raw.sound_tap),
    /** Something was chosen or has landed. */
    POP(R.raw.sound_pop),
    FLIP(R.raw.sound_flip),
    SWIPE(R.raw.sound_swipe),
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
    }
}

/** Plays with the volume of the phone's other short sounds. It never stops the music of another app. */
class SoundPlayer(context: Context) : Sounds {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val loaded = Sound.entries.associateWith { pool.load(context, it.file, 1) }

    override fun play(sound: Sound, step: Int) {
        // Some phones play these sounds on silent as well.
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        // A sound that is not loaded yet is skipped, because it would come too late.
        pool.play(loaded.getValue(sound), 1f, 1f, 0, 0, Sounds.speed(step))
    }
}
