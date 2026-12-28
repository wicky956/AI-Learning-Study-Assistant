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
import app.exampace.data.FullExam
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

private const val DAYS_SHOWN = 14
private const val EXAMS_SHOWN = 5

@Composable
fun PlanScreen(
    state: StudyState,
    onDate: (LocalDate?) -> Unit,
    onMinutes: (Int) -> Unit,
    onNewExam: () -> Unit,
    onOpenExam: (FullExam) -> Unit,
    onUpgrade: () -> Unit,
) = TabPage("Plan") {
    val goal = state.subject
    var pick by rememberSaveable { mutableStateOf(false) }
    var allDays by rememberSaveable { mutableStateOf(false) }

    Panel {
        PanelTitle(goal.name)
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
        if (state.quizResults.isEmpty() && state.readiness.cards == 0) {
            Hint("No results yet. The score uses remembered cards (50%), quiz results (30%) and covered topics (20%).")
        }
        Score("Remembered cards", state.readiness.cards)
        Score("Recent quizzes", state.readiness.quizzes)
        Score("Topics covered", state.readiness.topics)
        if (goal.examDate != null) {
            when {
                !state.isPro -> TextButton(onUpgrade) { Text("See your expected readiness on exam day (Pro)") }
                state.predictedReadiness != null ->
                    Text("About ${state.predictedReadiness}% on exam day if you keep this pace", fontWeight = FontWeight.SemiBold)
                else -> Hint("Study on 3 different days to see your expected readiness on exam day.")
            }
        }
    }

    Panel {
        PanelTitle("Practice exams")
        val (finished, open) = state.exams.partition { it.exam.finishedAt != null }
        open.forEach { exam ->
            val minutes = (exam.exam.secondsLeft + 59) / 60
            MainButton("Continue your exam (${count(minutes, "minute")} left)") { onOpenExam(exam) }
        }
        finished.take(EXAMS_SHOWN).forEach { exam ->
            TextButton({ onOpenExam(exam) }) {
                val day = exam.exam.createdAt.atZone(ZoneId.systemDefault()).toLocalDate().pretty()
                Text("$day: ${exam.questions.count { it.right }} of ${exam.questions.size} correct")
            }
        }
        if (open.isEmpty()) {
            Hint(
                when {
                    state.examsLeft > 0 && state.isPro -> "${count(state.examsLeft, "exam")} left this month"
                    state.examsLeft > 0 -> "Your first practice exam is free."
                    state.isPro -> "You have used this month's exams. New ones come on the 1st."
                    else -> "You have used your free practice exam."
                },
            )
            SecondButton("New practice exam", enabled = state.examsLeft > 0 || !state.isPro, onClick = onNewExam)
        }
    }

    if (state.sets.isNotEmpty()) {
        Panel {
            PanelTitle("Topics")
            state.sets.sortedBy { state.mastery.getValue(it.set.id) }.forEach { full ->
                val quiz = state.accuracy(full.set.id)?.let { "Quizzes ${(it * 100).roundToInt()}%" } ?: "No quiz yet"
                Column {
                    Score(full.set.title, (state.mastery.getValue(full.set.id) * 100).roundToInt())
                    Hint(quiz + (if (full.set.covered) ". Covered." else ". Not covered yet.") + if (full == state.weakestSet) " Needs the most work." else "")
                }
            }
        }
        Panel {
            PanelTitle(if (state.isPro) "Your personal plan" else "Your days")
            if (state.isPro) Hint("Weak topics come first and get more time.")
            else TextButton(onUpgrade) { Text("Get a plan built on your weak topics (Pro)") }
            val titles = state.sets.associate { it.set.id to it.set.title }
            val days = state.plan.days
            (if (allDays) days else days.take(DAYS_SHOWN)).forEach { day ->
                Column {
                    Text(if (day.date == state.today) "Today" else day.date.pretty(), fontWeight = FontWeight.SemiBold)
                    Hint(
                        when (day.phase) {
                            DayPhase.EXAM -> "Exam day"
                            DayPhase.REVIEW -> "Review: " + day.topicIds.mapNotNull { titles[it] }.joinToString().ifEmpty { "cards and quizzes" }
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
fun Score(label: String, percent: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Text("$percent%")
    }
    LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth())
}
