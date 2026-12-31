package app.learnstead.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.Safety
import app.learnstead.data.FullSet
import app.learnstead.data.GradedAnswer
import app.learnstead.data.Grading
import app.learnstead.data.Solution
import app.learnstead.data.StudyException
import app.learnstead.data.StudyRepository
import app.learnstead.data.Work
import app.learnstead.data.WorkKind
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Solve, written tests and the paper grader. Each keeps what it made, so it opens again without the internet.

data class ToolState(
    val busy: Boolean = false,
    val error: String? = null,
    /** The [Work] on the screen. */
    val opened: String? = null,
    /** It was made just now and not opened from the list. */
    val fresh: Boolean = false,
)

/** The state of one tool. The AI goes on working when the student leaves the page. */
class Tool(private val scope: CoroutineScope) {
    val state = MutableStateFlow(ToolState())

    fun reset() = state.update { if (it.busy) it else ToolState() }
    fun open(id: String) { state.value = ToolState(opened = id) }

    /** [make] returns the id of what it made. */
    fun run(make: suspend () -> String) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null) }
        scope.launch {
            state.value = try {
                ToolState(opened = make(), fresh = true)
            } catch (e: StudyException) {
                state.value.copy(busy = false, error = e.message)
            }
        }
    }
}

/** Shown when nothing is left. What was made before stays open to everyone. */
@Composable
fun NothingLeft(title: String, pro: String, isPro: Boolean, kind: Kind, @DrawableRes art: Int, onUpgrade: () -> Unit) = Panel {
    PanelHead(title, if (isPro) "You get new ones on the 1st." else pro, kind, art)
    if (!isPro) MainButton("See Pro", onClick = onUpgrade, icon = R.drawable.ic_crown)
}

@Composable
fun Earlier(title: String, works: List<Work>, @DrawableRes art: Int, hint: (Work) -> String? = { null }, onOpen: (Work) -> Unit) {
    if (works.isEmpty()) return
    var all by rememberSaveable { mutableStateOf(false) }
    PanelTitle(title)
    works.sortedByDescending { it.createdAt }.take(if (all) works.size else 5).forEach { work ->
        val day = work.createdAt.atZone(ZoneId.systemDefault()).toLocalDate().pretty()
        PickRow(art, work.title.short(60), hint = listOfNotNull(day, hint(work)).joinToString(". ")) { onOpen(work) }
    }
    if (works.size > 5 && !all) TextButton({ all = true }) { Text("Show all ${works.size}") }
}

fun String.short(most: Int) = if (length <= most) this else take(most).trimEnd() + "…"

/** Every AI answer can be reported and thrown away. */
@Composable
fun WorkActions(work: Work, onReport: (Work) -> Unit, onDelete: (Work) -> Unit) {
    var reported by rememberSaveable(work.id) { mutableStateOf(false) }
    var delete by rememberSaveable(work.id) { mutableStateOf(false) }
    Row {
        TextButton({ reported = true; onReport(work) }, enabled = !reported) { Text(if (reported) "Reported. Thank you." else "Report a mistake") }
        TextButton({ delete = true }) { Text("Delete") }
    }
    if (delete) ConfirmDialog("Delete this?", "It will be removed from this phone.", "Delete", { onDelete(work) }) { delete = false }
}

// Solve

