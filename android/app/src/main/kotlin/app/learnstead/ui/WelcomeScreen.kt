package app.learnstead.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.R
import app.learnstead.core.Skill
import app.learnstead.core.StudyAim
import app.learnstead.core.StudyLevel
import app.learnstead.core.StudyRules
import app.learnstead.data.Profile
import app.learnstead.reminders.Reminders
import app.learnstead.sound.Sound
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val DAILY_MINUTES = listOf(10, 15, 20, 25, 40)
private val SUBJECTS = listOf("Biology", "Chemistry", "Physics", "Maths", "History", "Geography", "English", "Computer Science", "Economics")

/** One page that shows the app, then one question on each page. Only the age and the subject are needed. */
private enum class Welcome(val question: String, val tint: Long, val mood: Mood = Mood.CALM, val doing: Doing = Doing.STAND, val prop: Int? = null) {
    SHOW("", 0xFFF3541A),
    AGE("Hi, I'm Pace! How old are you?", 0xFFF3541A, doing = Doing.WAVE),
    SUBJECT("What do you want to study first?", 0xFFD73986, doing = Doing.READ),
    LEVEL("Where do you study it?", 0xFF6A46FE, prop = R.drawable.art_backpack),
    SKILL("How well do you know it already?", 0xFF1753D7, Mood.THINK),
    AIM("What is your aim?", 0xFF1083D4, prop = R.drawable.art_medal),
    EXAM("When is your exam?", 0xFF0F9D63, prop = R.drawable.art_calendar),
    MINUTES("How much time do you have each day?", 0xFFF3541A, prop = R.drawable.art_clock),
    REMINDER("Shall I remind you every day?", 0xFFD73986, prop = R.drawable.art_bell),
    BEGIN("Your plan is ready!", 0xFF6A46FE, Mood.CHEER),
}

