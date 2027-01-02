package app.learnstead.ui

import android.app.Activity
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.learnstead.account.AccountState
import app.learnstead.account.Accounts
import app.learnstead.core.FREE_SUBJECTS
import app.learnstead.core.Learner
import app.learnstead.core.PathStep
import app.learnstead.core.Planner
import app.learnstead.core.Rating
import app.learnstead.core.Readiness
import app.learnstead.core.Skill
import app.learnstead.core.SkillCheck
import app.learnstead.core.SourcePage
import app.learnstead.core.StudyPath
import app.learnstead.core.StudyPlan
import app.learnstead.core.StudyRules
import app.learnstead.core.TopicNames
import app.learnstead.core.Use
import app.learnstead.data.Card
import app.learnstead.data.FullExam
import app.learnstead.data.FullSet
import app.learnstead.data.Message
import app.learnstead.data.MistakeTopic
import app.learnstead.data.Outcome
import app.learnstead.data.Page
import app.learnstead.data.PageReader
import app.learnstead.data.PathTopic
import app.learnstead.data.Profile
import app.learnstead.data.Question
import app.learnstead.data.QuizResultRow
import app.learnstead.data.SetProgress
import app.learnstead.data.StudyData
import app.learnstead.data.StudyDay
import app.learnstead.data.StudyException
import app.learnstead.data.StudyRepository
import app.learnstead.data.Subject
import app.learnstead.data.SubjectRecord
import app.learnstead.data.TutorMode
import app.learnstead.data.Work
import app.learnstead.data.WorkKind
import app.learnstead.data.freeLessonUsed
import app.learnstead.data.mistakeTopics
import app.learnstead.data.progressOf
import app.learnstead.data.toCore
import app.learnstead.data.withoutLesson
import app.learnstead.focus.FocusTimer
import app.learnstead.lecture.Heard
import app.learnstead.lecture.Lecture
import app.learnstead.lecture.Recorder
import app.learnstead.lecture.Spoken
import app.learnstead.lecture.Transcriber
import app.learnstead.store.Store
import app.learnstead.work.Busy
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Loading : Screen
    data object Welcome : Screen
    data class Ready(val study: StudyState) : Screen
}

