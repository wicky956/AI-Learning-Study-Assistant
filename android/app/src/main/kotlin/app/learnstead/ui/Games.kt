package app.learnstead.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.ads.Ads
import app.learnstead.core.Blank
import app.learnstead.core.Blanks
import app.learnstead.core.CardLevel
import app.learnstead.core.StudyLine
import app.learnstead.data.Card
import app.learnstead.data.FullSet
import app.learnstead.data.StudyRepository
import app.learnstead.sound.Sound
import kotlin.random.Random
import kotlinx.coroutines.delay

// Two games with the material of one set. The phone makes them from the notes and cards, without the AI.

data class BlankSession(
    val setId: String,
    val title: String,
    val items: List<Blank>,
    val index: Int = 0,
    /** What the student chose or typed. */
    val given: String? = null,
    val wasRight: Boolean = false,
    val correct: Int = 0,
    val inARow: Int = 0,
) {
    val item get() = items.getOrNull(index)

    fun answer(text: String): BlankSession {
        val right = Blanks.matches(text, item?.answer ?: return this)
        return if (given != null) this else copy(given = text, wasRight = right, correct = correct + if (right) 1 else 0, inARow = if (right) inARow + 1 else 0)
    }

    fun next() = if (given == null) this else copy(index = index + 1, given = null, wasRight = false)
}

fun blanksOf(full: FullSet, random: Random = Random.Default): List<Blank> = Blanks.make(
    full.notes.flatMap { note -> note.bullets.map { StudyLine(it, note.heading, note.sourcePage) } },
    full.pages.sortedBy { it.number }.map { StudyLine(it.text, "", it.number) },
    full.cards.map { it.back },
    random,
)

@Composable
fun BlankScreen(session: BlankSession?, set: FullSet?, onAnswer: (String) -> Unit, onNext: () -> Unit, onAgain: () -> Unit, ads: Ads?, onBack: () -> Unit) = SubPage(
    "Fill in the blank", onBack,
    actions = { if (session?.item != null) Counter(session.index + 1, session.items.size) },
    bottom = session?.item?.let { { BlankFeedback(session, set, onNext) } },
) {
    val item = session?.item
    if (session == null || item == null) {
        if (session != null && session.items.isNotEmpty()) {
            val percent = session.correct * 100 / session.items.size
            ResultHero(
                "${session.correct} of ${session.items.size} correct", "Next time you get other gaps.", percent,
                points = session.correct * StudyRepository.POINTS_PER_CORRECT_ANSWER, celebrate = percent >= CELEBRATE_FROM,
            )
        }
        ads?.Panel()
        MainButton("Play again", onClick = onAgain, icon = R.drawable.ic_again)
        SecondButton("Back to the set", onClick = onBack)
        return@SubPage
    }
    var typing by rememberSaveable { mutableStateOf(false) }
    RunBar((session.index + if (session.given != null) 1 else 0).toFloat() / session.items.size, Kind.EXAM.bright)
    AnimatedContent(
        session,
        transitionSpec = {
            (slideInHorizontally(arrival()) { it / 3 } + fadeIn(tween(200, 60))) togetherWith
                (slideOutHorizontally(tween(180, easing = EaseInCubic)) { -it / 4 } + fadeOut(tween(150))) using SizeTransform(clip = false)
        },
        contentKey = { it.index },
        label = "blank",
    ) { shown -> shown.item?.let { BlankView(shown, it, typing, { typing = !typing }, onAnswer) } }
}