@Composable
fun WelcomeScreen(model: StudyViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var at by rememberSaveable { mutableStateOf(Welcome.SHOW) }
    var forward by rememberSaveable { mutableStateOf(true) }
    var subject by rememberSaveable { mutableStateOf("") }
    var examDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(20) }
    var learner by rememberSaveable(stateSaver = LearnerSaver) { mutableStateOf(FirstLearner) }
    var age by rememberSaveable { mutableStateOf("") }
    var reminder by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // The last page with an answer. Going back shows the answers again, with a button to go on.
    var reached by rememberSaveable { mutableIntStateOf(0) }

    fun go(to: Welcome) {
        error = null
        forward = to > at
        at = to
    }

    fun next() {
        val years = age.toIntOrNull()
        val problem = when (at) {
            Welcome.AGE -> when {
                years == null || years !in 1..120 -> "Enter your age."
                !StudyRules.isOldEnough(years) -> "Learnstead is for people aged ${StudyRules.MIN_AGE} and older."
                else -> null
            }
            Welcome.SUBJECT -> if (subject.isBlank()) "Enter the subject you're studying." else null
            else -> null
        }
        if (problem != null) { error = problem; return }
        reached = maxOf(reached, at.ordinal)
        go(Welcome.entries[at.ordinal + 1])
    }

    /** A tap answers and goes on. The short wait shows what was chosen. */
    fun pick(change: () -> Unit) {
        val here = at
        change()
        reached = maxOf(reached, here.ordinal)
        scope.launch { delay(320); if (at == here) next() }
    }

    fun remind(on: Boolean) {
        reminder = on
        next()
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { remind(it) }

    fun begin(first: FirstMaterial) = model.start(
        Profile(age = age.toInt(), subjectId = "", reminderOn = reminder, reminderHour = 19, reminderMinute = 0),
        model.newSubject(subject, examDate, minutes, learner),
        first,
    )

    BackHandler(at != Welcome.SHOW) { go(Welcome.entries[at.ordinal - 1]) }

    if (at == Welcome.SHOW) {
        Showcase { next() }
        return
    }
    val answered = reached >= at.ordinal
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        QuestionHead(at) { go(Welcome.entries[at.ordinal - 1]) }
        AnimatedContent(
            at,
            Modifier.weight(1f),
            transitionSpec = {
                val side = if (forward) 1 else -1
                (slideInHorizontally(arrival()) { side * it / 3 } + fadeIn(tween(200, 60))) togetherWith
                    (slideOutHorizontally(tween(180)) { -side * it / 4 } + fadeOut(tween(140)))
            },
            label = "welcome",
        ) { step ->
            val done = reached >= step.ordinal
            val accent = Color(step.tint)
            Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(20.dp),
                    Arrangement.spacedBy(12.dp),
                ) {
                    when (step) {
                        Welcome.SHOW -> Unit
                        Welcome.AGE -> {
                            OutlinedTextField(
                                age,
                                { new -> age = new.filter(Char::isDigit).take(3) },
                                Modifier.fillMaxWidth(),
                                label = { Text("Your age") },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { next() }),
                            )
                            Hint("Your age stays on this phone. The app is for people aged ${StudyRules.MIN_AGE} and older.")
                        }
                        Welcome.SUBJECT -> {
                            OutlinedTextField(
                                subject, { subject = it }, Modifier.fillMaxWidth(), label = { Text("Subject") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { next() }),
                            )
                            Hint("Type any subject, or tap one. You can add more later.")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SUBJECTS.forEachIndexed { i, name -> SubjectChip(name, name == subject, accent, Modifier.arrive(100 + i * 40)) { subject = name; error = null } }
                            }
                            model.account?.let { BringBackPanel(it.collectAsStateWithLifecycle().value) { activity?.let { model.signIn(it, age.toInt()) } } }
                        }
                        Welcome.LEVEL -> {
                            Tiles(StudyLevel.entries, { it.art }, { it.label }, { null }, learner.level.takeIf { done }, accent) { pick { learner = learner.copy(level = it) } }
                            Hint("Your material is written for this level.")
                        }
                        Welcome.SKILL -> {
                            Skill.entries.forEachIndexed { i, skill ->
                                PickRow(skill.art, skill.label, Modifier.arrive(80 + i * 70), skill.hint, done && learner.skill == skill, accent = accent) { pick { learner = learner.copy(skill = skill) } }
                            }
                            Hint("A good guess is enough. Your first quiz will correct it.")
                        }
                        Welcome.AIM -> Tiles(StudyAim.entries, { it.art }, { it.label }, { it.hint }, learner.aim.takeIf { done }, accent) { pick { learner = learner.copy(aim = it) } }
                        Welcome.EXAM -> {
                            PickRow(R.drawable.art_calendar, examDate?.pretty() ?: "Choose exam date", Modifier.arrive(80), "Your topics are spread over the days until then.", examDate != null, accent = accent) { pickDate = true }
                            PickRow(R.drawable.art_seed, "I have no date yet", Modifier.arrive(150), "You can add it any time.", done && examDate == null, accent = accent) { pick { examDate = null } }
                        }
                        Welcome.MINUTES -> DAILY_MINUTES.forEachIndexed { i, m ->
                            PickRow(MINUTE_ART[i], "$m minutes", Modifier.arrive(60 + i * 50), MINUTE_WORDS[i], done && minutes == m, accent = accent) { pick { minutes = m } }
                        }
                        Welcome.REMINDER -> ReminderPhone(subject.trim())
                        Welcome.BEGIN -> Celebration(confetti = true) {
                            PlanSummary(subject.trim(), learner.level.label, learner.aim.label, examDate, minutes, reminder)
                        }
                    }
                    error?.let { ErrorText(it) }
                }
            }
        }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).padding(horizontal = 20.dp).padding(bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
            when (at) {
                Welcome.REMINDER -> {
                    MainButton("Yes, remind me") {
                        if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(context)) {
                            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            remind(true)
                        }
                    }
                    SecondButton("Not now") { remind(false) }
                }
                Welcome.BEGIN -> {
                    MainButton("Add my material", shine = true) { begin(FirstMaterial.OWN) }
                    SecondButton("Let the AI write my material") { begin(FirstMaterial.AI) }
                    TextButton({ begin(FirstMaterial.SAMPLE) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Try a sample chapter") }
                }
                Welcome.AGE, Welcome.SUBJECT -> MainButton("Next", onClick = ::next)
                Welcome.EXAM -> if (examDate != null || answered) MainButton("Next", onClick = ::next)
                else -> if (answered) MainButton("Next", onClick = ::next)
            }
        }
    }

    if (pickDate) ExamDateDialog(examDate, model.today, { examDate = it }) { pickDate = false }
}