@Composable
fun SolveScreen(state: StudyState, now: ToolState, tool: Tool, model: StudyViewModel, onUpgrade: () -> Unit, onBack: () -> Unit) {
    val work = state.works.firstOrNull { it.id == now.opened }
    val leave = { if (now.opened != null) tool.reset() else onBack() }
    BackHandler(now.opened != null) { leave() }
    var question by rememberSaveable { mutableStateOf("") }
    var danger by rememberSaveable { mutableStateOf(false) }
    val photos = rememberPagePhotos(1) { danger = false }
    SubPage("Solve a question", leave) {
        when {
            now.busy -> {
                PanelHead("Working it out", "This takes about half a minute.", Kind.EXAM, R.drawable.art_solve)
                MakingScene()
                Waiting("I show every step, not just the answer.", "At the end you get a similar question to try alone.")
            }
            now.opened != null -> if (work != null) {
                key(work.id) { 
                    SolutionView(work, work.solution, now.fresh) {
                        MainButton("Solve another question", icon = R.drawable.ic_camera) { question = ""; photos.clear(); tool.reset() }
                        WorkActions(work, model::reportWork) { tool.reset(); model.deleteWork(it.id) }
                    }
                }
            }
            else -> {
                if (state.solvesLeft == 0) {
                    NothingLeft("You have used this month's solved questions", "Pro solves up to ${app.learnstead.core.Use.SOLVES.pro} questions a month.", state.isPro, Kind.EXAM, R.drawable.art_solve, onUpgrade)
                } else {
                    PaceSays("Stuck? Show me the question. I explain it one step at a time.")
                    if (photos.pages.isEmpty()) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).rise(), Arrangement.spacedBy(12.dp)) {
                            PickTile(R.drawable.art_camera, "Take a photo", "One question at a time", onClick = photos.take)
                            PickTile(R.drawable.art_photo, "From gallery", "A photo you have", onClick = photos.choose)
                        }
                    } else {
                        PageStrip(photos, true)
                    }
                    OutlinedTextField(
                        question, { question = it.take(MAX_QUESTION); danger = false }, Modifier.fillMaxWidth().heightIn(min = 110.dp),
                        label = { Text(if (photos.pages.isEmpty()) "Or type the question" else "Add a note (optional)") }, shape = MaterialTheme.shapes.medium,
                    )
                    if (danger) Panel { Text(SAFETY_TEXT) }
                    now.error?.let { ErrorText(it) }
                    MainButton("Show me how", enabled = photos.pages.isNotEmpty() || question.trim().length >= 5, shine = true) {
                        if (Safety.mentionsDanger(question)) danger = true else model.solve(question.trim(), photos.pages.firstOrNull())
                    }
                    Hint("${count(state.solvesLeft, "question")} left this month. " + if (photos.pages.isEmpty()) "The AI can be wrong, so check the steps." else "The photo is sent to the AI and not kept. Leave out names and faces.")
                }
                Earlier("Solved before", state.worksOf(WorkKind.SOLUTION), R.drawable.art_solve) { tool.open(it.id) }
            }
        }
    }
}

private const val MAX_QUESTION = 2_000