@Composable
private fun BlankView(session: BlankSession, item: Blank, typing: Boolean, onSwitch: () -> Unit, onAnswer: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    val touch = LocalHapticFeedback.current
    val sounds = LocalSounds.current
    val stars = LocalStars.current
    val place = remember { Spot() }
    val open = session.given == null
    fun give(text: String) {
        if (!open) return
        val right = Blanks.matches(text, item.answer)
        touch.performHapticFeedback(if (right) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
        sounds.play(if (right) Sound.RIGHT else Sound.WRONG, if (right) session.inARow else 0)
        if (right) place.center()?.let(stars::send)
        onAnswer(text)
    }
    Hint(if (typing) "Type the missing word." else "Which word is missing?")
    val gap = Kind.EXAM.text
    val line = buildAnnotatedString {
        append(item.before)
        withStyle(SpanStyle(color = if (open) gap else rightColor, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) {
            // Always as long as this, so that the gap does not give the word away.
            append(if (open) "\u00A0".repeat(12) else item.answer)
        }
        append(item.after)
    }
    Box(Modifier.fillMaxWidth().spot(place).burst(session.wasRight).card(26.dp).padding(horizontal = 20.dp, vertical = 26.dp)) {
        Text(
            line, Modifier.semantics { if (open) contentDescription = "${item.before} blank ${item.after}" },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium, lineHeight = MaterialTheme.typography.headlineMedium.lineHeight,
        )
    }
    if (typing && open) {
        var text by rememberSaveable(session.index) { mutableStateOf("") }
        OutlinedTextField(
            text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Missing word") }, singleLine = true, shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { if (text.isNotBlank()) give(text) },
        )
        MainButton("Check", text.isNotBlank(), sound = null, icon = R.drawable.ic_check) { give(text) }
    } else if (typing) {
        if (!session.wasRight) Hint("You typed: ${session.given}")
    } else {
        item.choices.chunked(2).forEachIndexed { i, pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).arrive(80 + i * 70), Arrangement.spacedBy(12.dp)) {
                pair.forEach { word ->
                    val look = when {
                        open -> ChoiceLook.OPEN
                        word == item.answer -> ChoiceLook.RIGHT
                        word == session.given -> ChoiceLook.WRONG
                        else -> ChoiceLook.PASSED
                    }
                    Tile(word, look, enabled = open) { give(word) }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
    if (open) TextButton(onSwitch) { Text(if (typing) "Show me the words" else "Type the answer instead") }
}

/** A word or one half of a pair. */
@Composable
private fun RowScope.Tile(text: String, look: ChoiceLook, enabled: Boolean, small: Boolean = false, spot: Spot? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = when (look) {
        // Not the app color: orange is too close to the red of a wrong try.
        ChoiceLook.SELECTED -> Kind.EXAM.text
        ChoiceLook.RIGHT -> rightColor
        ChoiceLook.WRONG -> colors.error
        else -> null
    }
    Push(
        onClick, Modifier.weight(1f).fillMaxHeight().then(if (spot == null) Modifier else Modifier.spot(spot)).react(look).semantics { if (look == ChoiceLook.SELECTED) selected = true },
        accent?.copy(alpha = 0.12f)?.compositeOver(colors.surfaceContainerLow) ?: colors.surfaceContainerLow,
        accent?.darker(0.1f) ?: colors.outlineVariant.darker(0.06f), enabled = enabled, fades = false, line = accent ?: colors.outlineVariant, sound = null,
    ) {
        Text(
            text, Modifier.heightIn(min = if (small) 0.dp else 28.dp).padding(horizontal = 12.dp, vertical = 14.dp),
            style = if (small) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            color = accent ?: colors.onSurface,
        )
    }
}

@Composable
private fun BlankFeedback(session: BlankSession, set: FullSet?, onNext: () -> Unit) = AnimatedVisibility(
    session.given != null, enter = slideInVertically(spring(0.75f, 420f)) { it } + expandVertically() + fadeIn(), exit = ExitTransition.None,
) {
    val item = session.item ?: return@AnimatedVisibility
    if (session.given == null) return@AnimatedVisibility
    val bright = if (session.wasRight) CardLevel.MASTERED.bright else CardLevel.NEW.bright
    Column(
        Modifier.fillMaxWidth().background(bright.copy(alpha = 0.18f), RoundedCornerShape(26.dp, 26.dp, 0.dp, 0.dp)).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 14.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Pace(if (!session.wasRight) Mood.SORRY else if (session.inARow >= 3) Mood.PROUD else Mood.CHEER, 78.dp)
            Column(Modifier.weight(1f)) {
                Text(if (session.wasRight) "Correct" else "Not quite", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Hint(if (session.wasRight) "+${StudyRepository.POINTS_PER_CORRECT_ANSWER} points" else "It is \"${item.answer}\".")
            }
            SourceButton(set, item.page)
        }
        MainButton(if (session.index + 1 == session.items.size) "Finish" else "Next", onClick = onNext)
    }
}

data class MatchSession(
    val setId: String,
    val title: String,
    /** Card id, question and answer. */
    val pairs: List<Triple<String, String, String>>,
    val left: List<String>,
    val right: List<String>,
    val startedAt: Long,
    val pickedLeft: String? = null,
    val pickedRight: String? = null,
    val found: Set<String> = emptySet(),
    /** The two halves of the last wrong try. */
    val wrong: Pair<String, String>? = null,
    val misses: Int = 0,
    val seconds: Int? = null,
    val best: Int? = null,
) {
    fun question(id: String) = pairs.first { it.first == id }.second
    fun answer(id: String) = pairs.first { it.first == id }.third

    fun pick(id: String, isLeft: Boolean, now: Long): MatchSession {
        if (id in found || seconds != null) return this
        val next = if (isLeft) copy(pickedLeft = if (pickedLeft == id) null else id, wrong = null) else copy(pickedRight = if (pickedRight == id) null else id, wrong = null)
        val l = next.pickedLeft ?: return next
        val r = next.pickedRight ?: return next
        val open = next.copy(pickedLeft = null, pickedRight = null)
        if (l != r) return open.copy(wrong = l to r, misses = misses + 1)
        val all = found + l
        return open.copy(found = all, seconds = if (all.size == pairs.size) ((now - startedAt) / 1_000).toInt().coerceAtLeast(1) else null)
    }

    companion object {
        const val PAIRS = 5
        const val FEWEST = 3
        private const val LONGEST_FRONT = 130
        private const val LONGEST_BACK = 110

        /** Cards that fit on a tile. Two with the same answer would be unfair. */
        fun fitting(cards: List<Card>) = cards.filter { it.front.length <= LONGEST_FRONT && it.back.length <= LONGEST_BACK }
            .distinctBy { it.back.trim().lowercase() }.distinctBy { it.front.trim().lowercase() }

        fun of(full: FullSet, now: Long, random: Random = Random.Default): MatchSession? {
            val cards = fitting(full.cards).shuffled(random).take(PAIRS)
            if (cards.size < FEWEST) return null
            val ids = cards.map { it.id }
            return MatchSession(full.set.id, full.set.title, cards.map { Triple(it.id, it.front, it.back) }, ids.shuffled(random), ids.shuffled(random), now, best = full.set.bestMatchSeconds)
        }
    }
}

@Composable
fun MatchScreen(session: MatchSession?, now: () -> Long, onPick: (String, Boolean) -> Unit, onAgain: () -> Unit, ads: Ads?, onBack: () -> Unit) = SubPage(
    "Match", onBack,
    actions = { if (session != null && session.seconds == null) MatchClock(session, now) },
) {
    if (session == null) return@SubPage
    session.seconds?.let { seconds ->
        val record = session.best == null || seconds < session.best
        ResultHero(
            "All matched in ${count(seconds, "second")}",
            when {
                session.best == null -> "That is your time to beat."
                record -> "A new record. Your best was ${count(session.best, "second")}."
                else -> "Your best is ${count(session.best, "second")}."
            } + if (session.misses == 0) " And without a single mistake." else "",
            percent = null, points = session.pairs.size * StudyRepository.POINTS_PER_CARD, celebrate = record || session.misses == 0,
        )
        ads?.Panel()
        MainButton("Play again", onClick = onAgain, icon = R.drawable.ic_again)
        SecondButton("Back to the set", onClick = onBack)
        return@SubPage
    }
    val sounds = LocalSounds.current
    val touch = LocalHapticFeedback.current
    val stars = LocalStars.current
    val places = remember(session.pairs) { mutableMapOf<String, Spot>() }
    RunBar(session.found.size.toFloat() / session.pairs.size, Kind.STREAK.bright)
    Hint("Tap a question, then its answer.")
    fun pick(id: String, left: Boolean) {
        val after = session.pick(id, left, now())
        when {
            after.found.size > session.found.size -> { sounds.play(Sound.RIGHT, session.found.size); places[id]?.center()?.let(stars::send); touch.performHapticFeedback(HapticFeedbackType.Confirm) }
            after.misses > session.misses -> { sounds.play(Sound.WRONG, 0); touch.performHapticFeedback(HapticFeedbackType.Reject) }
            else -> sounds.play(Sound.POP, 0)
        }
        onPick(id, left)
    }
    session.left.zip(session.right).forEachIndexed { i, (l, r) ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 76.dp).arrive(60 + i * 60), Arrangement.spacedBy(12.dp)) {
            Half(session, l, true, places.getOrPut(l) { Spot() }) { pick(l, true) }
            Half(session, r, false, null) { pick(r, false) }
        }
    }
}

@Composable
private fun RowScope.Half(session: MatchSession, id: String, left: Boolean, spot: Spot?, onClick: () -> Unit) {
    val look = when {
        id in session.found -> ChoiceLook.RIGHT
        id == if (left) session.wrong?.first else session.wrong?.second -> ChoiceLook.WRONG
        id == if (left) session.pickedLeft else session.pickedRight -> ChoiceLook.SELECTED
        else -> ChoiceLook.OPEN
    }
    Tile(if (left) session.question(id) else session.answer(id), look, enabled = look != ChoiceLook.RIGHT, small = true, spot = spot, onClick = onClick)
}

@Composable
private fun MatchClock(session: MatchSession, now: () -> Long) {
    var seconds by remember(session.startedAt) { mutableIntStateOf(0) }
    LaunchedEffect(session.startedAt) {
        while (true) {
            seconds = ((now() - session.startedAt) / 1_000).toInt()
            delay(500)
        }
    }
    Text("%d:%02d".format(seconds / 60, seconds % 60), Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}
