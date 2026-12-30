package app.learnstead.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.ads.Ads
import app.learnstead.core.CardLevel
import app.learnstead.core.Rating
import app.learnstead.core.StudyRules
import app.learnstead.data.Card
import app.learnstead.data.FullSet
import app.learnstead.data.Question
import app.learnstead.data.StudyRepository
import app.learnstead.sound.Sound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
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
) = SubPage(
    "Flashcards", onBack,
    actions = { if (session?.card != null) Counter(session.remembered + 1, session.total) },
    bottom = session?.card?.let { { CardButtons(session.flipped, onFlip, onRate) } },
) {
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
        SecondButton("Continue learning", onClick = onBack)
        return@SubPage
    }
    TipCard(Tip.CARDS)
    // Where the open card goes: a remembered one leaves to the right, one that comes back leaves to the left.
    val before = remember { intArrayOf(session.remembered) }
    val known = session.remembered > before[0]
    SideEffect { before[0] = session.remembered }
    RunBar(session.remembered.toFloat() / session.total, Kind.CARDS.bright)
    sets.firstOrNull { it.set.id == card.setId }?.let { full ->
        LevelChips(levelsOf(full.cards), full.cards.firstOrNull { it.id == card.id }?.let { StudyRules.cardLevel(it.memory()) })
    }
    val sounds = LocalSounds.current
    val flip = { sounds.play(Sound.FLIP, 0); onFlip() }
    AnimatedContent(
        CardFace(card, session.flipped),
        transitionSpec = {
            val side = if (known) 1 else -1
            (scaleIn(arrival(), 0.9f) + fadeIn(tween(140))) togetherWith
                (slideOutHorizontally(tween(240, easing = EaseInCubic)) { it * side * 5 / 4 } + fadeOut(tween(240))) using SizeTransform(clip = false)
        },
        contentKey = { it.card.id },
        label = "card",
    ) { face ->
        FlipCard(face, more = session.queue.size > 1, flip, onKnown = { good -> onRate(if (good) Rating.GOOD else Rating.AGAIN) })
    }
    if (session.flipped) {
        Hint("You can also swipe the card: right if you knew it, left to see it again.")
        SourceButton(sets.firstOrNull { it.set.id == card.setId }, card.sourcePage)
    }
}

/** Such as 3 / 10, at the top of a session. */
@Composable
fun Counter(at: Int, of: Int) = Text(
    "$at / $of", Modifier.padding(end = 16.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
)

/** Two clear answers at the end of the screen, where the thumb is. */
@Composable
private fun CardButtons(flipped: Boolean, onFlip: () -> Unit, onRate: (Rating) -> Unit) = Column(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp)) {
    val sounds = LocalSounds.current
    if (!flipped) {
        MainButton("Show answer", sound = null) { sounds.play(Sound.FLIP, 0); onFlip() }
        return@Column
    }
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
        Verdict("Didn't know it", false, Modifier.weight(1f).fillMaxHeight()) { onRate(Rating.AGAIN) }
        Verdict("I knew it", true, Modifier.weight(1f).fillMaxHeight()) { onRate(Rating.GOOD) }
    }
    TextButton({ onRate(Rating.EASY) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Too easy") }
}

@Composable
private fun Verdict(text: String, good: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (good) CardLevel.MASTERED.bright else CardLevel.NEW.bright
    Push(onClick, modifier, color, content = Ink, lip = 5.dp, sound = Sound.SWIPE) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            Mark(good, Ink, Modifier.size(30.dp))
            Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

private data class CardFace(val card: Card, val flipped: Boolean)

/** The question in front and the answer on the back, on top of the rest of the deck. The open card can be swiped away. */
@Composable
private fun FlipCard(face: CardFace, more: Boolean, onFlip: () -> Unit, onKnown: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val touch = LocalHapticFeedback.current
    val sounds = LocalSounds.current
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
    val turn by animateFloatAsState(if (face.flipped) 180f else 0f, spring(0.78f, 260f), label = "flip")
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
                        sounds.play(Sound.SWIPE, 0)
                        onKnown(side.value > 0)
                    } else {
                        side.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                    }
                },
            ).heightIn(min = 320.dp).graphicsLayer {
                rotationY = turn
                // The card lifts from the deck while it turns.
                val high = 1 + 0.05f * sin(turn.coerceIn(0f, 180f) * PI.toFloat() / 180f)
                scaleX = high
                scaleY = high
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
        SwipeLabel("I knew it", Kind.TUTOR, Modifier.align(Alignment.TopStart)) { side.value / far }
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
) = SubPage(
    session?.title ?: "Quiz", onBack,
    actions = { if (session?.question != null) Counter(session.index + 1, session.questions.size) },
    bottom = session?.question?.let { { QuizFeedback(session, set, onNext, onAskTutor) } },
) {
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
            SecondButton("Continue learning", onClick = onBack)
        } else {
            MainButton("Continue learning", onClick = onBack)
        }
        return@SubPage
    }
    if (session.index == 0 && session.chosen == null) TipCard(Tip.QUIZ)
    RunBar((session.index + if (session.chosen != null) 1 else 0).toFloat() / session.questions.size, Kind.QUIZ.bright)
    AnimatedContent(
        session,
        transitionSpec = {
            (slideInHorizontally(arrival()) { it / 3 } + fadeIn(tween(200, 60))) togetherWith
                (slideOutHorizontally(tween(180, easing = EaseInCubic)) { -it / 4 } + fadeOut(tween(150))) using SizeTransform(clip = false)
        },
        contentKey = { it.question?.id },
        label = "question",
    ) { shown -> shown.question?.let { QuizQuestionView(shown, it, onAnswer, onReport) } }
}

