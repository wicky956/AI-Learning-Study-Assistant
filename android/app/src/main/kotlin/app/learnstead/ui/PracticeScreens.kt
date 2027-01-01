package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInCubic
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.learnstead.R
import app.learnstead.core.CardLevel
import app.learnstead.core.Rating
import app.learnstead.data.Card
import app.learnstead.data.FullSet
import app.learnstead.data.Question
import app.learnstead.data.StudyRepository
import app.learnstead.data.lessonOf
import app.learnstead.sound.Sound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The cards of the whole subject that are due today. */
@Composable
fun CardsScreen(session: CardSession?, sets: List<FullSet>, onFlip: () -> Unit, onRate: (Rating) -> Unit, onQuiz: (() -> Unit)?, onBack: () -> Unit) =
    FixedPage("Cards", onBack, { if (session?.card != null) Counter(session.remembered + 1, session.total) }) { CardsPane(session, sets, onFlip, onRate, onQuiz, null, onBack) }

/** A question on the board. It turns over to the answer, and then the student says how it was. */
@Composable
fun ColumnScope.CardsPane(
    session: CardSession?,
    sets: List<FullSet>,
    onFlip: () -> Unit,
    onRate: (Rating) -> Unit,
    onQuiz: (() -> Unit)?,
    onAgain: (() -> Unit)?,
    onBack: (() -> Unit)? = null,
) {
    val card = session?.card
    if (session == null || card == null) {
        val remembered = session?.remembered ?: 0
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
            if (session == null || session.total == 0) {
                Hint("There are no cards here.")
            } else {
                ResultHero(
                    "All cards done", "You remembered ${count(remembered, "card")}. Each one comes back shortly before you would forget it.",
                    percent = null, points = remembered * StudyRepository.POINTS_PER_CARD, celebrate = remembered > 0,
                )
            }
        }
        if (onQuiz != null) MainButton("Now the quiz", shine = true, onClick = onQuiz, icon = R.drawable.ic_quiz)
        if (onAgain != null && session != null && session.total > 0) SecondButton("Practise again", onClick = onAgain, icon = R.drawable.ic_again)
        if (onBack != null) SecondButton("Back to my class", onClick = onBack, icon = R.drawable.ic_home)
        return
    }
    StarBar(session.remembered.toFloat() / session.total)
    val sounds = LocalSounds.current
    val stars = LocalStars.current
    val place = remember { Spot() }
    val rate = { rating: Rating ->
        if (rating != Rating.AGAIN) place.center()?.let(stars::send)
        onRate(rating)
    }
    // Where the open card goes: a remembered one leaves to the right, one that comes back leaves to the left.
    val before = remember { intArrayOf(session.remembered) }
    val known = session.remembered > before[0]
    SideEffect { before[0] = session.remembered }
    AnimatedContent(
        CardFace(card, session.flipped),
        Modifier.weight(1f).fillMaxWidth().spot(place),
        transitionSpec = {
            val side = if (known) 1 else -1
            (scaleIn(arrival(), 0.92f) + fadeIn(tween(160, 60))) togetherWith (slideOutHorizontally(tween(260, easing = EaseInCubic)) { it * side * 5 / 4 } + fadeOut(tween(260))) using null
        },
        contentKey = { it.card.id },
        label = "card",
    ) { face ->
        Box(Modifier.fillMaxSize(), Alignment.TopCenter) { FlipBoard(face, session.total - session.remembered - 1, { sounds.play(Sound.FLIP, 0); onFlip() }) { good -> rate(if (good) Rating.GOOD else Rating.AGAIN) } }
    }
    if (!session.flipped) {
        MainButton("Turn the card", sound = null, icon = R.drawable.ic_turn) { sounds.play(Sound.FLIP, 0); onFlip() }
    } else {
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
            Text("How was it?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            SourceButton(sets.firstOrNull { it.set.id == card.setId }, card.sourcePage)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Answer("Forgot", R.drawable.ic_again, CardLevel.NEW, Modifier.weight(1f).arrive(0)) { rate(Rating.AGAIN) }
            Answer("Hard", R.drawable.ic_bulb, CardLevel.LEARNING, Modifier.weight(1f).arrive(50)) { rate(Rating.HARD) }
            Answer("Easy", R.drawable.ic_check, CardLevel.MASTERED, Modifier.weight(1f).arrive(100)) { rate(Rating.GOOD) }
        }
    }
}

