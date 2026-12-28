package app.exampace.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.exampace.core.DayPhase
import app.exampace.core.Planner
import app.exampace.core.Rating
import app.exampace.core.Readiness
import app.exampace.core.SourcePage
import app.exampace.core.StudyPlan
import app.exampace.core.StudyRules
import app.exampace.data.Card
import app.exampace.data.FullSet
import app.exampace.data.PageReader
import app.exampace.data.Profile
import app.exampace.data.Question
import app.exampace.data.StudyData
import app.exampace.data.StudyDay
import app.exampace.data.StudyException
import app.exampace.data.StudyRepository
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Loading : Screen
    data object Welcome : Screen
    data class Ready(val study: StudyState) : Screen
}

data class StudyState(
    val profile: Profile,
    val data: StudyData,
    val today: LocalDate,
    val now: Instant,
    val plan: StudyPlan,
    val readiness: Readiness,
    val streak: Int,
    val setsLeft: Int,
) {
    val sets get() = data.sets
    val day: StudyDay? = data.days.firstOrNull { it.date == today }
    val dueCards: List<Card> = StudyRules.dueCards(sets.flatMap { it.cards }, now) { it.due }.session
    val daysLeft: Long? = profile.goal.examDate?.let { ChronoUnit.DAYS.between(today, it) }

    /** Today's planned topic first. With nothing left to learn, the topic with the weakest quizzes. */
    val quizSet: FullSet? = run {
        val withQuestions = sets.filter { it.usableQuestions.isNotEmpty() }
        val planned = plan.days.firstOrNull { it.date == today && it.phase == DayPhase.LEARN }?.topicIds.orEmpty()
        planned.firstNotNullOfOrNull { id -> withQuestions.firstOrNull { it.set.id == id } }
            ?: withQuestions.minByOrNull { accuracy(it.set.id) ?: -1.0 }
    }

    fun accuracy(setId: String): Double? {
        val results = data.quizResults.filter { it.setId == setId }
        val total = results.sumOf { it.total }
        return if (total == 0) null else results.sumOf { it.correct }.toDouble() / total
    }
}

data class CardSession(val queue: List<Card>, val total: Int, val remembered: Int = 0, val flipped: Boolean = false) {
    val card get() = queue.firstOrNull()
}

data class QuizSession(
    val setId: String,
    val title: String,
    val questions: List<Question>,
    val index: Int = 0,
    val chosen: Int? = null,
    val correct: Int = 0,
    val answered: Int = 0,
    val finished: Boolean = false,
) {
    val question get() = questions.getOrNull(index)
}

data class NewSet(
    val title: String = "",
    val sourceName: String = "",
    val pages: List<SourcePage> = emptyList(),
    val reading: Boolean = false,
    val creating: Boolean = false,
    val error: String? = null,
    val createdId: String? = null,
)

class StudyViewModel(private val repository: StudyRepository, private val pageReader: PageReader) : ViewModel() {
    val today: LocalDate get() = repository.today()
    private val now = MutableStateFlow(repository.clock.instant())

