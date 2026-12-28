package app.learnstead.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.core.StudyRules
import app.learnstead.data.Profile
import app.learnstead.reminders.Reminders
import java.time.LocalDate

val DAILY_MINUTES = listOf(10, 15, 20, 25, 40)

@Composable
fun WelcomeScreen(model: StudyViewModel) {
    val today = model.today
    val context = LocalContext.current
    var subject by rememberSaveable { mutableStateOf("") }
    var examDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(20) }
    var learner by rememberSaveable(stateSaver = LearnerSaver) { mutableStateOf(FirstLearner) }
    var age by rememberSaveable { mutableStateOf("") }
    var reminder by rememberSaveable { mutableStateOf(true) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var wantsSample by rememberSaveable { mutableStateOf(false) }

    fun finish(reminderAllowed: Boolean) = model.start(
        Profile(
            age = age.toInt(),
            subjectId = "",
            reminderOn = reminderAllowed,
            reminderHour = 19,
            reminderMinute = 0,
        ),
        model.newSubject(subject, examDate, minutes, learner),
        wantsSample,
    )

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish(it) }

    fun submit(sample: Boolean) {
        val years = age.toIntOrNull()
        error = when {
            subject.isBlank() -> "Enter the subject you're studying."
            years == null || years !in 1..120 -> "Enter your age."
            !StudyRules.isOldEnough(years) -> "Learnstead is for people aged ${StudyRules.MIN_AGE} and older."
            else -> null
        }
        if (error != null) return
        wantsSample = sample
        if (reminder && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(context)) {
            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            finish(reminder)
        }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Hero {
            RunningTrack {
                Text("Learnstead", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            Text("Know what to study today", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Add your notes and get a daily plan of flashcards and quizzes up to your exam.", textAlign = TextAlign.Center)
        }

        OutlinedTextField(
            subject, { subject = it }, Modifier.fillMaxWidth(), label = { Text("Subject") }, singleLine = true,
        )

        LearnerForm(learner, "A good guess is enough. Your first quiz will correct it.") { learner = it }

        PanelTitle("Exam date")
        SecondButton(examDate?.pretty() ?: "Choose exam date") { pickDate = true }
        if (examDate != null) {
            FilterChip(false, { examDate = null }, { Text("Remove date") })
        } else {
            Hint("No exam? Leave this empty and study without a date.")
        }

        PanelTitle("Minutes a day")
        MinutesPicker(minutes) { minutes = it }

        OutlinedTextField(
            age,
            { new -> age = new.filter(Char::isDigit).take(3) },
            Modifier.fillMaxWidth(),
            label = { Text("Your age") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Remind me every day at 7:00 PM", Modifier.weight(1f))
            Switch(reminder, { reminder = it })
        }

        error?.let { ErrorText(it) }
        MainButton("Start") { submit(sample = false) }
        SecondButton("Try with a sample chapter") { submit(sample = true) }
    }

    if (pickDate) ExamDateDialog(examDate, today, { examDate = it }) { pickDate = false }
}

@Composable
fun MinutesPicker(selected: Int, onSelect: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    DAILY_MINUTES.forEach { m -> FilterChip(m == selected, { onSelect(m) }, { Text("$m") }) }
}
