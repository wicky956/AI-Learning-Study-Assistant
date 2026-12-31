package app.learnstead.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.core.Learner
import app.learnstead.core.Skill
import app.learnstead.core.Stage
import app.learnstead.core.StudyAim
import app.learnstead.core.StudyRules
import app.learnstead.core.TeachStyle
import app.learnstead.data.Profile
import app.learnstead.sound.Sound
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pace greets, is glad about the subject, explains, and thinks about the plan. */
private val WELCOME_MOODS = listOf(Mood.HAPPY, Mood.WOW, Mood.TEACH, Mood.THINK)

// The student finishes one sentence on the board. Each blank changes what or how Pace teaches, and nothing else is asked.

/** [start] is written on the board, and [why] says what the answer is for. */
private enum class Blank(val start: String, val why: String) {
    SUBJECT("I want to learn", "Finish the sentence. I teach the rest."),
    STAGE("I am in", "This decides what I teach."),
    AGE("My age is", "This decides how I explain."),
    REASON("I learn for", "No class needed. Your reason decides the topics."),
    KNOW("I know", "This decides where we begin."),
}

private class Option(val label: String, val hint: String? = null, val art: Int? = null, /** On the board, when it differs. */ val written: String = label)

/** All subjects of the app. */
val SUBJECTS = listOf("Biology", "Chemistry", "Physics", "Maths", "History", "Geography", "Business", "Computer Science")
/** What the student can still add. */
fun newSubjects(state: StudyState) = SUBJECTS.filter { name -> state.data.subjects.none { it.name.equals(name, ignoreCase = true) } }
private val CLASSES = listOf(Stage.CLASS_8, Stage.CLASS_9, Stage.CLASS_10, Stage.CLASS_11, Stage.CLASS_12, Stage.COLLEGE, Stage.UNIVERSITY)
private const val OUTSIDE = "Not in school"
private val REASONS = listOf(Stage.WORK to Option("my work", "Real cases, short lessons"), Stage.EXAM to Option("an exam", "The topics of that exam"), Stage.MYSELF to Option("myself", "From the basics, at my speed"))

/** The youngest age of each group. The app never asks for more than the group. */
private val AGES = listOf(13 to "13 to 15", 16 to "16 to 18", 19 to "19 to 24", 25 to "25 or over")
private val KNOWS = listOf(
    Skill.BEGINNER to Option("nothing yet", "We begin with the first idea"),
    Skill.INTERMEDIATE to Option("a little", "5 questions find your place"),
    Skill.ADVANCED to Option("a lot", "5 questions, then harder lessons"),
)

val DAILY_MINUTES = listOf(10, 15, 20, 25, 40)
private const val WRITE_MILLIS = 520L

@Composable
fun WelcomeScreen(model: StudyViewModel) {
    var back by rememberSaveable { mutableStateOf(false) }
    val account = model.account?.collectAsStateWithLifecycle()?.value
    if (back && account != null) {
        ComeBack(account, model) { back = false }
        return
    }
    Sentence(
        SUBJECTS, null, TeachStyle.YOUNG,
        onReturn = if (account == null) null else ({ back = true }),
        onBack = null,
    ) { subject, learner, age ->
        model.start(Profile(age = age, subjectId = "", reminderOn = false, reminderHour = 19, reminderMinute = 0, style = TeachStyle.of(age, learner.stage)), model.newSubject(subject, learner))
    }
}

/** The same sentence for one more subject. The age is known already. */
@Composable
fun NewSubjectScreen(state: StudyState, model: StudyViewModel, onDone: () -> Unit, onBack: () -> Unit) =
    Sentence(newSubjects(state), state.profile.age, state.profile.teachStyle, null, onBack) { subject, learner, _ -> model.addSubject(model.newSubject(subject, learner)); onDone() }