private val MINUTE_ART = listOf(R.drawable.art_seed, R.drawable.art_leaf, R.drawable.art_clock, R.drawable.art_flame, R.drawable.art_rocket)
private val MINUTE_WORDS = listOf("A quick daily run", "Light", "Regular", "Serious", "All in")

/** Two answers in a row, each with its picture. */
@Composable
private fun <T> Tiles(all: List<T>, art: (T) -> Int, title: (T) -> String, hint: (T) -> String?, chosen: T?, accent: Color, onPick: (T) -> Unit) =
    all.chunked(2).forEachIndexed { i, pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).arrive(70 + i * 80), Arrangement.spacedBy(12.dp)) {
            pair.forEach { PickTile(art(it), title(it), hint(it), it == chosen, accent = accent) { onPick(it) } }
        }
    }

@Composable
private fun SubjectChip(name: String, chosen: Boolean, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onClick, modifier, edge = if (chosen) accent else colors.outlineVariant.darker(0.06f), line = if (chosen) accent else colors.outlineVariant, radius = 16.dp, lip = 3.dp, sound = Sound.POP) {
        Row(Modifier.heightIn(min = 46.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Art(subjectArt(name), 24.dp)
            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** White clock and battery signs while the top of the page has a strong color. */
@Composable
private fun LightStatusBar() {
    val window = LocalActivity.current?.window ?: return
    val dark = isSystemInDarkTheme()
    DisposableEffect(window, dark) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = !dark }
    }
}

/** The colored block at the top of each question. */
@Composable
private fun QuestionHead(step: Welcome, onBack: () -> Unit) {
    // The color of the new question opens as a circle behind Pace.
    val color = Color(step.tint)
    var under by remember { mutableStateOf(color) }
    val flood = remember { Animatable(1f) }
    LaunchedEffect(step) {
        if (under == color) return@LaunchedEffect
        flood.snapTo(0f)
        flood.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        under = color
    }
    val steps = Welcome.entries.size - 1
    LightStatusBar()
    val part by animateFloatAsState(step.ordinal / steps.toFloat(), tween(500, easing = FastOutSlowInEasing), label = "steps")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(0.dp, 0.dp, 32.dp, 32.dp)).drawBehind {
            drawRect(under)
            if (under != color) drawCircle(color, size.width * 1.15f * flood.value, Offset(size.width - 72.dp.toPx(), size.height - 70.dp.toPx()))
        }.statusBarsPadding().padding(start = 8.dp, end = 20.dp, bottom = 18.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back", tint = Color.White) }
            Box(Modifier.weight(1f).height(12.dp).background(Color.White.copy(alpha = 0.32f), CircleShape).semantics { contentDescription = "Step ${step.ordinal} of $steps" }) {
                Box(Modifier.fillMaxWidth(part).height(12.dp).background(Color.White, CircleShape))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            WordsIn(step.question, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Box(Modifier.size(104.dp).background(Color(0xFFFFF7E8), CircleShape), Alignment.Center) { Pace(step.mood, 100.dp, doing = step.doing, prop = step.prop) }
        }
    }
}

/** What the reminder looks like: it drops in on a small phone. */
@Composable
private fun ReminderPhone(subject: String) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Column(
            Modifier.widthIn(max = 300.dp).fillMaxWidth().height(300.dp).background(colors.surfaceContainerLow, RoundedCornerShape(38.dp)).border(6.dp, colors.onSurface.copy(alpha = 0.82f), RoundedCornerShape(38.dp))
                .clearAndSetSemantics { contentDescription = "A phone with a reminder at 7:00 PM" }.padding(18.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(64.dp, 8.dp).background(colors.onSurface.copy(alpha = 0.82f), CircleShape))
            Text("7:00", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().pop(450).background(Kind.EXAM.wash, RoundedCornerShape(20.dp)).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Pace(Mood.CHEER, 44.dp)
                Column {
                    Text("Learnstead", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Your ${subject.ifEmpty { "study" }} cards are ready.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Hint("One reminder a day at 7:00 PM. You can change the time or turn it off in your profile.")
    }
}

/** Only what the student chose, in one look. */
@Composable
private fun PlanSummary(subject: String, level: String, aim: String, exam: LocalDate?, minutes: Int, reminder: Boolean) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    listOfNotNull(
        subjectArt(subject) to "$subject, ${level.lowercase()}",
        R.drawable.art_target to aim,
        R.drawable.art_calendar to (exam?.let { "Exam on ${it.pretty()}" } ?: "No exam date yet"),
        R.drawable.art_clock to "$minutes minutes a day",
        if (reminder) R.drawable.art_bell to "Reminder at 7:00 PM" else null,
    ).forEachIndexed { i, (art, text) ->
        Row(Modifier.fillMaxWidth().arrive(250 + i * 130), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(Color.White.copy(alpha = 0.92f), RoundedCornerShape(14.dp)), Alignment.Center) { Art(art, 30.dp) }
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

private class Scene(val title: String, val text: String, val kind: Kind)

private val SCENES = listOf(
    Scene("Your pages become your lessons", "Add photos, files or notes. You get short notes, flashcards and a quiz.", Kind.EXAM),
    Scene("Remember it with flashcards", "Each card comes back shortly before you would forget it.", Kind.CARDS),
    Scene("Find out what you know", "Quizzes explain every answer, and the tutor helps with mistakes.", Kind.QUIZ),
    Scene("Always know the next step", "One road leads you to your exam, a little every day.", Kind.TUTOR),
)
private const val SCENE_MILLIS = 3_600L

/** The first page: four small scenes that act out what the app does. */
@Composable
private fun Showcase(onStart: () -> Unit) {
    var at by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(at) {
        withInfiniteAnimationFrameNanos { } // Automated tests stop endless animations here.
        delay(SCENE_MILLIS)
        at = (at + 1) % SCENES.size
    }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
    ) {
        Text("Learnstead", Modifier.padding(top = 20.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.primary)
        AnimatedContent(
            at, Modifier.weight(1f).widthIn(max = 520.dp),
            transitionSpec = { (scaleIn(arrival(), 0.88f) + fadeIn(tween(200, 60))) togetherWith (slideOutHorizontally(tween(260, easing = EaseInCubic)) { -it } + fadeOut(tween(240))) },
            label = "scene",
        ) { i ->
            val scene = SCENES[i]
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Column(
                    Modifier.fillMaxWidth().slab(scene.kind.bright, scene.kind.bright.darker(), 32.dp, 7.dp).padding(18.dp).heightIn(min = 280.dp).clearAndSetSemantics { },
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    when (i) {
                        0 -> PagesScene()
                        1 -> CardScene()
                        2 -> QuizScene()
                        else -> RoadScene()
                    }
                }
                WordsIn(scene.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(scene.text, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        Row(Modifier.semantics { contentDescription = "Page ${at + 1} of ${SCENES.size}" }, Arrangement.spacedBy(8.dp)) {
            SCENES.indices.forEach { Box(Modifier.size(if (it == at) 26.dp else 9.dp, 9.dp).background(if (it == at) colors.vivid else colors.outlineVariant, CircleShape)) }
        }
        MainButton("Get started", modifier = Modifier.widthIn(max = 520.dp), onClick = onStart)
    }
}

private val Green = Color(0xFF22B573)
private val Paper = Color(0xFFFFFDF8)

@Composable
private fun PagesScene() = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(R.drawable.art_photo, R.drawable.art_pdf, R.drawable.art_text).forEachIndexed { i, art ->
            Box(Modifier.arrive(i * 130).size(72.dp).background(Paper, RoundedCornerShape(20.dp)), Alignment.Center) { Art(art, 46.dp) }
        }
    }
    Pace(Mood.CHEER, 84.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(R.drawable.art_notes to "Notes", R.drawable.art_cards to "Cards", R.drawable.art_quiz to "Quiz").forEachIndexed { i, (art, name) ->
            Column(Modifier.pop(900 + i * 260).size(84.dp).background(Paper, RoundedCornerShape(22.dp)), Arrangement.Center, Alignment.CenterHorizontally) {
                Art(art, 44.dp)
                Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Ink)
            }
        }
    }
}

@Composable
private fun CardScene() {
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1_500); open = true }
    val turn by animateFloatAsState(if (open) 180f else 0f, spring(0.7f, 120f), label = "turn")
    val back = turn > 90f
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(Modifier.widthIn(max = 260.dp).fillMaxWidth().height(160.dp).graphicsLayer { rotationY = turn; cameraDistance = 14 * density }.background(Paper, RoundedCornerShape(26.dp)), Alignment.Center) {
            Column(Modifier.graphicsLayer { if (back) rotationY = 180f }.padding(18.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Text(if (back) "Answer" else "Question", style = MaterialTheme.typography.labelLarge, color = Kind.CARDS.strong)
                Text(if (back) "The mitochondria" else "Which part of a cell releases energy?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink, textAlign = TextAlign.Center)
            }
        }
        Box(Modifier.height(44.dp)) {
            if (open) Text(
                "I knew it", Modifier.pop(500).background(Green, CircleShape).padding(horizontal = 22.dp, vertical = 10.dp),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Ink,
            )
        }
    }
}

@Composable
private fun QuizScene() {
    var picked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1_400); picked = true }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Text("Which gas do plants take in?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
        listOf("Oxygen", "Carbon dioxide", "Nitrogen").forEachIndexed { i, text ->
            val right = picked && i == 1
            Row(
                Modifier.fillMaxWidth().arrive(i * 110).background(if (right) Color(0xFFD9F7E8) else Paper, RoundedCornerShape(18.dp))
                    .border(3.dp, if (right) Green else Color.Transparent, RoundedCornerShape(18.dp)).padding(12.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(34.dp).background(if (right) Green else Color(0xFFEAE7E0), RoundedCornerShape(11.dp)), Alignment.Center) {
                    if (right) Mark(true, Color.White, Modifier.size(26.dp)) else Text("${'A' + i}", fontWeight = FontWeight.Bold, color = Ink)
                }
                Text(text, style = MaterialTheme.typography.titleMedium, color = Ink)
            }
        }
    }
}

@Composable
private fun RoadScene() {
    val run by rememberInfiniteTransition(label = "road").animateFloat(0f, 1f, infiniteRepeatable(tween(3_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "run")
    val lids by blink()
    androidx.compose.foundation.Canvas(Modifier.widthIn(max = 300.dp).fillMaxWidth().height(250.dp)) {
        val stops = listOf(0.14f to 0.86f, 0.82f to 0.62f, 0.2f to 0.36f, 0.78f to 0.13f).map { (x, y) -> androidx.compose.ui.geometry.Offset(x * size.width, y * size.height) }
        val road = androidx.compose.ui.graphics.Path().apply {
            moveTo(stops[0].x, stops[0].y)
            stops.zipWithNext { a, b -> val y = (a.y + b.y) / 2; cubicTo(a.x, y, b.x, y, b.x, b.y) }
        }
        val wide = androidx.compose.ui.graphics.drawscope.Stroke(14.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawPath(road, Paper.copy(alpha = 0.55f), style = wide)
        val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(road, false) }
        val done = androidx.compose.ui.graphics.Path().also { measure.getSegment(0f, measure.length * run, it) }
        drawPath(done, Green, style = wide)
        stops.forEachIndexed { i, at ->
            val reached = run >= i / 3f - 0.02f
            drawCircle(if (reached) Green.darker() else Paper.darker(0.14f), 23.dp.toPx(), at + androidx.compose.ui.geometry.Offset(0f, 5.dp.toPx()))
            drawCircle(if (reached) Green else Paper, 23.dp.toPx(), at)
        }
        val step = kotlin.math.sin(run * measure.length / 9.dp.toPx())
        drawPace(measure.getPosition(measure.length * run) - androidx.compose.ui.geometry.Offset(0f, 26.dp.toPx()), 21.dp.toPx(), if (run > 0.97f) Mood.CHEER else Mood.CALM, lids, step, kotlin.math.abs(step) * 0.15f)
    }
}

@Composable
fun MinutesPicker(selected: Int, onSelect: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    DAILY_MINUTES.forEach { m -> FilterChip(m == selected, { onSelect(m) }, { Text("$m") }) }
}
