package app.exampace

import android.content.Context
import androidx.room.Room
import app.exampace.data.Goal
import app.exampace.data.Profile
import app.exampace.data.StudyDatabase
import app.exampace.data.StudyRepository
import app.exampace.data.StudySetContent
import app.exampace.data.StudySetSource
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.json.JSONArray
import org.json.JSONObject

class TestClock(var time: Instant = Instant.parse("2026-12-28T10:00:00Z")) : Clock() {
    override fun instant() = time
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = error("not used")
    fun advance(duration: Duration) { time = time.plus(duration) }
}

val START: LocalDate = LocalDate.of(2026, 12, 28)

fun profile(examDate: LocalDate? = START.plusDays(10)) =
    Profile(age = 20, goal = Goal("Biology", examDate, 25, START), reminderOn = false, reminderHour = 19, reminderMinute = 0)

/** Stands in for the server: five cards and twenty questions, all quoting the page they came from. */
val fakeServer = StudySetSource { title, pages ->
    val page = pages.first()
    val quote = page.text.split(" ").take(5).joinToString(" ")
    val json = JSONObject()
        .put("title", title)
        .put("notes", JSONArray())
        .put("flashcards", JSONArray((1..5).map {
            JSONObject().put("front", "Front $it").put("back", "Back $it").put("sourcePage", page.pageNumber).put("supportingQuote", quote)
        }))
        .put("quizQuestions", JSONArray((1..20).map {
            JSONObject().put("question", "Question $it").put("choices", JSONArray(listOf("a", "b", "c", "d"))).put("correctIndex", 0)
                .put("explanation", "Because.").put("sourcePage", page.pageNumber).put("supportingQuote", quote)
        }))
    StudySetContent.parse(json, pages)
}

fun repository(context: Context, clock: Clock, source: StudySetSource = fakeServer) = StudyRepository(
    db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).allowMainThreadQueries().build(),
    source = source,
    sampleJson = { context.assets.open("sample_set.json").bufferedReader().use { it.readText() } },
    clock = clock,
)
