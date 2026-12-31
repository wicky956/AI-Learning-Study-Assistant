package app.learnstead

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.room.Room
import app.learnstead.core.Learner
import app.learnstead.core.QuizQuestion
import app.learnstead.core.SourcePage
import app.learnstead.data.Course
import app.learnstead.data.GradedAnswer
import app.learnstead.data.Grading
import app.learnstead.data.LessonRequest
import app.learnstead.data.Podcast
import app.learnstead.data.PodcastLine
import app.learnstead.data.Profile
import app.learnstead.data.ReportKind
import app.learnstead.data.Solution
import app.learnstead.data.SolutionStep
import app.learnstead.data.StartQuestion
import app.learnstead.data.StudyDatabase
import app.learnstead.data.StudyRepository
import app.learnstead.data.StudyServices
import app.learnstead.data.StudySetContent
import app.learnstead.data.Subject
import app.learnstead.data.TopicDraft
import app.learnstead.data.TopicList
import app.learnstead.data.TutorQuestion
import app.learnstead.data.TutorReply
import app.learnstead.data.WrittenQuestion
import app.learnstead.data.WrittenTest
import app.learnstead.lecture.Heard
import app.learnstead.lecture.Recorder
import app.learnstead.lecture.Recording
import app.learnstead.lecture.Spoken
import app.learnstead.lecture.Tape
import app.learnstead.lecture.Transcriber
import app.learnstead.store.Offer
import app.learnstead.store.Offers
import app.learnstead.store.PlanKind
import app.learnstead.store.ProPlan
import app.learnstead.store.Store
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.json.JSONArray
import org.json.JSONObject

class TestClock(var time: Instant = Instant.parse("2026-12-28T10:00:00Z")) : Clock() {
    override fun instant() = time
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = error("not used")
    fun advance(duration: Duration) { time = time.plus(duration) }
}

val START: LocalDate = LocalDate.of(2026, 12, 28)

fun profile() = Profile(age = 20, subjectId = "", reminderOn = false, reminderHour = 19, reminderMinute = 0)

fun subject(name: String = "Biology", examDate: LocalDate? = START.plusDays(10)) =
    Subject(name.lowercase(), name, examDate, 25, START, Instant.parse("2026-12-28T10:00:00Z"))

/** Stands in for the server: five cards and twenty questions, all quoting the page they came from. */
class FakeServices : StudyServices {
    val asked = mutableListOf<TutorQuestion>()
    val learners = mutableListOf<Learner>()
    val reports = mutableListOf<String>()
    var tutor: (TutorQuestion) -> TutorReply = { TutorReply("It happens in the cytosol.", listOf(it.passages.first().pageNumber)) }

    override suspend fun makeSet(title: String, pages: List<SourcePage>, learner: Learner) =
        StudySetContent.parse(content(title, pages, 20), pages).also { learners += learner }
    override suspend fun makeExam(title: String, pages: List<SourcePage>, learner: Learner): List<QuizQuestion> =
        StudySetContent.parse(content(title, pages, 40), pages).questions

    override suspend fun askTutor(question: TutorQuestion): TutorReply {
        asked += question
        return tutor(question)
    }

    val lessons = mutableListOf<LessonRequest>()
    override suspend fun makeTopics(course: Course, syllabus: String, check: Boolean) = syllabus.lines().filter { it.isNotBlank() }.map { TopicDraft(it, "About $it") }.let { topics ->
        TopicList(topics, if (check) makeStartTest(course, topics.map { it.title }) else emptyList())
    }
    override suspend fun makeStartTest(course: Course, topics: List<String>) =
        topics.indices.map { StartQuestion(it, "Know ${topics[it]}?", listOf("a", "b", "c", "d"), 0, "a") }
    override suspend fun makeLesson(course: Course, request: LessonRequest): StudySetContent {
        lessons += request
        val pages = List(if (request.mistakes.isEmpty()) 3 else 1) { SourcePage(it + 1, "Lesson part ${it + 1} explains ${request.topic.title} step by step.") }
        return StudySetContent.parse(content(request.topic.title, pages, 6), pages)
    }

