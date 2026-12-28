package app.exampace

import android.app.Activity
import android.content.Context
import androidx.room.Room
import app.exampace.core.Learner
import app.exampace.core.QuizQuestion
import app.exampace.core.SourcePage
import app.exampace.data.Profile
import app.exampace.data.ReportKind
import app.exampace.data.StudyDatabase
import app.exampace.data.StudyRepository
import app.exampace.data.StudyServices
import app.exampace.data.StudySetContent
import app.exampace.data.Subject
import app.exampace.data.TutorQuestion
import app.exampace.data.TutorReply
import app.exampace.store.Offer
import app.exampace.store.Offers
import app.exampace.store.PlanKind
import app.exampace.store.ProPlan
import app.exampace.store.Store
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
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
    var bonuses = 0
    var tutor: (TutorQuestion) -> TutorReply = { TutorReply("It happens in the cytosol.", listOf(it.passages.first().pageNumber)) }

    override suspend fun makeSet(title: String, pages: List<SourcePage>, learner: Learner) =
        StudySetContent.parse(content(title, pages, 20), pages).also { learners += learner }
    override suspend fun makeExam(title: String, pages: List<SourcePage>, learner: Learner): List<QuizQuestion> =
        StudySetContent.parse(content(title, pages, 40), pages).questions

    override suspend fun askTutor(question: TutorQuestion): TutorReply {
        asked += question
        return tutor(question)
    }

    override suspend fun addBonusReplies() { bonuses++ }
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
    sampleJson = { context.assets.open("sample_set.json").bufferedReader().use { it.readText() } },
    background = CoroutineScope(Dispatchers.Unconfined),
    clock = clock,
)
