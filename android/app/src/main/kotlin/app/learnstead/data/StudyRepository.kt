package app.learnstead.data

import androidx.room.withTransaction
import app.learnstead.core.FREE_SUBJECTS
import app.learnstead.core.Fsrs
import app.learnstead.core.MAX_PAGES_PER_SET
import app.learnstead.core.Material
import app.learnstead.core.PassageSearch
import app.learnstead.core.QuickSet
import app.learnstead.core.Rating
import app.learnstead.core.Readiness
import app.learnstead.core.Safety
import app.learnstead.core.SetPage
import app.learnstead.core.Skill
import app.learnstead.core.SourcePage
import app.learnstead.core.StudyPath
import app.learnstead.core.StudyRules
import app.learnstead.core.SubjectRating
import app.learnstead.core.Tier
import app.learnstead.core.Topic
import app.learnstead.core.TopicNames
import app.learnstead.core.Use
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class StudyData(
    val profile: Profile?,
    val subjects: List<Subject>,
    val sets: List<FullSet>,
    val quizResults: List<QuizResultRow>,
    val days: List<StudyDay>,
    val examResults: List<ExamResult>,
    val readinessDays: List<ReadinessDay>,
    val exams: List<FullExam>,
    val messages: List<Message>,
    val badges: List<Badge>,
    val subjectBadges: List<SubjectBadge>,
    val pathTopics: List<PathTopic> = emptyList(),
    val works: List<Work> = emptyList(),
) {
    val streakDays get() = streakDays(days)

    fun setsOf(subjectId: String) = sets.filter { it.set.subjectId == subjectId }

    fun readiness(subjectId: String, now: Instant) =
        readinessOf(setsOf(subjectId), quizResults.filter { it.subjectId == subjectId }, openTopics(subjectId), now)

    /** The AI Study Path of a subject, in the order of the course. */
    fun pathOf(subjectId: String): List<PathTopic> = pathTopics.filter { it.subjectId == subjectId }.sortedBy { it.position }

    private fun openTopics(subjectId: String) = setsOf(subjectId).let { sets -> pathOf(subjectId).withoutLesson(sets) }

    fun recordOf(subject: Subject) = SubjectRecord(
        subject,
        quizResults.filter { it.subjectId == subject.id && !it.sample }.sortedBy { it.finishedAt },
        subjectBadges.filter { it.subjectId == subject.id },
    )
}

/** How the student did in one subject so far. [results] come oldest first and leave out the sample chapter. */
data class SubjectRecord(val subject: Subject, val results: List<QuizResultRow>, val badges: List<SubjectBadge>) {
    val rating: SubjectRating? = ratingOf(results)
    val tier: Tier? = badges.maxOfOrNull { it.tier }
    val nextTier: Tier? = Tier.entries.firstOrNull { tier -> badges.none { it.tier == tier } }
    val practiceExams = results.filter { it.setId.isEmpty() }
}

/** Topics of the path that still wait for their lesson. They count as not covered, so one finished lesson is not a finished course. */
private fun readinessOf(sets: List<FullSet>, results: List<QuizResultRow>, open: List<PathTopic>, now: Instant): Readiness = StudyRules.readiness(
    sets.flatMap { set -> set.cards.map { it.memory() } }, results.map { it.toCore() }, sets.map { it.topic } + open.map { it.toCore() }, now,
)

fun List<PathTopic>.withoutLesson(sets: List<FullSet>): List<PathTopic> = filter { topic -> sets.none { it.set.id == topic.setId } }

fun PathTopic.toCore() = Topic(id, title, covered = false)

private fun streakDays(days: List<StudyDay>) = days.filter { it.finished }.map { it.date }.toSet()

/** What a finished quiz or practice exam changed in the subject. */
data class Outcome(val newSkill: Skill? = null, val newBadge: Tier? = null)

fun ratingOf(results: List<QuizResultRow>): SubjectRating? =
    SubjectRating.of(results.filterNot { it.sample }.sortedBy { it.finishedAt }.map { it.toCore() })

/** Without Pro each subject has one lesson from the AI. A lesson that was deleted still counts. */
fun freeLessonUsed(path: List<PathTopic>, sets: List<FullSet>): Boolean =
    sets.any { it.set.aiWritten } || path.any { topic -> topic.setId != null && sets.none { it.set.id == topic.setId } }