@Composable
private fun Answer(text: String, @DrawableRes icon: Int, level: CardLevel, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onClick, modifier, edge = level.bright, line = level.bright, sound = Sound.SWIPE) {
        Row(Modifier.padding(vertical = 13.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(17.dp), tint = if (isDark()) level.bright else level.bright.darker(0.3f))
            Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface)
        }
    }
}

/** Such as 3 / 10, at the top of a session. */
@Composable
fun Counter(at: Int, of: Int) = Text(
    "$at / $of", Modifier.padding(end = 8.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
)

private data class CardFace(val card: Card, val flipped: Boolean)

/** The question in front and the answer on the back. The open card can be swiped away. [left] cards wait below it. */
@Composable
private fun FlipBoard(face: CardFace, left: Int, onFlip: () -> Unit, onKnown: (Boolean) -> Unit) {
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
    // A short tick tells the finger that letting go is enough now.
    val enough by remember { derivedStateOf { abs(side.value) > far } }
    LaunchedEffect(enough) { if (enough && !decided) touch.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    val look = LocalLook.current
    Box(
        Modifier.fillMaxWidth().heightIn(max = 430.dp).fillMaxHeight().drawBehind {
            // The cards below come up a little while the open one is pulled away.
            val up = (abs(side.value) / size.width).coerceIn(0f, 1f)
            for (i in minOf(left, 2) downTo 1) {
                val inset = (i - up) * 12.dp.toPx()
                val face = Size(size.width - 2 * inset, size.height - (2 - i + up) * 7.dp.toPx())
                val wood = if (look.wood == null) 0f else 7.dp.toPx()
                drawRoundRect((look.wood ?: look.board).darker(0.16f * (i - up).coerceAtLeast(0f)), Offset(inset, 0f), face, CornerRadius(16.dp.toPx()))
                drawRoundRect(look.board.darker(0.1f), Offset(inset + wood, wood), Size(face.width - 2 * wood, face.height - 2 * wood - 4.dp.toPx()), CornerRadius(11.dp.toPx()))
            }
        }.padding(bottom = 14.dp),
    ) {
        Board(
            Modifier.fillMaxSize().draggable(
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
            ).graphicsLayer {
                rotationY = turn
                // The board lifts from the page while it turns.
                val high = 1 + 0.04f * sin(turn.coerceIn(0f, 180f) * PI.toFloat() / 180f)
                scaleX = high
                scaleY = high
                translationX = side.value
                rotationZ = side.value / size.width * 9
                cameraDistance = 14 * density
            },
        ) {
            Column(
                // The back is drawn mirrored by the turn, so it is mirrored once more to be readable.
                Modifier.fillMaxSize().graphicsLayer { if (back) rotationY = 180f }.clickable(!face.flipped, onClickLabel = "Turn the card", onClick = onFlip).verticalScroll(rememberScrollState()).padding(22.dp),
                Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                if (back) {
                    Chalk(face.card.back, if (face.card.back.length > 90) 25f else 33f, color = ChalkYellow, align = TextAlign.Center, wait = 40)
                    Chalk(face.card.front, 21f, align = TextAlign.Center)
                } else {
                    Chalk(face.card.front, if (face.card.front.length > 90) 26f else 33f, align = TextAlign.Center, wait = 200)
                    Chalk("Say it first, then turn", 21f, color = ChalkWhite.copy(alpha = 0.75f), align = TextAlign.Center)
                }
            }
        }
        SwipeLabel("Easy", CardLevel.MASTERED, Modifier.align(Alignment.TopStart)) { side.value / far }
        SwipeLabel("Forgot", CardLevel.NEW, Modifier.align(Alignment.TopEnd)) { -side.value / far }
    }
}

private val SWIPE_FAR = 96.dp

/** Says what letting go of the card will do. Screen readers use the buttons instead. */
@Composable
private fun SwipeLabel(text: String, level: CardLevel, modifier: Modifier, amount: () -> Float) = Text(
    text,
    modifier.padding(18.dp).graphicsLayer {
        val shown = amount().coerceIn(0f, 1f)
        alpha = shown
        scaleX = 0.7f + shown * 0.4f
        scaleY = scaleX
    }.background(level.bright, CircleShape).padding(horizontal = 18.dp, vertical = 8.dp).clearAndSetSemantics {},
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.Bold,
    color = Ink,
)

/** A quiz without a topic page, such as missed questions. */
@Composable
fun QuizScreen(state: StudyState, session: QuizSession?, model: StudyViewModel, onAsk: (Question) -> Unit, onHome: () -> Unit, onProfile: () -> Unit, onMistakes: () -> Unit, onBack: () -> Unit) =
    FixedPage(session?.title ?: "Quiz", onBack, { if (session?.question != null) Counter(session.index + 1, session.questions.size) }) {
        if (session?.question != null) {
            QuizPane(session, state.sets, model::answer, model::nextQuestion, model::reportQuestion, onAsk)
        } else {
            GradePane(state, session, session?.title ?: "Quiz", onHome, onProfile, onMistakes, null)
        }
    }

/** One question on the board with its answers. The explanation comes up from below. */
@Composable
fun ColumnScope.QuizPane(session: QuizSession?, sets: List<FullSet>, onAnswer: (Int) -> Unit, onNext: () -> Unit, onReport: () -> Unit, onAsk: (Question) -> Unit) {
    if (session?.question == null) return
    StarBar((session.index + if (session.chosen != null) 1 else 0).toFloat() / session.questions.size)
    AnimatedContent(
        session,
        Modifier.weight(1f),
        transitionSpec = {
            (slideInHorizontally(arrival()) { it / 3 } + fadeIn(tween(200, 60))) togetherWith (slideOutHorizontally(tween(180, easing = EaseInCubic)) { -it / 4 } + fadeOut(tween(150))) using null
        },
        contentKey = { it.question?.id },
        label = "question",
    ) { shown -> shown.question?.let { QuizQuestionView(shown, it, onAnswer, onReport) } }
    QuizFeedback(session, sets.firstOrNull { it.set.id == session.setId }, onNext, onAsk)
}

/** Percent of right answers that brings out the confetti. */
const val CELEBRATE_FROM = 70

@Composable
private fun QuizQuestionView(session: QuizSession, question: Question, onAnswer: (Int) -> Unit, onReport: () -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
    val touch = LocalHapticFeedback.current
    val sounds = LocalSounds.current
    val stars = LocalStars.current
    Board(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(horizontal = 18.dp, vertical = 14.dp), Alignment.CenterStart) {
            Chalk(question.question, if (question.question.length > 110) 22f else 26f, Modifier.semantics { heading() }, wait = 120)
        }
    }
    question.choices.forEachIndexed { i, choice ->
        val look = when {
            session.chosen == null -> ChoiceLook.OPEN
            i == question.correctIndex -> ChoiceLook.RIGHT
            i == session.chosen -> ChoiceLook.WRONG
            else -> ChoiceLook.PASSED
        }
        // The panel with the explanation takes the lower part, so the right answer moves to where it can be seen.
        val seen = remember { BringIntoViewRequester() }
        val place = remember { Spot() }
        if (look == ChoiceLook.RIGHT) LaunchedEffect(Unit) {
            delay(450)
            seen.bringIntoView()
        }
        Choice(choice, look, Modifier.bringIntoViewRequester(seen).spot(place).arrive(160 + i * 60).burst(look == ChoiceLook.RIGHT && session.chosen == question.correctIndex)) {
            val right = i == question.correctIndex
            touch.performHapticFeedback(if (right) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
            // Each right answer in a row sounds a little higher.
            sounds.play(if (right) Sound.RIGHT else Sound.WRONG, if (right) session.inARow else 0)
            if (right) place.center()?.let(stars::send)
            onAnswer(i)
        }
    }
    SmallLink("Report a mistake in this question", onReport)
}

/** Comes up from the end of the screen after an answer, so the way on is always in the same place. */
@Composable
private fun QuizFeedback(session: QuizSession, set: FullSet?, onNext: () -> Unit, onAsk: (Question) -> Unit) = AnimatedVisibility(
    session.chosen != null, enter = slideInVertically(spring(0.75f, 420f)) { it } + expandVertically() + fadeIn(), exit = ExitTransition.None,
) {
    val question = session.question
    if (question == null || session.chosen == null) return@AnimatedVisibility
    val right = session.chosen == question.correctIndex
    val bright = if (right) CardLevel.MASTERED.bright else CardLevel.NEW.bright
    val step = if (right || set == null) null else remember(set, question.sourcePage) { lessonOf(set).firstOrNull { it.page == question.sourcePage } }
    var board by rememberSaveable(question.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().background(bright.copy(alpha = 0.16f), RoundedCornerShape(20.dp)).padding(14.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        // 0: not asked, 1: on its way, 2: there.
        var why by rememberSaveable(question.id) { mutableStateOf(0) }
        if (why == 1) LaunchedEffect(Unit) { delay(1_300); why = 2; ProMock.replies-- }
        if (why < 2) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (LocalLook.current.showsPace) Pace(if (why == 1) Mood.THINK else if (!right) Mood.SORRY else if (session.inARow >= 3) Mood.PROUD else Mood.CHEER, 78.dp)
            Column(Modifier.weight(1f)) {
                Text(if (right) "Right!" else "Not quite", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (!right) Text("It comes back in your next quiz.", style = MaterialTheme.typography.bodySmall)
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
        if (why == 2) Say(ProMock.why(question), Modifier.heightIn(max = 250.dp)) else Column(Modifier.heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
            Text(question.explanation, style = MaterialTheme.typography.bodyMedium)
            Row {
                SourceButton(set, question.sourcePage, question.supportingQuote)
                if (right) TextButton({ onAsk(question) }) { Text("Ask Pace") }
            }
        }
        if (!right && why < 2) {
            val left = ProMock.replies
            SecondButton(if (why == 1) "Pace is thinking" else if (left > 0) "Explain why" else "Explain why with Pro", why == 0, icon = if (left > 0) R.drawable.ic_spark else R.drawable.ic_crown) { if (left > 0) why = 1 else ProMock.openPro(UpgradeReason.WHY) }
        }
        if (!right && ProMock.replies > 0) Text("${ProMock.replies} free explanations left this month", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        val next = if (session.index + 1 == session.questions.size) "Finish" else "Next"
        if (step == null) {
            MainButton(next, onClick = onNext)
        } else {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                SecondButton("See the board", modifier = Modifier.weight(0.5f)) { board = true }
                MainButton(next, modifier = Modifier.weight(0.5f), onClick = onNext)
            }
        }
    }
    if (board && step != null) {
        // The lesson again, without leaving the quiz.
        Dialog({ board = false }, DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.padding(14.dp).widthIn(max = 560.dp).background(MaterialTheme.colorScheme.background, RoundedCornerShape(24.dp)).padding(12.dp), Arrangement.spacedBy(10.dp),
            ) {
                StepBoard(step, Modifier.height(340.dp))
                Say(step.simpler ?: step.say, Modifier.heightIn(max = 170.dp))
                MainButton("Back to the quiz") { board = false }
            }
        }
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
fun Choice(text: String, look: ChoiceLook, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = when (look) {
        ChoiceLook.SELECTED -> colors.primary
        ChoiceLook.RIGHT -> rightColor
        ChoiceLook.WRONG -> colors.error
        ChoiceLook.OPEN, ChoiceLook.PASSED -> null
    }
    val border by animateColorAsState(accent ?: colors.outlineVariant, label = "border")
    val fill by animateColorAsState(accent?.copy(alpha = 0.12f)?.compositeOver(colors.surfaceContainerLow) ?: colors.surfaceContainerLow, label = "fill")
    Push(
        onClick, modifier.fillMaxWidth().react(look), fill, if (accent == null) colors.outlineVariant.darker(0.06f) else border.darker(0.1f), radius = 14.dp,
        enabled = look == ChoiceLook.OPEN || look == ChoiceLook.SELECTED, fades = false, line = border, align = Alignment.CenterStart, sound = null, // Quizzes answer with right or wrong, exams stay quiet.
    ) {
        Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                if (look.label != null && accent != null) Text(look.label, style = MaterialTheme.typography.labelMedium, color = accent)
            }
            if (look == ChoiceLook.RIGHT || look == ChoiceLook.WRONG) Mark(look == ChoiceLook.RIGHT, accent!!, Modifier.size(28.dp))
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
