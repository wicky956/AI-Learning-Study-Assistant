package app.learnstead.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.learnstead.ads.Ads
import app.learnstead.core.Rating
import app.learnstead.data.Card
import app.learnstead.data.FullSet
import app.learnstead.data.Question
import app.learnstead.data.StudyRepository
import app.learnstead.sound.Sound
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    TipCard(Tip.CARDS)
    var last by remember { mutableStateOf(Rating.GOOD) }
    RunBar(session.remembered.toFloat() / session.total, Kind.CARDS.bright)
    Hint("${session.total - session.remembered} left")
    val sounds = LocalSounds.current
    val flip = { sounds.play(Sound.FLIP, 0); onFlip() }
    val rate = { rating: Rating -> last = rating; onRate(rating) }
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
        FlipCard(face, more = session.queue.size > 1, flip, onKnown = { known -> rate(if (known) Rating.GOOD else Rating.AGAIN) })
    }
    if (!session.flipped) {
        MainButton("Show answer", onClick = flip)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val size = Modifier.weight(1f).heightIn(min = 52.dp)
            val shape = MaterialTheme.shapes.medium
            FilledTonalButton({ rate(Rating.AGAIN) }, size, shape = shape, colors = washed(Kind.QUIZ)) { Text("Again") }
            Button({ rate(Rating.GOOD) }, size, shape = shape) { Text("Good") }
            FilledTonalButton({ rate(Rating.EASY) }, size, shape = shape, colors = washed(Kind.TUTOR)) { Text("Easy") }
        }
        Hint("You can also swipe the card: right if you knew it, left to see it again.")
        SourceButton(sets.firstOrNull { it.set.id == card.setId }, card.sourcePage)
    }
}

private data class CardFace(val card: Card, val flipped: Boolean)

@Composable
private fun washed(kind: Kind) = ButtonDefaults.filledTonalButtonColors(containerColor = kind.wash, contentColor = kind.text)

/** The question in front and the answer on the back, on top of the rest of the deck. The open card can be swiped away. */
@Composable
private fun FlipCard(face: CardFace, more: Boolean, onFlip: () -> Unit, onKnown: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val touch = LocalHapticFeedback.current
    val side = remember { Animatable(0f) }
    var decided by remember { mutableStateOf(false) }
    // The last card can come straight back, and then it returns to its place.
    LaunchedEffect(face.flipped) {
        if (!face.flipped) {
            decided = false
            side.animateTo(0f)
        }
    }
    val far = with(LocalDensity.current) { SWIPE_FAR.toPx() }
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
            Modifier.fillMaxWidth().draggable(
                rememberDraggableState { by -> scope.launch { side.snapTo(side.value + by) } },
                Orientation.Horizontal,
                enabled = face.flipped && !decided,
                onDragStopped = { speed ->
                    if (abs(side.value) > far || abs(side.value) > far / 3 && abs(speed) > 1_200 && speed * side.value > 0) {
                        decided = true
                        touch.performHapticFeedback(HapticFeedbackType.Confirm)
                        onKnown(side.value > 0)
                    } else {
                        side.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                    }
                },
            ).heightIn(min = 300.dp).graphicsLayer {
                rotationY = turn
                translationX = side.value
                rotationZ = side.value / size.width * 9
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
        SwipeLabel("Good", Kind.TUTOR, Modifier.align(Alignment.TopStart)) { side.value / far }
        SwipeLabel("Again", Kind.QUIZ, Modifier.align(Alignment.TopEnd)) { -side.value / far }
    }
}

private val SWIPE_FAR = 96.dp

/** Says what letting go of the card will do. Screen readers use the buttons instead. */
@Composable
private fun SwipeLabel(text: String, kind: Kind, modifier: Modifier, amount: () -> Float) = Text(
    text,
    modifier.padding(16.dp).graphicsLayer {
        val shown = amount().coerceIn(0f, 1f)
        alpha = shown
        scaleX = 0.7f + shown * 0.4f
        scaleY = scaleX
    }.background(kind.bright, CircleShape).padding(horizontal = 18.dp, vertical = 8.dp).clearAndSetSemantics {},
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.Bold,
    color = Ink,
)