    val screen: StateFlow<Screen> = combine(repository.data, now) { data, _ ->
        val profile = data.profile ?: return@combine Screen.Welcome
        val instant = repository.clock.instant()
        val today = repository.today()
        val topics = data.sets.map { it.topic }
        Screen.Ready(
            StudyState(
                profile = profile,
                data = data,
                today = today,
                now = instant,
                plan = Planner.plan(profile.goal.toCore(), topics, today),
                readiness = StudyRules.readiness(
                    data.sets.flatMap { set -> set.cards.map { it.memory() } }, data.quizResults.map { it.toCore() }, topics, instant,
                ),
                streak = StudyRules.streak(data.days.filter { it.finished }.map { it.date }.toSet(), today),
                setsLeft = repository.setsLeft(profile),
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Screen.Loading)

    val cards = MutableStateFlow<CardSession?>(null)
    val quiz = MutableStateFlow<QuizSession?>(null)
    val newSet = MutableStateFlow(NewSet())
    private var newSetWork: Job? = null

    /** Called whenever the app comes to the front, because the date may have changed. */
    fun refresh() {
        now.value = repository.clock.instant()
        viewModelScope.launch { repository.startDay() }
    }

    fun start(profile: Profile, withSample: Boolean) = viewModelScope.launch {
        repository.saveProfile(profile)
        if (withSample) repository.addSample() else repository.startDay()
    }

    fun addSample() = viewModelScope.launch { repository.addSample() }
    fun updateProfile(change: (Profile) -> Profile) = viewModelScope.launch { repository.updateProfile(change) }

    // Flashcards

    fun startCards(cards: List<Card>) {
        this.cards.value = CardSession(cards, cards.size)
    }

    fun flip() = cards.update { it?.copy(flipped = true) }

    fun rate(rating: Rating) {
        val session = cards.value ?: return
        val card = session.card ?: return
        val rest = session.queue.drop(1)
        cards.value = session.copy(
            queue = if (rating == Rating.AGAIN) rest + card else rest,
            remembered = session.remembered + if (rating == Rating.AGAIN) 0 else 1,
            flipped = false,
        )
        viewModelScope.launch { repository.rateCard(card.id, rating) }
    }

    // Quiz

    fun startQuiz(set: FullSet) {
        val byId = set.questions.associateBy { it.id }
        val picked = StudyRules.pickQuiz(set.questions.sortedBy { it.position }.map { it.toCore() })
        quiz.value = QuizSession(set.set.id, set.set.title, picked.map { byId.getValue(it.id) })
    }

    fun answer(choice: Int) {
        val session = quiz.value ?: return
        val question = session.question ?: return
        if (session.chosen != null) return
        val right = choice == question.correctIndex
        quiz.value = session.copy(chosen = choice, answered = session.answered + 1, correct = session.correct + if (right) 1 else 0)
        viewModelScope.launch { repository.answerQuestion(question.id, right) }
    }

    fun nextQuestion() {
        val session = quiz.value ?: return
        advance(session.copy(index = session.index + 1, chosen = null))
    }

    /** A reported question does not count in the result, even when it was already answered. */
    fun reportQuestion() {
        val session = quiz.value ?: return
        val question = session.question ?: return
        val wasRight = session.chosen == question.correctIndex
        viewModelScope.launch { repository.reportQuestion(question.id) }
        advance(
            session.copy(
                questions = session.questions - question,
                chosen = null,
                answered = session.answered - if (session.chosen != null) 1 else 0,
                correct = session.correct - if (wasRight) 1 else 0,
            ),
        )
    }

    private fun advance(session: QuizSession) {
        val finished = session.index >= session.questions.size
        quiz.value = session.copy(finished = finished)
        if (finished && session.answered > 0) {
            viewModelScope.launch { repository.finishQuiz(session.setId, session.correct, session.answered) }
        }
    }

    // New study set

    fun resetNewSet() {
        newSetWork?.cancel()
        newSet.value = NewSet()
    }

    fun readPdf(uri: Uri) = read {
        val name = pageReader.fileName(uri)
        NewSet(name.removeSuffix(".pdf").replace('_', ' '), name, pageReader.readPdf(uri))
    }

    fun readPhotos(uris: List<Uri>) = read {
        NewSet("", if (uris.size == 1) "Photo" else "${uris.size} photos", pageReader.readPhotos(uris))
    }

    private fun read(block: suspend () -> NewSet) {
        newSetWork?.cancel()
        newSetWork = viewModelScope.launch {
            newSet.value = NewSet(reading = true)
            newSet.value = try {
                block()
            } catch (e: StudyException) {
                NewSet(error = e.message)
            }
        }
    }

    fun createSet(title: String, sourceName: String, pages: List<SourcePage>) {
        if (newSet.value.creating) return
        newSetWork = viewModelScope.launch {
            newSet.update { it.copy(creating = true, error = null) }
            try {
                val id = repository.createSet(title.trim(), sourceName, pages.filter { it.text.length >= PageReader.MIN_PAGE_TEXT })
                newSet.value = NewSet(createdId = id)
            } catch (e: StudyException) {
                newSet.update { it.copy(creating = false, error = e.message) }
            }
        }
    }

    // Editing

    fun editCard(id: String, front: String, back: String) = viewModelScope.launch { repository.editCard(id, front, back) }
    fun deleteCard(id: String) = viewModelScope.launch { repository.deleteCard(id) }
    fun updateQuestion(question: Question) = viewModelScope.launch { repository.updateQuestion(question) }
    fun deleteQuestion(id: String) = viewModelScope.launch { repository.deleteQuestion(id) }
    fun updateNote(note: app.exampace.data.Note) = viewModelScope.launch { repository.updateNote(note) }
    fun setCovered(id: String, covered: Boolean) = viewModelScope.launch { repository.setCovered(id, covered) }
    fun deleteSet(id: String) = viewModelScope.launch { repository.deleteSet(id) }

    fun recordExam(result: String, readiness: Int, nextExam: LocalDate?) =
        viewModelScope.launch { repository.recordExam(result, readiness, nextExam) }

    fun deleteEverything() = viewModelScope.launch { repository.deleteEverything() }
    suspend fun exportJson() = repository.exportJson()
}