    var solved = 0
    override suspend fun solve(subject: String, learner: Learner, question: String, photo: String?): Solution {
        solved++
        return Solution(question, listOf(SolutionStep("One", "First"), SolutionStep("Two", "Second")), "42", "Another?", "43")
    }
    override suspend fun makeWrittenTest(title: String, pages: List<SourcePage>, learner: Learner) =
        listOf(2, 4).map { WrittenQuestion("Explain $it", it, pages.first().pageNumber, pages.first().text.take(20)) }
    override suspend fun gradeTest(subject: String, learner: Learner, test: WrittenTest, pages: List<SourcePage>) =
        Grading(test.questions.zip(test.answers) { q, a -> GradedAnswer(q.question, a, if (a.isBlank()) 0 else q.maxPoints, q.maxPoints, "Fine", "Full") }, "Good", "More")
    override suspend fun gradePaper(subject: String, learner: Learner, task: String, text: String, photos: List<String>) =
        Grading(listOf(GradedAnswer("1", text, 3, 5, "Fine", "Full")), "", "")
    override suspend fun makePodcast(title: String, pages: List<SourcePage>, learner: Learner) = Podcast(listOf(PodcastLine(0, "Hello"), PodcastLine(1, "Hi")))

    override suspend fun report(kind: ReportKind, text: String, sourcePage: Int?) { reports += "$kind $text" }

    private fun content(title: String, pages: List<SourcePage>, questions: Int): JSONObject {
        fun quote(page: SourcePage) = page.text.split(" ").take(5).joinToString(" ")
        return JSONObject()
            .put("title", title)
            .put("notes", JSONArray())
            .put("flashcards", JSONArray((1..5).map {
                val page = pages.first()
                JSONObject().put("front", "Front $it").put("back", "Back $it").put("sourcePage", page.pageNumber).put("supportingQuote", quote(page))
            }))
            .put("quizQuestions", JSONArray((1..questions).map {
                val page = pages[it % pages.size]
                JSONObject().put("question", "Question $it").put("choices", JSONArray(listOf("a", "b", "c", "d"))).put("correctIndex", 0)
                    .put("explanation", "Because.").put("sourcePage", page.pageNumber).put("supportingQuote", quote(page))
            }))
    }
}

class FakeStore : Store {
    override val pro = MutableStateFlow<ProPlan?>(null)
    override val offers = MutableStateFlow<Offers>(
        Offers.Ready(listOf(Offer(PlanKind.EXAM_PASS, "$19.99"), Offer(PlanKind.YEARLY, "$44.99", trialDays = 7), Offer(PlanKind.MONTHLY, "$9.99"))),
    )
    override val message = MutableStateFlow<String?>(null)
    override fun refresh() = Unit
    override fun buy(activity: Activity, offer: Offer) { pro.value = ProPlan(offer.plan.id) }
    override fun restore() = Unit
}

fun repository(context: Context, clock: Clock, services: StudyServices = FakeServices(), store: Store = FakeStore()) = StudyRepository(
    db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).allowMainThreadQueries().build(),
    services = services,
    isPro = { store.pro.value != null },
    sampleJson = { file -> context.assets.open("samples/$file.json").bufferedReader().use { it.readText() } },
    background = CoroutineScope(Dispatchers.Unconfined),
    clock = clock,
)

/** Records nothing, but behaves like the phone's recorder. */
class FakeRecorder(private val clock: TestClock) : Recorder {
    override val state = MutableStateFlow(Recording())
    override val audio: Uri = Uri.parse("file:///lecture.m4a")
    override fun now() = clock.time.toEpochMilli()
    override fun start(maxMinutes: Int) { state.value = Recording(Tape.RUNNING, since = now()) }
    override fun pause() { state.value = Recording(Tape.PAUSED, state.value.length(now())) }
    override fun resume() { state.value = Recording(Tape.RUNNING, state.value.millis, now()) }
    override fun stop() { state.value = Recording(Tape.FULL, state.value.length(now())) }
    override fun discard() { state.value = Recording() }
    override fun loudness() = (now() / 120 % 97).let { 0.35f + 0.3f * kotlin.math.sin(it * 1.9f) * kotlin.math.cos(it * 0.7f) }
}

class FakeTranscriber(private val text: String, var length: Long = 60_000) : Transcriber {
    /** While it is false, the download and the writing stop in the middle. */
    val goesOn = MutableStateFlow(true)
    override val works = true
    override fun download(language: Spoken) = if (language == Spoken.ENGLISH) 105 else 208
    override fun millis(audio: Uri) = length
    override fun write(audio: Uri, language: Spoken) = flow {
        emit(Heard.Downloading(0.5f))
        goesOn.first { it }
        text.lines().forEachIndexed { i, line -> emit(Heard.Words(line, i * 1_000L)) }
    }
}