/** What the screens show: everything about the open subject, worked out from the saved data. */
data class StudyState(
    val profile: Profile,
    val subject: Subject,
    val data: StudyData,
    val today: LocalDate,
    val now: Instant,
    val isPro: Boolean,
    val streak: Int,
    val setsLeft: Int,
    val repliesLeft: Int,
    val examsLeft: Int,
    private val allPathsLeft: Int,
    val startTestsLeft: Int,
    private val allTopicsLeft: Int,
    val extrasLeft: Int,
    val solvesLeft: Int,
    val papersLeft: Int,
    val podcastsLeft: Int,
    val lecturesLeft: Int,
) {
    val sets: List<FullSet> = data.setsOf(subject.id)
    val folders: List<String> = sets.map { it.set.folder }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
    val quizResults: List<QuizResultRow> = data.quizResults.filter { it.subjectId == subject.id }
    val exams: List<FullExam> = data.exams.filter { it.exam.subjectId == subject.id }
    val works: List<Work> = data.works.filter { it.subjectId == subject.id }
    fun worksOf(kind: WorkKind) = works.filter { it.kind == kind }
    val messages: List<Message> = data.messages.filter { it.subjectId == subject.id }
    val readiness: Readiness = data.readiness(subject.id, now)
    val mastery: Map<String, Double> = sets.associate { it.set.id to it.mastery(now) }

    /** The AI Study Path, in the order of the course. */
    val path: List<PathTopic> = data.pathOf(subject.id)
    /** Without Pro each subject has one topic list and one lesson from the AI. */
    val pathsLeft: Int = if (isPro || path.isEmpty()) allPathsLeft else 0
    val topicsLeft: Int = if (isPro || !freeLessonUsed(path, sets)) allTopicsLeft else 0
    val topicsDone: Int = path.count { topic -> sets.any { it.set.id == topic.setId && it.set.covered } }

    /** Topics without a lesson, in the order in which the student should learn them. */
    private val openTopics: List<PathTopic> = path.withoutLesson(sets).let { open ->
        StudyPath.order(open.map { PathStep(it.id, made = false, it.known) }).map { step -> open.first { it.id == step.id } }
    }
    val nextTopic: PathTopic? = openTopics.firstOrNull()
    val freeTopicUsed: Boolean = !isPro && topicsLeft == 0

    /** The free lesson is also one of the free sets. */
    val canStartTopic: Boolean = topicsLeft > 0 && (isPro || setsLeft > 0)

    /** Titles for the plan, which also names topics that have no lesson yet. */
    val topicTitles: Map<String, String> = sets.associate { it.set.id to it.set.title } + path.associate { it.id to it.title }

    val plan: StudyPlan = (sets.map { it.topic } + openTopics.take(if (isPro) openTopics.size else if (canStartTopic) 1 else 0).map { it.toCore() }).let { topics ->
        // Topics without a lesson come after weak ones that the student has started.
        val known = openTopics.associate { it.id to 0.5 } + mastery
        if (isPro) Planner.personalPlan(subject.toCore(), topics, known, today) else Planner.plan(subject.toCore(), topics, today)
    }
    val day: StudyDay? = data.days.firstOrNull { it.date == today && it.subjectId == subject.id }
    val dueCards: List<Card> = StudyRules.dueCards(sets.flatMap { it.cards }, now) { it.due }.session
    val daysLeft: Long? = subject.examDate?.let { ChronoUnit.DAYS.between(today, it) }

    private val readinessHistory = data.readinessDays.filter { it.subjectId == subject.id }.associate { it.date to it.value }
    val predictedReadiness: Int? = subject.examDate?.let {
        StudyRules.predictReadiness(readinessHistory + (today to readiness.overall), today, it)
    }

    val record: SubjectRecord = data.recordOf(subject)

    /** From 1 to 5 in this subject. Each badge is one step. */
    val level: Int = levelWith(record.badges.size)

    /** The first topic that is started and not done yet. */
    val begun: FullSet? = path.firstNotNullOfOrNull { topic -> sets.firstOrNull { it.set.id == topic.setId && !it.set.covered } }

    /** What the student has done in each set. */
    val progress: Map<String, SetProgress> = sets.associate { it.set.id to progressOf(it) }

    /** What the student brought in, without the lessons of the class. */
    val ownSets: List<FullSet> = sets.filter { full -> !full.set.aiWritten && path.none { it.setId == full.set.id } }

    /** How much of each topic is done, in the order of the list. A topic without a lesson counts as 0. */
    val courseParts: List<Float> = (if (path.isEmpty()) ownSets.reversed().map { progress[it.set.id] } else path.map { progress[it.setId] }).map { it?.part ?: 0f }

    /** The whole course from 0 to 1. */
    val courseDone: Float = if (courseParts.isEmpty()) 0f else courseParts.average().toFloat()

    /** A line under a name: the class, or the reason to learn. */
    val stageText: String = subject.stage?.label ?: subject.level.label

    /** Today's planned topic first. With nothing planned, the topic the student knows least. */
    val quizSet: FullSet? = run {
        val withQuestions = sets.filter { it.usableQuestions.isNotEmpty() }
        val planned = plan.days.firstOrNull { it.date == today }?.topicIds.orEmpty()
        planned.firstNotNullOfOrNull { id -> withQuestions.firstOrNull { it.set.id == id } }
            ?: withQuestions.minByOrNull { mastery.getValue(it.set.id) }
    }

    /** The practised topic with the lowest result, once there is one that needs work. */
    val weakSets: List<FullSet> = sets.filter { set -> set.questions.any { it.timesAnswered > 0 } || set.cards.any { it.lastReview != null } }
        .filter { mastery.getValue(it.set.id) < StudyRules.MASTERED }
        .sortedBy { mastery.getValue(it.set.id) }
    val weakestSet: FullSet? = weakSets.firstOrNull()

    val mistakes: List<MistakeTopic> by lazy { mistakeTopics(sets) }

    fun accuracy(setId: String): Double? {
        val results = quizResults.filter { it.setId == setId }
        val total = results.sumOf { it.total }
        return if (total == 0) null else results.sumOf { it.correct }.toDouble() / total
    }
}

