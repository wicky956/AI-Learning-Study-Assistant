package app.learnstead.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.data.ExamQuestion
import app.learnstead.data.FullExam
import app.learnstead.data.FullSet
import app.learnstead.data.MistakeTopic
import app.learnstead.data.Outcome
import app.learnstead.data.StudyException
import app.learnstead.data.StudyRepository
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExamState(
    val examId: String? = null,
    val creating: Boolean = false,
    val error: String? = null,
    /** Counts down while the exam is on the screen. */
    val secondsLeft: Int = 0,
    val outcome: Outcome = Outcome(),
)

/** The practice exam that is open. Answers are saved at once, so an exam survives a closed app. */
class ExamSession(private val repository: StudyRepository, private val scope: CoroutineScope) {
    val state = MutableStateFlow(ExamState())

    fun reset() {
        if (!state.value.creating) state.value = ExamState()
    }

    fun open(exam: FullExam) {
        state.value = ExamState(exam.exam.id, secondsLeft = exam.exam.secondsLeft)
    }

    fun create() {
        if (state.value.creating) return
        state.value = ExamState(creating = true)
        scope.launch {
            state.value = try {
                ExamState(repository.createExam())
            } catch (e: StudyException) {
                ExamState(error = e.message)
            }
        }
    }

    /** Runs the clock until the time is over. Cancelling it pauses the exam. */
    suspend fun run(exam: FullExam) {
        state.update { it.copy(secondsLeft = exam.exam.secondsLeft) }
        while (state.value.secondsLeft > 0) {
            delay(1_000)
            state.update { it.copy(secondsLeft = it.secondsLeft - 1) }
        }
        finish()
    }

    fun pause() = saveTime()

    fun answer(question: ExamQuestion, choice: Int) {
        scope.launch { repository.answerExam(question.id, choice) }
        saveTime()
    }

    fun finish() {
        val id = state.value.examId ?: return
        scope.launch {
            val outcome = repository.finishExam(id)
            state.update { if (it.examId == id && outcome != Outcome()) it.copy(outcome = outcome) else it }
        }
    }

    fun report(question: ExamQuestion) = scope.launch { repository.reportExamQuestion(question) }

    private fun saveTime() {
        val current = state.value
        val id = current.examId ?: return
        scope.launch { repository.saveExamTime(id, current.secondsLeft) }
    }
}

@Composable
fun ExamScreen(state: StudyState, session: ExamSession, onRecord: () -> Unit, onMistakes: (MistakeTopic) -> Unit, onBack: () -> Unit) = SubPage("Practice exam", onBack) {
    val current by session.state.collectAsStateWithLifecycle()
    val exam = state.exams.firstOrNull { it.exam.id == current.examId }
    when {
        current.creating -> {
            Panel {
                PanelHead("Making your practice exam", null, Kind.EXAM)
                MakingScene(Kind.EXAM)
                Hint("It covers all your ${state.subject.name} material. This can take a minute.")
            }
            Waiting("Each question comes from your own pages.", "There are no hints until the end, just like in the real exam.", "You can pause and come back whenever you want.")
        }
        exam == null && current.examId == null -> {
            Panel {
                PanelHead("Check if you're ready", null, Kind.EXAM)
                Hint("Up to 40 new questions from all your ${state.subject.name} material, with a timer and no hints. You can pause and come back.")
            }
            current.error?.let { ErrorText(it) }
            MainButton("Make practice exam", shine = true) { session.create() }
        }
        exam == null -> Unit // It was just saved and shows up in a moment.
        exam.exam.finishedAt == null -> RunningExam(exam, current.secondsLeft, session, onBack)
        else -> {
            val asked = exam.questions.map { it.id }.toSet()
            val topic = state.mistakes.firstOrNull { topic -> topic.questions.any { it.id in asked } }
            ExamResultView(exam, state.sets, session, current.outcome, onRecord, topic?.let { { onMistakes(it) } })
        }
    }
}

