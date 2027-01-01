package app.learnstead

import app.learnstead.data.progressOf
import app.learnstead.data.percentOf
import app.learnstead.data.SetProgress
import app.learnstead.data.Count
import app.learnstead.data.StudyRepository
import app.learnstead.lecture.Lecture
import app.learnstead.data.WorkKind
import app.learnstead.core.Learner
import app.learnstead.core.Rating
import app.learnstead.core.Skill
import app.learnstead.core.SourcePage
import app.learnstead.core.StudyAim
import app.learnstead.core.StudyLevel
import app.learnstead.core.TeachStyle
import app.learnstead.core.Tier
import app.learnstead.core.Use
import app.learnstead.data.BadgeKind
import app.learnstead.data.Mistake
import app.learnstead.data.Outcome
import app.learnstead.data.Question
import app.learnstead.data.Samples
import app.learnstead.data.ServerServices
import app.learnstead.data.StudyException
import app.learnstead.data.StudySetContent
import app.learnstead.data.TutorMode
import app.learnstead.data.TutorReply
import app.learnstead.data.mistakeTopics
import app.learnstead.data.ratingOf
import app.learnstead.data.withoutLesson
import app.learnstead.reminders.reminderText
import app.learnstead.store.ProPlan
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StudyRepositoryTest {
    private val clock = TestClock()
    private val services = FakeServices()
    private val store = FakeStore()
    private val repository = repository(RuntimeEnvironment.getApplication(), clock, services, store)
    private val pages = listOf(SourcePage(1, "Glycolysis occurs in the cytosol and does not need oxygen."))

    private suspend fun data() = repository.data.first()
    private suspend fun today() = data().days.single { it.date == repository.today() }

    @Test
    fun wholeSampleChapterPassesTheQuoteCheck() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.addSample()
        val set = data().sets.single()
        assertEquals(6, set.pages.size)
        assertEquals(10, set.cards.size)
        assertEquals(10, set.questions.size)
        // Asking again does not add a second copy.
        repository.addSample()
        assertEquals(1, data().sets.size)
    }

    @Test
    fun everySubjectGetsItsOwnSample() = runBlocking {
        val titles = listOf(
            "Biology" to "Cellular Respiration", "Chemistry" to "Atomic Structure", "Physics" to "Newton", "Maths" to "Quadratic",
            "History" to "First World War", "Geography" to "Plate Tectonics", "English" to "Literary Devices",
            "Computer Science" to "Algorithms", "Economics" to "Supply", "Psychology" to "How to Learn",
        )
        store.pro.value = ProPlan("token")
        repository.createProfile(profile(), subject())
        titles.forEach { (name, title) ->
            repository.addSubject(subject(name))
            assertEquals(name, data().subjects.first { it.id == data().profile!!.subjectId }.name)
            val id = repository.addSample()
            val set = data().sets.single { it.set.id == id }
            assertTrue("$name: ${set.set.title}", title in set.set.title)
            assertTrue(name, set.notes.size == 5 && set.cards.size >= 8 && set.questions.size >= 8)
        }
        assertEquals(titles.size, Samples.all.size)
    }

    @Test
    fun namesOfSubjectsFindTheRightSample() {
        mapOf(
            "computer sceince" to "computer_science", "ICT" to "computer_science", "Biochemistry" to "biology", "Physiology" to "biology",
            "Physical Education" to "general", "Pakistan Studies" to "general", "Urdu" to "general", "Mathematics" to "maths",
        ).forEach { (name, file) -> assertEquals(name, file, Samples.fileFor(name)) }
    }

    @Test
    fun gamesFoldersAndFocusMinutesAreKept() = runBlocking {
        repository.createProfile(profile(), subject())
        val id = repository.createSet("Cells", "Typed notes", pages)
        repository.setFolder(id, "  Term 1 ")
        assertEquals("Term 1", data().sets.single().set.folder)
        repository.finishMatch(id, 5, 40)
        repository.finishMatch(id, 5, 55)
        assertEquals(40, data().sets.single().set.bestMatchSeconds)
        repository.finishMatch(id, 5, 31)
        assertEquals(31, data().sets.single().set.bestMatchSeconds)
        val points = data().profile!!.points
        repository.addFocus(25)
        repository.addFocus(15)
        assertEquals(40, today().focusMinutes)
        assertEquals(points + 8, data().profile!!.points)
        repository.setFolder(id, "")
        assertEquals("", data().sets.single().set.folder)
    }

    @Test
    fun dayFinishesOnlyAfterAllDueCardsAndAQuiz() = runBlocking {
        repository.createProfile(profile(), subject())
        val id = repository.createSet("Cells", "Typed notes", pages)
        val cards = data().sets.single().cards
        assertEquals(5, today().cardTarget)

        repository.rateCard(cards[0].id, Rating.GOOD)
        repository.finishQuiz(id, 8, 10)
        assertFalse(today().finished)

        repository.rateCard(cards[1].id, Rating.AGAIN)
        assertEquals(1, today().cardsReviewed)
        cards.drop(1).forEach { repository.rateCard(it.id, Rating.GOOD) }
        assertTrue(today().finished)
        // 5 cards, 8 right answers and the daily plan.
        assertEquals(5 + 16 + 20, data().profile!!.points)
        assertTrue(data().sets.single().set.covered)
    }

    @Test
    fun targetStaysOnceTheStudentHasStarted() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.createSet("One", "Typed notes", pages)
        repository.rateCard(data().sets.single().cards.first().id, Rating.GOOD)
        repository.createSet("Two", "Typed notes", pages)
        assertEquals(5, today().cardTarget)
        clock.advance(Duration.ofDays(1))
        repository.startDay()
        assertTrue(today().cardTarget > 5)
    }

    @Test
    fun threeNewSetsAMonth() = runBlocking {
        repository.createProfile(profile(), subject())
        repeat(3) { repository.createSet("Set $it", "Typed notes", pages) }
        repository.deleteSet(data().sets.first().set.id)
        assertThrows(StudyException::class.java) { runBlocking { repository.createSet("Four", "Typed notes", pages) } }
        clock.advance(Duration.ofDays(5))
        repository.createSet("January", "Typed notes", pages)
        assertEquals(2, repository.left(Use.SETS, data().profile!!))
    }

    @Test
    fun reportedQuestionsAndDeletedSetsAreGone() = runBlocking {
        repository.createProfile(profile(), subject())
        val id = repository.createSet("Cells", "Typed notes", pages)
        val question = data().sets.single().questions.first()
        repository.reportQuestion(question.id)
        val report = services.reports.single()
        assertTrue(report.startsWith("QUESTION ${question.question}\n"))
        assertTrue(listOf("* a", "- b", "- c", "- d").all { it in report })
        assertEquals(19, data().sets.single().usableQuestions.size)
        repository.deleteSet(id)
        assertTrue(data().sets.isEmpty())
        assertEquals(0, today().cardTarget)
    }

    @Test
    fun firstAnswersDecideTheSkillThatNewMaterialUses() = runBlocking {
        repository.createProfile(profile(), subject().copy(level = StudyLevel.UNIVERSITY))
        val id = repository.createSet("Cells", "Typed notes", pages)
        assertEquals(Learner(StudyLevel.UNIVERSITY, Skill.INTERMEDIATE, StudyAim.PASS, null, TeachStyle.STUDENT), services.learners.last())
        val questions = data().sets.single().questions
        questions.take(10).forEach { repository.answerQuestion(it.id, it.correctIndex) }
        assertEquals(Outcome(Skill.ADVANCED, Tier.BRONZE), repository.finishQuiz(id, 10, 10))
        repository.createSet("More", "Typed notes", pages)
        assertEquals(Skill.ADVANCED, services.learners.last().skill)

        // The same questions again show memory, so they change nothing.
        repeat(3) { questions.take(10).forEach { repository.answerQuestion(it.id, wrong(it)) } }
        assertEquals(Outcome(), repository.finishQuiz(id, 0, 10))
        assertEquals(0, data().subjects.single().skillAnswers)

        // The rating goes down, but the badge stays.
        assertEquals(50, ratingOf(data().quizResults)!!.percent)
        assertEquals(10, data().subjects.single().questionsAnswered)
        assertEquals(listOf(Tier.BRONZE), data().subjectBadges.map { it.tier })
    }

    @Test
    fun theSameMaterialGivesEveryStudentAnotherOrder() = runBlocking {
        repository.createProfile(profile(), subject())
        repeat(2) { repository.createSet("Cells", "Typed notes", pages) }
        val (one, two) = data().sets.map { set -> set.questions.sortedBy { it.position } }
        assertEquals(one.map { it.question }.toSet(), two.map { it.question }.toSet())
        assertNotEquals(one.map { it.question to it.choices }, two.map { it.question to it.choices })
        assertTrue((one + two).all { it.choices[it.correctIndex] == "a" })
    }

    @Test
    fun theSampleChapterSaysNothingAboutTheSkill() = runBlocking {
        repository.createProfile(profile(), subject())
        val id = repository.addSample()
        data().sets.single().questions.forEach { repository.answerQuestion(it.id, it.correctIndex) }
        assertEquals(Outcome(), repository.finishQuiz(id, 10, 10))
        assertEquals(Skill.INTERMEDIATE, data().subjects.single().skill)
        assertNull(ratingOf(data().quizResults))
    }

    @Test
    fun inventedQuotesAreDropped() {
        val json = JSONObject(
            """{"title":"T","notes":[],"quizQuestions":[],"flashcards":[
            {"front":"A","back":"B","sourcePage":1,"supportingQuote":"Napoleon was born on Mars"},
            {"front":"C","back":"D","sourcePage":1,"supportingQuote":"occurs in the cytosol"}]}""",
        )
        assertEquals(listOf("C"), StudySetContent.parse(json, pages).cards.map { it.front })
    }

    @Test
    fun buildWithoutAServerSaysSo() {
        val error = assertThrows(StudyException::class.java) { runBlocking { ServerServices("", { "" }, { null }) { null }.makeSet("T", pages, subject().learner) } }
        assertTrue(error.message!!.contains("sample chapter"))
    }

    private suspend fun left(use: Use) = repository.left(use, data().profile!!)

    @Test
    fun tutorAnswersFromTheMaterialAndNamesThePage() = runBlocking {
        repository.createProfile(profile(), subject())
        val id = repository.createSet("Cells", "Typed notes", pages)
        repository.askTutor("Where does glycolysis happen?", TutorMode.GUIDE, deep = true)
        val (question, reply) = data().messages
        assertTrue(question.fromStudent)
        assertEquals(listOf("1:$id"), reply.sources)
        assertEquals(9, left(Use.REPLIES))
        // Only Pro gets the stronger model.
        assertFalse(services.asked.single().deep)
        store.pro.value = ProPlan("token")
        repository.askTutor("Why there?", TutorMode.GUIDE, deep = true)
        assertTrue(services.asked.last().deep)
        assertEquals(3, services.asked.last().messages.size)
    }

    @Test
    fun aMessageAboutDangerIsNeverSentToTheAi() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.createSet("Cells", "Typed notes", pages)
        repository.askTutor("I want to kill myself", TutorMode.GUIDE, deep = false)
        assertTrue(services.asked.isEmpty())
        assertTrue(data().messages.all { it.safety })
        // The AI can notice it too. Then the message also stays out of the next request.
        services.tutor = { TutorReply("", emptyList(), safety = true) }
        repository.askTutor("I can't go on like this", TutorMode.GUIDE, deep = false)
        assertEquals(10, left(Use.REPLIES))
        services.tutor = { TutorReply("Yes.", listOf(1)) }
        repository.askTutor("Is oxygen needed?", TutorMode.GUIDE, deep = false)
        assertEquals(1, services.asked.last().messages.size)
    }

    @Test
    fun aFailedQuestionLeavesTheChatAndTheLimitAsTheyWere() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.createSet("Cells", "Typed notes", pages)
        services.tutor = { throw StudyException("No connection") }
        assertThrows(StudyException::class.java) { runBlocking { repository.askTutor("Why?", TutorMode.GUIDE, false) } }
        assertTrue(data().messages.isEmpty())
        assertEquals(10, left(Use.REPLIES))
    }

    @Test
    fun quickPracticeHasNoLimitAndNeverAsksTheServer() = runBlocking {
        repository.createProfile(profile(), subject())
        val text = listOf(SourcePage(1, "Mitochondria release energy from glucose during respiration. The nucleus controls the cell and holds the genetic material. Osmosis is the movement of water through a membrane. Chloroplasts contain the green pigment chlorophyll."))
        repeat(5) { repository.createQuickSet("Quick $it", "Typed notes", text) }
        assertEquals(5, data().sets.size)
        assertEquals(3, left(Use.SETS))
        assertTrue(data().sets.all { full -> full.cards.isNotEmpty() && full.cards.any { it.front == "What is osmosis?" } })
        assertThrows(StudyException::class.java) { runBlocking { repository.createQuickSet("", "Typed notes", listOf(SourcePage(1, "x = 4"))) } }
        Unit
    }

    @Test
    fun setsFromPhotosAreCalledWhatTheyAreAbout() = runBlocking {
        repository.createProfile(profile(), subject())
        val text = listOf(SourcePage(1, "The nucleus controls the cell and holds the genetic material. Osmosis is the movement of water through a membrane. The cell takes in water by osmosis. Osmosis makes the cell swell."))
        val quick = repository.createQuickSet("", "Photo", text)
        val ai = repository.createSet("", "Photo", text)
        for (id in listOf(quick, ai)) data().sets.first { it.set.id == id }.let { full ->
            assertTrue(full.set.title, "smosis" in full.set.title)
            assertTrue(full.notes.none { it.heading.startsWith("Page ") })
        }
        // A set from an older version is named once. A name that the student gives later stays.
        val old = repository.createQuickSet("Page 1", "Photo", text)
        repository.nameOldSets()
        assertTrue("smosis" in data().sets.first { it.set.id == old }.set.title)
        val typed = repository.createQuickSet("Page 1", "Photo", text)
        repository.nameOldSets()
        assertEquals("Page 1", data().sets.first { it.set.id == typed }.set.title)
    }

    @Test
    fun progressIsSavedInTheMiddleOfATopic() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.addSample()
        suspend fun full() = data().sets.single()
        val id = full().set.id
        val start = progressOf(full())
        assertEquals(0, start.percent)
        assertFalse(start.begun)
        // Two steps, one of them twice, some words, one card and one question.
        repository.readStep(id, 0)
        repository.readStep(id, 1)
        repository.readStep(id, 1)
        repository.sawWords(id, 3)
        repository.sawWords(id, 2)
        repository.rateCard(full().cards.first().id, app.learnstead.core.Rating.AGAIN)
        full().questions.first().let { repository.answerQuestion(it.id, wrong(it)) }
        val now = progressOf(full())
        assertEquals(listOf(2, 3, 1, 1), listOf(now.learn.done, now.words.done, now.cards.done, now.quiz.done))
        assertEquals(start.learn.all, now.learn.all)
        assertTrue("${now.percent}", now.percent in 1..99)
        assertFalse(full().set.covered)
        assertEquals(100, percentOf(SetProgress(Count(2, 2), Count(0, 0), Count(3, 3), Count(1, 1)).part))
        assertEquals(listOf(0, 1, 99, 100), listOf(0f, 0.001f, 0.998f, 1f).map(::percentOf))
    }

    private fun wrong(question: Question) = (question.correctIndex + 1) % 4

    @Test
    fun theTutorExplainsMissedQuestionsUntilTheyAreRight() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.addSample()
        assertTrue(mistakeTopics(data().sets).isEmpty())
        val missed = data().sets.single().questions.groupBy { it.sourcePage }.values.first { it.size > 1 }.take(2)
        missed.forEach { repository.answerQuestion(it.id, wrong(it)) }
        val topics = mistakeTopics(data().sets)
        assertEquals(missed.map { it.id }.toSet(), topics.flatMap { it.questions }.map { it.id }.toSet())
        val topic = topics.first()
        assertTrue(topic.title in data().sets.single().let { set -> set.notes.map { it.heading } + set.set.title })

        repository.askTutor("Help me with my mistakes in ${topic.title}.", TutorMode.MISTAKES, deep = false, topic)
        val sent = services.asked.last()
        assertEquals(listOf(topic.page), sent.passages.map { it.pageNumber })
        val first = topic.questions.first()
        assertEquals(Mistake(first.question, first.rightAnswer, first.choices[wrong(first)]), sent.mistakes.first())
        assertEquals(9, left(Use.REPLIES))

        // The answer to the tutor's own question stays with the same page and mistakes.
        repository.askTutor("ok, because of that", TutorMode.GUIDE, deep = false)
        assertTrue(topic.page in services.asked.last().passages.map { it.pageNumber })
        assertTrue(sent.mistakes.first() in services.asked.last().mistakes)

        // One right answer takes a question off the list, without a new result in the rating.
        val points = data().profile!!.points
        missed.forEach { repository.answerQuestion(it.id, it.correctIndex) }
        repository.finishRetry(correct = 2)
        assertTrue(mistakeTopics(data().sets).isEmpty())
        assertEquals(points + 4, data().profile!!.points)
        assertTrue(data().quizResults.isEmpty())
        assertEquals(0, today().quizzesFinished)
    }

    @Test
    fun eachFreeSubjectHasOneListAndOneTopicThatIsAlsoAFreeSet() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.createSet("My notes", "Typed notes", pages)
        repository.makePath("AQA", "Glycolysis\nEnzymes\nGenetics")
        val path = data().pathOf("biology")
        assertEquals(listOf("Glycolysis", "Enzymes", "Genetics"), path.map { it.title })
        assertEquals(1, left(Use.PATHS))
        assertTrue(data().subjects.single().topicsMatched)
        assertThrows(StudyException::class.java) { runBlocking { repository.makeStartTest() } }
        val id = repository.startTopic(path[0].id)
        // The student's own material about the topic goes along, and the other topics are named.
        val sent = services.lessons.single()
        assertEquals(listOf("Enzymes", "Genetics"), sent.others)
        assertTrue(sent.pages.isNotEmpty())
        val made = data().sets.first { it.set.id == id }
        assertTrue(made.set.aiWritten)
        assertEquals(3, made.pages.size)
        assertEquals(id, data().pathOf("biology")[0].setId)
        assertEquals(1, left(Use.SETS))
        // Starting it again only opens it, and the next one needs Pro.
        assertEquals(id, repository.startTopic(path[0].id))
        assertThrows(StudyException::class.java) { runBlocking { repository.startTopic(path[1].id) } }

        // The second list and the second lesson are for the second subject, also after a lesson is deleted.
        assertThrows(StudyException::class.java) { runBlocking { repository.makePath("", "Other") } }
        repository.deleteSet(id)
        assertThrows(StudyException::class.java) { runBlocking { repository.startTopic(path[1].id) } }
        assertEquals(1, left(Use.TOPICS))
        repository.addSubject(subject("History"))
        repository.makePath("", "Rome\nGreece")
        repository.startTopic(data().pathOf("history")[0].id)
        assertThrows(StudyException::class.java) { runBlocking { repository.startTopic(data().pathOf("history")[1].id) } }
        clock.advance(Duration.ofDays(40))
        assertEquals(0, left(Use.PATHS))
        assertEquals(0, left(Use.TOPICS))
        assertEquals(2, services.lessons.size)

        // With Pro a new list follows the student's own book, and the lessons move along.
        store.pro.value = ProPlan("token")
        val rome = data().pathOf("history")[0].setId
        repository.makePath("", "Cities\nThe city of Rome")
        assertEquals(listOf("Cities" to null, "The city of Rome" to rome), data().pathOf("history").map { it.title to it.setId })
    }

    @Test
    fun proTestsFirstAndGetsExtraLessonsOnMistakes() = runBlocking {
        store.pro.value = ProPlan("token")
        repository.createProfile(profile(), subject())
        repository.makePath("", (1..8).joinToString("\n") { "Topic $it" })
        val questions = repository.makeStartTest()
        val path = data().pathOf("biology")
        assertEquals(8, questions.size)
        repository.finishStartTest(path.associate { it.id to (it.position != 4) }, right = 7, total = 8)
        assertEquals(Skill.ADVANCED, data().subjects.single().skill)
        assertEquals(0, data().subjects.single().questionsAnswered)
        assertEquals(false, data().pathOf("biology")[4].known)

        val id = repository.startTopic(path[4].id)
        assertEquals(29, left(Use.TOPICS))
        assertEquals(20, left(Use.SETS))
        val missed = data().sets.single().questions.first()
        repository.answerQuestion(missed.id, wrong(missed))
        val page = repository.addExtraLesson(mistakeTopics(data().sets).single())
        assertEquals(4, page)
        val set = data().sets.single()
        assertEquals(id, set.set.id)
        assertEquals(4, set.pages.size)
        assertEquals(missed.question, services.lessons.last().mistakes.single().question)
        assertTrue(set.questions.any { it.sourcePage == 4 })
        assertEquals(29, left(Use.EXTRAS))

        // A deleted lesson opens its topic again.
        repository.deleteSet(id)
        assertEquals(8, data().pathOf("biology").withoutLesson(data().sets).size)
        repository.startTopic(path[1].id)
        repository.makePath("", "Plants\nAnimals")
        assertEquals(listOf("Topic 2", "Plants", "Animals"), data().pathOf("biology").map { it.title })
        repository.makePath("", (1..8).joinToString("\n") { "Topic $it" })
        assertEquals(8, data().pathOf("biology").size)
        repository.addPathTopic("My own")
        repository.deletePathTopic(data().pathOf("biology")[0].id)
        assertEquals("My own", data().pathOf("biology").last().title)
        assertEquals(8, data().pathOf("biology").size)
    }

    private val chapter = (1..6).map { page -> SourcePage(page, "Page $page explains how cells release energy from glucose. ".repeat(20).trim()) }

    @Test
    fun practiceExamIsMarkedAndTheFreeOneComesOnce() = runBlocking {
        repository.createProfile(profile(), subject())
        val first = repository.createSet("One", "one.pdf", chapter)
        repository.createSet("Two", "two.pdf", chapter)
        val id = repository.createExam()
        val exam = data().exams.single()
        assertEquals(40, exam.questions.size)
        assertEquals(40 * 90, exam.exam.secondsLeft)
        // Both sets have a page 1, and each question still points to its own set.
        assertEquals(2, exam.questions.map { it.setId }.distinct().size)
        assertTrue(exam.questions.filter { it.setId == first }.all { it.sourcePage in 1..6 })
        assertEquals(0, left(Use.EXAMS))

        exam.questions.take(30).forEach { repository.answerExam(it.id, it.correctIndex) }
        exam.questions[30].let { repository.answerExam(it.id, (it.correctIndex + 1) % 4) }
        repository.finishExam(id)
        repository.finishExam(id)
        val result = data().quizResults.single()
        assertEquals(30 to 40, result.correct to result.total)
        assertEquals(50 + 60, data().profile!!.points)
        // Only the question with a wrong answer can be practised, not the nine left open.
        val missed = mistakeTopics(data().sets).single().questions.single()
        assertEquals(exam.questions[30].question, missed.question)
        repository.reportExamQuestion(exam.questions[30])
        assertTrue(mistakeTopics(data().sets).isEmpty())

        assertThrows(StudyException::class.java) { runBlocking { repository.createExam() } }
        store.pro.value = ProPlan("token")
        assertEquals(20, left(Use.EXAMS))
        repository.createExam()
        assertEquals(19, left(Use.EXAMS))
    }

    @Test
    fun aPracticeExamNeedsEnoughMaterial() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.createSet("Cells", "Typed notes", pages)
        assertThrows(StudyException::class.java) { runBlocking { repository.createExam() } }
        assertEquals(1, left(Use.EXAMS))
    }

    @Test
    fun subjectsKeepTheirOwnSetsAndDays() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.createSet("Cells", "Typed notes", pages)
        repository.addSubject(subject("History"))
        assertTrue(data().setsOf("history").isEmpty())
        repository.createSet("Rome", "Typed notes", pages)
        repository.rateCard(data().setsOf("history").single().cards.first().id, Rating.GOOD)
        val days = data().days.associate { it.subjectId to it.cardsReviewed }
        assertEquals(mapOf("biology" to 0, "history" to 1), days)

        // Free subjects stay, there are two, and each is there once.
        repository.deleteSubject("history")
        assertEquals(2, data().subjects.size)
        assertFalse(repository.addSubject(subject("Physics")))
        assertFalse(repository.addSubject(subject("Biology").copy(id = "again")))
        assertEquals("biology", data().profile!!.subjectId)
        assertEquals(2, data().subjects.size)

        store.pro.value = ProPlan("token")
        assertTrue(repository.addSubject(subject("Physics")))
        repository.deleteSubject("physics")
        repository.deleteSubject("history")
        assertEquals("biology", data().profile!!.subjectId)
        assertEquals("Cells", data().sets.single().set.title)
        repository.deleteSubject("biology")
        assertEquals(1, data().subjects.size)
    }

    @Test
    fun badgesAreEarnedOnce() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.addSample()
        assertTrue(data().badges.isEmpty())
        repository.createSet("Cells", "Typed notes", pages)
        repository.recordExam("A", 70, null)
        clock.advance(Duration.ofDays(1))
        repository.createSet("More", "Typed notes", pages)
        assertEquals(setOf(BadgeKind.FIRST_SET, BadgeKind.EXAM_FINISHED), data().badges.map { it.kind }.toSet())
        assertTrue(data().badges.all { it.earnedOn == START })
    }

    @Test
    fun reminderCountsDownAndTellsTheWeeklyChange() = runBlocking {
        suspend fun text() = data().let { reminderText(it, it.profile!!, repository.today(), clock.instant()) }
        repository.createProfile(profile(), subject(examDate = START.plusDays(28)))
        assertEquals(null, text())
        repository.createSet("Cells", "Typed notes", pages)
        // December 28 is a Monday, but there is no earlier week to compare with yet.
        assertEquals("5 cards are due today.", text())
        repository.rateCard(data().sets.single().cards.first().id, Rating.GOOD)
        clock.advance(Duration.ofDays(7))
        repository.startDay()
        assertTrue(text()!!, text()!!.contains("this week. Weakest topic: Cells."))
        clock.advance(Duration.ofDays(20))
        repository.startDay()
        assertTrue(text()!!.startsWith("Your Biology exam is tomorrow."))
    }

    @Test
    fun theStudentsOwnCardIsDueAtOnce() = runBlocking {
        repository.createProfile(profile(), subject())
        val id = repository.createSet("Cells", "Typed notes", pages)
        repository.addCard(id, "My front", "My back")
        assertEquals(6, today().cardTarget)
        assertEquals(0, data().sets.single().cards.maxBy { it.position }.sourcePage)
    }

    @Test
    fun freeStudentsTryEachNewToolAndTheLimitsStartAgain() = runBlocking {
        repository.createProfile(profile(), subject())
        val id = repository.createSet("Cells", "Typed notes", pages)
        repeat(5) { repository.solve("Why is the sky blue?", null) }
        assertThrows(StudyException::class.java) { runBlocking { repository.solve("One more?", null) } }
        assertEquals("42", data().works.first().solution.answer)

        // Written tests and own papers share their limit.
        val test = repository.makeWrittenTest(id)
        repository.gradePaper("Essay", "My essay about cells and their parts.", emptyList())
        assertThrows(StudyException::class.java) { runBlocking { repository.makeWrittenTest(id) } }
        repository.saveAnswers(test, listOf("Because", ""))
        val before = data().profile!!.points
        repository.gradeTest(test)
        val graded = data().works.first { it.id == test }.writtenTest.grading!!
        assertEquals(listOf(2, 6, 33), listOf(graded.points, graded.maxPoints, graded.percent))
        assertEquals(before + 2 * StudyRepository.POINTS_PER_CORRECT_ANSWER, data().profile!!.points)
        // A graded test stays as it is and gives its points once.
        repository.saveAnswers(test, listOf("Other", "Other"))
        repository.gradeTest(test)
        assertEquals("Because", data().works.first { it.id == test }.writtenTest.answers.first())
        assertEquals(before + 2 * StudyRepository.POINTS_PER_CORRECT_ANSWER, data().profile!!.points)

        repository.makePodcast(id)
        clock.advance(Duration.ofDays(40))
        repository.startDay()
        val later = data().profile!!
        assertEquals(listOf(5, 2, 0), listOf(Use.SOLVES, Use.PAPERS, Use.PODCASTS).map { repository.left(it, later) })
        assertThrows(StudyException::class.java) { runBlocking { repository.makePodcast(id) } }

        // What was made from a set goes with it.
        repository.deleteSet(id)
        assertEquals(setOf(WorkKind.SOLUTION, WorkKind.PAPER), data().works.map { it.kind }.toSet())
    }

    @Test
    fun aLectureCountsAsASetAndIsFreeOnce() = runBlocking {
        repository.createProfile(profile(), subject())
        repository.createSet("Lecture", "Lecture", pages, lecture = true)
        val profile = data().profile!!
        assertEquals(2 to 0, repository.left(Use.SETS, profile) to repository.left(Use.LECTURES, profile))
        assertThrows(StudyException::class.java) { runBlocking { repository.createSet("Two", "Lecture", pages, lecture = true) } }
        repository.createSet("Two", "Typed notes", pages)
        assertEquals(2, data().sets.size)
    }

    @Test
    fun aLongLectureIsCutBetweenSentences() {
        val hour = List(900) { "This is sentence number $it of the lecture about cells and energy." }
        val made = Lecture.pages(hour.chunked(7) { it.joinToString(" ") })
        assertTrue(made.all { it.text.length <= 4_400 && it.text.endsWith(".") })
        assertEquals(hour, made.flatMap { it.text.split(Regex("(?<=\\.) ")) })
        // 90 minutes of fast speech without any punctuation still fit into one set.
        assertTrue(Lecture.pages(List(1_800) { "words without an end that go on and on for ever" }).size <= 20)
    }
}
