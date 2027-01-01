package app.learnstead.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.learnstead.R
import app.learnstead.core.CardLevel
import app.learnstead.core.TeachStyle
import app.learnstead.data.FullSet
import app.learnstead.data.StudyRepository
import app.learnstead.data.wordsOf
import app.learnstead.sound.Sound
import kotlinx.coroutines.delay

/** School and college students know letters. Adults see the percent itself. */
fun gradeOf(percent: Int, style: TeachStyle): String = if (style == TeachStyle.ADULT) "$percent%" else letterOf(percent)

fun letterOf(percent: Int) = when {
    percent >= 85 -> "A"
    percent >= 70 -> "B"
    percent >= 55 -> "C"
    percent >= 40 -> "D"
    else -> "E"
}

/** The teacher draws a circle on the board and writes the grade into it. */
@Composable
private fun GradeCircle(percent: Int, size: Dp) {
    val sounds = LocalSounds.current
    var seen by rememberSaveable { mutableStateOf(false) }
    val circle = remember { Animatable(if (seen) 1f else 0f) }
    val letter = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (seen) return@LaunchedEffect
        delay(500)
        sounds.play(Sound.CHALK, 0)
        circle.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        sounds.play(Sound.STAMP, 0)
        letter.animateTo(1f, spring(0.45f, Spring.StiffnessMedium))
        seen = true
    }
    val grade = gradeOf(percent, LocalLook.current.style)
    val measure = remember { PathMeasure() }
    Box(Modifier.size(size).clearAndSetSemantics { contentDescription = "Your grade: $grade" }, Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val edge = 5.dp.toPx()
            // It ends a little inside of its start, as a circle drawn by hand does.
            val path = Path().apply {
                arcTo(Rect(edge, edge, this@Canvas.size.width - edge, this@Canvas.size.height - edge), -110f, 200f, true)
                arcTo(Rect(edge * 1.6f, edge * 0.4f, this@Canvas.size.width - edge * 0.6f, this@Canvas.size.height - edge), 90f, 178f, false)
            }
            measure.setPath(path, false)
            val part = circle.value
            if (part > 0f) {
                val shown = Path().also { measure.getSegment(0f, measure.length * part, it) }
                drawPath(shown, ChalkPink, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                if (part < 1f) chalkTip(measure.getPosition(measure.length * part), ChalkPink, part * 30)
            }
        }
        Text(
            grade, Modifier.graphicsLayer { val s = 1.8f - 0.8f * letter.value; scaleX = s; scaleY = s; alpha = letter.value.coerceIn(0f, 1f) },
            style = chalkStyle(if (grade.length > 2) 40f else 66f), color = ChalkYellow,
        )
    }
}

/** Five steps for the level. A new one fills up in front of the student. */
@Composable
fun LevelSteps(level: Int, isNew: Boolean) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
    repeat(TOP_LEVEL) { i -> Bar(if (i < level) 1f else 0f, CardLevel.MASTERED.bright, Modifier.weight(1f), wait = if (isNew && i == level - 1) 1_900 else 100 + i * 90) }
}

/** The end of a quiz: the grade on the board, and what it changed in the student's profile. */
@Composable
fun ColumnScope.GradePane(state: StudyState, session: QuizSession?, title: String, onHome: () -> Unit, onProfile: () -> Unit, onMistakes: () -> Unit, onAgain: (() -> Unit)?) {
    if (session == null || session.answered == 0) {
        Column(Modifier.weight(1f)) { Board(Modifier.fillMaxWidth()) { Chalk("There is too little text here for a quiz. Learn with the cards, or add another page.", 22f, Modifier.padding(20.dp), wait = 60) } }
        MainButton("Back to my class", onClick = onHome, icon = R.drawable.ic_home)
        return
    }
    val percent = session.correct * 100 / session.answered
    val good = percent >= CELEBRATE_FROM
    val points = session.correct * StudyRepository.POINTS_PER_CORRECT_ANSWER
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.zIndex(1f)) {
            Board(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Chalk(title, 31f, wait = 60, lines = 2)
                    Chalk("${session.correct} of ${session.answered} right", 23f, wait = 260)
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceAround, Alignment.Bottom) {
                        GradeCircle(percent, 122.dp)
                        if (LocalLook.current.showsPace) Pace(if (percent >= TOP_FROM) Mood.PROUD else if (good) Mood.CHEER else Mood.CALM, 136.dp)
                    }
                }
            }
            if (good) Confetti()
        }
        Applause(if (good) Sound.FINISH else Sound.READY)
        var later by rememberSaveable { mutableStateOf(false) }
        val wrong = session.answered - session.correct
        if (wrong > 0 && !later) LessonOffer(wrong, { ProMock.openPro(UpgradeReason.SETS) }) { later = true }
        Panel {
            Text("Your profile changed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val badge = session.outcome.newBadge
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(state.subject.name, style = MaterialTheme.typography.titleSmall)
                Text("Level ${state.level} of $TOP_LEVEL", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            LevelSteps(state.level, badge != null)
            if (badge != null) News(R.drawable.art_medal, "New badge: ${badge.label}. You reached level ${state.level}.")
            session.outcome.newSkill?.let { News(R.drawable.art_bars, "Your skill is now \"${it.label}\". New lessons and quizzes fit that.") }
            News(R.drawable.art_exam, "+$points points")
            val missed = session.answered - session.correct
            when {
                session.retry && missed == 0 -> News(R.drawable.art_done, "Fixed! These questions are off your list.")
                missed > 0 -> News(R.drawable.art_target, "You missed ${count(missed, "question")}. ${if (missed == 1) "It comes" else "They come"} back in your next quiz.")
                !session.retry -> News(R.drawable.art_done, "This topic is done.")
            }
        }
    }
    val missed = session.correct < session.answered && state.mistakes.isNotEmpty()
    MainButton("Back to my class", onClick = onHome, icon = R.drawable.ic_home)
    Row(Modifier.fillMaxWidth(), Arrangement.Center) {
        if (missed) TextButton(onMistakes) { Text("Explain my mistakes") } else if (onAgain != null) TextButton(onAgain) { Text("Another quiz") }
        TextButton(onProfile) { Text("See my profile") }
    }
}

