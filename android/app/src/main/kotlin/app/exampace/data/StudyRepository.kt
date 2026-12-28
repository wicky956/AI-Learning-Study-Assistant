package app.exampace.data

import androidx.room.withTransaction
import app.exampace.core.Fsrs
import app.exampace.core.Rating
import app.exampace.core.SourcePage
import app.exampace.core.StudyRules
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class StudyData(
    val profile: Profile?,
    val sets: List<FullSet>,
    val quizResults: List<QuizResultRow>,
    val days: List<StudyDay>,
    val examResults: List<ExamResult>,
)

class StudyRepository(
    private val db: StudyDatabase,
    private val source: StudySetSource,
    private val sampleJson: () -> String,
    val clock: Clock = Clock.systemDefaultZone(),
) {
    private val dao = db.dao()
    private val fsrs = Fsrs()

    val data: Flow<StudyData> = combine(
        dao.watchProfile(), dao.watchSets(), dao.watchQuizResults(), dao.watchDays(), dao.watchExamResults(),
        ::StudyData,
    )

    fun today(): LocalDate = LocalDate.now(clock)

    suspend fun saveProfile(profile: Profile) = dao.saveProfile(profile)

    suspend fun updateProfile(change: (Profile) -> Profile) = db.withTransaction {
        dao.profile()?.let { dao.saveProfile(change(it)) }
    }

    /**
     * Sets today's work. The target is fixed once the student has started, so a card that is
     * rated Again, or a set added at noon, does not move the finish line.
     */
    suspend fun startDay() = db.withTransaction {
        val today = today()
        val day = dao.day(today)
        if (day != null && (day.cardsReviewed > 0 || day.quizzesFinished > 0)) return@withTransaction
        val sets = dao.sets()
        val due = StudyRules.dueCards(sets.flatMap { it.cards }, clock.instant()) { it.due }
        dao.saveDay(StudyDay(today, due.session.size, quizNeeded = sets.any { it.usableQuestions.isNotEmpty() }))
    }

    fun setsLeft(profile: Profile): Int {
        val used = if (profile.usageMonth == YearMonth.from(today()).toString()) profile.setsThisMonth else 0
        return (FREE_SETS_PER_MONTH - used).coerceAtLeast(0)
    }

    /** Returns the id of the new set. */
    suspend fun createSet(title: String, sourceName: String, pages: List<SourcePage>): String {
        val profile = dao.profile() ?: error("No profile yet")
        if (setsLeft(profile) == 0) {
            throw StudyException("You have made $FREE_SETS_PER_MONTH sets this month. You can still study all of them.")
        }
        val content = source.create(title, pages)
        if (content.cards.isEmpty() && content.questions.isEmpty()) {
            throw StudyException("There wasn't enough in these pages to make cards or questions. Try more pages.")
        }
        val id = save(content, title.ifBlank { content.title }.ifBlank { "Study set" }, sourceName, sample = false)
        updateProfile {
            it.copy(
                usageMonth = YearMonth.from(today()).toString(),
                setsThisMonth = FREE_SETS_PER_MONTH - setsLeft(it) + 1,
            )
        }
        startDay()
        return id
    }

    suspend fun addSample(): String {
        dao.sets().firstOrNull { it.set.sample }?.let { return it.set.id }
        val json = JSONObject(sampleJson())
        val content = StudySetContent.parse(json, StudySetContent.parsePages(json))
        val id = save(content, content.title, json.getString("sourceName"), sample = true)
        startDay()
        return id
    }

    private suspend fun save(content: StudySetContent, title: String, sourceName: String, sample: Boolean): String {
        val id = UUID.randomUUID().toString()
        val now = clock.instant()
        db.withTransaction {
            dao.insertSet(StudySet(id, title, sourceName, now, sample = sample))
            dao.insertPages(content.pages.map { Page(id, it.pageNumber, it.text) })
            dao.insertNotes(content.notes.mapIndexed { i, n -> Note("$id-n$i", id, i, n.heading, n.bullets, n.sourcePage) })
            dao.insertCards(content.cards.mapIndexed { i, c -> Card("$id-c$i", id, i, c.front, c.back, c.sourcePage, due = now) })
            dao.insertQuestions(
                content.questions.mapIndexed { i, q ->
                    Question("$id-q$i", id, i, q.question, q.choices, q.correctIndex, q.explanation, q.sourcePage, q.supportingQuote)
                },
            )
        }
        return id
    }

    suspend fun rateCard(cardId: String, rating: Rating) = db.withTransaction {
        val card = dao.card(cardId) ?: return@withTransaction
        dao.updateCard(card.with(fsrs.review(card.memory(), rating, clock.instant())))
        // A card rated Again comes back in the same session, and counts once it is remembered.
        if (rating != Rating.AGAIN) progress(points = POINTS_PER_CARD) { it.copy(cardsReviewed = it.cardsReviewed + 1) }
    }

    suspend fun answerQuestion(questionId: String, correct: Boolean) = db.withTransaction {
        val q = dao.question(questionId) ?: return@withTransaction
        dao.updateQuestion(q.copy(timesAnswered = q.timesAnswered + 1, lastAnswerCorrect = correct))
    }

    suspend fun finishQuiz(setId: String, correct: Int, total: Int) = db.withTransaction {
        dao.addQuizResult(QuizResultRow(setId = setId, correct = correct, total = total, finishedAt = clock.instant()))
        dao.setCovered(setId, true)
        progress(points = correct * POINTS_PER_CORRECT_ANSWER) { it.copy(quizzesFinished = it.quizzesFinished + 1) }
    }

    private suspend fun progress(points: Int, change: (StudyDay) -> StudyDay) {
        val today = today()
        val before = dao.day(today) ?: StudyDay(today, cardTarget = 0, quizNeeded = true)
        val changed = change(before)
        val finishedNow = !before.finished && changed.progress().complete
        dao.saveDay(changed.copy(finished = before.finished || finishedNow))
        val earned = points + if (finishedNow) POINTS_PER_DAILY_PLAN else 0
        updateProfile { it.copy(points = it.points + earned) }
    }

    /** The question leaves practice at once and stays out. */
    suspend fun reportQuestion(id: String) = db.withTransaction {
        dao.question(id)?.let { dao.updateQuestion(it.copy(reported = true)) }
    }

    suspend fun updateQuestion(question: Question) = dao.updateQuestion(question)
    suspend fun deleteQuestion(id: String) = dao.deleteQuestion(id)

    suspend fun editCard(id: String, front: String, back: String) = db.withTransaction {
        dao.card(id)?.let { dao.updateCard(it.copy(front = front, back = back)) }
    }

    suspend fun deleteCard(id: String) = dao.deleteCard(id)
    suspend fun updateNote(note: Note) = dao.updateNote(note)
    suspend fun setCovered(id: String, covered: Boolean) = dao.setCovered(id, covered)

    suspend fun deleteSet(id: String) {
        dao.deleteSet(id)
        startDay()
    }

    suspend fun recordExam(result: String, readiness: Int, nextExam: LocalDate?) = db.withTransaction {
        val profile = dao.profile() ?: return@withTransaction
        val examDate = profile.goal.examDate ?: return@withTransaction
        dao.addExamResult(ExamResult(subject = profile.goal.subject, examDate = examDate, readiness = readiness, result = result))
        dao.saveProfile(profile.copy(goal = profile.goal.copy(examDate = nextExam, startedOn = today())))
    }

    suspend fun exportJson(): String {
        val sets = dao.sets().map { full ->
            JSONObject()
                .put("title", full.set.title)
                .put("source", full.set.sourceName)
                .put("notes", JSONArray(full.notes.sortedBy { it.position }.map {
                    JSONObject().put("heading", it.heading).put("bullets", JSONArray(it.bullets)).put("page", it.sourcePage)
                }))
                .put("cards", JSONArray(full.cards.sortedBy { it.position }.map {
                    JSONObject().put("front", it.front).put("back", it.back).put("page", it.sourcePage).put("due", it.due.toString())
                }))
                .put("questions", JSONArray(full.usableQuestions.sortedBy { it.position }.map {
                    JSONObject().put("question", it.question).put("choices", JSONArray(it.choices))
                        .put("answer", it.choices[it.correctIndex]).put("explanation", it.explanation).put("page", it.sourcePage)
                }))
        }
        return JSONObject().put("exportedAt", clock.instant().toString()).put("studySets", JSONArray(sets)).toString(2)
    }

    /** The real monthly limit belongs on the server. This one only guides the student. */
    suspend fun deleteEverything() = withContext(Dispatchers.IO) { db.clearAllTables() }

    companion object {
        const val FREE_SETS_PER_MONTH = 3
        const val POINTS_PER_CARD = 1
        const val POINTS_PER_CORRECT_ANSWER = 2
        const val POINTS_PER_DAILY_PLAN = 20
    }
}
