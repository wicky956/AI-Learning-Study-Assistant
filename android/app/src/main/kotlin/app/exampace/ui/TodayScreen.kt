package app.exampace.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.exampace.ads.Ads
import app.exampace.core.StudyRules
import java.time.LocalDate

@Composable
fun TodayScreen(
    state: StudyState,
    onCards: () -> Unit,
    onQuiz: () -> Unit,
    onAdd: () -> Unit,
    onSample: () -> Unit,
    onChangeMinutes: (Int) -> Unit,
    onRecordExam: (result: String, next: LocalDate?) -> Unit,
    onSubjects: () -> Unit,
    onRewards: () -> Unit,
    onPracticeExam: () -> Unit,
    ads: Ads?,
) = TabPage("Today") {
    val goal = state.subject
    val left = state.daysLeft
    Hint(
        when {
            left == null -> goal.name
            left > 1 -> "${goal.name} exam in $left days"
            left == 1L -> "${goal.name} exam tomorrow"
            left == 0L -> "${goal.name} exam today"
            else -> "${goal.name} exam was on ${goal.examDate?.pretty()}"
        },
    )
    TextButton(onSubjects) { Text(if (state.data.subjects.size > 1) "Change subject" else "Subjects") }

    if (left != null && left <= 0) ExamPanel(state, onRecordExam)

    if (state.sets.isEmpty()) {
        Panel {
            PanelTitle("Add your first material")
            Hint("Use a PDF, a photo of a page or your own notes.")
            MainButton("Add material", onClick = onAdd)
            SecondButton("Try a sample chapter", onClick = onSample)
        }
        return@TabPage
    }

    val day = state.day
    if (day?.finished == true) {
        Panel {
            PanelTitle("Today's plan is done")
            Hint("Your streak is ${count(state.streak, "day")}. Come back tomorrow for the next step.")
        }
    }

    Panel {
        PanelTitle("1. Flashcards")
        val due = state.dueCards.size
        if (due > 0) {
            Hint(
                "${count(due, "card")} due" +
                    if (due == StudyRules.MAX_SESSION_CARDS) ". A session never has more than ${StudyRules.MAX_SESSION_CARDS}." else ".",
            )
            MainButton("Review cards", onClick = onCards)
        } else {
            Hint("Nothing is due now.")
        }
    }

    state.quizSet?.let { set ->
        Panel {
            PanelTitle("2. Short quiz")
            Hint(set.set.title + if (set == state.weakestSet) ". This is your weakest topic." else "")
            val done = (day?.quizzesFinished ?: 0) > 0
            if (done || state.dueCards.isNotEmpty()) {
                SecondButton(if (done) "Take another quiz" else "Start quiz", onClick = onQuiz)
            } else {
                MainButton("Start quiz", onClick = onQuiz)
            }
        }
    }

    if (left != null && left in 1..14) {
        Panel {
            PanelTitle("Test yourself before the exam")
            Hint("A practice exam shows what still needs work.")
            SecondButton("Practice exam", onClick = onPracticeExam)
        }
    }
    ads?.Panel()

    if (state.plan.extraMinutesNeededPerDay > 0) {
        val needed = goal.dailyMinutes + state.plan.extraMinutesNeededPerDay
        Panel {
            PanelTitle("Your topics need more time")
            Hint("To cover everything before the exam, you need about $needed minutes a day. Your limit is ${goal.dailyMinutes}.")
            SecondButton("Change to $needed minutes") { onChangeMinutes(needed) }
        }
    }

    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                PanelTitle("Readiness")
                Hint("Streak: ${count(state.streak, "day")}. Level ${StudyRules.level(state.profile.points)}.")
            }
            Text("${state.readiness.overall}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator({ state.readiness.overall / 100f }, Modifier.fillMaxWidth())
        TextButton(onRewards) { Text("See rewards") }
    }
    SecondButton("Add material", onClick = onAdd)
}

@Composable
private fun ExamPanel(state: StudyState, onRecordExam: (String, LocalDate?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Panel {
        PanelTitle(if (state.daysLeft == 0L) "Good luck today!" else "How did the exam go?")
        Hint("After the exam, save your result and set the next date.")
        MainButton("Record result") { open = true }
    }
    if (!open) return
    var result by rememberSaveable { mutableStateOf("") }
    var next by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var pick by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Exam result") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(result, { result = it }, label = { Text("Score or grade") }, singleLine = true)
                SecondButton(next?.let { "Next exam: ${it.pretty()}" } ?: "Add next exam date") { pick = true }
            }
        },
        confirmButton = {
            TextButton(enabled = result.isNotBlank(), onClick = { onRecordExam(result.trim(), next); open = false }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
    )
    if (pick) ExamDateDialog(next, state.today, { next = it }) { pick = false }
}