/** Percent of right answers that brings out the confetti. */
const val CELEBRATE_FROM = 70

@Composable
private fun QuizQuestionView(
    session: QuizSession,
    question: Question,
    onAnswer: (Int) -> Unit,
    onReport: () -> Unit,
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
    if (session.chosen != null && session.chosen != question.correctIndex) TipCard(Tip.WRONG_ANSWER)
    TextButton(onReport) { Text("Report a mistake in this question") }
}

/** Comes up from the end of the screen after an answer, so the way on is always in the same place. */
@Composable
private fun QuizFeedback(session: QuizSession, set: FullSet?, onNext: () -> Unit, onAskTutor: (Question) -> Unit) = AnimatedVisibility(
    session.chosen != null, enter = slideInVertically(spring(0.75f, 420f)) { it } + expandVertically() + fadeIn(), exit = ExitTransition.None,
) {
    val question = session.question
    if (question == null || session.chosen == null) return@AnimatedVisibility
    val right = session.chosen == question.correctIndex
    val bright = if (right) CardLevel.MASTERED.bright else CardLevel.NEW.bright
    Column(
        Modifier.fillMaxWidth().background(bright.copy(alpha = 0.18f), RoundedCornerShape(26.dp, 26.dp, 0.dp, 0.dp)).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 14.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Pace(if (right) Mood.CHEER else Mood.SORRY, 60.dp)
            Column(Modifier.weight(1f)) {
                Text(if (right) "Correct" else "Not quite", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Hint(if (right) "+${StudyRepository.POINTS_PER_CORRECT_ANSWER} points" else "It will come back in your next quiz.")
            }
            if (session.inARow >= 3) {
                Text(
                    "${session.inARow} in a row",
                    Modifier.pop(250).background(Gold, CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Ink,
                )
            }
        }
        // A long explanation scrolls, so the button stays where it is.
        Column(Modifier.heightIn(max = 170.dp).verticalScroll(rememberScrollState())) {
            Text(question.explanation, style = MaterialTheme.typography.bodyMedium)
            Row {
                SourceButton(set, question.sourcePage, question.supportingQuote)
                TextButton({ onAskTutor(question) }) { Text("Ask the tutor") }
            }
        }
        MainButton(if (session.index + 1 == session.questions.size) "Finish" else "Next question", onClick = onNext)
    }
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
    val border by animateColorAsState(accent ?: colors.outlineVariant, label = "border")
    val fill by animateColorAsState(accent?.copy(alpha = 0.12f)?.compositeOver(colors.surfaceContainerLow) ?: colors.surfaceContainerLow, label = "fill")
    val letter by animateColorAsState(accent ?: colors.surfaceVariant, label = "letter")
    Push(
        onClick, modifier.fillMaxWidth().react(look), fill, if (accent == null) colors.outlineVariant.darker(0.06f) else border.darker(0.1f),
        enabled = look == ChoiceLook.OPEN || look == ChoiceLook.SELECTED, fades = false, line = border, align = Alignment.CenterStart, sound = null, // Quizzes answer with right or wrong, exams stay quiet.
    ) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(letter, RoundedCornerShape(12.dp)), Alignment.Center) {
                if (look == ChoiceLook.RIGHT || look == ChoiceLook.WRONG) {
                    Mark(look == ChoiceLook.RIGHT, colors.surfaceContainerLow, Modifier.size(28.dp))
                } else Text(
                    "${'A' + index}",
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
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
