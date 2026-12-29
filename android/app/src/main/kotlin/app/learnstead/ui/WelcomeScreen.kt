package app.learnstead.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.R
import app.learnstead.core.StudyRules
import app.learnstead.data.Profile
import app.learnstead.reminders.Reminders
import java.time.LocalDate

val DAILY_MINUTES = listOf(10, 15, 20, 25, 40)

/** The welcome: three pictures of what the app does, then one question at a time. Only the age and the subject are needed. */
private enum class Welcome { TODAY, MATERIAL, READY, AGE, SUBJECT, SKILL, EXAM, REMINDER, BEGIN }

@Composable
fun WelcomeScreen(model: StudyViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var at by rememberSaveable { mutableStateOf(Welcome.TODAY) }
    var forward by rememberSaveable { mutableStateOf(true) }
    var subject by rememberSaveable { mutableStateOf("") }
    var examDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(20) }
    var learner by rememberSaveable(stateSaver = LearnerSaver) { mutableStateOf(FirstLearner) }
    var age by rememberSaveable { mutableStateOf("") }
    var reminder by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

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
        if (problem == null) go(Welcome.entries[at.ordinal + 1]) else error = problem
    }

    fun remind(on: Boolean) {
        reminder = on
        go(Welcome.BEGIN)
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { remind(it) }

    fun begin(first: FirstMaterial) = model.start(
        Profile(age = age.toInt(), subjectId = "", reminderOn = reminder, reminderHour = 19, reminderMinute = 0),
        model.newSubject(subject, examDate, minutes, learner),
        first,
    )

    BackHandler(at != Welcome.TODAY) { go(Welcome.entries[at.ordinal - 1]) }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 20.dp)) {
        val first = Welcome.AGE.ordinal
        if (at >= Welcome.AGE) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
                IconButton({ go(Welcome.entries[at.ordinal - 1]) }) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
                Box(Modifier.weight(1f).padding(bottom = 18.dp)) {
                    RunBar((at.ordinal - first + 1f) / (Welcome.entries.size - first), Kind.CARDS.bright)
                }
            }
        }
        AnimatedContent(
            at,
            Modifier.weight(1f),
            transitionSpec = {
                val side = if (forward) 1 else -1
                (slideInHorizontally(tween(320)) { side * it / 3 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(240)) { -side * it / 3 } + fadeOut(tween(160)))
            },
            label = "welcome",
        ) { step ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                Arrangement.spacedBy(16.dp, if (step < Welcome.AGE) Alignment.CenterVertically else Alignment.Top),
            ) {
                when (step) {
                    Welcome.TODAY -> Intro("Know what to study today", "Learnstead gives you a small plan for every day, up to your exam.") {
                        RunningTrack { Text("Learnstead", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                    }
                    Welcome.MATERIAL -> Intro("Your pages become your lessons", "Add a PDF, a photo or your notes. You get short notes, flashcards and quizzes from them.") {
                        MakingScene(Kind.CARDS)
                    }
                    Welcome.READY -> Intro("See how ready you are", "Quizzes, practice exams and a tutor show what still needs work. Badges show how far you've come.") {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Ring(85, Kind.CARDS.bright, 132.dp, track = LocalContentColor.current.copy(alpha = 0.18f))
                            Pace(Mood.CHEER, 92.dp)
                        }
                    }
                    Welcome.AGE -> {
                        PaceSays("Hi, I'm Pace! I run with you to your exam. First, how old are you?", Mood.CHEER)
                        OutlinedTextField(
                            age,
                            { new -> age = new.filter(Char::isDigit).take(3) },
                            Modifier.fillMaxWidth(),
                            label = { Text("Your age") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { next() }),
                        )
                        Hint("Your age stays on this phone. The app is for people aged ${StudyRules.MIN_AGE} and older.")
                    }
                    Welcome.SUBJECT -> {
                        PaceSays("What do you want to study first? You can add more subjects later.")
                        OutlinedTextField(
                            subject, { subject = it }, Modifier.fillMaxWidth(), label = { Text("Subject") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { next() }),
                        )
                        LevelChoice(learner) { learner = it }
                        Hint("Your material is written for this level.")
                        model.account?.let { BringBackPanel(it.collectAsStateWithLifecycle().value) { activity?.let { model.signIn(it, age.toInt()) } } }
                    }
                    Welcome.SKILL -> {
                        PaceSays("How well do you know it already? A good guess is enough, your first quiz will correct it.")
                        SkillChoice(learner) { learner = it }
                        AimChoice(learner) { learner = it }
                    }
                    Welcome.EXAM -> {
                        PaceSays("When is your exam? I spread your topics over the days until then.")
                        PanelTitle("Exam date")
                        SecondButton(examDate?.pretty() ?: "Choose exam date") { pickDate = true }
                        if (examDate != null) {
                            FilterChip(false, { examDate = null }, { Text("Remove date") })
                        } else {
                            Hint("No exam? Go on without a date.")
                        }
                        PanelTitle("Minutes a day")
                        MinutesPicker(minutes) { minutes = it }
                    }
                    Welcome.REMINDER -> {
                        PaceSays("A little every day beats a long night. Shall I remind you at 7:00 PM?")
                        Panel { PanelHead("One reminder a day", "It tells you what is due today. You can change the time or turn it off in Settings.", Kind.STREAK, R.drawable.ic_notification) }
                    }
                    Welcome.BEGIN -> Celebration(confetti = true) {
                        Pace(Mood.CHEER, 132.dp)
                        Text("You're all set for ${subject.trim()}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text("Study from your own pages, or let the AI write the lessons for you.", textAlign = TextAlign.Center)
                    }
                }
                error?.let { ErrorText(it) }
            }
        }
        Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
            when (at) {
                Welcome.TODAY, Welcome.MATERIAL, Welcome.READY -> {
                    Dots(at.ordinal, first)
                    MainButton(if (at == Welcome.READY) "Get started" else "Next", onClick = ::next)
                    if (at != Welcome.READY) SecondButton("Skip") { go(Welcome.AGE) }
                }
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
                else -> MainButton("Next", onClick = ::next)
            }
        }
    }

    if (pickDate) ExamDateDialog(examDate, model.today, { examDate = it }) { pickDate = false }
}

@Composable
private fun Intro(title: String, text: String, picture: @Composable ColumnScope.() -> Unit) = Hero {
    picture()
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(text, textAlign = TextAlign.Center)
}

@Composable
private fun Dots(at: Int, count: Int) = Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { contentDescription = "Page ${at + 1} of $count" },
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
) {
    repeat(count) {
        Box(Modifier.size(if (it == at) 24.dp else 8.dp, 8.dp).background(if (it == at) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
    }
}

@Composable
fun MinutesPicker(selected: Int, onSelect: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    DAILY_MINUTES.forEach { m -> FilterChip(m == selected, { onSelect(m) }, { Text("$m") }) }
}
