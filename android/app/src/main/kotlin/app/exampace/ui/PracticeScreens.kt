package app.exampace.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.exampace.ads.Ads
import app.exampace.core.Rating
import app.exampace.data.FullSet
import app.exampace.data.Question

@Composable
fun CardsScreen(
    session: CardSession?,
    sets: List<FullSet>,
    onFlip: () -> Unit,
    onRate: (Rating) -> Unit,
    onQuiz: (() -> Unit)?,
    ads: Ads?,
    onBack: () -> Unit,
) = SubPage("Flashcards", onBack) {
    val card = session?.card
    if (session == null || card == null) {
        Panel {
            PanelTitle("Session done")
            Hint("You remembered ${count(session?.remembered ?: 0, "card")}. Each one comes back shortly before you would forget it.")
        }
        ads?.Panel()
        if (onQuiz != null) MainButton("Take a short quiz", onClick = onQuiz)
        SecondButton("Back to Today", onClick = onBack)
        return@SubPage
    }
    LinearProgressIndicator({ session.remembered.toFloat() / session.total }, Modifier.fillMaxWidth())
    Hint("${session.total - session.remembered} left")
    Panel(Modifier.heightIn(min = 240.dp)) {
        Text(card.front, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (session.flipped) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(card.back, style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (!session.flipped) {
        MainButton("Show answer", onClick = onFlip)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val size = Modifier.weight(1f).heightIn(min = 52.dp)
            OutlinedButton({ onRate(Rating.AGAIN) }, size) { Text("Again") }
            Button({ onRate(Rating.GOOD) }, size) { Text("Good") }
            FilledTonalButton({ onRate(Rating.EASY) }, size) { Text("Easy") }
        }
        SourceButton(sets.firstOrNull { it.set.id == card.setId }, card.sourcePage)
    }
}

@Composable
fun QuizScreen(
    session: QuizSession?,
    set: FullSet?,
    onAnswer: (Int) -> Unit,
    onNext: () -> Unit,
    onReport: () -> Unit,
    onAskTutor: (Question) -> Unit,
    ads: Ads?,
    onBack: () -> Unit,
) = SubPage(session?.title ?: "Quiz", onBack) {
    val question = session?.question
    if (session == null || question == null) {
        Panel {
            if (session != null && session.answered > 0) {
                PanelTitle("${session.correct} of ${session.answered} correct")
                Hint("Questions you missed come first in the next quiz.")
            } else {
                PanelTitle("No questions left in this set")
            }
        }
        ads?.Panel()
        MainButton("Back to Today", onClick = onBack)
        return@SubPage
    }
    LinearProgressIndicator({ session.index.toFloat() / session.questions.size }, Modifier.fillMaxWidth())
    Hint("Question ${session.index + 1} of ${session.questions.size}")
    Text(question.question, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    question.choices.forEachIndexed { i, choice ->
        val look = when {
            session.chosen == null -> ChoiceLook.OPEN
            i == question.correctIndex -> ChoiceLook.RIGHT
            i == session.chosen -> ChoiceLook.WRONG
            else -> ChoiceLook.PASSED
        }
        Choice(choice, look) { onAnswer(i) }
    }
    if (session.chosen != null) {
        Panel {
            PanelTitle(if (session.chosen == question.correctIndex) "Correct" else "Not quite")
            Text(question.explanation)
            Row {
                SourceButton(set, question.sourcePage, question.supportingQuote)
                TextButton({ onAskTutor(question) }) { Text("Ask the tutor") }
            }
        }
        MainButton(if (session.index + 1 == session.questions.size) "Finish" else "Next question", onClick = onNext)
    }
    TextButton(onReport) { Text("Report a mistake in this question") }
}

enum class ChoiceLook(val label: String?) {
    OPEN(null),
    SELECTED("Your answer"),
    RIGHT("Right answer"),
    WRONG("Your answer"),
    PASSED(null),
}

@Composable
fun Choice(text: String, look: ChoiceLook, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = when (look) {
        ChoiceLook.SELECTED -> colors.primary
        ChoiceLook.RIGHT -> rightColor
        ChoiceLook.WRONG -> colors.error
        ChoiceLook.OPEN, ChoiceLook.PASSED -> null
    }
    Surface(
        onClick,
        Modifier.fillMaxWidth(),
        enabled = look == ChoiceLook.OPEN || look == ChoiceLook.SELECTED,
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerLow,
        border = if (accent == null) BorderStroke(1.dp, colors.outlineVariant) else BorderStroke(2.dp, accent),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (look.label != null && accent != null) {
                Text(look.label, style = MaterialTheme.typography.labelMedium, color = accent)
            }
        }
    }
}

/** Opens the page text that a card, note or question came from. */
@Composable
fun SourceButton(set: FullSet?, page: Int, quote: String? = null) {
    val text = set?.pages?.firstOrNull { it.number == page }?.text ?: return
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton({ open = true }) { Text("See page $page") }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Page $page") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!quote.isNullOrBlank()) item { Text("“$quote”", fontWeight = FontWeight.SemiBold) }
                    item { Text(text) }
                }
            },
            confirmButton = { TextButton({ open = false }) { Text("Close") } },
        )
    }
}