@Composable
fun QuizScreen(
    session: QuizSession?,
    set: FullSet?,
    onAnswer: (Int) -> Unit,
    onNext: () -> Unit,
    onReport: () -> Unit,
    onAskTutor: (Question) -> Unit,
    onRecord: () -> Unit,
    /** Opens the tutor with the missed questions. Null when there are none in this set. */
    onMistakes: (() -> Unit)?,
    ads: Ads?,
    onBack: () -> Unit,
) = SubPage(session?.title ?: "Quiz", onBack) {
    val question = session?.question
    if (session == null || question == null) {
        if (session != null && session.answered > 0) {
            val percent = session.correct * 100 / session.answered
            ResultHero(
                "${session.correct} of ${session.answered} correct",
                when {
                    !session.retry -> "Questions you missed come back in the next quiz."
                    session.correct == session.answered -> "Fixed! These questions are off your list."
                    else -> "The right ones are off your list. The others stay until you get them."
                },
                percent,
                points = session.correct * StudyRepository.POINTS_PER_CORRECT_ANSWER,
                celebrate = percent >= CELEBRATE_FROM,
            )
            OutcomeNews(session.outcome, onRecord)
        } else {
            Panel { PanelTitle("No questions left in this set") }
        }
        ads?.Panel()
        val missed = session != null && session.correct < session.answered
        if (onMistakes != null && (missed || session?.retry == true)) {
            MainButton(if (missed) "Explain my mistakes" else "Fix the next topic", onClick = onMistakes)
            SecondButton("Back to Today", onClick = onBack)
        } else {
            MainButton("Back to Today", onClick = onBack)
        }
        return@SubPage
    }
    if (session.index == 0 && session.chosen == null) TipCard(Tip.QUIZ)
    RunBar((session.index + if (session.chosen != null) 1 else 0).toFloat() / session.questions.size, Kind.QUIZ.bright)
    AnimatedContent(
        session,
        transitionSpec = {
            (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith
                (slideOutHorizontally(tween(200)) { -it / 3 } + fadeOut(tween(150))) using SizeTransform(clip = false)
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
    val sounds = LocalSounds.current
    Text("Question ${session.index + 1} of ${session.questions.size}", style = MaterialTheme.typography.labelLarge, color = Kind.QUIZ.text)
    Text(question.question, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    question.choices.forEachIndexed { i, choice ->
        val look = when {
            session.chosen == null -> ChoiceLook.OPEN
            i == question.correctIndex -> ChoiceLook.RIGHT
            i == session.chosen -> ChoiceLook.WRONG
            else -> ChoiceLook.PASSED
        }
        Choice(i, choice, look, Modifier.arrive(80 + i * 60).burst(look == ChoiceLook.RIGHT && session.chosen == question.correctIndex)) {
            val right = i == question.correctIndex
            touch.performHapticFeedback(if (right) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
            // Each right answer in a row sounds a little higher.
            sounds.play(if (right) Sound.RIGHT else Sound.WRONG, if (right) session.inARow else 0)
            onAnswer(i)
        }
    }
    if (session.chosen != null) {
        val right = session.chosen == question.correctIndex
        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Pace(if (right) Mood.CHEER else Mood.SORRY, 72.dp)
                Column(Modifier.weight(1f)) {
                    PanelTitle(if (right) "Correct" else "Not quite")
                    Hint(if (right) "+${StudyRepository.POINTS_PER_CORRECT_ANSWER} points" else "It will come back in your next quiz.")
                }
                if (session.inARow >= 3) {
                    Text(
                        "${session.inARow} in a row",
                        Modifier.pop(250).background(Kind.STREAK.bright, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                    )
                }
            }
            Text(question.explanation)
            Row {
                SourceButton(set, question.sourcePage, question.supportingQuote)
                TextButton({ onAskTutor(question) }) { Text("Ask the tutor") }
            }
        }
        if (!right) TipCard(Tip.WRONG_ANSWER)
        // The explanation can be below the edge of the screen, so the page moves up to it.
        val next = remember { BringIntoViewRequester() }
        LaunchedEffect(Unit) {
            delay(500)
            next.bringIntoView()
        }
        Box(Modifier.bringIntoViewRequester(next)) {
            MainButton(if (session.index + 1 == session.questions.size) "Finish" else "Next question", onClick = onNext)
        }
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
fun Choice(index: Int, text: String, look: ChoiceLook, modifier: Modifier = Modifier, onClick: () -> Unit) {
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
        modifier.fillMaxWidth().press(source).react(look),
        enabled = look == ChoiceLook.OPEN || look == ChoiceLook.SELECTED,
        shape = RoundedCornerShape(18.dp),
        color = fill,
        border = BorderStroke(if (accent == null) 1.dp else 2.dp, border),
        interactionSource = source,
    ) {
        Row(Modifier.padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).background(letter, CircleShape), Alignment.Center) {
                if (look == ChoiceLook.RIGHT || look == ChoiceLook.WRONG) {
                    Mark(look == ChoiceLook.RIGHT, colors.surfaceContainerLow, Modifier.size(28.dp))
                } else Text(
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
