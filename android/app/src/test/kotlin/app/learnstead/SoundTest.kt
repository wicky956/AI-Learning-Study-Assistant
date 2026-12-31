package app.learnstead

import android.media.AudioManager
import app.learnstead.sound.Calm
import app.learnstead.sound.Sound
import app.learnstead.sound.SoundPlayer
import app.learnstead.sound.Sounds
import app.learnstead.sound.whySilent
import app.learnstead.ui.Wins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSoundPool
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class SoundTest {
    @Test
    fun aSilentPhoneStaysSilent() {
        val context = RuntimeEnvironment.getApplication()
        val player = SoundPlayer(context)
        val pool = shadowOf(ReflectionHelpers.getField<android.media.SoundPool>(player, "pool")) as ShadowSoundPool
        val audio = context.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        player.play(Sound.RIGHT, 0)
        assertEquals(false, pool.wasResourcePlayed(Sound.RIGHT.file))
        assertTrue(whySilent(audio)!!.contains("on silent"))
        listOf(AudioManager.RINGER_MODE_VIBRATE to Sound.RIGHT, AudioManager.RINGER_MODE_NORMAL to Sound.WRONG).forEach { (mode, sound) ->
            audio.ringerMode = mode
            player.play(sound, 0)
            assertEquals(true, pool.wasResourcePlayed(sound.file))
        }
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        assertEquals(null, whySilent(audio))
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
        assertTrue(whySilent(audio)!!.contains("media volume"))
    }

    @Test
    fun rightAnswersInARowRiseByOneOctaveAtMost() {
        assertEquals(1f, Sounds.speed(0), 0.001f)
        assertEquals(2f, Sounds.speed(5), 0.001f)
        assertEquals(2f, Sounds.speed(40), 0.001f)
    }

    @Test
    fun higherNotesAreSofterAndNeverSilent() {
        assertEquals(1f, Sounds.volume(0), 0.001f)
        assertTrue(Sounds.volume(1) < 1f)
        assertTrue(Sounds.volume(40) > 0.5f)
    }

    @Test
    fun chalkRestsBetweenLines() {
        var now = 0L
        val heard = mutableListOf<Pair<Sound, Long>>()
        val calm = Calm({ sound, _ -> heard += sound to now }, { now })
        listOf(0L, 300L, 900L, 2_500L).forEach { now = it; calm.play(Sound.CHALK, 0) }
        calm.play(Sound.RIGHT, 0)
        calm.play(Sound.RIGHT, 1)
        assertEquals(listOf(Sound.CHALK to 0L, Sound.CHALK to 2_500L, Sound.RIGHT to 2_500L, Sound.RIGHT to 2_500L), heard)
    }

    @Test
    fun winsAreCelebratedOnce() {
        val wins = Wins()
        wins.update(mapOf("level 1" to "You reached level 1"))
        assertEquals(emptyList<String?>(), wins.take())
        wins.update(mapOf("level 2" to "You reached level 2", "b BRONZE" to null))
        assertEquals(listOf("You reached level 2", null), wins.take())
        assertEquals(emptyList<String?>(), wins.take())
    }
}
