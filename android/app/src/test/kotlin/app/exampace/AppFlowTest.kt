package app.exampace

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.work.testing.WorkManagerTestInitHelper
import app.exampace.data.PageReader
import app.exampace.ui.ExamPaceUi
import app.exampace.ui.StudyViewModel
import java.io.File
import java.time.Duration
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Walks through the app as a student does. Run with -Dshots=<folder> to also save pictures of the screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class AppFlowTest {
    @get:Rule
    val ui = createAndroidComposeRule<ComponentActivity>()
    private val clock = TestClock()
    private lateinit var model: StudyViewModel

    @Before
    fun open() {
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(ui.activity)
        model = StudyViewModel(repository(ui.activity, clock), PageReader(ui.activity))
        ui.setContent { ExamPaceUi(model) }
    }

    private fun waitFor(text: String) = ui.waitUntil(10_000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) {
        waitFor(text)
        val node = ui.onAllNodesWithText(text)[0]
        if (node.fetchSemanticsNode().isInsideScroll()) node.performScrollTo()
        node.performClick()
        ui.waitForIdle()
    }

    private fun SemanticsNode.isInsideScroll() = generateSequence(parent) { it.parent }.any { SemanticsActions.ScrollBy in it.config }

    private fun shot(name: String) {
        val folder = System.getProperty("shots") ?: return
        val bitmap = ui.onRoot().captureToImage().asAndroidBitmap()
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun onboard(age: String, button: String) {
        waitFor("Subject")
        ui.onNodeWithText("Subject").performTextInput("Biology")
        ui.onNodeWithText("Your age").performScrollTo().performTextInput(age)
        shot("1-welcome")
        tap(button)
    }

    @Test
    fun youngerThan13IsStopped() {
        onboard("12", "Start")
        waitFor("aged 13 and older")
        ui.onNodeWithText("Start").assertIsDisplayed()
    }

    @Test
    fun sampleChapterFromCardsToFinishedDay() {
        onboard("20", "Try with a sample chapter")
        waitFor("10 cards due")
        shot("2-today")
        tap("Review cards")
        tap("Show answer")
        shot("3-card")
        tap("Again")
        repeat(10) { tap("Show answer"); tap("Good") }
        waitFor("You remembered 10 cards")
        tap("Take a short quiz")
        repeat(10) { i ->
            waitFor("Question ${i + 1} of 10")
            val question = model.quiz.value!!.question!!
            tap(question.choices[if (i == 0) (question.correctIndex + 1) % 4 else question.correctIndex])
            if (i == 0) { waitFor("Not quite"); shot("4-quiz") }
            tap(if (i == 9) "Finish" else "Next question")
        }
        waitFor("9 of 10 correct")
        tap("Back to Today")
        waitFor("Today's plan is done")
        shot("5-done")
        tap("Library")
        waitFor("Covered")
        ui.onNodeWithText("Cellular Respiration", substring = true).performClick()
        waitFor("Core Equation")
        shot("6-notes")
        ui.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        tap("Plan")
        waitFor("Your days")
        shot("7-plan")
        tap("Settings")
        waitFor("Daily reminder")
        shot("8-settings")
    }

    @Test
    fun ownNotesBecomeASetAndTheStreakEndsAfterMissedDays() {
        onboard("20", "Start")
        tap("Add material")
        tap("Notes")
        ui.onNodeWithText("Paste or type your notes").performTextInput("Glycolysis occurs in the cytosol and does not need oxygen.")
        ui.onNodeWithText("Topic name").performScrollTo().performTextInput("Glycolysis")
        shot("9-new-set")
        tap("Make study set")
        waitFor("I have covered this topic")
        shot("10-new-set-made")
        ui.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor("5 cards due")
        tap("Review cards")
        repeat(5) { tap("Show answer"); tap("Good") }
        tap("Take a short quiz")
        repeat(10) { tap("a"); tap(if (it == 9) "Finish" else "Next question") }
        tap("Back to Today")
        waitFor("Your streak is 1 day")
        clock.advance(Duration.ofDays(14))
        model.refresh()
        waitFor("Streak: 0 days")
    }
}
