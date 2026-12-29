package app.learnstead.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.R
import app.learnstead.core.Learner
import app.learnstead.core.Skill
import app.learnstead.core.StudyAim
import app.learnstead.core.StudyPath
import app.learnstead.core.Use
import app.learnstead.data.FullSet
import app.learnstead.data.MistakeTopic
import app.learnstead.data.Page
import app.learnstead.data.PathTopic
import app.learnstead.data.StartQuestion
import app.learnstead.data.StudyException
import app.learnstead.data.StudyRepository
import app.learnstead.sound.Sound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the AI is making now. */
enum class PathWork { TOPICS, TEST, LESSON, EXTRA }

/** A lesson to open, at one of its pages. */
data class OpenLesson(val setId: String, val page: Int = 1)

data class PathState(
    val work: PathWork? = null,
    val error: String? = null,
    val test: List<StartQuestion> = emptyList(),
    val answers: List<Int> = emptyList(),
    val testFinished: Boolean = false,
    val newSkill: Skill? = null,
    val ready: OpenLesson? = null,
)

/** The AI Study Path of the open subject. The work goes on when the student leaves the page. */
class PathSession(private val repository: StudyRepository, private val scope: CoroutineScope) {
    val state = MutableStateFlow(PathState())
    private var again: () -> Unit = {}

    private fun work(kind: PathWork, block: suspend () -> PathState) {
        if (state.value.work != null) return
        again = { work(kind, block) }
        state.value = PathState(kind)
        scope.launch {
            state.value = try {
                block()
            } catch (e: StudyException) {
                PathState(error = e.message)
            }
        }
    }

    fun tryAgain() = again()
    fun makeTopics(examBoard: String, syllabus: String) = work(PathWork.TOPICS) { repository.makePath(examBoard.trim(), syllabus.trim()); PathState() }
    fun makeTest() = work(PathWork.TEST) { PathState(test = repository.makeStartTest()) }
    fun start(topic: PathTopic) = work(PathWork.LESSON) { PathState(ready = OpenLesson(repository.startTopic(topic.id))) }
    fun extra(topic: MistakeTopic) = work(PathWork.EXTRA) { PathState(ready = OpenLesson(topic.setId, repository.addExtraLesson(topic))) }

    /** The lesson was opened, or the student went back. */
    fun opened() = state.update { it.copy(ready = null, error = null) }
    fun skipTest() = scope.launch { repository.skipStartTest() }
    fun closeTest() { state.value = PathState() }

    fun answer(choice: Int, path: List<PathTopic>) {
        val now = state.value
        if (now.test.isEmpty() || now.testFinished) return
        val answers = now.answers + choice
        val finished = answers.size == now.test.size
        state.value = now.copy(answers = answers, testFinished = finished)
        if (!finished) return
        val right = now.test.zip(answers) { question, answer -> question.topic to (answer == question.correctIndex) }
        val known = right.groupBy({ it.first }, { it.second }).mapNotNull { (at, all) -> path.getOrNull(at)?.let { it.id to all.all { ok -> ok } } }
        scope.launch {
            val skill = repository.finishStartTest(known.toMap(), right.count { it.second }, right.size)
            state.update { it.copy(newSkill = skill) }
        }
    }

    fun edit(change: suspend StudyRepository.() -> Unit) = scope.launch { repository.change() }
}

private const val MAX_SYLLABUS = 12_000
private const val MAX_CONTENTS_PHOTOS = 5

@Composable
fun PathScreen(
    state: StudyState,
    session: PathSession,
    contents: Contents,
    onPhotos: (List<Uri>) -> Unit,
    onContentsUsed: () -> Unit,
    onLearner: (Learner) -> Unit,
    onOpen: (OpenLesson) -> Unit,
    onStart: (PathTopic) -> Unit,
    onTest: () -> Unit,
    onUpgrade: () -> Unit,
    onBack: () -> Unit,
) = SubPage("AI Study Path", onBack) {
    val now by session.state.collectAsStateWithLifecycle()
    var form by rememberSaveable { mutableStateOf<PathForm?>(null) }
    when {
        now.work == PathWork.TOPICS -> {
            PanelHead("Planning ${state.subject.name}", "This can take a minute.", Kind.TUTOR, R.drawable.ic_spark)
            MakingScene(Kind.TUTOR)
            Waiting("The topics fit your level and your aim.", "You can add and remove topics afterwards.", "Each lesson is written when you start it.")
        }
        state.path.isEmpty() || form != null -> PathForm(
            state, now.error, form == PathForm.MATCH, contents, onPhotos, onContentsUsed, onLearner, onUpgrade,
            onCancel = if (form != null) ({ form = null }) else null,
        ) { board, syllabus ->
            form = null
            session.makeTopics(board, syllabus)
        }
        else -> {
            now.error?.let { ErrorText(it) }
            PathList(state, session, onOpen, onStart, onTest, onUpgrade) { form = it }
        }
    }
}

