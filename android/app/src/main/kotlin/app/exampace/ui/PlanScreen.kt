package app.exampace.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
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
import app.exampace.core.DayPhase
import java.time.LocalDate
import kotlin.math.roundToInt

private const val DAYS_SHOWN = 14

@Composable
fun PlanScreen(state: StudyState, onDate: (LocalDate?) -> Unit, onMinutes: (Int) -> Unit) = TabPage("Plan") {
    val goal = state.profile.goal
    var pick by rememberSaveable { mutableStateOf(false) }
    var allDays by rememberSaveable { mutableStateOf(false) }

    Panel {
        PanelTitle(goal.subject)
        Hint(goal.examDate?.let { "Exam on ${it.pretty()}" } ?: "Studying without an exam date")
        Row {
            TextButton({ pick = true }) { Text(if (goal.examDate == null) "Add exam date" else "Change date") }
            if (goal.examDate != null) TextButton({ onDate(null) }) { Text("Remove date") }
        }
        Hint("Minutes a day: ${goal.dailyMinutes}")
        MinutesPicker(goal.dailyMinutes, onMinutes)
    }

    Panel {
        PanelTitle("Readiness: ${state.readiness.overall}%")
        if (state.data.quizResults.isEmpty() && state.readiness.cards == 0) {
            Hint("No results yet. The score uses remembered cards (50%), quiz results (30%) and covered topics (20%).")
        }
        Score("Remembered cards", state.readiness.cards)
        Score("Recent quizzes", state.readiness.quizzes)
        Score("Topics covered", state.readiness.topics)
    }

    if (state.sets.isNotEmpty()) {
        Panel {
            PanelTitle("Topics")
            state.sets.forEach { full ->
                val quiz = state.accuracy(full.set.id)?.let { "Quizzes ${(it * 100).roundToInt()}%" } ?: "No quiz yet"
                Column {
                    Text(full.set.title, fontWeight = FontWeight.SemiBold)
                    Hint(quiz + if (full.set.covered) ". Covered." else ". Not covered yet.")
                }
            }
        }
        Panel {
            PanelTitle("Your days")
            val titles = state.sets.associate { it.set.id to it.set.title }
            val days = state.plan.days
            (if (allDays) days else days.take(DAYS_SHOWN)).forEach { day ->
                Column {
                    Text(if (day.date == state.today) "Today" else day.date.pretty(), fontWeight = FontWeight.SemiBold)
                    Hint(
                        when (day.phase) {
                            DayPhase.EXAM -> "Exam day"
                            DayPhase.REVIEW -> "Review cards and quizzes"
                            DayPhase.LEARN -> day.topicIds.mapNotNull { titles[it] }.joinToString().ifEmpty { "Review cards and quizzes" }
                        },
                    )
                }
            }
            if (!allDays && days.size > DAYS_SHOWN) TextButton({ allDays = true }) { Text("Show all ${days.size} days") }
        }
    }

    if (state.data.examResults.isNotEmpty()) {
        Panel {
            PanelTitle("Past exams")
            state.data.examResults.forEach { Hint("${it.subject}, ${it.examDate.pretty()}: ${it.result} (readiness was ${it.readiness}%)") }
        }
    }
    if (pick) ExamDateDialog(goal.examDate, state.today, { onDate(it) }) { pick = false }
}

@Composable
private fun Score(label: String, percent: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Text("$percent%")
    }
    LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth())
}
