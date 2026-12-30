package app.learnstead

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import app.learnstead.focus.Ambience
import app.learnstead.focus.FocusNotice
import app.learnstead.focus.FocusTimer
import app.learnstead.focus.Noise
import app.learnstead.focus.Phase
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class FocusTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private var now = 1_000_000_000L
    private fun timer() = FocusTimer(context.getSharedPreferences("focus", 0)) { now }
    private fun pass(minutes: Double) { now += (minutes * 60_000).toLong() }

    @Test
    fun aSessionCountsOnceAlsoWhenTheAppWasClosed() {
        timer().start(25)
        pass(24.0)
        assertEquals(0, timer().check())
        assertEquals(60_000, timer().millisLeft())
        pass(30.0)
        val later = timer()
        assertEquals(25, later.check())
        assertEquals(0, later.check())
        assertEquals(0, timer().check())
        assertEquals(Phase.FOCUS_DONE, later.focus.value.phase)
        later.rest()
        assertEquals(5 * 60_000L, later.millisLeft())
        pass(5.0)
        assertEquals(0, later.check())
        assertEquals(Phase.BREAK_DONE, later.focus.value.phase)
        assertEquals(25, later.focus.value.minutes)
    }

    @Test
    fun aPauseDoesNotCountAndAnEarlyEndCountsFullMinutes() {
        val timer = timer()
        timer.start(15)
        pass(3.5)
        timer.pause()
        pass(60.0)
        assertEquals(0, timer.check())
        timer.resume()
        pass(1.0)
        assertEquals(4, timer.stop())
        assertEquals(4, timer.focus.value.studied)
        timer.start(15)
        pass(0.5)
        assertEquals(0, timer.stop())
        assertEquals(Phase.READY, timer.focus.value.phase)
    }

    @Test
    fun theSignalIsSetOnlyWhileTheAppIsAway() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        val notices = shadowOf(context.getSystemService(NotificationManager::class.java))
        val timer = FocusTimer()
        FocusNotice.leave(context, timer.focus.value)
        assertNull(alarms.peekNextScheduledAlarm())
        timer.start(25)
        FocusNotice.leave(context, timer.focus.value)
        assertNotNull(alarms.peekNextScheduledAlarm())
        assertEquals(1, notices.size())
        FocusNotice.back(context)
        assertNull(alarms.peekNextScheduledAlarm())
        assertEquals(0, notices.size())
    }

    @Test
    fun theBackgroundSoundsRepeatWithoutAClick() = listOf(Ambience.RAIN, Ambience.WAVES, Ambience.HUM).forEach { kind ->
        val sound = Noise.samples(kind)
        assertTrue(sound.maxOf { abs(it.toInt()) } in 10_000..20_000)
        val usual = sound.toList().zipWithNext { a, b -> abs(a - b) }.max()
        assertTrue("$kind", abs(sound.last() - sound.first()) <= usual)
    }
}