@Composable
private fun RunningExam(exam: FullExam, secondsLeft: Int, session: ExamSession, onBack: () -> Unit) {
    var index by rememberSaveable(exam.exam.id) {
        mutableIntStateOf(exam.questions.indexOfFirst { it.answer == null }.coerceAtLeast(0))
    }
    var submit by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(exam.exam.id) { session.run(exam) }
    DisposableEffect(exam.exam.id) { onDispose { session.pause() } }

    val questions = exam.questions
    val question = questions[index.coerceIn(questions.indices)]
    val open = questions.count { it.answer == null }
    Row(Modifier.fillMaxWidth()) {
        Text("Question ${index + 1} of ${questions.size}", Modifier.weight(1f))
        Text("%d:%02d left".format(secondsLeft / 60, secondsLeft % 60), fontWeight = FontWeight.SemiBold)
    }
    RunBar((questions.size - open).toFloat() / questions.size, Kind.EXAM.bright)
    Text(question.question, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    question.choices.forEachIndexed { i, choice ->
        Choice(i, choice, if (question.answer == i) ChoiceLook.SELECTED else ChoiceLook.OPEN) { session.answer(question, i) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val size = Modifier.weight(1f).heightIn(min = 52.dp)
        OutlinedButton({ index-- }, size, enabled = index > 0) { Text("Back") }
        OutlinedButton({ index++ }, size, enabled = index < questions.lastIndex) { Text("Next") }
    }
    MainButton("Submit exam") { submit = true }
    TextButton(onBack) { Text("Pause and continue later") }
    if (submit) {
        ConfirmDialog(
            "Submit your exam?",
            if (open == 0) "You answered every question." else "${count(open, "question")} without an answer will count as wrong.",
            "Submit",
            session::finish,
        ) { submit = false }
    }
}

@Composable
private fun ExamResultView(
    exam: FullExam,
    sets: List<FullSet>,
    session: ExamSession,
    outcome: Outcome,
    onRecord: () -> Unit,
    /** Opens the tutor with the missed questions. Null when there are none to fix. */
    onMistakes: (() -> Unit)?,
) {
    val questions = exam.questions
    val correct = questions.count { it.right }
    var onlyWrong by rememberSaveable { mutableStateOf(true) }
    val percent = if (questions.isEmpty()) 0 else (correct * 100.0 / questions.size).roundToInt()
    ResultHero(
        "$correct of ${questions.size} correct",
        "The questions you missed are below, with the right answers.",
        percent,
        points = StudyRepository.POINTS_PER_EXAM + correct * StudyRepository.POINTS_PER_CORRECT_ANSWER,
        celebrate = percent >= CELEBRATE_FROM,
    )
    OutcomeNews(outcome, onRecord)
    if (onMistakes != null) MainButton("Explain my mistakes", onClick = onMistakes)
    val byTopic = questions.groupBy { it.setId }.mapNotNull { (id, list) -> sets.firstOrNull { it.set.id == id }?.let { it.set.title to list } }
    if (byTopic.size > 1) {
        Panel {
            PanelTitle("By topic")
            byTopic.sortedBy { (_, list) -> list.count { it.right }.toDouble() / list.size }.forEach { (title, list) ->
                Score(title, (list.count { it.right } * 100.0 / list.size).roundToInt())
            }
        }
    }
    PanelTitle(if (onlyWrong) "Questions to review" else "All questions")
    val shown = if (onlyWrong) questions.filterNot { it.right } else questions
    if (shown.isEmpty()) Hint("You got everything right.")
    shown.forEach { question ->
        Panel {
            Text(question.question, fontWeight = FontWeight.SemiBold)
            Hint("Right answer: ${question.choices[question.correctIndex]}")
            if (!question.right) Hint(question.answer?.let { "Your answer: ${question.choices[it]}" } ?: "You didn't answer this one.")
            Text(question.explanation)
            Row {
                SourceButton(sets.firstOrNull { it.set.id == question.setId }, question.sourcePage, question.supportingQuote)
                TextButton({ session.report(question) }) { Text("Report") }
            }
        }
    }
    SecondButton(if (onlyWrong) "Show all questions" else "Show only mistakes") { onlyWrong = !onlyWrong }
}