@Composable
private fun Sentence(subjects: List<String>, knownAge: Int?, style: TeachStyle, onReturn: (() -> Unit)?, onBack: (() -> Unit)?, onDone: (String, Learner, Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var at by rememberSaveable { mutableIntStateOf(0) }
    var subject by rememberSaveable { mutableStateOf("") }
    var stage by rememberSaveable { mutableStateOf<Stage?>(null) }
    var outside by rememberSaveable { mutableStateOf(false) }
    var age by rememberSaveable { mutableStateOf(knownAge) }
    var skill by rememberSaveable { mutableStateOf<Skill?>(null) }
    var tooYoung by rememberSaveable { mutableStateOf(false) }
    var busy by rememberSaveable { mutableStateOf(false) }

    val blanks = Blank.entries.filter { (it != Blank.AGE || knownAge == null) && (it != Blank.REASON || outside) }
    val now = blanks[at.coerceAtMost(blanks.lastIndex)]
    fun written(blank: Blank): String? = when (blank) {
        Blank.SUBJECT -> subject.ifEmpty { null }
        Blank.STAGE -> if (outside) OUTSIDE.lowercase() else stage?.label
        Blank.AGE -> AGES.firstOrNull { it.first == age }?.second
        Blank.REASON -> REASONS.firstOrNull { it.first == stage }?.second?.label
        Blank.KNOW -> KNOWS.firstOrNull { it.first == skill }?.second?.label
    }

    /** Writes the answer on the board, and then goes on. */
    fun pick(change: () -> Unit) {
        if (busy) return
        busy = true
        change()
        scope.launch {
            delay(WRITE_MILLIS)
            busy = false
            val all = Blank.entries.filter { (it != Blank.AGE || knownAge == null) && (it != Blank.REASON || outside) }
            if (at < all.lastIndex) at++
            else onDone(subject.trim(), stage!!.let { Learner(it.level, skill!!, StudyAim.PASS, it) }, age!!)
        }
    }
    fun before() { if (tooYoung) tooYoung = false else if (at > 0) at-- else onBack?.invoke() }
    BackHandler(tooYoung || at > 0 || onBack != null, ::before)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
            Board(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().heightIn(min = if (outside) 262.dp else 224.dp).padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
                    blanks.take(at + 1).forEachIndexed { i, blank ->
                        SentenceLine(if (blank == Blank.STAGE && outside) "I am" else blank.start, written(blank), if (blank == Blank.SUBJECT) SUBJECTS.maxBy { it.length } else null, i == at) { if (!busy && i < at) at = i }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                WordsIn(
                    if (tooYoung) "Learnstead is for people aged ${StudyRules.MIN_AGE} and older." else now.why,
                    Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, MaterialTheme.typography.titleMedium, FontWeight.Bold,
                )
                // Pace has a room of its own beside the question.
                Pace(
                    if (tooYoung) Mood.SORRY else WELCOME_MOODS[at.coerceIn(0, WELCOME_MOODS.lastIndex)], 96.dp,
                    doing = if (at == 0 && !tooYoung) Doing.WAVE else Doing.STAND, scene = at,
                )
            }
            if (tooYoung) {
                Hint("Come back when you are ${StudyRules.MIN_AGE}. Your teacher or parents can help you find an app for your age.")
                SecondButton("Back") { tooYoung = false }
                return@Column
            }
            AnimatedContent(
                now,
                transitionSpec = {
                    val side = if (targetState >= initialState) 1 else -1
                    (slideInHorizontally(arrival()) { side * it / 3 } + fadeIn(tween(200, 60))) togetherWith (slideOutHorizontally(tween(180)) { -side * it / 4 } + fadeOut(tween(140)))
                },
                label = "options",
            ) { blank ->
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    when (blank) {
                        Blank.SUBJECT -> {
                            Grid(subjects.map { Option(it, art = subjectArt(it)) }, subject) { i -> pick { subject = subjects[i] } }
                            if (onReturn != null) TextButton(onReturn, Modifier.align(Alignment.CenterHorizontally)) { Text("I have used Learnstead before", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Blank.STAGE -> Grid(CLASSES.map { Option(it.label) } + Option(OUTSIDE), if (outside) OUTSIDE else stage?.label) { i ->
                            pick {
                                outside = i > CLASSES.lastIndex
                                stage = CLASSES.getOrNull(i)
                            }
                        }
                        Blank.AGE -> {
                            Grid(AGES.map { Option(it.second) }, AGES.firstOrNull { it.first == age }?.second) { i -> pick { age = AGES[i].first } }
                            Hint("Only this group is used, to choose the words and examples.", Modifier.padding(horizontal = 4.dp))
                            TextButton({ tooYoung = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("I am under ${StudyRules.MIN_AGE}") }
                        }
                        Blank.REASON -> REASONS.forEachIndexed { i, (reason, option) -> PickRow(null, option.label, Modifier.arrive(60 + i * 70), option.hint, stage == reason) { pick { stage = reason } } }
                        Blank.KNOW -> KNOWS.forEachIndexed { i, (level, option) -> PickRow(null, option.label, Modifier.arrive(60 + i * 70), option.hint, skill == level) { pick { skill = level } } }
                    }
                }
            }
        }
    }
}

/** One line of the sentence. The answer is written over a chalk line, and an open one has a blinking cursor. */
@Composable
private fun SentenceLine(start: String, answer: String?, longest: String?, open: Boolean, onChange: () -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    // The line is written small enough for the longest answer, so that no answer is cut off.
    val part = longest?.let {
        val pen = rememberTextMeasurer()
        val room = constraints.maxWidth - with(LocalDensity.current) { 24.dp.toPx() }
        // Large letters of the phone do not grow evenly, so each size is tried.
        val sizes = (20 downTo 9).map { part -> part / 20f }
        val styles = sizes.map { part -> chalkStyle(29f * part) to chalkStyle(28f * part) }
        val fits = styles.indexOfFirst { (first, second) -> pen.measure(start, first, softWrap = false, maxLines = 1).size.width + pen.measure(it, second, softWrap = false, maxLines = 1).size.width <= room }
        sizes[if (fits < 0) sizes.lastIndex else fits]
    } ?: 1f
    Row(
        Modifier.fillMaxWidth().clickable(!open, onClickLabel = "Change it", role = Role.Button, onClick = onChange), Arrangement.spacedBy(10.dp), Alignment.Bottom,
    ) {
        Chalk(start, 29f * part, wait = 80, lines = 1)
        val blink = if (open && answer == null) rememberInfiniteTransition(label = "cursor").animateFloat(
            1f, 0f, infiniteRepeatable(keyframes { durationMillis = 1_000; 1f at 0; 1f at 500; 0f at 501; 0f at 1_000 }, RepeatMode.Restart), label = "cursor",
        ) else null
        val filled by animateFloatAsState(if (answer != null) 1f else 0f, tween(420, easing = LinearEasing), label = "line")
        Box(
            Modifier.weight(1f).heightIn(min = 38.dp).drawBehind {
                val y = size.height - 1.5.dp.toPx()
                val thick = 2.5.dp.toPx()
                if (filled < 1f) drawLine(ChalkYellow, Offset(size.width * filled, y), Offset(size.width, y), thick, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx())))
                if (filled > 0f) drawLine(ChalkYellow, Offset(0f, y), Offset(size.width * filled, y), thick, StrokeCap.Round)
                blink?.let { drawLine(ChalkYellow, Offset(6.dp.toPx(), size.height * 0.18f), Offset(6.dp.toPx(), size.height * 0.82f), 3.dp.toPx(), StrokeCap.Round, alpha = it.value) }
            }.padding(start = 6.dp, bottom = 5.dp),
            Alignment.BottomStart,
        ) {
            if (answer != null) Chalk(answer, 28f * part, color = ChalkYellow, wait = 40, lines = 1)
        }
    }
}

/** Two short answers in a row. */
@Composable
private fun Grid(options: List<Option>, chosen: String?, onPick: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val colors = MaterialTheme.colorScheme
    options.chunked(2).forEachIndexed { r, pair ->
        Row(Modifier.fillMaxWidth().arrive(40 + r * 60), Arrangement.spacedBy(10.dp)) {
            pair.forEachIndexed { c, option ->
                val on = option.label == chosen
                Push(
                    { onPick(r * 2 + c) }, Modifier.weight(1f), edge = if (on) colors.primary else colors.outlineVariant.darker(0.06f), line = if (on) colors.primary else colors.outlineVariant,
                    radius = 14.dp, align = if (option.art == null) Alignment.Center else Alignment.CenterStart, sound = Sound.POP,
                ) {
                    Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        option.art?.let { Art(it, 25.dp) }
                        Text(option.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2)
                    }
                }
            }
        }
    }
}

/** For someone with a new phone: only the age group, because it decides if there can be an account, and then Google. */
@Composable
private fun ComeBack(account: app.learnstead.account.AccountState, model: StudyViewModel, onBack: () -> Unit) = SubPage("Welcome back", onBack) {
    val activity = LocalActivity.current
    var age by rememberSaveable { mutableStateOf<Int?>(null) }
    Hero {
        Chalk("Welcome back!", 32f, wait = 80)
        Chalk(if (age == null) "First, your age" else "Now sign in with Google", 23f, color = ChalkYellow, wait = 200)
    }
    if (age == null) Grid(AGES.map { Option(it.second) }, null) { age = AGES[it].first }
    else BringBackPanel(account) { activity?.let { model.signIn(it, age) } }
    Box(Modifier.height(8.dp).width(1.dp))
}

/** How long to study each day, on the plan. */
@Composable
fun MinutesPicker(selected: Int, onSelect: (Int) -> Unit) = Choices(DAILY_MINUTES, selected, { "$it" }, onSelect)
