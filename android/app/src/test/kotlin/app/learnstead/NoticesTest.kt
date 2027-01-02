package app.learnstead

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.learnstead.ui.ErrorText
import app.learnstead.ui.LearnsteadTheme
import app.learnstead.ui.More
import app.learnstead.ui.Problem
import app.learnstead.ui.SubPage
import app.learnstead.ui.Tone
import app.learnstead.ui.scrolls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoticesTest {
    @get:Rule
    val ui = createComposeRule()

    /** The message belongs to the end of a page that is much longer than the screen. */
    @Test
    fun aProblemIsSeenWithoutScrollingAndComesBackWhenItHappensAgain() {
        val problem = mutableStateOf<Problem?>(null)
        ui.setContent {
            LearnsteadTheme {
                SubPage("Page", {}) {
                    Box(Modifier.height(4_000.dp))
                    ErrorText("Take page 2 again", Tone.CAREFUL)
                    problem.value?.let { ErrorText(it) }
                }
            }
        }
        ui.onNodeWithText("Take page 2 again").assertIsDisplayed()
        problem.value = Problem("No internet")
        ui.onNodeWithText("No internet").assertIsDisplayed()
        ui.onNodeWithText("Take page 2 again").assertDoesNotExist()

        ui.onNodeWithContentDescription("Close this message").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("No internet").assertDoesNotExist()
        ui.onNodeWithText("Take page 2 again").assertIsDisplayed()

        // The same words, but a new failure.
        problem.value = Problem("No internet")
        ui.onNodeWithText("No internet").assertIsDisplayed()
        problem.value = null
        ui.waitForIdle()
        ui.onNodeWithText("No internet").assertDoesNotExist()
    }

    @Test
    fun aTapOnTheArrowGoesOnAndDoesNotPressTheBoard() {
        var pressed = 0
        var at = { 0 }
        ui.setContent {
            val state = rememberScrollState().also { s -> at = { s.value } }
            LearnsteadTheme {
                Box(Modifier.clickable { pressed++ }) {
                    Column(Modifier.testTag("box").size(200.dp).scrolls(state, more = More.FADE)) { repeat(40) { Text("Line $it", Modifier.fillMaxWidth().clickable { pressed++ }) } }
                }
            }
        }
        val box = ui.onNodeWithTag("box", useUnmergedTree = true)
        box.performTouchInput { down(Offset(width / 2f, height - 15.dp.toPx())); up() }
        ui.waitForIdle()
        assertTrue(at() > 0)
        assertEquals(0, pressed)
        box.performTouchInput { down(Offset(width / 2f, height / 4f)); up() }
        ui.waitForIdle()
        assertEquals(1, pressed)
    }
}
