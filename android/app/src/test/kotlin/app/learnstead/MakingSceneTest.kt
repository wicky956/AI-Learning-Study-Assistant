package app.learnstead

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.learnstead.core.TeachStyle
import app.learnstead.sound.Sound
import app.learnstead.sound.Sounds
import app.learnstead.ui.LearnsteadTheme
import app.learnstead.ui.LocalSounds
import app.learnstead.ui.LocalSubject
import app.learnstead.ui.Making
import app.learnstead.ui.MakingScene
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MakingSceneTest {
    // The scene never ends, so the test moves the clock by itself.
    @get:Rule
    val ui = createComposeRule(object : InfiniteAnimationPolicy {
        override suspend fun <R> onInfiniteOperation(block: suspend () -> R): R = block()
    })
    private val heard = mutableListOf<Sound>()
    private val what = mutableStateOf(Making.TOPICS)

    private fun show(style: TeachStyle) {
        ui.mainClock.autoAdvance = false
        ui.setContent {
            LearnsteadTheme(style) {
                CompositionLocalProvider(LocalSubject provides "Biology", LocalSounds provides Sounds { sound, _ -> heard += sound }) {
                    Surface { Column { key(what.value) { MakingScene(what.value, "A fact.") } } }
                }
            }
        }
    }

    private fun everyScene(style: TeachStyle) {
        show(style)
        Making.entries.forEach {
            what.value = it
            repeat(3) { ui.mainClock.advanceTimeBy(7_000); ui.onNodeWithContentDescription("Please wait").captureToImage() }
        }
    }

    @Test fun everySceneRunsForARound() = everyScene(TeachStyle.YOUNG)
    @Test @Config(qualifiers = "w320dp-h560dp-night") fun alsoOnASmallPhone() = everyScene(TeachStyle.STUDENT)
    @Test fun alsoWithoutPace() = everyScene(TeachStyle.ADULT)

    @Test @Config(qualifiers = "w411dp-h891dp-420dpi")
    fun aBubblePopsOnce() {
        show(TeachStyle.YOUNG)
        ui.mainClock.advanceTimeBy(700)
        ui.onNodeWithText("A fact.").assertExists()
        // The first idea is at this place by now.
        repeat(2) {
            ui.onNodeWithContentDescription("Please wait").performTouchInput { down(Offset(width * 0.64f, 372.dp.toPx())); up() }
            ui.mainClock.advanceTimeBy(100)
        }
        assertEquals(listOf(Sound.POP), heard)
    }
}
