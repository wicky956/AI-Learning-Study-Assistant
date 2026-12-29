package app.learnstead.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.ads.Ads
import app.learnstead.core.StudyRules
import app.learnstead.data.MistakeTopic
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import kotlin.math.roundToInt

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
    onStep: (FirstStep) -> Unit,
    onPlan: () -> Unit,
    onMistakes: (MistakeTopic) -> Unit,
    onPath: () -> Unit,
    /** Null when the student is signed in already, or cannot sign in. */
    onSave: (() -> Unit)?,
    ads: Ads?,
) = TabPage(
    "Today",
    action = {
        TextButton(onSubjects) { Text(if (state.data.subjects.size > 1) "Change subject" else "Subjects") }
    },
) {
    val goal = state.subject
    val left = state.daysLeft
    Hero {
        Text(
            when {
                left == null -> goal.name
                left > 1 -> "${goal.name} exam in $left days"
                left == 1L -> "${goal.name} exam tomorrow"
                left == 0L -> "${goal.name} exam today"
                else -> "${goal.name} exam was on ${goal.examDate?.pretty()}"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        val ready by grow(state.readiness.overall / 100f, wait = 350)
        Track({ ready }) {
            Text("${(ready * 100).roundToInt()}%", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
            Text(if (goal.examDate == null) "ready" else "ready for the exam", style = MaterialTheme.typography.labelLarge)
        }
    }

    if (left != null && left <= 0) ExamPanel(state, onRecordExam)

    val guided = Guide.STEPS_CLOSED !in state.seen
    if (guided) FirstSteps(state, onStep, onSample, onPath)
    if (state.sets.isEmpty() && guided) return@TabPage
    if (state.sets.isEmpty()) {
        Panel {
            PanelHead("Add your first material", "Use a PDF, a photo of a page or your own notes.", Kind.CARDS, R.drawable.ic_pdf)
            MainButton("Add material", shine = true, onClick = onAdd)
            SecondButton("Let the AI write it", onClick = onPath)
            SecondButton("Try a sample chapter", onClick = onSample)
        }
        return@TabPage
    }

    val day = state.day
    if (day?.finished == true) {
        Panel {
            PanelHead(
                "Today's plan is done",
                "Your streak is ${count(state.streak, "day")}. Come back tomorrow for the next step.",
                Kind.TUTOR,
                done = true,
            )
            PaceSays("Well done. Rest helps you remember, so I'm taking a nap.", Mood.SLEEP)
        }
    }

    if (!guided) TodayTip(state, onPlan, onRewards, onPracticeExam, onPath, onSave)

    Panel {
        val due = state.dueCards.size
        PanelHead(
            "1. Flashcards",
            when (due) {
                0 -> "Nothing is due now."
                StudyRules.MAX_SESSION_CARDS -> "${count(due, "card")} due. A session never has more than $due."
                else -> "${count(due, "card")} due."
            },
            Kind.CARDS,
            done = due == 0 && (day?.cardsReviewed ?: 0) > 0,
        )
        if (day != null && day.cardTarget > 0) Bar(day.cardsReviewed.toFloat() / day.cardTarget, Kind.CARDS.bright)
        if (due > 0) MainButton("Review cards", shine = true, onClick = onCards)
    }

    state.quizSet?.let { set ->
        Panel {
            val done = (day?.quizzesFinished ?: 0) > 0
            PanelHead("2. Short quiz", set.set.title + if (set == state.weakestSet) ". This is your weakest topic." else "", Kind.QUIZ, done = done)
            if (done || state.dueCards.isNotEmpty()) {
                SecondButton(if (done) "Take another quiz" else "Start quiz", onClick = onQuiz)
            } else {
                MainButton("Start quiz", shine = true, onClick = onQuiz)
            }
        }
    }

    if (state.path.isNotEmpty()) {
        Panel {
            val next = state.nextTopic
            PanelHead(
                "AI Study Path",
                pathProgress(state) + if (next != null && state.canStartTopic) " Next: ${next.title}." else "",
                Kind.TUTOR, R.drawable.ic_spark, done = next == null && state.topicsDone == state.path.size,
            )
            SecondButton("Open my path", onClick = onPath)
        }
    }

    state.mistakes.firstOrNull()?.takeIf { !guided }?.let { topic ->
        Panel {
            PanelHead("Fix your mistakes", missedText(topic), Kind.TUTOR, R.drawable.ic_target)
            SecondButton("Open with the tutor") { onMistakes(topic) }
        }
    }

    if (left != null && left in 1..14) {
        Panel {
            PanelHead("Test yourself before the exam", "A practice exam shows what still needs work.", Kind.EXAM)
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
        PanelHead("Streak: ${count(state.streak, "day")}. Level ${StudyRules.level(state.profile.points)}.", null, Kind.STREAK)
        Week(state)
        TextButton(onRewards) { Text("See rewards") }
    }
    SecondButton("Add material", onClick = onAdd)
}

/** The last seven days, with a flame for each finished plan. */
@Composable
private fun Week(state: StudyState) {
    val finished = state.data.streakDays
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        (6L downTo 0L).map { state.today.minusDays(it) }.forEachIndexed { i, date ->
            val done = date in finished
            val name = date.dayOfWeek.getDisplayName(DayStyle.SHORT, locale)
            Column(
                Modifier.clearAndSetSemantics { contentDescription = "$name: ${if (done) "plan finished" else "not finished"}" },
                Arrangement.spacedBy(4.dp),
                Alignment.CenterHorizontally,
            ) {
                IconTile(
                    R.drawable.ic_streak,
                    if (done) Kind.STREAK.bright else MaterialTheme.colorScheme.surfaceVariant,
                    if (done) Modifier.pop(250 + i * 90) else Modifier,
                    size = 34.dp,
                    tint = if (done) Color(0xFF14213D) else MaterialTheme.colorScheme.outline,
                )
                Text(
                    name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (date == state.today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (date == state.today) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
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