/** The steps come one at a time, so the student can think before each one. */
@Composable
private fun SolutionView(work: Work, solution: Solution, fresh: Boolean, end: @Composable () -> Unit) {
    var shown by rememberSaveable { mutableIntStateOf(if (fresh) 1 else solution.steps.size + 1) }
    var practice by rememberSaveable { mutableStateOf(false) }
    val done = shown > solution.steps.size
    if (fresh) Applause(app.learnstead.sound.Sound.READY)
    Panel {
        PanelHead("Your question", null, Kind.EXAM, R.drawable.art_solve)
        SelectionContainer { Text(solution.question.ifBlank { work.title }, fontWeight = FontWeight.SemiBold) }
    }
    solution.steps.take(shown).forEachIndexed { i, step ->
        key(i) {
            val kind = Kind.entries[i % Kind.entries.size]
            Row(Modifier.fillMaxWidth().rise().card().padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(34.dp).background(kind.bright, CircleShape), Alignment.Center) { Text("${i + 1}", color = Color.White, fontWeight = FontWeight.Bold) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                    PanelTitle(step.title)
                    SelectionContainer { Text(step.text) }
                }
            }
        }
    }
    if (!done) {
        PaceSays(if (shown == solution.steps.size) "What is the answer? Say it before you look." else "What would you do next?", Mood.THINK)
        MainButton(if (shown == solution.steps.size) "Show the answer" else "Next step") { shown++ }
        TextButton({ shown = solution.steps.size + 1 }) { Text("Show everything") }
        return
    }
    Hero {
        Text("Answer", style = MaterialTheme.typography.labelLarge)
        SelectionContainer { Text(solution.answer, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
    }
    if (solution.practice.isNotBlank()) Panel {
        PanelHead("Now you try", null, Kind.QUIZ, R.drawable.art_target)
        Text(solution.practice)
        if (practice) Text("Answer: ${solution.practiceAnswer}", fontWeight = FontWeight.SemiBold) else SecondButton("Show the answer", icon = R.drawable.ic_bulb) { practice = true }
    }
    end()
}

// Written tests

@Composable
fun WrittenScreen(state: StudyState, full: FullSet, now: ToolState, tool: Tool, model: StudyViewModel, onUpgrade: () -> Unit, onBack: () -> Unit) {
    val works = state.worksOf(WorkKind.WRITTEN_TEST).filter { it.setId == full.set.id }
    val work = works.firstOrNull { it.id == now.opened }
    val test = work?.writtenTest
    val leave = { if (now.opened != null && !now.busy) tool.reset() else onBack() }
    BackHandler(now.opened != null) { leave() }
    val answering = work != null && test?.grading == null && !now.busy
    var index by rememberSaveable(now.opened) { mutableIntStateOf(0) }
    var answers by rememberSaveable(now.opened) { mutableStateOf<List<String>?>(null) }
    var submit by rememberSaveable { mutableStateOf(false) }
    val mine = answers ?: test?.answers.orEmpty()

    SubPage(
        "Written test", leave,
        bottom = if (!answering) null else ({ PageButtons(index, mine.size, "Hand in", { index = it }) { submit = true } }),
    ) {
        when {
            now.busy -> {
                PanelHead(if (test == null) "Writing your test" else "Reading your answers", "This takes about half a minute.", Kind.EXAM, if (test == null) R.drawable.art_written else R.drawable.art_grade)
                MakingScene()
                if (test == null) Waiting("Answer in your own words, as in a real exam.", "You get points for each right idea, not for long sentences.")
                else Waiting("Each answer is compared with your own pages.", "You will see what was good and what was missing.")
            }
            now.opened != null -> if (work != null && test != null) {
                val grading = test.grading
                if (grading != null) {
                    GradingView(grading, now.fresh, points = grading.points * StudyRepository.POINTS_PER_CORRECT_ANSWER) { i ->
                        test.questions.getOrNull(i)?.let { SourceButton(full, it.sourcePage, it.supportingQuote) }
                    }
                    MainButton("Back to the set", onClick = onBack)
                    WorkActions(work, model::reportWork) { tool.reset(); model.deleteWork(it.id) }
                } else {
                    LaunchedEffect(answers) {
                        delay(500)
                        answers?.let { model.saveAnswers(work.id, it) }
                    }
                    val question = test.questions[index.coerceIn(test.questions.indices)]
                    RunBar((index + 1f) / test.questions.size, Kind.EXAM.bright)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("Question ${index + 1} of ${test.questions.size}", style = MaterialTheme.typography.labelLarge, color = Kind.EXAM.text)
                        Text(count(question.maxPoints, "point"), style = MaterialTheme.typography.labelLarge, color = Kind.EXAM.text)
                    }
                    Text(question.question, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    key(index) {
                        OutlinedTextField(
                            mine[index], { new -> answers = mine.toMutableList().also { it[index] = new.take(MAX_ANSWER) } },
                            Modifier.fillMaxWidth().heightIn(min = 180.dp), label = { Text("Your answer") }, shape = MaterialTheme.shapes.medium,
                        )
                    }
                    Hint("Your answers are saved while you write. You can come back later.")
                    now.error?.let { ErrorText(it) }
                    if (submit) {
                        val open = mine.count { it.isBlank() }
                        ConfirmDialog(
                            "Hand in your test?", if (open == 0) "You answered every question." else "${count(open, "question")} without an answer will get no points.", "Hand in",
                            { model.handIn(work.id, mine) },
                        ) { submit = false }
                    }
                }
            }
            else -> {
                if (state.papersLeft == 0) {
                    NothingLeft("You have used this month's written tests", "Pro includes ${app.learnstead.core.Use.PAPERS.pro} written tests and graded papers a month.", state.isPro, Kind.EXAM, R.drawable.art_written, onUpgrade)
                } else {
                    Panel {
                        PanelHead("Write it in your own words", "Five questions from ${full.set.title}. The AI grades your answers and shows what was missing.", Kind.EXAM, R.drawable.art_written)
                        now.error?.let { ErrorText(it) }
                        MainButton("Make a written test", shine = true, icon = R.drawable.ic_spark) { model.makeWrittenTest(full.set.id) }
                        Hint("${count(state.papersLeft, "test")} or graded ${if (state.papersLeft == 1) "paper" else "papers"} left this month")
                    }
                }
                Earlier("Your tests", works, R.drawable.art_written, { w -> w.writtenTest.grading?.let { "${it.points} of ${it.maxPoints} points" } ?: "Not handed in yet" }) { tool.open(it.id) }
            }
        }
    }
}

private const val MAX_ANSWER = 3_000

/** Forward and back stay in the same place. The last page leads to the end. */
@Composable
fun PageButtons(index: Int, count: Int, end: String, onGo: (Int) -> Unit, onEnd: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
        SecondButton("Back", index > 0, Modifier.weight(1f)) { onGo(index - 1) }
        if (index < count - 1) MainButton("Next", modifier = Modifier.weight(2f), icon = R.drawable.ic_next) { onGo(index + 1) } else MainButton(end, modifier = Modifier.weight(2f), onClick = onEnd)
    }

// Own papers

@Composable
fun PaperScreen(state: StudyState, now: ToolState, tool: Tool, model: StudyViewModel, onUpgrade: () -> Unit, onBack: () -> Unit) {
    val work = state.works.firstOrNull { it.id == now.opened }
    val leave = { if (now.opened != null) tool.reset() else onBack() }
    BackHandler(now.opened != null) { leave() }
    var task by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    val photos = rememberPagePhotos(MAX_PAPER_PHOTOS) { }
    SubPage("Grade my paper", leave) {
        when {
            now.busy -> {
                PanelHead("Reading your paper", "This takes about half a minute.", Kind.QUIZ, R.drawable.art_grade)
                MakingScene()
                Waiting("I look for the right ideas in each answer.", "You will see how to get the missing points.")
            }
            now.opened != null -> if (work != null) {
                GradingView(work.grading, now.fresh, points = 0) { }
                MainButton("Grade another paper", icon = R.drawable.ic_camera) { task = ""; text = ""; photos.clear(); tool.reset() }
                WorkActions(work, model::reportWork) { tool.reset(); model.deleteWork(it.id) }
            }
            else -> {
                if (state.papersLeft == 0) {
                    NothingLeft("You have used this month's graded papers", "Pro includes ${app.learnstead.core.Use.PAPERS.pro} written tests and graded papers a month.", state.isPro, Kind.QUIZ, R.drawable.art_grade, onUpgrade)
                } else {
                    PaceSays("Did you finish a past paper or an essay? I grade it and show what to improve.")
                    PageStrip(photos, true)
                    if (!photos.full) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                        SecondButton(if (photos.pages.isEmpty()) "Take a photo" else "Take another page", modifier = Modifier.weight(1f), onClick = photos.take)
                        SecondButton("From gallery", modifier = Modifier.weight(1f), onClick = photos.choose)
                    }
                    if (photos.pages.isEmpty()) OutlinedTextField(
                        text, { text = it.take(MAX_PAPER_TEXT) }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text("Or paste your answer") }, shape = MaterialTheme.shapes.medium,
                    )
                    OutlinedTextField(task, { task = it.take(MAX_TASK) }, Modifier.fillMaxWidth(), label = { Text("What was the task? (optional)") }, shape = MaterialTheme.shapes.medium)
                    now.error?.let { ErrorText(it) }
                    MainButton("Grade my paper", enabled = photos.pages.isNotEmpty() || text.trim().length >= MIN_PAPER_TEXT, shine = true, icon = R.drawable.ic_check) {
                        model.gradePaper(task.trim(), if (photos.pages.isEmpty()) text.trim() else "", photos.pages)
                    }
                    Hint("${count(state.papersLeft, "paper")} or written ${if (state.papersLeft == 1) "test" else "tests"} left this month. Up to $MAX_PAPER_PHOTOS photos. They are sent to the AI and not kept, so cover your name.")
                }
                Earlier("Graded before", state.worksOf(WorkKind.PAPER), R.drawable.art_grade, { "${it.grading.points} of ${it.grading.maxPoints} points" }) { tool.open(it.id) }
            }
        }
    }
}

