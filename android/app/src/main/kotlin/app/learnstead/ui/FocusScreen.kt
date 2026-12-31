package app.learnstead.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import app.learnstead.R
import app.learnstead.data.StudyRepository
import app.learnstead.focus.Ambience
import app.learnstead.focus.AmbiencePlayer
import app.learnstead.focus.Focus
import app.learnstead.focus.FocusTimer
import app.learnstead.focus.Noise
import app.learnstead.focus.Phase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val LENGTHS = listOf(15 to "A short start", 25 to "The classic", 45 to "One long lesson", 60 to "Deep work")
private val LENGTH_ART = listOf(R.drawable.art_seed, R.drawable.art_timer, R.drawable.art_flame, R.drawable.art_rocket)

/** Such as 24:05. It rounds up, so a new timer starts with its full time. */
fun clockText(millis: Long): String = ((millis + 999) / 1_000).let { "%d:%02d".format(it / 60, it % 60) }

@Composable
fun FocusScreen(timer: FocusTimer, focus: Focus, minutesToday: Int, onStop: () -> Unit, onBack: () -> Unit) = SubPage("Focus timer", onBack) {
    var minutes by rememberSaveable { mutableIntStateOf(focus.minutes) }
    var ambience by rememberSaveable { mutableStateOf(Ambience.OFF) }
    if (focus.active) Sounding(if (focus.endsAt == null) Ambience.OFF else ambience)
    when (focus.phase) {
        Phase.READY -> {
            PaceSays("Put the phone next to your book. I will read as well, and tell you when it is time to rest.")
            PanelTitle("How long do you want to study?")
            LENGTHS.zip(LENGTH_ART).chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).rise(), Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (length, art) -> PickTile(art, "${length.first} minutes", length.second, chosen = minutes == length.first) { minutes = length.first } }
                }
            }
            AmbienceRow(ambience) { ambience = it }
            MainButton("Start", shine = true, icon = R.drawable.ic_play) { timer.start(minutes) }
            if (minutesToday > 0) Hint("Today: ${count(minutesToday, "minute")} with the timer.")
        }
        Phase.FOCUS, Phase.BREAK -> {
            Running(timer, focus)
            AmbienceRow(ambience) { ambience = it }
            if (focus.endsAt == null) MainButton("Go on", icon = R.drawable.ic_play) { timer.resume() } else SecondButton("Pause", icon = R.drawable.ic_pause) { timer.pause() }
            SecondButton(if (focus.phase == Phase.BREAK) "Skip the break" else "End now") { if (focus.phase == Phase.BREAK) timer.close() else onStop() }
            Hint("The timer also runs while you use another app. The background sound stops then.")
        }
        Phase.FOCUS_DONE -> {
            ResultHero(
                "You studied for ${count(focus.studied, "minute")}", "Today: ${count(minutesToday, "minute")} with the timer.", percent = null,
                points = focus.studied / StudyRepository.MINUTES_PER_POINT, celebrate = focus.studied >= focus.minutes,
            )
            MainButton("Take a ${if (focus.minutes >= 45) 10 else 5} minute break") { timer.rest() }
            SecondButton("Done for now") { timer.close(); onBack() }
        }
        Phase.BREAK_DONE -> {
            Hero {
                Pace(Mood.CHEER, 132.dp)
                Text("Your break is over", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Ready for the next round?", style = MaterialTheme.typography.bodyMedium)
            }
            MainButton("Start ${focus.minutes} minutes") { timer.start(focus.minutes) }
            SecondButton("Done for now") { timer.close(); onBack() }
        }
    }
}

@Composable
private fun AmbienceRow(chosen: Ambience, onPick: (Ambience) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelTitle("Background sound")
    Chips(Ambience.entries.map { it.label }, chosen.ordinal) { onPick(Ambience.entries[it]) }
}

/** The ring empties while the time goes by. It moves once a second and not all the time, which saves battery. */
@Composable
private fun Running(timer: FocusTimer, focus: Focus) {
    val view = LocalView.current
    DisposableEffect(focus.endsAt) {
        view.keepScreenOn = focus.endsAt != null
        onDispose { view.keepScreenOn = false }
    }
    var left by remember(focus) { mutableLongStateOf(timer.millisLeft()) }
    LaunchedEffect(focus) {
        while (focus.endsAt != null) {
            left = timer.millisLeft()
            delay(left % 1_000 + 20)
        }
    }
    val resting = focus.phase == Phase.BREAK
    val total = (if (resting) (if (focus.minutes >= 45) 10 else 5) else focus.minutes) * 60_000f
    val kind = if (resting) Kind.TUTOR else Kind.CARDS
    val rest = MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.fillMaxWidth().rise(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(264.dp), Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val w = 18.dp.toPx()
                val inner = Size(size.width - w, size.height - w)
                drawArc(rest, 0f, 360f, false, Offset(w / 2, w / 2), inner, style = Stroke(w))
                drawArc(kind.bright, -90f, 360f * (left / total).coerceIn(0f, 1f), false, Offset(w / 2, w / 2), inner, style = Stroke(w, cap = StrokeCap.Round))
            }
            Pace(if (resting) Mood.SLEEP else Mood.CALM, 176.dp)
        }
        Text(
            clockText(left), Modifier.clearAndSetSemantics { contentDescription = "${count(((left + 59_999) / 60_000).toInt(), "minute")} left" },
            style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
        )
        Text(
            when {
                focus.endsAt == null -> "Paused"
                resting -> "Look away from the screen, drink something, stretch."
                else -> "Stay with one thing. Pace is reading too."
            },
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Plays while the page is open and the app is in front. */
@Composable
private fun Sounding(ambience: Ambience) {
    if (ambience == Ambience.OFF) return
    val context = LocalContext.current
    val player = remember { AmbiencePlayer(context) }
    var samples by remember(ambience) { mutableStateOf<ShortArray?>(null) }
    LaunchedEffect(ambience) { samples = withContext(Dispatchers.Default) { Noise.samples(ambience) } }
    LifecycleStartEffect(samples) {
        samples?.let(player::play)
        onStopOrDispose { player.stop() }
    }
}
