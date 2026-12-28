package app.exampace.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.exampace.R
import app.exampace.ads.Ads
import app.exampace.core.Rating
import app.exampace.data.Card
import app.exampace.data.FullSet
import app.exampace.data.Question
import app.exampace.data.StudyRepository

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
        val remembered = session?.remembered ?: 0
        ResultHero(
            "Session done",
            "You remembered ${count(remembered, "card")}. Each one comes back shortly before you would forget it.",
            percent = null,
            points = remembered * StudyRepository.POINTS_PER_CARD,
            celebrate = remembered > 0,
        )
        ads?.Panel()
        if (onQuiz != null) MainButton("Take a short quiz", onClick = onQuiz)
        SecondButton("Back to Today", onClick = onBack)
        return@SubPage
    }
    var last by remember { mutableStateOf(Rating.GOOD) }
    Bar(session.remembered.toFloat() / session.total, Kind.CARDS.bright, wait = 0)
    Hint("${session.total - session.remembered} left")
    AnimatedContent(
        CardFace(card, session.flipped),
        // A remembered card leaves to the right. One that comes back leaves to the left.
        transitionSpec = {
            val side = if (last == Rating.AGAIN) -1 else 1
            (scaleIn(tween(260), 0.92f) + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(260)) { it * side } + fadeOut(tween(260))) using SizeTransform(clip = false)
        },
        contentKey = { it.card.id },
        label = "card",
    ) { face ->
        FlipCard(face, more = session.queue.size > 1, onFlip)
    }
    if (!session.flipped) {
        MainButton("Show answer", onClick = onFlip)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val size = Modifier.weight(1f).heightIn(min = 52.dp)
            val rate = { rating: Rating -> last = rating; onRate(rating) }
            val shape = MaterialTheme.shapes.medium
            FilledTonalButton({ rate(Rating.AGAIN) }, size, shape = shape, colors = washed(Kind.QUIZ)) { Text("Again") }
            Button({ rate(Rating.GOOD) }, size, shape = shape) { Text("Good") }
            FilledTonalButton({ rate(Rating.EASY) }, size, shape = shape, colors = washed(Kind.TUTOR)) { Text("Easy") }
        }
        SourceButton(sets.firstOrNull { it.set.id == card.setId }, card.sourcePage)
    }
}

private data class CardFace(val card: Card, val flipped: Boolean)

@Composable
private fun washed(kind: Kind) = ButtonDefaults.filledTonalButtonColors(containerColor = kind.wash, contentColor = kind.text)

