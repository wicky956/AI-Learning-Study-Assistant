package app.learnstead.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.learnstead.core.StudyRules
import app.learnstead.data.StudyData
import app.learnstead.sound.Sound
import app.learnstead.sound.Sounds
import kotlinx.coroutines.delay

val LocalSounds = staticCompositionLocalOf { Sounds { _, _ -> } }
val LocalWins = staticCompositionLocalOf { Wins() }

/** Takes the place of the phone's vibration when the student turned it off. */
object NoVibration : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/**
 * New levels and badges since the last celebration. They can come in the middle of a flashcard session,
 * so they wait here for the next result page.
 */
class Wins {
    private var all: Map<String, String?>? = null
    private var seen = emptySet<String>()

    fun update(data: StudyData) = update(
        buildMap {
            val level = StudyRules.level(data.profile?.points ?: 0)
            put("level $level", "You reached level $level")
            data.badges.forEach { put("badge ${it.kind}", "New badge: ${it.kind.title}") }
            // The result page has its own panel for these.
            data.subjectBadges.forEach { put("${it.subjectId} ${it.tier}", null) }
        },
    )

    fun update(now: Map<String, String?>) {
        if (all == null) seen = now.keys
        all = now
    }

    /** What is new, each with its text. The next call has only what came after this one. */
    fun take(): List<String?> {
        val now = all.orEmpty()
        val new = now.filterKeys { it !in seen }.values.toList()
        seen = seen + now.keys
        return new
    }
}

/** Plays the [sound] of a finished step once and names what was won. A new level or badge has its own sound. */
@Composable
fun Applause(sound: Sound) {
    val sounds = LocalSounds.current
    val wins = LocalWins.current
    var news by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    LaunchedEffect(Unit) {
        if (news != null) return@LaunchedEffect
        // The result is saved by then, and the last answer has finished sounding.
        delay(400)
        val new = wins.take()
        news = ArrayList(new.filterNotNull())
        sounds.play(if (new.isEmpty()) sound else Sound.BADGE, 0)
    }
    news?.forEach { text ->
        Surface(Modifier.pop(100), shape = CircleShape, color = Kind.CARDS.bright, contentColor = Ink) {
            Text(text, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}
