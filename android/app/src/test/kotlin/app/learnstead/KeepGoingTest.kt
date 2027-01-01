package app.learnstead

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.work.testing.WorkManagerTestInitHelper
import app.learnstead.work.Busy
import app.learnstead.work.KeepGoing
import app.learnstead.work.WorkService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Work goes on while the student is in another app. */
@RunWith(RobolectricTestRunner::class)
class KeepGoingTest {
    /** Its clock keeps the endless animations of the screen from running forever. */
    @get:org.junit.Rule
    val ui = androidx.compose.ui.test.junit4.v2.createEmptyComposeRule()
    private val app: Application = RuntimeEnvironment.getApplication()
    private val notices = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
    private val work = MutableStateFlow<Busy?>(null)
    private var wrong = false
    private val keep = KeepGoing(app, CoroutineScope(Dispatchers.Unconfined), work) { wrong }
    private fun title() = notices.getNotification(KeepGoing.ID)?.extras?.getString(Notification.EXTRA_TITLE)

    @Test
    fun aServiceRunsUntilTheWorkIsDoneAndThenTheStudentHears() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        work.value = Busy.LESSON
        keep.leaving()
        keep.gone()
        assertEquals(WorkService::class.java.name, shadowOf(app).nextStartedService.component!!.className)
        assertNull(title())
        work.value = null
        assertEquals(WorkService::class.java.name, shadowOf(app).nextStoppedService.component!!.className)
        assertEquals("Your lesson is ready", title())
        keep.back()
        assertNull(title())
    }

    @Test
    fun itSaysWhenTheWorkFailed() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        work.value = Busy.EXAM
        keep.leaving(); keep.gone()
        wrong = true
        work.value = null
        assertEquals("That didn't work", title())
    }

    @Test
    fun nothingHappensWithoutWorkOrWhenTheStudentIsBackInTime() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        keep.leaving(); keep.gone()
        assertNull(shadowOf(app).nextStartedService)
        work.value = Busy.TOPICS
        keep.leaving(); keep.gone(); keep.back()
        work.value = null
        assertNull(title())
    }

    @Test
    fun theServiceShowsWhatIsBeingMadeAndEndsInTime() {
        val service = Robolectric.buildService(WorkService::class.java, Intent().putExtra(WorkService.DOING, "Writing your lesson")).create().startCommand(0, 1)
        val shown = shadowOf(service.get()).lastForegroundNotification
        assertEquals("Writing your lesson", shown.extras.getString(Notification.EXTRA_TITLE))
        service.get().onTimeout(1)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    /** Android can close the screen alone to save memory. The work belongs to the app and is not lost with it. */
    @Test
    fun workGoesOnWhenAndroidClosesTheScreen() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val model = (app as LearnsteadApp).model
        val gate = CompletableDeferred<String>()
        val first = ActivityScenario.launch(MainActivity::class.java)
        model.solve.run { gate.await() }
        ui.waitForIdle()
        assertEquals(Busy.SOLUTION, model.work.value)
        first.moveToState(Lifecycle.State.CREATED)
        assertEquals(WorkService::class.java.name, generateSequence { shadowOf(app).nextStartedService }.last().component!!.className)
        first.close()
        gate.complete("solution")
        ui.waitForIdle()
        ActivityScenario.launch(MainActivity::class.java).use {
            assertSame(model, app.model)
            assertEquals("solution", model.solve.state.value.opened)
            assertNull(model.work.value)
        }
    }
}
