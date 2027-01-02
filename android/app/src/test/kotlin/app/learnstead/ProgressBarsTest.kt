package app.learnstead

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.learnstead.core.TeachStyle
import app.learnstead.data.Count
import app.learnstead.data.SetProgress
import app.learnstead.ui.CourseBar
import app.learnstead.ui.LearnsteadTheme
import app.learnstead.ui.TopicCard
import app.learnstead.ui.TopicTab
import app.learnstead.ui.next
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProgressBarsTest {
    @get:Rule
    val ui = createComposeRule()

    private val middle = SetProgress(Count(4, 4), Count(6, 6), Count(6, 12), Count(0, 5))

    private fun look(name: String, letters: Float = 1f) {
        RuntimeEnvironment.setFontScale(letters)
        val opened = mutableListOf<TopicTab>()
        ui.setContent {
            LearnsteadTheme(TeachStyle.STUDENT) {
                Surface {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                        CourseBar(List(11) { if (it == 0) middle.part else 0f })
                        CourseBar(List(40) { if (it < 9) 1f else 0f })
                        TopicCard("Algorithms", middle) { opened += it }
                        TopicCard("The Industrial Revolution in the north of England", SetProgress(Count(1, 9), Count(0, 0), Count(112, 130), Count(10, 10))) { }
                        TopicCard("Programming", null) { }
                    }
                }
            }
        }
        ui.onNodeWithText("63%").assertExists()
        ui.onNode(hasContentDescription("Cards") and hasStateDescription("6 of 12")).assertHasClickAction().performClick()
        assertEquals(listOf(TopicTab.CARDS), opened)
        val folder = System.getProperty("shots") ?: return
        File(folder, "$name.png").outputStream().use { ui.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test @Config(qualifiers = "w411dp-h860dp-420dpi") fun everyPartShowsItsProgress() = look("60-bars")
    @Test @Config(qualifiers = "w411dp-h860dp-night-420dpi") fun alsoInTheDark() = look("60-bars-dark")
    @Test @Config(qualifiers = "w320dp-h860dp-320dpi") fun alsoOnASmallPhone() = look("60-bars-small")
    @Test @Config(qualifiers = "w320dp-h1200dp-320dpi") fun alsoWithLargeLetters() = look("60-bars-large", 1.6f)

    @Test
    fun theFirstUnfinishedPartComesNext() {
        assertEquals(TopicTab.CARDS to Count(6, 12), middle.next())
        assertNull(SetProgress(Count(4, 4), Count(0, 0), Count(1, 1), Count(2, 2)).next())
    }
}