/** The question in front and the answer on the back, on top of the rest of the deck. */
@Composable
private fun FlipCard(face: CardFace, more: Boolean, onFlip: () -> Unit) {
    val turn by animateFloatAsState(if (face.flipped) 180f else 0f, tween(420, easing = FastOutSlowInEasing), label = "flip")
    val back = turn > 90f
    Box(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        if (more) {
            val under = Kind.CARDS.wash.compositeOver(MaterialTheme.colorScheme.background)
            Box(Modifier.matchParentSize().padding(horizontal = 24.dp).offset(y = 14.dp).background(under, RoundedCornerShape(28.dp)))
            Box(Modifier.matchParentSize().padding(horizontal = 12.dp).offset(y = 7.dp).background(Kind.CARDS.bright.copy(alpha = 0.6f).compositeOver(under), RoundedCornerShape(28.dp)))
        }
        Surface(
            onFlip,
            Modifier.fillMaxWidth().heightIn(min = 300.dp).graphicsLayer {
                rotationY = turn
                cameraDistance = 14 * density
            },
            enabled = !face.flipped,
            shape = RoundedCornerShape(28.dp),
            color = if (back) Kind.CARDS.wash.compositeOver(MaterialTheme.colorScheme.surfaceContainerLow) else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(2.dp, Kind.CARDS.bright),
        ) {
            Column(
                // The back is drawn mirrored by the turn, so it is mirrored once more to be readable.
                Modifier.graphicsLayer { if (back) rotationY = 180f }.padding(24.dp),
                Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Text(if (back) "Answer" else "Question", style = MaterialTheme.typography.labelLarge, color = Kind.CARDS.text)
                if (back) {
                    Text(face.card.front, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(face.card.back, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                } else {
                    Text(face.card.front, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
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
        if (session != null && session.answered > 0) {
            val percent = session.correct * 100 / session.answered
            ResultHero(
                "${session.correct} of ${session.answered} correct",
                "Questions you missed come first in the next quiz.",
                percent,
                points = session.correct * StudyRepository.POINTS_PER_CORRECT_ANSWER,
                celebrate = percent >= CELEBRATE_FROM,
            )
        } else {
            Panel { PanelTitle("No questions left in this set") }
        }
        ads?.Panel()
        MainButton("Back to Today", onClick = onBack)
        return@SubPage
    }
    Bar((session.index + if (session.chosen != null) 1 else 0).toFloat() / session.questions.size, Kind.QUIZ.bright, wait = 0)
    AnimatedContent(
        session,
        transitionSpec = {
            (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith
                (slideOutHorizontally(tween(200)) { -it / 3 } + fadeOut(tween(150)))
        },
        contentKey = { it.question?.id },
        label = "question",
    ) { shown -> shown.question?.let { QuizQuestionView(shown, it, set, onAnswer, onNext, onReport, onAskTutor) } }
}

/** Percent of right answers that brings out the confetti. */
const val CELEBRATE_FROM = 70

@Composable
private fun QuizQuestionView(
    session: QuizSession,
    question: Question,
    set: FullSet?,
    onAnswer: (Int) -> Unit,
    onNext: () -> Unit,
    onReport: () -> Unit,
    onAskTutor: (Question) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    val touch = LocalHapticFeedback.current
    Text("Question ${session.index + 1} of ${session.questions.size}", style = MaterialTheme.typography.labelLarge, color = Kind.QUIZ.text)
    Text(question.question, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    question.choices.forEachIndexed { i, choice ->
        val look = when {
            session.chosen == null -> ChoiceLook.OPEN
            i == question.correctIndex -> ChoiceLook.RIGHT
            i == session.chosen -> ChoiceLook.WRONG
            else -> ChoiceLook.PASSED
        }
        Choice(i, choice, look) {
            touch.performHapticFeedback(if (i == question.correctIndex) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
            onAnswer(i)
        }
    }
    if (session.chosen != null) {
        val right = session.chosen == question.correctIndex
        Panel {
            PanelHead(
                if (right) "Correct" else "Not quite",
                if (right) "+${StudyRepository.POINTS_PER_CORRECT_ANSWER} points" else "It will come back in your next quiz.",
                if (right) Kind.TUTOR else Kind.QUIZ,
                if (right) R.drawable.ic_check else R.drawable.ic_target,
            )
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
fun Choice(index: Int, text: String, look: ChoiceLook, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = when (look) {
        ChoiceLook.SELECTED -> colors.primary
        ChoiceLook.RIGHT -> rightColor
        ChoiceLook.WRONG -> colors.error
        ChoiceLook.OPEN, ChoiceLook.PASSED -> null
    }
    val source = remember { MutableInteractionSource() }
    val border by animateColorAsState(accent ?: colors.outlineVariant, label = "border")
    val fill by animateColorAsState(accent?.copy(alpha = 0.12f)?.compositeOver(colors.surfaceContainerLow) ?: colors.surfaceContainerLow, label = "fill")
    val letter by animateColorAsState(accent ?: colors.surfaceVariant, label = "letter")
    Surface(
        onClick,
        Modifier.fillMaxWidth().press(source).react(look),
        enabled = look == ChoiceLook.OPEN || look == ChoiceLook.SELECTED,
        shape = RoundedCornerShape(18.dp),
        color = fill,
        border = BorderStroke(if (accent == null) 1.dp else 2.dp, border),
        interactionSource = source,
    ) {
        Row(Modifier.padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).background(letter, CircleShape), Alignment.Center) {
                Text(
                    "${'A' + index}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (accent == null) colors.onSurfaceVariant else colors.surfaceContainerLow,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyLarge)
                if (look.label != null && accent != null) {
                    Text(look.label, style = MaterialTheme.typography.labelMedium, color = accent)
                }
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
