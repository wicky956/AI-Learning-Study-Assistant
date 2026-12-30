package app.learnstead.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.learnstead.core.KeyTerms
import app.learnstead.data.FullSet
import app.learnstead.data.Note
import app.learnstead.sound.Sound

/** The notes, one point at a time, with a moment to repeat each note from memory. */
@Composable
fun LearnScreen(full: FullSet, onDone: () -> Unit, onCards: (() -> Unit)?, onQuiz: () -> Unit, onBack: () -> Unit) = SubPage("Step by step", onBack) {
    val notes = remember(full.notes) { full.notes.filter { it.bullets.isNotEmpty() }.sortedBy { it.position } }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var points by rememberSaveable { mutableIntStateOf(1) }
    val note = notes.getOrNull(index)

    if (note == null) {
        LaunchedEffect(Unit) { onDone() }
        ResultHero(
            "You went through ${count(notes.size, "note")}",
            if (onCards != null) "Reading alone is quickly forgotten. The flashcards make it stay." else "Reading alone is quickly forgotten. A short quiz makes it stay.",
            percent = null,
            points = 0,
            celebrate = notes.isNotEmpty(),
            sound = Sound.READY,
        )
        if (onCards != null) MainButton("Review the flashcards", shine = true, onClick = onCards)
        if (full.usableQuestions.isNotEmpty()) {
            if (onCards == null) MainButton("Take a short quiz", shine = true, onClick = onQuiz) else SecondButton("Take a short quiz", onClick = onQuiz)
        }
        SecondButton("Read again") { index = 0; points = 1 }
        return@SubPage
    }

    val kind = Kind.entries[index % Kind.entries.size]
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        notes.forEachIndexed { i, n ->
            val part = if (i < index) 1f else if (i == index) points.toFloat() / n.bullets.size else 0f
            Bar(part, Kind.entries[i % Kind.entries.size].bright, Modifier.weight(1f), wait = 0)
        }
    }
    AnimatedContent(
        index,
        transitionSpec = {
            (slideInHorizontally(arrival()) { it / 2 } + fadeIn(tween(200, 60))) togetherWith
                (slideOutHorizontally(tween(180)) { -it / 3 } + fadeOut(tween(140))) using SizeTransform(clip = false)
        },
        label = "note",
    ) { i ->
        notes.getOrNull(i)?.let { shown ->
            NotePage(shown, Kind.entries[i % Kind.entries.size], if (i == index) points else shown.bullets.size, full)
        }
    }
    val complete = points >= note.bullets.size
    PaceSays(
        if (complete) "Look away and say it in your own words. Then go on." else "Read this point, then go to the next one.",
        if (complete) Mood.THINK else Mood.CALM,
    )
    MainButton(if (!complete) "Next point" else if (index == notes.lastIndex) "Finish" else "Next note", shine = false) {
        if (complete) { index++; points = 1 } else points++
    }
    Row {
        if (index > 0) TextButton({ index--; points = notes[index].bullets.size }) { Text("Back one note") }
        SourceButton(full, note.sourcePage)
    }
}

@Composable
private fun NotePage(note: Note, kind: Kind, points: Int, full: FullSet) = Surface(
    Modifier.fillMaxWidth().heightIn(min = 320.dp).zIndex(1f),
    shape = RoundedCornerShape(28.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    Column(Modifier.background(kind.wash).padding(22.dp), Arrangement.spacedBy(16.dp)) {
        Text(
            note.heading,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        note.bullets.forEachIndexed { i, bullet ->
            AnimatedVisibility(i < points, enter = expandVertically(arrival()) + fadeIn(tween(220, 80)) + slideInVertically(arrival()) { it / 2 }) {
                Point(bullet, note, full, kind, number = i + 1, wait = 350, big = true)
            }
        }
    }
}

/** One line of a note with its important words marked. */
@Composable
fun Point(text: String, note: Note, full: FullSet, kind: Kind, number: Int, wait: Int, big: Boolean = false) {
    val places = remember(text, note.heading, full.cards) { KeyTerms.find(text, note.heading, full.cards.map { it.back }) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(if (big) 28.dp else 24.dp).background(kind.bright, CircleShape), Alignment.Center) {
            Text("$number", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
        }
        MarkedText(
            text,
            places,
            kind.bright.copy(alpha = if (big) 0.42f else 0.3f),
            Modifier.weight(1f),
            if (big) MaterialTheme.typography.bodyLarge.run { copy(fontSize = fontSize * 1.12f, lineHeight = lineHeight * 1.15f) } else MaterialTheme.typography.bodyLarge,
            wait,
        )
    }
}
