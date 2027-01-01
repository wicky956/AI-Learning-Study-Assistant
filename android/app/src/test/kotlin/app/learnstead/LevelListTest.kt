package app.learnstead

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import app.learnstead.core.CardLevel
import app.learnstead.core.TeachStyle
import app.learnstead.ui.LearnsteadTheme
import app.learnstead.ui.TabPage
import app.learnstead.ui.Way
import app.learnstead.ui.WayList
import app.learnstead.ui.knownText
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The list of My notes shows how well the cards of each set are known. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LevelListTest {
    @get:Rule
    val ui = createComposeRule()

    private fun levels(vararg n: Int) = CardLevel.entries.zip(n.toList()).toMap()

    @Composable
    private fun Sets() = LearnsteadTheme(TeachStyle.STUDENT) {
        Surface {
            TabPage("My notes", "Your own pages become a lesson and a quiz") {
                WayList(
                    listOf(
                        Triple(R.drawable.art_laptop, "Computer Networking", levels(41, 2, 0, 0)), Triple(R.drawable.art_leaf, "Cells and DNA", levels(6, 7, 8, 4)),
                        Triple(R.drawable.art_done, "The water cycle", levels(0, 0, 0, 16)), Triple(R.drawable.art_history, "The Industrial Revolution in the north of England", levels(20, 0, 0, 0)),
                    ).map { (art, title, levels) -> Way(art, title, knownText(levels), levels = levels) { } },
                )
            }
        }
    }

    private fun look(name: String) {
        ui.setContent { Sets() }
        listOf("0%", "0 of 43 cards known well", "48%", "12 of 25 cards known well", "4 mastered", "8 familiar", "7 learning", "6 new", "100%", "All 16 cards known well", "20 cards, not started").forEach {
            if (it != "0%") ui.onNodeWithText(it, useUnmergedTree = true).assertExists(it)
        }
        val folder = System.getProperty("shots") ?: return
        File(folder, "$name.png").outputStream().use { ui.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test @Config(qualifiers = "w411dp-h700dp-420dpi") fun everySetShowsItsLevels() = look("60-levels")
    @Test @Config(qualifiers = "w411dp-h700dp-night-420dpi") fun alsoInTheDark() = look("60-levels-dark")
    @Test @Config(qualifiers = "w320dp-h700dp-320dpi") fun alsoOnASmallPhone() = look("60-levels-small")

    @Test
    fun theWordsFitTheNumbers() {
        assertEquals("1 card known well", knownText(levels(0, 0, 1, 0)))
        assertEquals("0 cards", knownText(levels(0, 0, 0, 0)))
        assertEquals("0 of 1 card known well", knownText(levels(0, 1, 0, 0)))
    }
}
