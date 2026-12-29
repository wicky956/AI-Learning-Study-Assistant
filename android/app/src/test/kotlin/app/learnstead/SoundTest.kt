package app.learnstead

import android.media.AudioManager
import app.learnstead.sound.Sound
import app.learnstead.sound.SoundPlayer
import app.learnstead.sound.Sounds
import app.learnstead.ui.Wins
import org.junit.Assert.assertEquals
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
        listOf(AudioManager.RINGER_MODE_SILENT, AudioManager.RINGER_MODE_VIBRATE).forEach { mode ->
            audio.ringerMode = mode
            player.play(Sound.RIGHT, 0)
            assertEquals(false, pool.wasResourcePlayed(Sound.RIGHT.file))
        }
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        player.play(Sound.RIGHT, 0)
        assertEquals(true, pool.wasResourcePlayed(Sound.RIGHT.file))
    }

    @Test
    fun rightAnswersInARowRiseByOneOctaveAtMost() {
        assertEquals(1f, Sounds.speed(0), 0.001f)
        assertEquals(2f, Sounds.speed(5), 0.001f)
        assertEquals(2f, Sounds.speed(40), 0.001f)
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
