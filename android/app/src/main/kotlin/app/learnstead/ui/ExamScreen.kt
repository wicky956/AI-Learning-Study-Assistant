package app.learnstead.ui

import app.learnstead.R
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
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
fun ExamScreen(state: StudyState, session: ExamSession, onRecord: () -> Unit, onMistakes: (MistakeTopic) -> Unit, onBack: () -> Unit) {
    val current by session.state.collectAsStateWithLifecycle()
    val exam = state.exams.firstOrNull { it.exam.id == current.examId }
    val running = exam?.takeIf { it.exam.finishedAt == null }
    var index by rememberSaveable(running?.exam?.id) { mutableIntStateOf(running?.questions?.indexOfFirst { it.answer == null }?.coerceAtLeast(0) ?: 0) }
    var submit by rememberSaveable { mutableStateOf(false) }
    SubPage(
    "Practice exam", onBack,
    actions = { if (running != null) Clock(current.secondsLeft) },
    bottom = running?.let { { ExamButtons(index, it.questions.size, { index = it }) { submit = true } } },
) {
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
        exam.exam.finishedAt == null -> RunningExam(exam, index.coerceIn(exam.questions.indices), { index = it }, submit, { submit = it }, session, onBack)
        else -> {
            val asked = exam.questions.map { it.id }.toSet()
            val topic = state.mistakes.firstOrNull { topic -> topic.questions.any { it.id in asked } }
            ExamResultView(exam, state.sets, session, current.outcome, onRecord, topic?.let { { onMistakes(it) } })
        }
    }
    }
}

@Composable
private fun Clock(secondsLeft: Int) = Row(
    Modifier.padding(end = 16.dp).background(Kind.EXAM.wash, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Art(R.drawable.art_clock, 20.dp)
    Text("%d:%02d".format(secondsLeft / 60, secondsLeft % 60), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
}

/** Forward and back stay in the same place. The last question leads to the end. */
@Composable
private fun ExamButtons(index: Int, count: Int, onGo: (Int) -> Unit, onSubmit: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
        SecondButton("Back", index > 0, Modifier.weight(1f)) { onGo(index - 1) }
        if (index < count - 1) MainButton("Next", modifier = Modifier.weight(2f)) { onGo(index + 1) } else MainButton("Finish exam", modifier = Modifier.weight(2f), onClick = onSubmit)
    }

@Composable
private fun RunningExam(exam: FullExam, index: Int, onGo: (Int) -> Unit, submit: Boolean, onSubmit: (Boolean) -> Unit, session: ExamSession, onBack: () -> Unit) {
    LaunchedEffect(exam.exam.id) { session.run(exam) }
    DisposableEffect(exam.exam.id) { onDispose { session.pause() } }

    val questions = exam.questions
    val question = questions[index]
    val open = questions.count { it.answer == null }
    Text("Question ${index + 1} of ${questions.size}", style = MaterialTheme.typography.labelLarge, color = Kind.EXAM.text)
    QuestionDots(exam, index, onGo)
    Text(question.question, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    question.choices.forEachIndexed { i, choice ->
        Choice(i, choice, if (question.answer == i) ChoiceLook.SELECTED else ChoiceLook.OPEN) { session.answer(question, i) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        TextButton(onBack) { Text("Pause and continue later") }
        TextButton({ onSubmit(true) }) { Text("Submit exam") }
    }
    if (submit) {
        ConfirmDialog(
            "Submit your exam?",
            if (open == 0) "You answered every question." else "${count(open, "question")} without an answer will count as wrong.",
            "Submit",
            session::finish,
        ) { onSubmit(false) }
    }
}

/** One dot for each question: full when it is answered. A tap goes there. */
@Composable
private fun QuestionDots(exam: FullExam, index: Int, onGo: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    val far = with(LocalDensity.current) { 38.dp.roundToPx() }
    LaunchedEffect(index) { scroll.animateScrollTo((index - 3).coerceAtLeast(0) * far) }
    Row(Modifier.horizontalScroll(scroll), Arrangement.spacedBy(6.dp)) {
        exam.questions.forEachIndexed { i, question ->
            val answered = question.answer != null
            Box(
                Modifier.size(32.dp).background(if (answered) Kind.EXAM.bright else colors.surfaceVariant, CircleShape)
                    .border(2.5.dp, if (i == index) colors.onSurface else Color.Transparent, CircleShape).clip(CircleShape).clickable { onGo(i) }
                    .clearAndSetSemantics { contentDescription = "Go to question ${i + 1}, ${if (answered) "answered" else "open"}"; onClick { onGo(i); true } },
                Alignment.Center,
            ) { Text("${i + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (answered) Color.White else colors.onSurfaceVariant) }
        }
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