const val TOP_LEVEL = 5
fun levelWith(badges: Int) = (badges + 1).coerceAtMost(TOP_LEVEL)

/** Why the upgrade screen is open, so that it can start with what the student needs. */
enum class UpgradeReason(val text: String) {
    MENU("Study with everything Learnstead has."),
    FIRST_QUIZ("You finished a quiz from your own material. Pro makes many more."),
    WHY("Learn the reason behind every answer."),
    SETS("You have used this month's free AI lessons."),
    REPLIES("You have used this month's free tutor replies."),
    EXAM("You have used your free practice exam."),
    SUBJECT("The free version has $FREE_SUBJECTS subjects. Pro opens all of them."),
    SOLVE("Get every homework question explained step by step."),
    PAPER("Write more tests and get every answer graded."),
    PODCAST("Listen to all your study sets."),
    LECTURE("Turn whole lectures into study sets."),
    PATH("Let the AI teach you the whole course."),
    MONTH_BEFORE("Your exam is less than a month away."),
    TWO_WEEKS_BEFORE("Your exam is less than two weeks away."),
}

data class CardSession(
    val queue: List<Card>,
    val total: Int,
    val remembered: Int = 0,
    val flipped: Boolean = false,
    /** Null for cards from several sets. */
    val setId: String? = null,
) {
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
    /** Right answers since the last mistake. */
    val inARow: Int = 0,
    val outcome: Outcome = Outcome(),
    /** Only questions the student missed before. */
    val retry: Boolean = false,
    val finished: Boolean = false,
) {
    val question get() = questions.getOrNull(index)
}

/** The AI's explanation of one wrong answer, shown in the quiz itself. */
data class Why(val questionId: String = "", val waiting: Boolean = false, val reply: Message? = null, val error: Problem? = null)

data class NewSet(
    val title: String = "",
    val sourceName: String = "",
    val pages: List<SourcePage> = emptyList(),
    val reading: Boolean = false,
    val creating: Boolean = false,
    val error: Problem? = null,
    val createdId: String? = null,
    /** While a lecture is written down: the last words, or the language is still coming. */
    val heard: String = "",
    val lecturing: Boolean = false,
    val downloading: Boolean = false,
    /** How much of the download or the recording is done, from 0 to 1. */
    val part: Float = 0f,
    val lecture: Uri? = null,
    /** What was read in photos. The student can change it before it is used. */
    val photographed: List<app.learnstead.data.PhotoPage> = emptyList(),
)

/** The text of a photographed contents page. The student checks it before it is used. */
data class Contents(val reading: Boolean = false, val text: String = "", val error: Problem? = null)