/** Why the form is open while there is a list already. */
enum class PathForm { NEW, MATCH }

@Composable
private fun PathForm(
    state: StudyState,
    error: String?,
    /** Makes the list again from the student's own syllabus or book. */
    match: Boolean,
    contents: Contents,
    onPhotos: (List<Uri>) -> Unit,
    onContentsUsed: () -> Unit,
    onLearner: (Learner) -> Unit,
    onUpgrade: () -> Unit,
    onCancel: (() -> Unit)?,
    onMake: (String, String) -> Unit,
) {
    var board by rememberSaveable { mutableStateOf(state.subject.examBoard) }
    var syllabus by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(contents.text) {
        if (contents.text.isNotBlank()) {
            syllabus = "$syllabus\n${contents.text}".trim().take(MAX_SYLLABUS)
            onContentsUsed()
        }
    }
    if (state.pathsLeft == 0) {
        Panel {
            PanelHead("No new topic lists left", if (state.isPro) "You get more on the 1st." else "You can still add and remove topics yourself.", Kind.TUTOR, R.drawable.ic_lock)
        }
        if (!state.isPro) MainButton("See Pro", onClick = onUpgrade)
        if (onCancel != null) SecondButton("Keep my topics", onClick = onCancel)
        return
    }
    if (match) {
        PanelHead("Match your own course", "Take a photo of the contents page of your book, or paste your syllabus.", Kind.TUTOR, R.drawable.ic_library)
    } else {
        PanelHead("No material? No problem", "The AI plans your whole course and writes a lesson for each topic.", Kind.TUTOR, R.drawable.ic_spark)
    }
    if (onCancel != null) Hint("The new list takes the place of the old one. Lessons you already have stay.")
    if (!match) Panel {
        PanelTitle(state.subject.name)
        LearnerForm(state.subject.learner, "A good guess is enough. The app adjusts it with your answers.", onLearner)
        Hint(
            if (state.subject.aim == StudyAim.PASS) "To pass: the topics that matter most, explained simply."
            else "For a top grade: the whole course, with the finer details and harder questions.",
        )
    }
    if (!match) OutlinedTextField(board, { board = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Exam or exam board (optional)") }, singleLine = true)
    OutlinedTextField(
        syllabus, { syllabus = it.take(MAX_SYLLABUS) }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
        label = { Text(if (match) "Your topics or syllabus" else "Paste your syllabus (optional)") }, maxLines = 8,
    )
    ContentsPhoto(contents.reading, onPhotos)
    contents.error?.let { ErrorText(it) }
    Hint(
        if (syllabus.isNotBlank()) "Check the text and correct it where needed. The list will follow it."
        else "With a syllabus or your book's contents page, the list follows your own course. Without one, the AI lists what such a course usually covers.",
    )
    error?.let { ErrorText(it) }
    MainButton(if (match) "Match my topics" else "Make my topic list", enabled = !contents.reading && (!match || syllabus.isNotBlank()), shine = true) { onMake(board, syllabus) }
    if (onCancel != null) TextButton(onCancel) { Text("Keep my topics") }
    AiNote()
}

/** Reads the contents page of the student's book. The photo stays on the phone. */
@Composable
private fun ContentsPhoto(reading: Boolean, onPhotos: (List<Uri>) -> Unit) {
    val context = LocalContext.current
    var file by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = file
        if (taken && uri != null) onPhotos(listOf(uri))
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_CONTENTS_PHOTOS)) { if (it.isNotEmpty()) onPhotos(it) }
    SecondButton(if (reading) "Reading the photo" else "Take a photo of the contents page", !reading) {
        val uri = newPhotoFile(context)
        file = uri
        camera.launch(uri)
    }
    TextButton({ photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !reading) { Text("Choose photos") }
}

@Composable
private fun PathList(
    state: StudyState,
    session: PathSession,
    onOpen: (OpenLesson) -> Unit,
    onStart: (PathTopic) -> Unit,
    onTest: () -> Unit,
    onUpgrade: () -> Unit,
    onForm: (PathForm) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var added by rememberSaveable { mutableStateOf("") }
    val sets = state.sets.associateBy { it.set.id }
    val next = state.nextTopic
    val fresh = state.path.none { it.setId in sets }

    Hero {
        Text(state.subject.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        RunBar(state.topicsDone.toFloat() / state.path.size, Kind.CARDS.bright)
        Text(pathProgress(state))
    }
    TipCard(Tip.PATH)

    if (!state.subject.topicsMatched) {
        Panel {
            PanelHead("Do these topics match your book?", "The AI listed what such a course usually covers. Your own course can differ.", Kind.TUTOR, R.drawable.ic_library)
            MainButton("Match them with my book") { onForm(PathForm.MATCH) }
            TextButton({ session.edit { confirmTopics() } }) { Text("Yes, they match") }
        }
    }
    if (state.isPro && fresh && !state.subject.startTestDone && state.startTestsLeft > 0) {
        Panel {
            PanelHead("What do you know already?", "8 quick questions. Topics you find hard then come first.", Kind.QUIZ, R.drawable.ic_target)
            MainButton("Take the start test", shine = true, onClick = onTest)
            TextButton({ session.skipTest() }) { Text("Skip it") }
        }
    }
    val begun = state.path.firstNotNullOfOrNull { topic -> sets[topic.setId]?.takeIf { !it.set.covered } }
    when {
        begun != null -> Panel {
            PanelHead(begun.set.title, "Read the lesson and finish its quiz. Then this topic is done.", Kind.TUTOR, R.drawable.ic_notes)
            MainButton("Continue this topic", shine = true) { onOpen(OpenLesson(begun.set.id)) }
        }
        next == null -> Unit
        state.canStartTopic -> Panel {
            PanelHead(
                next.title,
                next.summary.ifEmpty { "Your next topic" },
                Kind.CARDS, R.drawable.ic_spark,
            )
            if (next.known == false) Hint("The start test showed that this one needs work.")
            if (!state.isPro) Hint("Your first topic is free. It uses one of your ${Use.SETS.free} free sets.")
            MainButton("Start this topic", shine = true) { onStart(next) }
        }
        state.isPro -> Panel { PanelHead("All ${Use.TOPICS.pro} topics of this month started", "New ones come on the 1st. You can still study the ones you have.", Kind.CARDS, R.drawable.ic_lock) }
        !fresh || state.freeTopicUsed -> Panel {
            PanelHead("Keep going with Pro", "${pathProgress(state)} Pro opens ${Use.TOPICS.pro} topics a month.", Kind.CARDS, R.drawable.ic_premium)
            MainButton("See Pro", shine = true, onClick = onUpgrade)
        }
        else -> Panel {
            PanelHead("Your free sets are used", "The first topic needs one free set. You get new ones on the 1st.", Kind.CARDS, R.drawable.ic_lock)
            SecondButton("See Pro", onClick = onUpgrade)
        }
    }

    PanelTitle("Topics")
    state.path.forEachIndexed { i, topic ->
        val set = sets[topic.setId]
        val open = set != null || state.isPro && state.canStartTopic || topic == next && state.canStartTopic
        TopicRow(
            i + 1, topic, set, open,
            onClick = when {
                editing -> null
                set != null -> ({ onOpen(OpenLesson(set.set.id)) })
                open -> ({ onStart(topic) })
                !state.isPro -> onUpgrade
                else -> null
            },
            onRemove = if (editing && set == null) ({ session.edit { deletePathTopic(topic.id) } }) else null,
        )
    }
    if (editing) {
        if (state.path.size < StudyPath.MAX_TOPICS) {
            OutlinedTextField(added, { added = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("New topic") }, singleLine = true)
            SecondButton("Add topic", added.isNotBlank()) {
                val title = added.trim()
                session.edit { addPathTopic(title) }
                added = ""
            }
        }
        TextButton({ onForm(PathForm.NEW) }) { Text("Make a new list") }
        MainButton("Done") { editing = false }
    } else {
        SecondButton("Change topics") { editing = true }
    }
    AiNote()
}

fun pathProgress(state: StudyState): String {
    val done = "${state.topicsDone} of ${count(state.path.size, "topic")} done."
    val left = state.daysLeft
    return if (left != null && left > 0) "$done Your exam is in ${count(left.toInt(), "day")}." else done
}

@Composable
private fun TopicRow(number: Int, topic: PathTopic, set: FullSet?, open: Boolean, onClick: (() -> Unit)?, onRemove: (() -> Unit)?) = Surface(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        if (set?.set?.covered == true) {
            Box(Modifier.size(36.dp).background(Kind.TUTOR.bright, CircleShape), Alignment.Center) { Mark(right = true, Ink, Modifier.size(28.dp)) }
        } else {
            Box(Modifier.size(36.dp).background(if (open) Kind.CARDS.bright else colors.surfaceVariant, CircleShape), Alignment.Center) {
                Text("$number", fontWeight = FontWeight.Bold, color = if (open) Ink else colors.onSurfaceVariant)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(topic.title, fontWeight = FontWeight.SemiBold)
            Hint(
                when {
                    set?.set?.covered == true -> "Done"
                    set != null -> "Lesson ready"
                    topic.known == true -> "You may know this already"
                    topic.known == false -> "Needs work"
                    else -> topic.summary
                }.ifEmpty { "Your own topic" },
            )
        }
        when {
            onRemove != null -> TextButton(onRemove) { Text("Remove") }
            !open -> Icon(painterResource(R.drawable.ic_lock), contentDescription = "Locked", tint = colors.outline)
        }
    }
}

@Composable
fun AiNote() = Hint("Lessons are written by AI and checked by AI a second time. They can still be wrong, so compare important facts with your course. Report anything that looks wrong.")

/** The AI writes a lesson. It opens by itself when the student is still here. */
@Composable
fun MakingLessonScreen(session: PathSession, onReady: (OpenLesson) -> Unit, onBack: () -> Unit) = SubPage("AI Study Path", onBack) {
    val now by session.state.collectAsStateWithLifecycle()
    val sounds = LocalSounds.current
    LaunchedEffect(now.ready) {
        now.ready?.let {
            session.opened()
            sounds.play(Sound.READY, 0)
            onReady(it)
        }
    }
    if (now.error != null) {
        PaceSays("That didn't work.", Mood.SORRY)
        ErrorText(now.error.orEmpty())
        MainButton("Try again") { session.tryAgain() }
        SecondButton("Back", onClick = onBack)
        return@SubPage
    }
    PanelHead(if (now.work == PathWork.EXTRA) "Writing an extra lesson" else "Writing your lesson", "This can take a minute.", Kind.TUTOR, R.drawable.ic_spark)
    MakingScene(Kind.TUTOR)
    Waiting("First the AI writes the lesson.", "Then it checks every fact a second time.", "At the end it makes your cards and questions from the lesson.")
}

/** The test before the first lesson. It shows no right answers, because it only finds out what to teach first. */
@Composable
fun StartTestScreen(state: StudyState, session: PathSession, onBack: () -> Unit) = SubPage("Start test", onBack) {
    val now by session.state.collectAsStateWithLifecycle()
    val question = now.test.getOrNull(now.answers.size)
    when {
        now.work == PathWork.TEST -> {
            PanelHead("Making 8 questions", "This takes a few seconds.", Kind.QUIZ, R.drawable.ic_target)
            MakingScene(Kind.QUIZ)
        }
        now.error != null -> {
            ErrorText(now.error.orEmpty())
            MainButton("Try again") { session.makeTest() }
            SecondButton("Go on without the test") { session.skipTest(); session.closeTest(); onBack() }
        }
        now.testFinished -> {
            val weak = state.path.count { it.known == false }
            val right = now.test.zip(now.answers).count { (q, a) -> q.correctIndex == a }
            ResultHero(
                "$right of ${now.test.size} correct",
                if (weak == 0) "You know a lot already. Topics you got right come last." else "${count(weak, "topic")} you found hard ${if (weak == 1) "comes" else "come"} first now.",
                percent = right * 100 / now.test.size, points = 0, celebrate = false,
            )
            now.newSkill?.let { Panel { PanelHead("Your skill is now ${it.label}", "The lessons are written for it.", Kind.CARDS, R.drawable.ic_star) } }
            MainButton("See my path") { session.closeTest(); onBack() }
        }
        question != null -> {
            RunBar(now.answers.size.toFloat() / now.test.size, Kind.QUIZ.bright)
            AnimatedContent(
                now.answers.size,
                transitionSpec = {
                    (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it / 3 } + fadeOut(tween(150))) using SizeTransform(clip = false)
                },
                label = "question",
            ) { at ->
                now.test.getOrNull(at)?.let { shown ->
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Question ${at + 1} of ${now.test.size}", style = MaterialTheme.typography.labelLarge, color = Kind.QUIZ.text)
                        Text(shown.question, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        // A tap on the question that slides out must not answer the next one.
                        shown.choices.forEachIndexed { i, choice -> Choice(i, choice, ChoiceLook.OPEN) { if (at == session.state.value.answers.size) session.answer(i, state.path) } }
                        TextButton({ if (at == session.state.value.answers.size) session.answer(-1, state.path) }) { Text("I don't know") }
                    }
                }
            }
        }
    }
}

/** The lesson itself, one page at a time. */
@Composable
fun LessonScreen(
    full: FullSet,
    firstPage: Int,
    onReport: (Page) -> Unit,
    onDone: () -> Unit,
    onCards: (() -> Unit)?,
    onQuiz: () -> Unit,
    onBack: () -> Unit,
) = SubPage(full.set.title, onBack) {
    val pages = full.pages.sortedBy { it.number }
    var index by rememberSaveable { mutableIntStateOf(pages.indexOfFirst { it.number == firstPage }.coerceAtLeast(0)) }
    var reported by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val page = pages.getOrNull(index)
    if (page == null) {
        LaunchedEffect(Unit) { onDone() }
        ResultHero(
            "You finished the lesson", "Now make it stay. Practise it while it is fresh.",
            percent = null, points = 0, celebrate = pages.isNotEmpty(), sound = Sound.READY,
        )
        if (onCards != null) MainButton("Review the flashcards", shine = true, onClick = onCards)
        if (full.usableQuestions.isNotEmpty()) {
            if (onCards == null) MainButton("Take a short quiz", shine = true, onClick = onQuiz) else SecondButton("Take a short quiz", onClick = onQuiz)
        }
        SecondButton("Read again") { index = 0 }
        return@SubPage
    }
    RunBar((index + 1f) / pages.size, Kind.TUTOR.bright)
    AnimatedContent(
        index,
        transitionSpec = {
            val side = if (targetState > initialState) 1 else -1
            (slideInHorizontally(tween(320)) { side * it / 3 } + fadeIn(tween(260))) togetherWith
                (slideOutHorizontally(tween(240)) { -side * it / 3 } + fadeOut(tween(160))) using SizeTransform(clip = false)
        },
        label = "page",
    ) { i ->
        pages.getOrNull(i)?.let { shown ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val heading = shown.text.substringBefore('\n')
                Text("Page ${shown.number} of ${pages.last().number}. Written by AI", style = MaterialTheme.typography.labelLarge, color = Kind.TUTOR.text)
                Text(heading, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                shown.text.substringAfter('\n', "").split('\n').filter { it.isNotBlank() }.forEach {
                    Text(it.trim(), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
    MainButton(if (index == pages.lastIndex) "Finish" else "Next page") { index++ }
    Row {
        if (index > 0) TextButton({ index-- }) { Text("Back one page") }
        if (page.number in reported) Hint("Thank you, we will check this page.", Modifier.padding(12.dp))
        else TextButton({ reported = reported + page.number; onReport(page) }) { Text("Report a mistake") }
    }
}