class StudyRepository(
    private val db: StudyDatabase,
    private val services: StudyServices,
    private val isPro: () -> Boolean,
    /** Reads one file of [Samples]. */
    private val sampleJson: (file: String) -> String,
    /** Outlives a screen, so that reports are sent even when the student moves on. */
    private val background: CoroutineScope,
    val clock: Clock = Clock.systemDefaultZone(),
    private val random: Random = Random.Default,
) {
    private val dao = db.dao()
    private val fsrs = Fsrs()

    val data: Flow<StudyData> = combine(
        combine(dao.watchProfile(), dao.watchSubjects(), dao.watchSets(), ::Triple),
        combine(dao.watchQuizResults(), dao.watchDays(), dao.watchExamResults(), ::Triple),
        combine(dao.watchReadiness(), dao.watchExams(), dao.watchMessages(), ::Triple),
        combine(dao.watchBadges(), dao.watchSubjectBadges(), dao.watchPathTopics(), ::Triple),
        dao.watchWorks(),
    ) { (profile, subjects, sets), (quizResults, days, examResults), (readiness, exams, messages), (badges, subjectBadges, path), works ->
        StudyData(profile, subjects, sets, quizResults, days, examResults, readiness, exams, messages, badges, subjectBadges, path, works)
    }

    fun today(): LocalDate = LocalDate.now(clock)

    // Profile and subjects

    suspend fun createProfile(profile: Profile, subject: Subject) = db.withTransaction {
        dao.saveSubject(subject)
        dao.saveProfile(profile.copy(subjectId = subject.id))
    }

    suspend fun updateProfile(change: (Profile) -> Profile) = db.withTransaction {
        dao.profile()?.let { dao.saveProfile(change(it)) }
    }

    suspend fun updateSubject(change: (Subject) -> Subject) = db.withTransaction {
        openSubject()?.let { dao.saveSubject(change(it)) }
    }

    /** Opens the subject instead when it is there already. Returns false when nothing was added. */
    suspend fun addSubject(subject: Subject): Boolean {
        val added = db.withTransaction {
            val all = dao.subjects()
            val same = all.firstOrNull { it.name.equals(subject.name, ignoreCase = true) }
            if (same == null && !isPro() && all.size >= FREE_SUBJECTS) return@withTransaction false
            if (same == null) dao.saveSubject(subject)
            updateProfile { it.copy(subjectId = (same ?: subject).id) }
            same == null
        }
        startDay()
        return added
    }

    suspend fun selectSubject(id: String) {
        updateProfile { it.copy(subjectId = id) }
        startDay()
    }

    /** Free subjects stay. The last one cannot be deleted, because the app always has one open. */
    suspend fun deleteSubject(id: String) {
        db.withTransaction {
            if (!isPro() && dao.subjects().size <= FREE_SUBJECTS) return@withTransaction
            val other = dao.subjects().firstOrNull { it.id != id } ?: return@withTransaction
            dao.deleteSubject(id)
            updateProfile { if (it.subjectId == id) it.copy(subjectId = other.id) else it }
        }
        startDay()
    }

    private suspend fun openSubject(): Subject? = dao.profile()?.let { dao.subject(it.subjectId) }

    /** True the first time only. Used for the moments when the upgrade screen opens by itself. */
    suspend fun firstTime(moment: String): Boolean = db.withTransaction {
        val profile = dao.profile() ?: return@withTransaction false
        if (moment in profile.promptsSeen) return@withTransaction false
        dao.saveProfile(profile.copy(promptsSeen = profile.promptsSeen + moment))
        true
    }

    /** True the first time on each day. */
    suspend fun firstToday(moment: String): Boolean = db.withTransaction {
        val profile = dao.profile() ?: return@withTransaction false
        val mark = "$moment:${today()}"
        if (mark in profile.promptsSeen) return@withTransaction false
        dao.saveProfile(profile.copy(promptsSeen = profile.promptsSeen.filterNot { it.startsWith("$moment:") } + mark))
        true
    }

    // The day

    /**
     * Sets today's work. The target is fixed once the student has started, so a card that is
     * rated Again, or a set added at noon, does not move the finish line.
     */
    suspend fun startDay() = db.withTransaction {
        val subject = openSubject() ?: return@withTransaction
        saveReadiness()
        val today = today()
        val day = dao.day(today, subject.id)
        if (day != null && (day.cardsReviewed > 0 || day.quizzesFinished > 0)) return@withTransaction
        val sets = dao.sets().filter { it.set.subjectId == subject.id }
        val due = StudyRules.dueCards(sets.flatMap { it.cards }, clock.instant()) { it.due }
        dao.saveDay(StudyDay(today, subject.id, due.session.size, quizNeeded = sets.any { it.usableQuestions.isNotEmpty() }, focusMinutes = day?.focusMinutes ?: 0))
    }

    private suspend fun progress(points: Int, change: (StudyDay) -> StudyDay) {
        val subject = openSubject() ?: return
        val today = today()
        val before = dao.day(today, subject.id) ?: StudyDay(today, subject.id, cardTarget = 0, quizNeeded = true)
        val changed = change(before)
        val finishedNow = !before.finished && changed.progress().complete
        dao.saveDay(changed.copy(finished = before.finished || finishedNow))
        val earned = points + if (finishedNow) POINTS_PER_DAILY_PLAN else 0
        updateProfile { it.copy(points = it.points + earned) }
        saveReadiness()
        awardBadges()
    }

    private suspend fun saveReadiness() {
        val subject = openSubject() ?: return
        val sets = dao.sets().filter { it.set.subjectId == subject.id }
        val results = dao.quizResults().filter { it.subjectId == subject.id }
        dao.saveReadiness(ReadinessDay(subject.id, today(), readinessOf(sets, results, dao.pathTopics(subject.id).withoutLesson(sets), clock.instant()).overall))
    }

    private suspend fun awardBadges() {
        val sets = dao.sets()
        val now = clock.instant()
        val earned = buildList {
            if (sets.any { !it.set.sample }) add(BadgeKind.FIRST_SET)
            if (StudyRules.streak(streakDays(dao.days()), today()) >= 7) add(BadgeKind.WEEK_STREAK)
            if (sets.any { it.mastery(now) >= StudyRules.MASTERED }) add(BadgeKind.TOPIC_MASTERED)
            if (dao.examResults().isNotEmpty()) add(BadgeKind.EXAM_FINISHED)
        }
        earned.forEach { dao.addBadge(Badge(it, today())) }
    }

    // Limits

    fun left(use: Use, profile: Profile): Int {
        val pro = isPro()
        val sameMonth = profile.usageMonth == YearMonth.from(today()).toString()
        val used = when (use) {
            Use.SETS -> if (sameMonth) profile.setsUsed else 0
            Use.REPLIES -> if (sameMonth) profile.repliesUsed else 0
            Use.EXAMS -> if (!pro) (if (profile.sampleExamUsed) 1 else 0) else if (sameMonth) profile.examsUsed else 0
            Use.PATHS -> if (!pro) listOf(profile.freePathUsed, profile.secondFreePathUsed).count { it } else if (sameMonth) profile.pathsUsed else 0
            Use.TOPICS -> if (!pro) listOf(profile.freeTopicUsed, profile.secondFreeTopicUsed).count { it } else if (sameMonth) profile.topicsUsed else 0
            Use.START_TESTS -> if (sameMonth) profile.startTestsUsed else 0
            Use.EXTRAS -> if (sameMonth) profile.extrasUsed else 0
            Use.SOLVES -> if (sameMonth) profile.solvesUsed else 0
            Use.PAPERS -> if (sameMonth) profile.papersUsed else 0
            Use.PODCASTS -> if (!pro) (if (profile.freePodcastUsed) 1 else 0) else if (sameMonth) profile.podcastsUsed else 0
            Use.LECTURES -> if (!pro) (if (profile.freeLectureUsed) 1 else 0) else if (sameMonth) profile.lecturesUsed else 0
        }
        return (use.limit(pro) - used).coerceAtLeast(0)
    }

    private suspend fun checkLeft(use: Use, message: String) {
        val profile = dao.profile() ?: error("No profile yet")
        if (left(use, profile) == 0) throw StudyException(message)
    }

    private suspend fun countUse(use: Use, amount: Int = 1) {
        val pro = isPro()
        val month = YearMonth.from(today()).toString()
        updateProfile { old ->
            val p = if (old.usageMonth == month) old else old.copy(
                usageMonth = month, setsUsed = 0, repliesUsed = 0, examsUsed = 0,
                pathsUsed = 0, startTestsUsed = 0, topicsUsed = 0, extrasUsed = 0,
                solvesUsed = 0, papersUsed = 0, podcastsUsed = 0, lecturesUsed = 0,
            )
            when (use) {
                Use.SETS -> p.copy(setsUsed = p.setsUsed + amount)
                Use.REPLIES -> p.copy(repliesUsed = p.repliesUsed + amount)
                Use.EXAMS -> if (pro) p.copy(examsUsed = p.examsUsed + amount) else p.copy(sampleExamUsed = true)
                Use.PATHS -> if (pro) p.copy(pathsUsed = p.pathsUsed + amount) else p.copy(freePathUsed = true, secondFreePathUsed = p.freePathUsed)
                Use.TOPICS -> if (pro) p.copy(topicsUsed = p.topicsUsed + amount) else p.copy(freeTopicUsed = true, secondFreeTopicUsed = p.freeTopicUsed)
                Use.START_TESTS -> p.copy(startTestsUsed = p.startTestsUsed + amount)
                Use.EXTRAS -> p.copy(extrasUsed = p.extrasUsed + amount)
                Use.SOLVES -> p.copy(solvesUsed = p.solvesUsed + amount)
                Use.PAPERS -> p.copy(papersUsed = p.papersUsed + amount)
                Use.PODCASTS -> if (pro) p.copy(podcastsUsed = p.podcastsUsed + amount) else p.copy(freePodcastUsed = true)
                Use.LECTURES -> if (pro) p.copy(lecturesUsed = p.lecturesUsed + amount) else p.copy(freeLectureUsed = true)
            }
        }
    }

    // Study sets

    /** Returns the id of the new set. */
    suspend fun createSet(title: String, sourceName: String, pages: List<SourcePage>, lecture: Boolean = false, topicId: String? = null): String {
        checkLeft(Use.SETS, "You have made all your sets for this month. You can still study them.")
        if (lecture) checkLeft(Use.LECTURES, "You have used your free lecture recording. Pro includes them.")
        val subject = openSubject() ?: error("No subject yet")
        val made = services.makeSet(title.ifBlank { sourceName }, pages, learner(subject))
        val content = withContext(Dispatchers.Default) { made.copy(notes = named(made.notes, subject.name)) }
        if (content.cards.isEmpty() && content.questions.isEmpty()) {
            throw StudyException("There wasn't enough in these pages to make cards or questions. Try more pages.")
        }
        // The server sends back the name that it got, and for photos that is only "Photo".
        val name = title.ifBlank { withContext(Dispatchers.Default) { TopicNames(subject.name).of(pages, content.notes.map { it.heading }) } }
        val id = save(subject.id, content, name, sourceName, sample = false)
        putInPath(subject.id, topicId, id)
        countUse(Use.SETS)
        if (lecture) countUse(Use.LECTURES)
        startDay()
        awardBadges()
        return id
    }

    /**
     * Practice from the student's own pages, made on the phone without the AI and the internet.
     * It costs nothing, so it has no limit and does not count as one of the sets.
     */
    suspend fun createQuickSet(title: String, sourceName: String, chosen: List<SourcePage>, topicId: String? = null): String {
        val subject = openSubject() ?: error("No subject yet")
        val pages = QuickSet.repair(chosen)
        val made = withContext(Dispatchers.Default) { QuickSet.make(pages, random, subject.name) }
        if (made.cards.size + made.questions.size < FEWEST_QUICK) {
            throw StudyException("The phone found too few clear sentences in these pages. Try pages with more text, or make an AI lesson.")
        }
        val content = StudySetContent(
            title, pages,
            made.notes.map { DraftNote(it.heading, it.lines, it.page) },
            made.cards.map { DraftCard(it.front, it.back, it.page) },
            made.questions,
            made.words.map { DraftWord(it.word, it.meaning, it.page) },
        )
        val id = save(subject.id, content, title.ifBlank { made.title }, sourceName, sample = false, quick = true)
        putInPath(subject.id, topicId, id)
        startDay()
        awardBadges()
        return id
    }

    private fun named(notes: List<DraftNote>, subject: String): List<DraftNote> {
        if (notes.all { TopicNames.isName(it.heading) }) return notes
        val names = TopicNames(subject)
        val taken = notes.map { it.heading }.toMutableSet()
        return notes.map { note -> if (TopicNames.isName(note.heading)) note else note.copy(heading = names.ofLines(note.bullets, taken) ?: note.heading).also { taken += it.heading } }
    }

    /** Up to 0.28.0 sets from photos could be called "Page 1" or "Photo". They get a name from their pages, once. */
    suspend fun nameOldSets() {
        val old = dao.sets().filter { full -> !full.set.sample && (TopicNames.isOldDefault(full.set.title) || full.notes.any { TopicNames.isOldDefault(it.heading) }) }
        if (!firstTime("topic-names") || old.isEmpty()) return
        val subjects = dao.subjects().associate { it.id to it.name }
        withContext(Dispatchers.Default) {
            for (full in old) {
                val names = TopicNames(subjects[full.set.subjectId].orEmpty())
                val notes = full.notes.sortedBy { it.position }
                val headings = notes.map { it.heading }.filterNot(TopicNames::isOldDefault)
                val title = if (TopicNames.isOldDefault(full.set.title)) names.of(full.pages.sortedBy { it.number }.map { SourcePage(it.number, it.text) }, headings) else full.set.title
                val taken = headings.toMutableSet()
                db.withTransaction {
                    if (title != full.set.title) dao.setTitle(full.set.id, title)
                    for (note in notes) if (TopicNames.isOldDefault(note.heading)) dao.updateNote(note.copy(heading = names.ofLines(note.bullets, taken) ?: title).also { taken += it.heading })
                }
            }
        }
    }

    /** Pages of the student's own book can take the place of the AI's lesson. */
    private suspend fun putInPath(subjectId: String, topicId: String?, setId: String) {
        topicId?.let { wanted -> dao.pathTopics(subjectId).firstOrNull { it.id == wanted } }?.let { dao.savePathTopics(listOf(it.copy(setId = setId))) }
    }

    suspend fun addSample(): String {
        val subject = openSubject() ?: error("No subject yet")
        val json = JSONObject(sampleJson(Samples.fileFor(subject.name)))
        val content = StudySetContent.parse(json, StudySetContent.parsePages(json))
        val source = json.getString("sourceName")
        // Up to 0.16.1 every subject got the biology sample, so an old one does not count as this subject's sample.
        dao.sets().firstOrNull { it.set.sample && it.set.subjectId == subject.id && it.set.sourceName == source }?.let { return it.set.id }
        val id = save(subject.id, content, content.title, source, sample = true)
        startDay()
        return id
    }

    private suspend fun save(subjectId: String, content: StudySetContent, title: String, sourceName: String, sample: Boolean, aiWritten: Boolean = false, quick: Boolean = false): String {
        val id = UUID.randomUUID().toString()
        val now = clock.instant()
        db.withTransaction {
            dao.insertSet(StudySet(id, subjectId, title, sourceName, now, sample = sample, aiWritten = aiWritten, quick = quick))
            dao.insertPages(content.pages.map { Page(id, it.pageNumber, it.text, content.board(it.pageNumber)) })
            dao.insertWords(content.words.mapIndexed { i, w -> Word("$id-w$i", id, i, w.word, w.meaning, w.sourcePage) })
            dao.insertNotes(content.notes.mapIndexed { i, n -> Note("$id-n$i", id, i, n.heading, n.bullets, n.sourcePage) })
            dao.insertCards(content.cards.mapIndexed { i, c -> Card("$id-c$i", id, i, c.front, c.back, c.sourcePage, due = now) })
            dao.insertQuestions(
                // Another order on every phone, because students who share material also share answers.
                content.questions.map { it.shuffled(random) }.shuffled(random).mapIndexed { i, q ->
                    Question("$id-q$i", id, i, q.question, q.choices, q.correctIndex, q.explanation, q.sourcePage, q.supportingQuote)
                },
            )
        }
        return id
    }

    // AI Study Path

    /** The class comes from the subject, and the way to explain from the profile. */
    private suspend fun learner(subject: Subject) = subject.learner.copy(style = dao.profile()?.teachStyle)

    private suspend fun course(subject: Subject) = Course(subject.name, subject.examBoard, learner(subject))

    /**
     * Makes the list of topics for the open subject. An older list goes, but every lesson
     * stays: it moves to the new topic with the same name, or keeps its own place at the start.
     */
    /** With [check] it returns a few questions that find the place to begin. Their topics are positions in the new path. */
    suspend fun makePath(examBoard: String, syllabus: String, check: Boolean = false): List<StartQuestion> {
        checkLeft(Use.PATHS, "You have used all your topic lists. You can still change the list you have.")
        if (!isPro() && openSubject()?.let { dao.pathTopics(it.id) }.orEmpty().isNotEmpty()) throw StudyException("Each free subject has one topic list. You can still change the list you have.")
        updateSubject { it.copy(examBoard = examBoard) }
        val subject = openSubject() ?: error("No subject yet")
        val (topics, questions) = services.makeTopics(course(subject), syllabus, check)
        if (topics.isEmpty()) throw StudyException("The AI couldn't make topics for this subject. Check its name and try again.")
        val shift = db.withTransaction {
            val sets = dao.sets().map { it.set.id }.toSet()
            val begun = dao.pathTopics(subject.id).filter { it.setId in sets }.toMutableList()
            val new = topics.map { topic ->
                val same = begun.firstOrNull { PassageSearch.sameTopic(it.title, topic.title) }?.also { begun -= it }
                PathTopic(UUID.randomUUID().toString(), subject.id, 0, topic.title, topic.summary, same?.setId, short = topic.short)
            }
            dao.deletePath(subject.id)
            dao.savePathTopics((begun + new).mapIndexed { i, topic -> topic.copy(position = i) })
            dao.saveSubject((dao.subject(subject.id) ?: subject).copy(startTestDone = false, topicsMatched = syllabus.isNotBlank()))
            countUse(Use.PATHS)
            begun.size
        }
        startDay()
        return questions.map { it.copy(topic = it.topic + shift) }
    }

    suspend fun addPathTopic(title: String) {
        val subject = openSubject() ?: return
        val last = dao.pathTopics(subject.id)
        if (last.size >= StudyPath.MAX_TOPICS) return
        dao.savePathTopics(listOf(PathTopic(UUID.randomUUID().toString(), subject.id, (last.lastOrNull()?.position ?: -1) + 1, title, "")))
    }

    suspend fun deletePathTopic(id: String) = dao.deletePathTopic(id)

    suspend fun makeStartTest(): List<StartQuestion> {
        checkLeft(Use.START_TESTS, "You have used all your start tests for this month.")
        val subject = openSubject() ?: error("No subject yet")
        val questions = services.makeStartTest(course(subject), dao.pathTopics(subject.id).map { it.title })
        if (questions.isEmpty()) throw StudyException("The start test couldn't be made. Try again.")
        countUse(Use.START_TESTS)
        // The AI often puts the right answer first.
        return questions.map { q ->
            val order = q.choices.indices.shuffled(random)
            q.copy(choices = order.map { q.choices[it] }, correctIndex = order.indexOf(q.correctIndex))
        }
    }

    /** [answers] says for a topic id if every question about it was right. The answers also set the skill. */
    suspend fun finishStartTest(answers: Map<String, Boolean>, right: Int, total: Int): Skill? = db.withTransaction {
        val subject = openSubject() ?: return@withTransaction null
        dao.savePathTopics(dao.pathTopics(subject.id).filter { it.id in answers }.map { it.copy(known = answers[it.id]) })
        // These questions are not part of any set, so they do not count for the badges.
        updateSubject { it.with(it.skillCheck.add(total, right)).copy(startTestDone = true) }
        checkSkill()
    }

    suspend fun confirmTopics() = updateSubject { it.copy(topicsMatched = true) }
    suspend fun skipStartTest() = updateSubject { it.copy(startTestDone = true) }

    /** Lets the AI write the lesson of a topic. Returns the id of its new set. */
    suspend fun startTopic(topicId: String): String {
        val subject = openSubject() ?: error("No subject yet")
        val path = dao.pathTopics(subject.id)
        val topic = path.first { it.id == topicId }
        val sets = dao.sets()
        sets.firstOrNull { it.set.id == topic.setId }?.let { return it.set.id }
        val pro = isPro()
        checkLeft(Use.TOPICS, if (pro) "You have started all your topics for this month. You can still study them." else "Your free topics are used. Pro opens the others.")
        if (!pro && freeLessonUsed(path, sets.filter { it.set.subjectId == subject.id })) throw StudyException("Each free subject has one AI topic. Pro opens the others.")
        // The free lesson is also one of the free sets.
        if (!pro) checkLeft(Use.SETS, "A free topic is one of your free sets, and you have used them all. You get new ones on the 1st.")
        val own = sets.filter { it.set.subjectId == subject.id && !it.set.sample && !it.set.aiWritten }.flatMap { full ->
            full.pages.sortedBy { it.number }.map { SetPage(full.set.id, SourcePage(it.number, it.text)) }
        }
        val request = LessonRequest(
            TopicDraft(topic.title, topic.summary),
            path.filter { it.id != topicId }.map { it.title },
            PassageSearch.find("${topic.title} ${topic.summary}", own).map { it.page },
        )
        val content = services.makeLesson(course(subject), request)
        if (content.pages.isEmpty() || content.questions.isEmpty()) throw StudyException("The lesson didn't turn out well. Try again.")
        val id = save(subject.id, content, topic.title, AI_SOURCE, sample = false, aiWritten = true)
        // The student may have removed the topic from the list in the meantime.
        dao.pathTopics(subject.id).firstOrNull { it.id == topicId }?.let { dao.savePathTopics(listOf(it.copy(setId = id))) }
        countUse(Use.TOPICS)
        if (!pro) countUse(Use.SETS)
        startDay()
        awardBadges()
        return id
    }

    /** Adds a short lesson about the missed questions to their AI lesson. Returns the number of its first page. */
    suspend fun addExtraLesson(topic: MistakeTopic): Int {
        checkLeft(Use.EXTRAS, "You have used all your extra lessons for this month.")
        val full = dao.sets().first { it.set.id == topic.setId }
        val subject = dao.subject(full.set.subjectId) ?: error("No subject yet")
        val request = LessonRequest(
            TopicDraft(topic.title, full.set.title), emptyList(),
            full.pages.filter { it.number == topic.page }.map { SourcePage(it.number, it.text) },
            topic.questions.take(MAX_TUTOR_MISTAKES).map { it.toMistake() },
        )
        val content = services.makeLesson(course(subject), request)
        if (content.pages.isEmpty()) throw StudyException("The extra lesson didn't turn out well. Try again.")
        val shift = full.pages.maxOf { it.number }
        val key = UUID.randomUUID().toString()
        val now = clock.instant()
        db.withTransaction {
            dao.insertPages(content.pages.map { Page(full.set.id, it.pageNumber + shift, it.text, content.board(it.pageNumber)) })
            val words = full.words.maxOfOrNull { it.position + 1 } ?: 0
            dao.insertWords(content.words.mapIndexed { i, w -> Word("$key-w$i", full.set.id, words + i, w.word, w.meaning, w.sourcePage + shift) })
            val notes = full.notes.maxOfOrNull { it.position + 1 } ?: 0
            dao.insertNotes(content.notes.mapIndexed { i, n -> Note("$key-n$i", full.set.id, notes + i, n.heading, n.bullets, n.sourcePage + shift) })
            val cards = full.cards.maxOfOrNull { it.position + 1 } ?: 0
            dao.insertCards(content.cards.mapIndexed { i, c -> Card("$key-c$i", full.set.id, cards + i, c.front, c.back, c.sourcePage + shift, due = now) })
            val questions = full.questions.maxOfOrNull { it.position + 1 } ?: 0
            dao.insertQuestions(
                content.questions.map { it.shuffled(random) }.mapIndexed { i, q ->
                    Question("$key-q$i", full.set.id, questions + i, q.question, q.choices, q.correctIndex, q.explanation, q.sourcePage + shift, q.supportingQuote)
                },
            )
            countUse(Use.EXTRAS)
        }
        startDay()
        return shift + 1
    }

    fun reportLesson(title: String, page: Page) = report(ReportKind.LESSON, "$title\n${page.text}", page.number)

    suspend fun updateQuestion(question: Question) = dao.updateQuestion(question)
    suspend fun deleteQuestion(id: String) = dao.deleteQuestion(id)

    /** The student's own card has no page in the material, so its page is 0. */
    suspend fun addCard(setId: String, front: String, back: String) {
        val position = dao.sets().first { it.set.id == setId }.cards.maxOfOrNull { it.position + 1 } ?: 0
        dao.insertCards(listOf(Card(UUID.randomUUID().toString(), setId, position, front, back, sourcePage = 0, due = clock.instant())))
        startDay()
    }

    suspend fun editCard(id: String, front: String, back: String) = db.withTransaction {
        dao.card(id)?.let { dao.updateCard(it.copy(front = front, back = back)) }
    }

    suspend fun deleteCard(id: String) = dao.deleteCard(id)
    suspend fun updateNote(note: Note) = dao.updateNote(note)
    /** Saved at once, so that nothing is lost when the student leaves in the middle. */
    suspend fun readStep(setId: String, step: Int) = db.withTransaction {
        dao.set(setId)?.let { if ("$step" !in it.readSteps) dao.updateSet(it.copy(readSteps = it.readSteps + "$step")) }
    }

    suspend fun sawWords(setId: String, words: Int) = db.withTransaction {
        dao.set(setId)?.let { if (words > it.wordsSeen) dao.updateSet(it.copy(wordsSeen = words)) }
    }

    /** Up to 0.28.0 the app did not save how far a lesson was read. What is done counts as read, once. */
    suspend fun fillProgress() {
        if (!firstTime("progress")) return
        for (full in dao.sets()) if (full.set.covered) db.withTransaction {
            dao.set(full.set.id)?.let { dao.updateSet(it.copy(readSteps = lessonOf(full).indices.map(Int::toString), wordsSeen = wordsOf(full).size)) }
        }
    }

    suspend fun setCovered(id: String, covered: Boolean) = dao.setCovered(id, covered)

    suspend fun deleteSet(id: String) {
        dao.deleteSet(id)
        dao.deleteWorksOf(id)
        startDay()
    }

    // Practice

    suspend fun rateCard(cardId: String, rating: Rating) = db.withTransaction {
        val card = dao.card(cardId) ?: return@withTransaction
        dao.updateCard(card.with(fsrs.review(card.memory(), rating, clock.instant())))
        // A card rated Again comes back in the same session, and counts once it is remembered.
        if (rating != Rating.AGAIN) progress(points = POINTS_PER_CARD) { it.copy(cardsReviewed = it.cardsReviewed + 1) }
    }

    suspend fun answerQuestion(questionId: String, choice: Int) = db.withTransaction {
        val q = dao.question(questionId) ?: return@withTransaction
        val correct = choice == q.correctIndex
        dao.updateQuestion(q.copy(timesAnswered = q.timesAnswered + 1, lastAnswerCorrect = correct, lastChoice = choice))
        // The sample chapter has the same questions for everyone, so it says little about the student's own course.
        val sample = dao.sets().any { it.set.id == q.setId && it.set.sample }
        if (q.timesAnswered == 0 && !sample) countForSkill(answers = 1, right = if (correct) 1 else 0)
    }

    private suspend fun countForSkill(answers: Int, right: Int) = updateSubject {
        it.with(it.skillCheck.add(answers, right)).copy(questionsAnswered = it.questionsAnswered + answers)
    }

    /** Returns the new skill when it changed. */
    private suspend fun checkSkill(): Skill? {
        val before = openSubject()?.skill
        updateSubject { it.with(it.skillCheck.evaluate()) }
        return openSubject()?.skill?.takeIf { it != before }
    }

    /** Returns the best badge when this result earned a new one. */
    private suspend fun awardSubjectBadge(): Tier? {
        val subject = openSubject() ?: return null
        val rating = ratingOf(dao.quizResults().filter { it.subjectId == subject.id }) ?: return null
        val new = rating.earned(subject.questionsAnswered) - dao.subjectBadges(subject.id).map { it.tier }.toSet()
        dao.addSubjectBadges(new.map { SubjectBadge(subject.id, it, today()) })
        return new.maxOrNull()
    }

    suspend fun finishQuiz(setId: String, correct: Int, total: Int): Outcome = db.withTransaction {
        addResult(setId, correct, total, sample = dao.sets().any { it.set.id == setId && it.set.sample })
        dao.setCovered(setId, true)
        progress(points = correct * POINTS_PER_CORRECT_ANSWER) { it.copy(quizzesFinished = it.quizzesFinished + 1) }
        Outcome(checkSkill(), awardSubjectBadge())
    }

    /** Trying missed questions again gives points only. It must not raise the rating or finish the daily quiz. */
    suspend fun finishRetry(correct: Int) = db.withTransaction { progress(points = correct * POINTS_PER_CORRECT_ANSWER) { it } }

    /** Games give points like answers do, and they leave the rating alone as well. */
    suspend fun finishMatch(setId: String, pairs: Int, seconds: Int) = db.withTransaction {
        dao.saveMatchTime(setId, seconds)
        progress(points = pairs * POINTS_PER_CARD) { it }
    }

    suspend fun addFocus(minutes: Int) = db.withTransaction { progress(points = minutes / MINUTES_PER_POINT) { it.copy(focusMinutes = it.focusMinutes + minutes) } }

    suspend fun setFolder(id: String, folder: String) = dao.setFolder(id, folder.trim())

    private suspend fun addResult(setId: String, correct: Int, total: Int, sample: Boolean = false) {
        val subject = openSubject() ?: return
        dao.addQuizResult(
            QuizResultRow(subjectId = subject.id, setId = setId, correct = correct, total = total, finishedAt = clock.instant(), sample = sample),
        )
    }

    /** The question leaves practice at once and stays out. */
    suspend fun reportQuestion(id: String) {
        val question = dao.question(id) ?: return
        dao.updateQuestion(question.copy(reported = true))
        report(ReportKind.QUESTION, describe(question.question, question.choices, question.correctIndex), question.sourcePage)
    }

    private fun describe(question: String, choices: List<String>, correctIndex: Int) =
        "$question\n" + choices.mapIndexed { i, choice -> (if (i == correctIndex) "* " else "- ") + choice }.joinToString("\n")

    /** What was reported is already gone from the phone, so a failure to send it changes nothing for the student. */
    private fun report(kind: ReportKind, text: String, sourcePage: Int?) {
        background.launch {
            try {
                services.report(kind, text, sourcePage)
            } catch (_: StudyException) {
            }
        }
    }

    // Practice exams

    /** Returns the id of the new exam. */
    suspend fun createExam(): String {
        checkLeft(Use.EXAMS, "You have used your practice exams.")
        val subject = openSubject() ?: error("No subject yet")
        val pages = pagesOf(subject.id)
        if (!Material.hasEnoughForExam(pages)) {
            throw StudyException("There is too little material for a practice exam. Add more to this subject.")
        }
        // Several sets can have a page 1, so the pages get new numbers for the request.
        val numbered = Material.examPages(pages).mapIndexed { i, page -> i + 1 to page }.toMap()
        val questions = services.makeExam(subject.name, numbered.map { (number, page) -> SourcePage(number, page.page.text) }, learner(subject))
        if (questions.size < MIN_EXAM_QUESTIONS) {
            throw StudyException("There is too little material for a practice exam. Add more to this subject.")
        }
        val id = UUID.randomUUID().toString()
        db.withTransaction {
            dao.insertExam(PracticeExam(id, subject.id, clock.instant(), secondsLeft = questions.size * SECONDS_PER_EXAM_QUESTION))
            dao.insertExamQuestions(
                questions.map { it.shuffled(random) }.shuffled(random).mapIndexed { i, q ->
                    val page = numbered.getValue(q.sourcePage)
                    ExamQuestion(
                        "$id-$i", id, i, page.setId, q.question, q.choices, q.correctIndex, q.explanation,
                        page.page.pageNumber, q.supportingQuote,
                    )
                },
            )
            countUse(Use.EXAMS)
        }
        return id
    }

    private suspend fun pagesOf(subjectId: String): List<SetPage> =
        dao.sets().filter { it.set.subjectId == subjectId }.flatMap { full ->
            full.pages.sortedBy { it.number }.map { SetPage(full.set.id, SourcePage(it.number, it.text)) }
        }

    suspend fun answerExam(questionId: String, answer: Int) = dao.answerExamQuestion(questionId, answer)
    suspend fun saveExamTime(examId: String, secondsLeft: Int) = dao.saveExamTime(examId, secondsLeft)

    suspend fun finishExam(examId: String): Outcome = db.withTransaction {
        val full = dao.exam(examId) ?: return@withTransaction Outcome()
        if (full.exam.finishedAt != null) return@withTransaction Outcome()
        dao.updateExam(full.exam.copy(finishedAt = clock.instant()))
        val correct = full.questions.count { it.right }
        keepMistakes(full)
        addResult(setId = "", correct, full.questions.size)
        progress(points = POINTS_PER_EXAM + correct * POINTS_PER_CORRECT_ANSWER) { it.copy(quizzesFinished = it.quizzesFinished + 1) }
        countForSkill(answers = full.questions.count { it.answer != null }, right = correct)
        Outcome(checkSkill(), awardSubjectBadge())
    }

    /** Missed exam questions join the quizzes of their set, so that the student can learn and fix them. */
    private suspend fun keepMistakes(exam: FullExam) {
        val sets = dao.sets().associateBy { it.set.id }
        exam.questions.filter { it.answer != null && !it.right }.groupBy { it.setId }.forEach { (setId, missed) ->
            val next = (sets[setId] ?: return@forEach).questions.maxOfOrNull { it.position + 1 } ?: 0
            dao.insertQuestions(
                missed.mapIndexed { i, q ->
                    Question(
                        q.id, setId, next + i, q.question, q.choices, q.correctIndex, q.explanation, q.sourcePage, q.supportingQuote,
                        timesAnswered = 1, lastAnswerCorrect = false, lastChoice = q.answer,
                    )
                },
            )
        }
    }

    suspend fun reportExamQuestion(question: ExamQuestion) {
        dao.reportExamQuestion(question.id)
        dao.deleteQuestion(question.id)
        report(ReportKind.QUESTION, describe(question.question, question.choices, question.correctIndex), question.sourcePage)
    }

    // Tutor

    /**
     * Sends a question and saves the reply. For [TutorMode.GUIDE] the text is the student's own.
     * For [TutorMode.MISTAKES] a button writes it and [topic] says which mistakes to explain.
     * Returns the reply, or null when nothing was asked. The other modes ask about the last answer, so the search also uses the last real question.
     */
    suspend fun askTutor(text: String, mode: TutorMode, deep: Boolean, topic: MistakeTopic? = null, here: Page? = null): Message? {
        val subject = openSubject() ?: return null
        val before = dao.messages().filter { it.subjectId == subject.id && !it.safety && !it.reported }
        val question = Message(subjectId = subject.id, fromStudent = true, text = text)
        // The words of a button come from the notes, for example from a psychology chapter, and not from the student.
        if (topic == null && Safety.mentionsDanger(text)) {
            // Both stay out of later questions to the AI.
            dao.addMessage(question.copy(safety = true))
            return keepReply(Message(subjectId = subject.id, fromStudent = false, text = "", safety = true))
        }
        checkLeft(Use.REPLIES, "You have used all your tutor replies for this month.")
        val pages = pagesOf(subject.id)
        val asked = if (mode == TutorMode.GUIDE || mode == TutorMode.MISTAKES) text else before.lastOrNull { it.fromStudent && it.text !in FOLLOW_UPS.values }?.text ?: text
        val passages = if (topic != null) {
            val words = topic.questions.joinToString(" ") { "${it.question} ${it.supportingQuote}" }
            pages.filter { it.setId == topic.setId && it.page.pageNumber == topic.page }.map { PassageSearch.cut(words, it) }
        } else {
            // An answer to the tutor's own question, or a short "why?", is about the page of the last reply.
            val last = before.lastOrNull { !it.fromStudent && it.sources.isNotEmpty() }?.sources.orEmpty()
            val current = pages.filter { "${it.page.pageNumber}:${it.setId}" in last }.take(1)
                .map { PassageSearch.cut("$asked ${before.last { m -> !m.fromStudent }.text}", it) }
            val found = PassageSearch.find(asked, pages)
            val open = pages.filter { it.setId == here?.setId && it.page.pageNumber == here.number }.map { PassageSearch.cut(asked, it) }
            // The page that the student is looking at comes first.
            (open + found.take(PassageSearch.MAX_PASSAGES - 1) + current + found.drop(PassageSearch.MAX_PASSAGES - 1))
                .distinctBy { it.page.pageNumber }.take(PassageSearch.MAX_PASSAGES)
        }.ifEmpty { pages.distinctBy { it.page.pageNumber }.take(1) }
        if (passages.isEmpty()) throw StudyException("Add some study material first. The tutor explains your own pages.")

        val sets = dao.sets().associateBy { it.set.id }
        val mistakes = topic?.questions ?: passages.flatMap { passage ->
            sets.getValue(passage.setId).usableQuestions
                .filter { it.lastAnswerCorrect == false && it.sourcePage == passage.page.pageNumber }
        }

        val questionId = dao.addMessage(question)
        try {
            val reply = services.askTutor(
                TutorQuestion(
                    subject.name, learner(subject), mode, deep && isPro(), (before + question).takeLast(MAX_TUTOR_MESSAGES),
                    passages.map { it.page }, mistakes.take(MAX_TUTOR_MISTAKES).map { it.toMistake() },
                ),
            )
            if (reply.safety) {
                dao.deleteMessage(questionId)
                dao.addMessage(question.copy(safety = true))
            } else {
                countUse(Use.REPLIES)
            }
            val sources = passages.filter { it.page.pageNumber in reply.pages }.map { "${it.page.pageNumber}:${it.setId}" }
            return keepReply(Message(subjectId = subject.id, fromStudent = false, text = reply.text, sources = sources, safety = reply.safety))
        } catch (e: StudyException) {
            dao.deleteMessage(questionId)
            throw e
        }
    }

    private suspend fun keepReply(message: Message) = message.copy(id = dao.addMessage(message))

    suspend fun reportMessage(message: Message) {
        dao.reportMessage(message.id)
        report(ReportKind.TUTOR, message.text, null)
    }

    suspend fun clearChat() {
        openSubject()?.let { dao.clearMessages(it.id) }
    }

    // Solve, written tests, own papers and podcasts

    private suspend fun keep(subject: Subject, kind: WorkKind, title: String, content: JSONObject, setId: String = ""): String {
        val id = UUID.randomUUID().toString()
        dao.saveWork(Work(id, subject.id, setId, kind, title.replace('\n', ' ').take(MAX_WORK_TITLE), content.toString(), clock.instant()))
        return id
    }

    /** All of these return the id of the new [Work]. */
    suspend fun solve(question: String, photo: String?): String {
        checkLeft(Use.SOLVES, "You have used all your solved questions for this month.")
        val subject = openSubject() ?: error("No subject yet")
        val solution = services.solve(subject.name, learner(subject), question, photo)
        if (solution.steps.isEmpty()) throw StudyException("The question couldn't be solved. Try again.")
        val id = keep(subject, WorkKind.SOLUTION, solution.question.ifBlank { question }, solution.toJson())
        countUse(Use.SOLVES)
        return id
    }

    suspend fun makeWrittenTest(setId: String): String {
        checkLeft(Use.PAPERS, "You have used all your written tests for this month.")
        val (subject, title, pages) = materialOf(setId)
        val questions = services.makeWrittenTest(title, pages, learner(subject))
        if (questions.isEmpty()) throw StudyException("There is too little material for a written test. Try another set.")
        val id = keep(subject, WorkKind.WRITTEN_TEST, title, WrittenTest(questions, questions.map { "" }).toJson(), setId)
        countUse(Use.PAPERS)
        return id
    }

    /** Written answers take time, so they are saved while the student types. */
    suspend fun saveAnswers(id: String, answers: List<String>) = db.withTransaction {
        val work = dao.work(id) ?: return@withTransaction
        val test = work.writtenTest
        if (test.grading == null) dao.saveWork(work.copy(content = test.copy(answers = answers).toJson().toString()))
    }

    suspend fun gradeTest(id: String) {
        val work = dao.work(id) ?: return
        val test = work.writtenTest
        if (test.grading != null) return
        val (subject, _, all) = materialOf(work.setId)
        val pages = all.filter { page -> test.questions.any { it.sourcePage == page.pageNumber } }.ifEmpty { all.take(1) }
        val grading = services.gradeTest(subject.name, learner(subject), test, pages)
        if (grading.answers.size != test.questions.size) throw StudyException("The test couldn't be graded. Try again.")
        db.withTransaction {
            dao.saveWork(work.copy(content = test.copy(grading = grading).toJson().toString()))
            progress(points = grading.points * POINTS_PER_CORRECT_ANSWER) { it }
        }
    }

    suspend fun gradePaper(task: String, text: String, photos: List<String>): String {
        checkLeft(Use.PAPERS, "You have used all your graded papers for this month.")
        val subject = openSubject() ?: error("No subject yet")
        val grading = services.gradePaper(subject.name, learner(subject), task, text, photos)
        if (grading.answers.isEmpty()) throw StudyException("We couldn't find any answers in this paper.")
        val id = keep(subject, WorkKind.PAPER, task.ifBlank { "My paper" }, grading.toJson())
        countUse(Use.PAPERS)
        return id
    }

    suspend fun makePodcast(setId: String): String {
        checkLeft(Use.PODCASTS, "You have used your podcasts.")
        val (subject, title, pages) = materialOf(setId)
        val podcast = services.makePodcast(title, pages, learner(subject))
        if (podcast.lines.isEmpty()) throw StudyException("There is too little material for a podcast. Try another set.")
        val id = keep(subject, WorkKind.PODCAST, title, podcast.toJson(), setId)
        countUse(Use.PODCASTS)
        return id
    }

    private suspend fun materialOf(setId: String): Triple<Subject, String, List<SourcePage>> {
        val full = dao.sets().first { it.set.id == setId }
        val subject = dao.subject(full.set.subjectId) ?: error("No subject yet")
        // Extra lessons can make an AI set longer than one request may be.
        val pages = full.pages.sortedBy { it.number }.filter { it.text.isNotBlank() }.take(MAX_PAGES_PER_SET).map { SourcePage(it.number, it.text) }
        return Triple(subject, full.set.title, pages)
    }

    suspend fun deleteWork(id: String) = dao.deleteWork(id)

    fun reportWork(work: Work) = report(
        when (work.kind) {
            WorkKind.SOLUTION -> ReportKind.SOLUTION
            WorkKind.PODCAST -> ReportKind.PODCAST
            else -> ReportKind.GRADING
        },
        "${work.title}\n${work.content}".take(2_000), null,
    )

    // Exam day and data

    suspend fun recordExam(result: String, readiness: Int, nextExam: LocalDate?) = db.withTransaction {
        val subject = openSubject() ?: return@withTransaction
        val examDate = subject.examDate ?: return@withTransaction
        dao.addExamResult(ExamResult(subject = subject.name, examDate = examDate, readiness = readiness, result = result))
        dao.saveSubject(subject.copy(examDate = nextExam, startedOn = today()))
        awardBadges()
    }

    suspend fun exportJson(): String {
        val names = dao.subjects().associate { it.id to it.name }
        val sets = dao.sets().map { full ->
            JSONObject()
                .put("subject", names[full.set.subjectId])
                .put("title", full.set.title)
                .put("source", full.set.sourceName)
                .put("notes", JSONArray(full.notes.sortedBy { it.position }.map {
                    JSONObject().put("heading", it.heading).put("bullets", JSONArray(it.bullets)).put("page", it.sourcePage)
                }))
                .put("words", JSONArray(full.words.sortedBy { it.position }.map {
                    JSONObject().put("word", it.word).put("meaning", it.meaning).put("page", it.sourcePage)
                }))
                .put("cards", JSONArray(full.cards.sortedBy { it.position }.map {
                    JSONObject().put("front", it.front).put("back", it.back).put("page", it.sourcePage).put("due", it.due.toString())
                }))
                .put("questions", JSONArray(full.usableQuestions.sortedBy { it.position }.map {
                    JSONObject().put("question", it.question).put("choices", JSONArray(it.choices))
                        .put("answer", it.choices[it.correctIndex]).put("explanation", it.explanation).put("page", it.sourcePage)
                }))
        }
        val results = dao.quizResults().sortedBy { it.finishedAt }.map {
            JSONObject().put("subject", names[it.subjectId]).put("correct", it.correct).put("total", it.total)
                .put("practiceExam", it.setId.isEmpty()).put("finishedAt", it.finishedAt.toString())
        }
        return JSONObject().put("exportedAt", clock.instant().toString()).put("results", JSONArray(results)).put("studySets", JSONArray(sets)).toString(2)
    }

    val backup = Backup(db)

    suspend fun deleteEverything() = withContext(Dispatchers.IO) { db.clearAllTables() }

    companion object {
        const val AI_SOURCE = "AI Study Path"
        const val POINTS_PER_CARD = 1
        const val MINUTES_PER_POINT = 5
        const val POINTS_PER_CORRECT_ANSWER = 2
        const val POINTS_PER_DAILY_PLAN = 20
        const val POINTS_PER_EXAM = 50
        const val SECONDS_PER_EXAM_QUESTION = 90
        const val MIN_EXAM_QUESTIONS = 10
        private const val FEWEST_QUICK = 3
        private const val MAX_TUTOR_MESSAGES = 8
        private const val MAX_WORK_TITLE = 120
        private const val MAX_TUTOR_MISTAKES = 4

        /** What the buttons under a reply write in the chat. */
        val FOLLOW_UPS = mapOf(
            TutorMode.SIMPLER to "Explain that in a simpler way.",
            TutorMode.EXAMPLE to "Give me an example.",
            TutorMode.QUIZ to "Quiz me on this.",
        )
    }
}