class StudyViewModel(
    private val repository: StudyRepository,
    private val pageReader: PageReader,
    private val store: Store,
    /** Null when this build cannot sign in with Google. */
    private val accounts: Accounts? = null,
    val focusTimer: FocusTimer = FocusTimer(),
    /** Null when nothing can be recorded. */
    val recorder: Recorder? = null,
    val transcriber: Transcriber? = null,
) : ViewModel() {
    val today: LocalDate get() = repository.today()
    private val now = MutableStateFlow(repository.clock.instant())

    val screen: StateFlow<Screen> = combine(repository.data, now, store.pro) { data, _, pro ->
        val profile = data.profile ?: return@combine Screen.Welcome
        val subject = data.subjects.firstOrNull { it.id == profile.subjectId } ?: return@combine Screen.Loading
        Screen.Ready(
            StudyState(
                profile = profile,
                subject = subject,
                data = data,
                today = repository.today(),
                now = repository.clock.instant(),
                isPro = pro != null,
                streak = StudyRules.streak(data.streakDays, repository.today()),
                setsLeft = repository.left(Use.SETS, profile),
                repliesLeft = repository.left(Use.REPLIES, profile),
                examsLeft = repository.left(Use.EXAMS, profile),
                allPathsLeft = repository.left(Use.PATHS, profile),
                startTestsLeft = repository.left(Use.START_TESTS, profile),
                allTopicsLeft = repository.left(Use.TOPICS, profile),
                extrasLeft = repository.left(Use.EXTRAS, profile),
                solvesLeft = repository.left(Use.SOLVES, profile),
                papersLeft = repository.left(Use.PAPERS, profile),
                podcastsLeft = repository.left(Use.PODCASTS, profile),
                lecturesLeft = repository.left(Use.LECTURES, profile),
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Screen.Loading)

    /** Set when the upgrade screen should open by itself. */
    val upgrade = MutableStateFlow<UpgradeReason?>(null)
    val tutor = TutorSession(repository, viewModelScope)
    val exam = ExamSession(repository, viewModelScope)
    val path = PathSession(repository, viewModelScope)
    val solve = Tool(viewModelScope)
    val written = Tool(viewModelScope)
    val paper = Tool(viewModelScope)
    val podcast = Tool(viewModelScope)
    val cards = MutableStateFlow<CardSession?>(null)
    val quiz = MutableStateFlow<QuizSession?>(null)
    val blanks = MutableStateFlow<BlankSession?>(null)
    val match = MutableStateFlow<MatchSession?>(null)
    val newSet = MutableStateFlow(NewSet())
    private var newSetWork: Job? = null

    /** Called whenever the app comes to the front, because the date or the plan may have changed. */
    fun refresh() {
        now.value = repository.clock.instant()
        store.refresh()
        checkFocus()
        viewModelScope.launch {
            repository.startDay()
            launch { repository.nameOldSets(); repository.fillProgress() }
            val state = screen.first { it != Screen.Loading } as? Screen.Ready ?: return@launch
            launch { accounts?.check(state.study.profile.age) }
            val daysLeft = state.study.daysLeft ?: return@launch
            // A student who has only just started should see the app first.
            val subject = state.study.subject
            if (subject.createdAt.atZone(repository.clock.zone).toLocalDate() == state.study.today) return@launch
            when (daysLeft) {
                in 1..14 -> suggestUpgrade(UpgradeReason.TWO_WEEKS_BEFORE, subject.id)
                in 15..30 -> suggestUpgrade(UpgradeReason.MONTH_BEFORE, subject.id)
            }
        }
    }

    /** Opens the upgrade screen by itself, once for each reason, and never for Pro. */
    private suspend fun suggestUpgrade(reason: UpgradeReason, subjectId: String = "") {
        if (store.pro.value == null && repository.firstTime(reason.name + subjectId)) upgrade.value = reason
    }

    /** The first subject. The topics are made at once, so that the class can begin. */
    fun start(profile: Profile, subject: Subject) = viewModelScope.launch {
        repository.createProfile(profile, subject)
        repository.startDay()
        planTopics(subject)
    }

    /** Someone who knows a little or a lot gets a few questions with the topics, to find the place to begin. */
    private fun planTopics(subject: Subject) = path.makeTopics("", "", check = subject.skill != Skill.BEGINNER)
    fun planTopics() { (screen.value as? Screen.Ready)?.let { planTopics(it.study.subject) } }

    fun addSample(onReady: (String) -> Unit) = viewModelScope.launch { onReady(repository.addSample()) }
    fun updateProfile(change: (Profile) -> Profile) = viewModelScope.launch { repository.updateProfile(change) }
    fun updateSubject(change: (Subject) -> Subject) = viewModelScope.launch { repository.updateSubject(change) }

    fun addSubject(subject: Subject) = viewModelScope.launch {
        // The first list of a new subject. The screen can still show the old one.
        if (repository.addSubject(subject) && repository.data.first().profile?.let { repository.left(Use.PATHS, it) } != 0) planTopics(subject)
    }

    fun newSubject(name: String, learner: Learner) = Subject(
        UUID.randomUUID().toString(), name.trim(), null, DAILY_MINUTES[2], today, repository.clock.instant(),
        learner.level, learner.skill, learner.aim, stage = learner.stage,
    )

    /** A skill that the student sets by hand is checked again with the next answers. */
    fun setLearner(learner: Learner) = updateSubject {
        val check = if (learner.skill == it.skill) it.skillCheck else SkillCheck(learner.skill)
        it.copy(level = learner.level, aim = learner.aim, stage = learner.stage).with(check)
    }

    fun selectSubject(id: String) = viewModelScope.launch { repository.selectSubject(id) }
    fun deleteSubject(id: String) = viewModelScope.launch { repository.deleteSubject(id) }

    // Saved progress

    val account: StateFlow<AccountState>? = accounts?.state

    /** With an [age] in the welcome steps, before there is a profile. */
    fun signIn(activity: Activity, age: Int? = null) = viewModelScope.launch { accounts?.signIn(activity, age) }
    fun saveNow() = viewModelScope.launch { accounts?.saveNow() }
    fun signOut(activity: Activity) = viewModelScope.launch { accounts?.signOut(activity) }
    fun deleteSavedProgress() = viewModelScope.launch { accounts?.delete() }

    fun chooseProgress(useSaved: Boolean) = viewModelScope.launch {
        val age = (screen.value as? Screen.Ready)?.study?.profile?.age ?: return@launch
        accounts?.choose(useSaved, age)
    }

    // Flashcards

    fun startCards(cards: List<Card>, setId: String? = null) {
        this.cards.value = CardSession(cards, cards.size, setId = setId)
    }

    /** The cards of one set that are due, or the next ones when none is. */
    fun startCards(set: FullSet) {
        val (due, later) = set.cards.sortedBy { it.due }.partition { !it.due.isAfter(repository.clock.instant()) }
        startCards(due.ifEmpty { later }.take(StudyRules.MAX_SESSION_CARDS), set.set.id)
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

    /** Only the missed questions of one topic. */
    fun startRetry(topic: MistakeTopic) {
        quiz.value = QuizSession(topic.setId, topic.title, topic.questions.shuffled().take(StudyRules.QUIZ_LENGTH), retry = true)
    }

    fun answer(choice: Int) {
        val session = quiz.value ?: return
        val question = session.question ?: return
        if (session.chosen != null) return
        val right = choice == question.correctIndex
        quiz.value = session.copy(
            chosen = choice,
            answered = session.answered + 1,
            correct = session.correct + if (right) 1 else 0,
            inARow = if (right) session.inARow + 1 else 0,
        )
        viewModelScope.launch { repository.answerQuestion(question.id, choice) }
    }

    fun nextQuestion() {
        val session = quiz.value ?: return
        // A second tap while the next question slides in must not skip it.
        if (session.chosen == null) return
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
                inARow = session.inARow - if (wasRight) 1 else 0,
            ),
        )
    }

    private fun advance(session: QuizSession) {
        val finished = session.index >= session.questions.size
        quiz.value = session.copy(finished = finished)
        why.value = Why() // The same question later can get another wrong answer, and then needs another reason.
        if (finished && session.answered > 0) {
            viewModelScope.launch {
                if (session.retry) {
                    repository.finishRetry(session.correct)
                    return@launch
                }
                val outcome = repository.finishQuiz(session.setId, session.correct, session.answered)
                quiz.update { if (it?.finished == true) it.copy(outcome = outcome) else it }
                offerLesson(session)
            }
        }
    }

    val why = MutableStateFlow(Why())

    /** Explains the answer just given. It counts as one reply of the tutor and also stays in the chat. */
    fun explainAnswer() {
        val session = quiz.value ?: return
        val question = session.question ?: return
        val chosen = session.chosen ?: return
        if (why.value.questionId == question.id && (why.value.waiting || why.value.reply != null)) return
        why.value = Why(question.id, waiting = true)
        viewModelScope.launch {
            val answer = try {
                val topic = MistakeTopic(session.setId, question.sourcePage, session.title, listOf(question.copy(lastChoice = chosen)))
                Why(question.id, reply = repository.askTutor("Explain why my answer was wrong: ${question.question}", TutorMode.MISTAKES, false, topic))
            } catch (e: StudyException) {
                Why(question.id, error = e.problem())
            }
            // The student may have gone on to the next question. The chat keeps the reply.
            why.update { if (it.questionId == question.id) answer else it }
        }
    }

    fun reportWhy() {
        val reply = why.value.reply ?: return
        why.update { it.copy(reply = reply.copy(reported = true)) }
        viewModelScope.launch { repository.reportMessage(reply) }
    }

    /** The finished quiz that ends with the offer of an AI lesson on the same pages. At most one a day. */
    val lessonOffer = MutableStateFlow<QuizSession?>(null)
    private var offeredFor: List<Question>? = null
    fun closeOffer() { lessonOffer.value = null }

    private suspend fun offerLesson(session: QuizSession) {
        val study = (screen.value as? Screen.Ready)?.study ?: return
        if (session.correct == session.answered || study.sets.none { it.set.id == session.setId && it.set.quick }) return
        if (study.isPro && study.setsLeft == 0) return
        if (repository.firstToday("LESSON_OFFER")) { lessonOffer.value = session; offeredFor = session.questions }
    }

    /** The same pages again, this time explained by the AI. */
    fun lessonFrom(full: FullSet, topicId: String?) {
        closeOffer()
        resetNewSet()
        createSet(full.set.title, full.set.sourceName, full.pages.sortedBy { it.number }.map { SourcePage(it.number, it.text) }, topicId = topicId)
    }

    /** When the student leaves the result of a quiz on their own material. After an AI topic, the board itself offers Pro. */
    fun leaveQuiz(set: FullSet?) {
        // One offer for one quiz is enough.
        val offered = lessonOffer.value != null || offeredFor == quiz.value?.questions
        closeOffer()
        if (offered || quiz.value?.finished != true || set == null || set.set.sample || set.set.aiWritten) return
        viewModelScope.launch { suggestUpgrade(UpgradeReason.FIRST_QUIZ) }
    }

    // Games

    fun startBlanks(set: FullSet) { blanks.value = BlankSession(set.set.id, set.set.title, blanksOf(set)) }
    fun answerBlank(text: String) = blanks.update { it?.answer(text) }

    fun nextBlank() {
        val before = blanks.value ?: return
        val after = before.next()
        blanks.value = after
        if (before.item != null && after.item == null) viewModelScope.launch { repository.finishRetry(after.correct) }
    }

    fun startMatch(set: FullSet) { match.value = MatchSession.of(set, matchTime()) }
    fun matchTime() = repository.clock.millis()

    fun pickMatch(id: String, left: Boolean) {
        val before = match.value ?: return
        val after = before.pick(id, left, matchTime())
        match.value = after
        if (before.seconds == null && after.seconds != null) viewModelScope.launch { repository.finishMatch(after.setId, after.pairs.size, after.seconds) }
    }

    // Focus timer

    /** Counts a session that has ended, also when that was while the app was closed. */
    fun checkFocus() = countFocus(focusTimer.check())
    fun stopFocus() = countFocus(focusTimer.stop())
    private fun countFocus(minutes: Int) { if (minutes > 0) viewModelScope.launch { repository.addFocus(minutes) } }

    // Solve, written tests, own papers and podcasts

    fun solve(question: String, photo: Uri?) = solve.run { repository.solve(question, photo?.let { pageReader.small(it) }) }
    fun makeWrittenTest(setId: String) = written.run { repository.makeWrittenTest(setId) }
    fun saveAnswers(id: String, answers: List<String>) = viewModelScope.launch { repository.saveAnswers(id, answers) }

    fun handIn(id: String, answers: List<String>) = written.run {
        if (answers.all { it.isBlank() }) throw StudyException("Write at least one answer first.")
        repository.saveAnswers(id, answers)
        repository.gradeTest(id)
        id
    }

    fun gradePaper(task: String, text: String, photos: List<Uri>) = paper.run { repository.gradePaper(task, text, photos.map { pageReader.small(it) }) }
    fun makePodcast(setId: String) = podcast.run { repository.makePodcast(setId) }
    fun deleteWork(id: String) = viewModelScope.launch { repository.deleteWork(id) }
    fun reportWork(work: Work) { repository.reportWork(work) }

    // New study set

    fun resetNewSet() {
        newSetWork?.cancel()
        newSet.value = NewSet()
    }

    fun readFile(uri: Uri) = read {
        val name = pageReader.fileName(uri)
        val title = name.replace(Regex("""\.(pdf|docx|pptx)$""", RegexOption.IGNORE_CASE), "").replace('_', ' ')
        // "scan 0012" tells nothing, so then the name comes from the pages.
        NewSet(if (TopicNames.isEmpty(title)) "" else title, name, pageReader.readFile(uri))
    }

    fun readPhotos(uris: List<Uri>, topic: String = "") = read {
        val read = pageReader.readPhotos(uris, "$topic ${subjectName()}")
        NewSet("", if (uris.size == 1) "Photo" else "${uris.size} photographed pages", read.map { it.page }, photographed = read)
    }

    private fun subjectName() = (screen.value as? Screen.Ready)?.study?.subject?.name.orEmpty()

    fun changePage(number: Int, text: String) = newSet.update { form ->
        val changed = form.photographed.map { if (it.page.pageNumber == number) it.copy(page = it.page.copy(text = text)) else it }
        form.copy(photographed = changed, pages = changed.map { it.page })
    }

    /** Writes a recording down, part by part. The words so far are on the screen. */
    fun writeLecture(audio: Uri, language: Spoken, maxMinutes: Int) {
        val transcriber = transcriber ?: return
        newSetWork?.cancel()
        newSetWork = viewModelScope.launch {
            newSet.value = NewSet(reading = true, lecturing = true)
            newSet.value = try {
                val millis = withContext(Dispatchers.IO) { transcriber.millis(audio) }
                if (millis == 0L) throw StudyException("This recording couldn't be opened. Choose an MP3, M4A or WAV file.")
                // The recorder stops a moment after the last minute.
                if (millis > maxMinutes * 60_000L + 5_000) throw StudyException("This recording is too long. It can have up to $maxMinutes minutes.")
                val parts = mutableListOf<String>()
                transcriber.write(audio, language).collect { heard ->
                    when (heard) {
                        is Heard.Downloading -> newSet.update { it.copy(downloading = true, part = heard.part) }
                        is Heard.Words -> {
                            if (heard.text.isNotBlank()) parts += heard.text
                            newSet.update { it.copy(downloading = false, part = (heard.millis.toFloat() / millis).coerceIn(0f, 1f), heard = (it.heard + " " + heard.text).trim().takeLast(400)) }
                        }
                    }
                }
                val pages = Lecture.pages(parts)
                if (pages.sumOf { it.text.length } < MIN_LECTURE_TEXT) throw StudyException("There was too little speech in this recording. Put the phone closer to the teacher, or choose another language.")
                NewSet("", "Lecture", pages, lecture = audio)
            } catch (e: StudyException) {
                NewSet(error = e.problem())
            }
        }
    }

    private fun read(block: suspend () -> NewSet) {
        newSetWork?.cancel()
        newSetWork = viewModelScope.launch {
            newSet.value = NewSet(reading = true)
            newSet.value = try {
                block()
            } catch (e: StudyException) {
                NewSet(error = e.problem())
            }
        }
    }

    fun createSet(title: String, sourceName: String, pages: List<SourcePage>, lecture: Boolean = false, topicId: String? = null) {
        if (newSet.value.creating) return
        newSetWork = viewModelScope.launch {
            newSet.update { it.copy(creating = true, error = null) }
            try {
                val id = repository.createSet(title.trim(), sourceName, pages.filter { it.text.length >= PageReader.MIN_PAGE_TEXT }, lecture, topicId)
                if (lecture && newSet.value.lecture == recorder?.audio) recorder?.discard()
                newSet.value = NewSet(createdId = id)
                if ((screen.value as? Screen.Ready)?.study?.setsLeft == 0) suggestUpgrade(UpgradeReason.SETS)
            } catch (e: StudyException) {
                newSet.update { it.copy(creating = false, error = e.problem()) }
            }
        }
    }

    /** Practice made on the phone. It has no limit, and nothing is sent. */
    fun createQuickSet(title: String, sourceName: String, pages: List<SourcePage>, topicId: String? = null) {
        if (newSet.value.creating) return
        newSetWork = viewModelScope.launch {
            newSet.update { it.copy(creating = true, error = null) }
            try {
                newSet.value = NewSet(createdId = repository.createQuickSet(title.trim(), sourceName, pages.filter { it.text.length >= PageReader.MIN_PAGE_TEXT }, topicId))
            } catch (e: StudyException) {
                newSet.update { it.copy(creating = false, error = e.problem()) }
            }
        }
    }

    val contents = MutableStateFlow(Contents())

    fun readContents(uris: List<Uri>) = viewModelScope.launch {
        contents.value = Contents(reading = true)
        contents.value = try {
            Contents(text = pageReader.readPhotos(uris, subjectName()).joinToString("\n") { it.page.text })
        } catch (e: StudyException) {
            Contents(error = e.problem())
        }
    }

    /** What is being made right now, or null. It goes on while the app is in the background. */
    val work: StateFlow<Busy?> = combine(
        path.state.map { if (it.work == null) null else if (it.work == PathWork.TOPICS) Busy.TOPICS else if (it.work == PathWork.TEST) Busy.TEST else Busy.LESSON },
        newSet.map { if (it.creating) Busy.LESSON else if (!it.reading) null else if (it.lecturing) Busy.LECTURE else Busy.PAGES },
        exam.state.map { if (it.creating) Busy.EXAM else null },
        solve.state.map { if (it.busy) Busy.SOLUTION else null },
        written.state.map { if (it.busy) Busy.WRITTEN else null },
        paper.state.map { if (it.busy) Busy.PAPER else null },
        podcast.state.map { if (it.busy) Busy.PODCAST else null },
        why.map { if (it.waiting) Busy.ANSWER else null },
        tutor.state.map { if (it.waiting) Busy.ANSWER else null },
    ) { all -> all.firstNotNullOfOrNull { it } }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun failed(what: Busy): Boolean = when (what) {
        Busy.TOPICS, Busy.TEST -> path.state.value.error
        Busy.LESSON -> path.state.value.error ?: newSet.value.error
        Busy.PAGES, Busy.LECTURE -> newSet.value.error
        Busy.EXAM -> exam.state.value.error
        Busy.SOLUTION -> solve.state.value.error
        Busy.WRITTEN -> written.state.value.error
        Busy.PAPER -> paper.state.value.error
        Busy.PODCAST -> podcast.state.value.error
        Busy.ANSWER -> why.value.error ?: tutor.state.value.error
    } != null

    // Editing

    fun addCard(setId: String, front: String, back: String) = viewModelScope.launch { repository.addCard(setId, front, back) }
    fun editCard(id: String, front: String, back: String) = viewModelScope.launch { repository.editCard(id, front, back) }
    fun deleteCard(id: String) = viewModelScope.launch { repository.deleteCard(id) }
    fun updateQuestion(question: Question) = viewModelScope.launch { repository.updateQuestion(question) }
    fun deleteQuestion(id: String) = viewModelScope.launch { repository.deleteQuestion(id) }
    fun updateNote(note: app.learnstead.data.Note) = viewModelScope.launch { repository.updateNote(note) }
    fun readStep(setId: String, step: Int) = viewModelScope.launch { repository.readStep(setId, step) }
    fun sawWords(setId: String, words: Int) = viewModelScope.launch { repository.sawWords(setId, words) }
    fun setCovered(id: String, covered: Boolean) = viewModelScope.launch { repository.setCovered(id, covered) }
    fun setFolder(id: String, folder: String) = viewModelScope.launch { repository.setFolder(id, folder) }
    fun deleteSet(id: String) = viewModelScope.launch { repository.deleteSet(id) }

    fun recordExam(result: String, readiness: Int, nextExam: LocalDate?) =
        viewModelScope.launch { repository.recordExam(result, readiness, nextExam) }

    /** The saved progress goes first. When that fails, nothing is deleted. */
    fun deleteEverything() = viewModelScope.launch { if (accounts?.delete() != false) repository.deleteEverything() }
    fun reportLesson(set: FullSet, page: Page) = repository.reportLesson(set.set.title, page)
    suspend fun exportJson() = repository.exportJson()

    private companion object { const val MIN_LECTURE_TEXT = 200 }
}