private const val MAX_PAPER_PHOTOS = 4
private const val MAX_PAPER_TEXT = 15_000
private const val MIN_PAPER_TEXT = 40
private const val MAX_TASK = 1_000

// The result of both

@Composable
private fun GradingView(grading: Grading, fresh: Boolean, points: Int, source: @Composable (Int) -> Unit) {
    val title = "${grading.points} of ${grading.maxPoints} points"
    if (fresh) ResultHero(title, "Below you see what was right and what was missing.", grading.percent, points, celebrate = grading.percent >= CELEBRATE_FROM)
    else Panel { PanelHead(title, "${grading.percent}%", Kind.EXAM, R.drawable.art_grade) }
    if (grading.strengths.isNotBlank() || grading.improve.isNotBlank()) Panel {
        if (grading.strengths.isNotBlank()) PanelHead("What went well", grading.strengths, Kind.TUTOR, R.drawable.art_done)
        if (grading.improve.isNotBlank()) PanelHead("What to do next", grading.improve, Kind.QUIZ, R.drawable.art_target)
    }
    grading.answers.forEachIndexed { i, answer -> key(i) { GradedPanel(answer) { source(i) } } }
    Hint("The AI can be wrong. Your teacher's grade is the one that counts.")
}

@Composable
private fun GradedPanel(answer: GradedAnswer, source: @Composable () -> Unit) = Panel {
    val color = when {
        answer.points * 10 >= answer.maxPoints * 7 -> Color(0xFF22B573)
        answer.points * 10 >= answer.maxPoints * 4 -> Color(0xFFFFB020)
        else -> Color(0xFFFF5D73)
    }
    var model by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(answer.question, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Text(
            "${answer.points} of ${answer.maxPoints}", Modifier.background(color.copy(alpha = 0.22f), CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.lerp(color, MaterialTheme.colorScheme.onSurface, 0.55f),
        )
    }
    val part by grow(answer.points.toFloat() / answer.maxPoints)
    Box(Modifier.fillMaxWidth().height(8.dp).background(color.copy(alpha = 0.18f), CircleShape)) { Box(Modifier.fillMaxWidth(part).height(8.dp).background(color, CircleShape)) }
    Hint(if (answer.answer.isBlank()) "You didn't answer this one." else "Your answer: ${answer.answer}")
    Text(answer.feedback)
    if (model) Text("A full answer: ${answer.modelAnswer}")
    Row {
        if (!model && answer.modelAnswer.isNotBlank()) TextButton({ model = true }) { Text("Show a full answer") }
        source()
    }
}