@Composable
private fun News(art: Int, text: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Art(art, 26.dp)
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
}

/** Where the quizzes lead. */
class QuizLinks(val quick: (FullSet) -> Unit, val blanks: (FullSet) -> Unit, val match: (FullSet) -> Unit, val written: (FullSet) -> Unit, val exam: () -> Unit, val mistakes: () -> Unit)

/** Every way to be tested, for one topic or for the whole subject. */
@Composable
fun QuizzesScreen(state: StudyState, first: String?, links: QuizLinks, onBack: () -> Unit) = SubPage("Quizzes", onBack) {
    var chosen by rememberSaveable { mutableStateOf(first ?: state.quizSet?.set?.id) }
    val set = state.sets.firstOrNull { it.set.id == chosen } ?: state.sets.firstOrNull()
    if (set == null) {
        Hint("Open your first topic, or add your own pages. Then the quizzes are here.")
        return@SubPage
    }
    if (state.sets.size > 1) {
        GroupHead("Topic", null)
        Chips(state.sets.map { topicName(state, it) }, state.sets.indexOf(set)) { chosen = state.sets[it].set.id }
    } else {
        Hint(topicName(state, set))
    }
    val hasBlanks = remember(set.notes, set.pages, set.cards) { blanksOf(set, kotlin.random.Random(1)).size >= 3 }
    val hasMatch = remember(set.cards) { MatchSession.fitting(set.cards).size >= MatchSession.FEWEST }
    val questions = set.usableQuestions.size
    WayList(
        listOf(
            Way(R.drawable.art_quiz, "Quick quiz", if (questions == 0) "This topic has no questions" else "Up to ${count(minOf(questions, app.learnstead.core.StudyRules.QUIZ_LENGTH), "question")}, with a grade", questions > 0) { links.quick(set) },
            Way(R.drawable.art_blank, "Fill the blank", if (hasBlanks) "One word is missing" else "This topic has too few notes", hasBlanks) { links.blanks(set) },
            Way(R.drawable.art_match, "Match game", if (!hasMatch) "This topic has too few cards" else set.set.bestMatchSeconds?.let { "Best: ${count(it, "second")}" } ?: "Pair question and answer", hasMatch) { links.match(set) },
            Way(R.drawable.art_written, "Written test", "Your own words, with a grade", set.pages.any { it.text.isNotBlank() }) { links.written(set) },
        ),
    )
    GroupHead("Whole subject", null)
    WayList(
        listOfNotNull(
            if (state.mistakes.isEmpty()) null else Way(R.drawable.art_target, "My mistakes", count(state.mistakes.sumOf { it.questions.size }, "question") + " to try again", onClick = links.mistakes),
            Way(R.drawable.art_exam, "Practice exam", "A timer and no hints, like the real one", onClick = links.exam),
        ),
    )
}

/** The words of every topic that is open. */
@Composable
fun WordsScreen(state: StudyState, onCards: (FullSet) -> Unit, onBack: () -> Unit) = FixedPage("Words", onBack) {
    val sets = remember(state.sets) { state.sets.map { it to wordsOf(it) }.filter { it.second.isNotEmpty() } }
    var chosen by rememberSaveable { mutableStateOf(state.begun?.set?.id) }
    val now = sets.firstOrNull { it.first.set.id == chosen } ?: sets.firstOrNull()
    if (sets.size > 1) Chips(sets.map { topicName(state, it.first) }, sets.indexOf(now)) { chosen = sets[it].first.set.id }
    androidx.compose.runtime.key(now?.first?.set?.id) {
        WordsPane(now?.second.orEmpty(), if (now?.first?.cards.isNullOrEmpty()) null else "Practise with cards") { now?.let { onCards(it.first) } }
    }
}
