package app.learnstead

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.work.testing.WorkManagerTestInitHelper
import app.learnstead.account.Accounts
import app.learnstead.account.GoogleIdentity
import app.learnstead.account.GoogleSignIn
import app.learnstead.account.PretendAccountServer
import app.learnstead.data.PageReader
import app.learnstead.sound.Sound
import app.learnstead.ui.AppParts
import app.learnstead.ui.LearnsteadUi
import app.learnstead.ui.Screen
import app.learnstead.ui.StudyViewModel
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Walks through the app as a student does. Run with -Dshots=<folder> to also save pictures of the screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class AppFlowTest {
    @get:Rule
    val ui = createAndroidComposeRule<ComponentActivity>()
    private val clock = TestClock()
    private val store = FakeStore()
    private lateinit var model: StudyViewModel
    private lateinit var repository: app.learnstead.data.StudyRepository
    private val online by lazy { PretendAccountServer(ui.activity.getSharedPreferences("server", 0)) }

    private fun accounts() = Accounts(
        object : GoogleSignIn { override suspend fun ask(activity: android.app.Activity, nonce: String) = GoogleIdentity("test-sara", "sara@example.com") },
        online, repository.backup, ui.activity.getSharedPreferences("account", 0), { "phone" },
    )

    @Before
    fun open() {
        // The provider remembers the folder of the test before this one.
        androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(ui.activity)
        model = StudyViewModel(repository(ui.activity, clock, ai, store).also { repository = it }, PageReader(ui.activity), store, accounts(), app.learnstead.focus.FocusTimer { clock.time.toEpochMilli() }, FakeRecorder(clock), transcriber)
        newPhone.value = model
        ui.setContent { LearnsteadUi(newPhone.value!!, AppParts(store, light = light, sounds = { sound, step -> heard += sound to step })) }
    }

    private val light = app.learnstead.ui.LightChoice()
    private val ai = object : app.learnstead.data.StudyServices by PretendAi(delayMillis = 0) {
        var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        override suspend fun makeLesson(course: app.learnstead.data.Course, request: app.learnstead.data.LessonRequest): app.learnstead.data.StudySetContent { gate?.await(); return real.makeLesson(course, request) }
        var offline = false
        var listsUsed = false
        val real = PretendAi(delayMillis = 0)
        var topicsGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        override suspend fun gradeTest(subject: String, learner: app.learnstead.core.Learner, test: app.learnstead.data.WrittenTest, pages: List<app.learnstead.core.SourcePage>): app.learnstead.data.Grading { gate?.await(); return real.gradeTest(subject, learner, test, pages) }
        override suspend fun makeTopics(course: app.learnstead.data.Course, syllabus: String, check: Boolean) =
            if (topicsGate != null) { topicsGate!!.await(); real.makeTopics(course, syllabus, check) } else if (listsUsed) throw app.learnstead.data.StudyException("You have used your free topic lists. Pro includes 10 a month.", status = 429)
            else if (offline) throw app.learnstead.data.StudyException("No internet connection.") else real.makeTopics(course, syllabus, check)
    }
    private val transcriber = FakeTranscriber(NOTES)
    private val newPhone = androidx.compose.runtime.mutableStateOf<StudyViewModel?>(null)
    private val heard = mutableListOf<Pair<Sound, Int>>()

    private fun waitFor(text: String) = ui.waitUntil(10_000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) {
        waitFor(text)
        val node = ui.onAllNodesWithText(text)[0]
        if (node.fetchSemanticsNode().isInsideScroll()) node.performScrollTo()
        node.performClick()
        ui.waitForIdle()
    }

    /** For buttons without words on them. */
    private fun press(description: String) {
        ui.waitUntil(10_000) { ui.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty() }
        val node = ui.onAllNodes(hasContentDescription(description))[0]
        if (node.fetchSemanticsNode().isInsideScroll()) node.performScrollTo()
        node.performClick()
        ui.waitForIdle()
    }

    private fun SemanticsNode.isInsideScroll() = generateSequence(parent) { it.parent }.any { SemanticsActions.ScrollBy in it.config }

    private fun shot(name: String) {
        val folder = System.getProperty("shots") ?: return
        val bitmap = ui.onRoot().captureToImage().asAndroidBitmap()
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun onboard(stage: String = "College", age: String = "19 to 24", know: String = "nothing yet", subject: String = "Biology") {
        waitFor("I want to learn")
        shot("0-subject")
        listOf(subject, stage, age, know).forEach { answer ->
            tap(answer)
            // The answer is written on the board before the next line.
            ui.mainClock.advanceTimeBy(1_500)
            ui.waitForIdle()
            shot("0-${answer.replace(' ', '-')}")
        }
        waitFor("Practise")
    }

    /** The sample chapter shows everything without the AI. */
    private fun sample() {
        onboard()
        tap("My notes")
        tap("See a sample chapter")
        waitFor("Ask about this")
    }

    /** Opens the topic page of a set from My notes. */
    private fun openSet(title: String) {
        tap("My notes")
        unfold(title)
        press("Learn")
        waitFor("Ask about this")
    }

    /** The newest set shows its bars already, the others after a tap. */
    private fun unfold(title: String) {
        waitFor("Made from my pages")
        val node = ui.onNodeWithText(title, substring = true).performScrollTo()
        if (ui.onAllNodes(hasText(title, substring = true) and hasStateDescription("Open")).fetchSemanticsNodes().isEmpty()) node.performClick()
        ui.waitForIdle()
    }

    private fun answerQuiz(wrong: Set<Int> = emptySet()) {
        waitFor("Question 1 of")
        val questions = model.quiz.value!!.questions.size
        repeat(questions) { i ->
            val question = model.quiz.value!!.question!!
            waitFor("Question ${i + 1} of")
            // A choice can be the same word as the title of the topic.
            ui.onAllNodesWithText(question.choices[(question.correctIndex + if (i in wrong) 1 else 0) % 4]).let { it[it.fetchSemanticsNodes().lastIndex] }.performScrollTo().performClick()
            tap(if (i == questions - 1) "Finish" else "Next")
        }
    }

    private fun rateAllCards() = repeat(model.cards.value!!.total) { tap("Turn the card"); tap("Easy") }

    @Test
    fun youngerThan13IsStopped() {
        tap("Biology")
        tap("Class 9")
        tap("I am under 13")
        waitFor("aged 13 and older.")
        shot("0-young")
        tap("Back")
        waitFor("13 to 15")
    }

    @Test
    fun aFirstTopicFromTheEmptyBoardToTheGrade() {
        onboard("Class 9", "13 to 15")
        waitFor("Your board is empty.")
        assertEquals(12, model.study.path.size)
        shot("1-class")
        ui.onNodeWithText("Start").performClick()
        waitFor("Ask about this")
        repeat(8) { i ->
            if (ui.onAllNodesWithText("I get it").fetchSemanticsNodes().isNotEmpty()) { shot("2-learn$i"); tap("I get it") }
        }
        shot("2-last")
        tap("Now the words")
        shot("2-words")
        tap("Practise with cards")
        shot("2-card")
        tap("Turn the card")
        shot("2-card-back")
        tap("Easy")
        repeat(model.cards.value!!.total - 1) { tap("Turn the card"); tap("Easy") }
        waitFor("All cards done")
        tap("Now the quiz")
        shot("2-quiz")
        answerQuiz(setOf(0))
        waitFor("Your profile changed")
        shot("2-grade")
        tap("Back to my class")
        waitFor("1 of 12 done")
        shot("3-class")
        tap("Me")
        shot("3-me")
        press("Settings")
        tap("How Pace teaches me")
        shot("3-teach")
        tap("Adult")
        waitUntilGone("Why do we save water?")
        shot("3-teach-adult")
        back()
        back()
        tap("Class")
        shot("3-class-adult")
    }

    @Test
    fun aLearnerOutsideSchoolBeginsWithQuestions() {
        onboardOutside()
        waitFor("Where do we begin?")
        shot("4-questions")
        tap("Start")
        repeat(5) { i ->
            waitFor("Question ${i + 1} of 5")
            if (i == 0) shot("4-question")
            tap(if (i == 3) "I don't know" else model.path.state.value.test[i].let { it.choices[it.correctIndex] })
        }
        waitFor("4 of 5 correct")
        shot("4-result")
        tap("To my class")
        waitFor("The questions showed a gap here")
        shot("4-class")
    }

    private fun onboardOutside() {
        tap("Biology")
        tap("Not in school")
        tap("25 or over")
        waitFor("my work")
        shot("4-reason")
        tap("my work")
        tap("a little")
    }

    @Test
    fun progressIsSavedAndComesBackOnANewPhone() {
        sample()
        back()
        tap("Me")
        shot("account-me")
        press("Settings")
        shot("account-settings")
        tap("Save my progress")
        tap("Sign in with Google")
        waitFor("Your progress is saved")
        waitFor("Last saved")
        shot("account-saved")

        // A new phone has the app's first page and the same account.
        kotlinx.coroutines.runBlocking { repository.deleteEverything() }
        ui.activity.getSharedPreferences("account", 0).edit().clear().commit()
        model = StudyViewModel(repository, PageReader(ui.activity), store, accounts())
        newPhone.value = model
        tap("I have used Learnstead before")
        tap("19 to 24")
        waitFor("Now sign in with Google")
        shot("account-welcome")
        tap("Sign in with Google")
        waitFor("Practise")
        assertEquals(19, model.study.profile.age)
        assertEquals(1, model.study.ownSets.size)
        assertEquals("Biology", model.study.subject.name)
        assertEquals("sara@example.com", model.account!!.value.email)

        // Another phone saves, and this one has changed as well.
        kotlinx.coroutines.runBlocking {
            online.save("test-sara", repository.backup.make()!!.data, null, replace = true)
            repository.updateProfile { it.copy(points = 777) }
        }
        tap("Me")
        press("Settings")
        tap("Save my progress")
        tap("Save now")
        waitFor("Which progress do you want to keep?")
        tap("Keep what is on this phone")
        waitUntilGone("Which progress do you want to keep?")
        assertEquals(777, model.study.profile.points)
        back()
        tap("My data")
        tap("Delete everything")
        waitFor("and your saved progress from your account")
        tap("Delete")
        waitFor("I want to learn")
        assertEquals(null, model.account!!.value.email)
        assertEquals(null, kotlinx.coroutines.runBlocking { online.load("test-sara", null) })
    }

    private fun waitUntilGone(text: String) = ui.waitUntil(10_000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty() }

    @Test
    fun sampleChapterFromCardsToFinishedDay() {
        sample()
        shot("5-learn")
        tap("Cards")
        tap("Turn the card")
        tap("Forgot")
        // The open card can be swiped as well: left to see it again, right when it was known.
        tap("Turn the card")
        swipeCard(right = false)
        assertEquals(0, model.cards.value!!.remembered)
        tap("Turn the card")
        swipeCard(right = true)
        assertEquals(1, model.cards.value!!.remembered)
        repeat(9) { tap("Turn the card"); tap(if (it % 2 == 0) "Easy" else "Hard") }
        waitFor("You remembered 10 cards")
        shot("5-cards-done")
        heard.clear()
        tap("Now the quiz")
        repeat(10) { i ->
            waitFor("Question ${i + 1} of 10")
            val question = model.quiz.value!!.question!!
            tap(question.choices[if (i == 0) (question.correctIndex + 1) % 4 else question.correctIndex])
            if (i == 0) {
                waitFor("Not quite")
                shot("5-quiz-wrong")
                tap("See the board")
                tap("Back to the quiz")
            }
            if (i == 3) shot("5-quiz-right")
            tap(if (i == 9) "Finish" else "Next")
        }
        waitFor("9 of 10 right")
        // One wrong answer first. After that, every right one in a row is a step higher.
        assertEquals(listOf(Sound.WRONG to 0) + (0..8).map { Sound.RIGHT to it }, heard.filter { it.first == Sound.WRONG || it.first == Sound.RIGHT })
        ui.waitUntil(5_000) { heard.any { it.first == Sound.FINISH || it.first == Sound.BADGE } }
        shot("5-grade")
        tap("Explain my mistakes")
        waitFor("You missed 1 question here")
        shot("6-mistakes")
        tap("Explain my mistakes")
        waitFor("You picked")
        waitFor("Got it now?")
        shot("6-explained")
        tap("Try these questions again")
        tap(model.quiz.value!!.question!!.rightAnswer)
        tap("Finish")
        waitFor("off your list")
        shot("6-fixed")
        assertTrue(model.study.mistakes.isEmpty())
        tap("Back to my class")
        waitFor("Today is done")
        shot("7-class")
        tap("My notes")
        waitFor("Made from my pages")
        shot("7-notes")
        press("Quiz")
        tap("Notes")
        shot("7-topic-notes")
        tap("Notes, cards and questions")
        waitFor("Core Equation")
        shot("7-manage")
        back()
        back()
        tap("Me")
        tap("My exam")
        waitFor("Your days")
        shot("8-plan")
        back()
        press("Settings")
        waitFor("Daily reminder")
        tap("Dark")
        assertEquals(app.learnstead.ui.LightMode.DARK, light.mode)
        shot("8-settings")
        tap("As phone")
        tap("Listen to one")
        assertEquals(Sound.FINISH, heard.last().first)
        tap("Sounds")
        waitUntilGone("Listen to one")
        tap("Vibration")
        ui.waitUntil(5_000) { ui.waitForIdle(); !model.study.profile.vibrationOn }
        heard.clear()
        tap("How Learnstead works")
        shot("8-guide")
        back()
        back()
        tap("Class")
        tap("Quizzes")
        shot("8-quizzes")
        tap("Quick quiz")
        waitFor("Question 1 of 10")
        tap(model.quiz.value!!.question!!.rightAnswer)
        waitFor("Right!")
        assertTrue(heard.isEmpty())
    }

    @Test
    fun gamesFoldersSearchAndTheFocusTimer() {
        sample()
        back()
        addNotes("Photosynthesis", NOTES)

        openSet("Cellular Respiration")
        tap("Notes")
        tap("Games and tests")
        waitFor("Quick quiz")
        shot("30-set")
        tap("Fill the blank")
        waitFor("Which word is missing?")
        shot("30-blank")
        val rounds = model.blanks.value!!.items.size
        assertTrue(rounds >= 5)
        repeat(rounds) { i ->
            val item = model.blanks.value!!.item!!
            when (i) {
                0 -> tap(item.choices.first { it != item.answer })
                1 -> {
                    tap("Type the answer instead")
                    ui.onNode(hasSetTextAction()).performTextInput(item.answer.uppercase())
                    shot("30-type")
                    tap("Check")
                    waitFor("Correct")
                    shot("30-typed")
                }
                else -> { ui.onNode(hasSetTextAction()).performTextInput(item.answer); tap("Check") }
            }
            if (i == 0) { waitFor("Not quite"); shot("30-blank-wrong") }
            tap(if (i == rounds - 1) "Finish" else "Next")
        }
        waitFor("${rounds - 1} of $rounds correct")
        shot("30-blank-done")
        tap("Back to the set")

        tap("Match game")
        waitFor("Tap a question, then its answer.")
        val first = model.match.value!!
        tap(first.question(first.left[0]))
        tap(first.answer(first.right.first { it != first.left[0] }))
        assertEquals(1, model.match.value!!.misses)
        tap(first.question(first.left[1]))
        tap(first.answer(first.left[1]))
        tap(first.question(first.left[2]))
        shot("30-match")
        tap(first.answer(first.left[2]))
        (listOf(first.left[0]) + first.left.drop(3)).forEach { tap(first.question(it)); tap(first.answer(it)) }
        waitFor("All matched in")
        shot("30-match-done")
        tap("Back to the set")
        waitFor("Best: ")

        // A text field in a dialog never lets this test environment rest, so the name does not go through the dialog.
        model.setFolder(model.study.sets.first { it.set.title.startsWith("Cellular") }.set.id, "Term 1")
        back()
        back()
        waitFor("In Term 1")
        shot("31-library")
        tap("Term 1")
        waitUntilGone("Photosynthesis")
        tap("All")
        waitFor("Photosynthesis")

        tap("Me")
        tap("Focus timer")
        waitFor("How long do you want to study?")
        shot("32-focus")
        tap("25 minutes")
        tap("Start")
        waitForLabel("25 minutes left")
        shot("32-running")
        clock.advance(Duration.ofMinutes(10))
        tap("Pause")
        waitFor("Paused")
        waitForLabel("15 minutes left")
        back()
        tap("Class")
        waitFor("15 minutes left, paused")
        shot("32-study")
        tap("Focus timer")
        tap("Go on")
        clock.advance(Duration.ofMinutes(16))
        model.refresh()
        waitFor("You studied for 25 minutes")
        shot("32-done")
        ui.waitUntil(5_000) { ui.waitForIdle(); model.study.day!!.focusMinutes == 25 }
        tap("Take a 5 minute break")
        waitForLabel("5 minutes left")
        shot("32-break")
        clock.advance(Duration.ofMinutes(6))
        model.refresh()
        waitFor("Your break is over")
        tap("Done for now")
        waitFor("Practise")
    }

    @Test
    fun questionsAreSolvedAndWrittenWorkIsGraded() {
        sample()
        back()
        tap("Ask")
        tap("Solve photo")
        waitFor("Or type the question")
        ui.onNode(hasSetTextAction()).performTextInput("I want to kill myself")
        tap("Show me how")
        waitFor("You matter more than any exam")
        assertTrue(model.study.works.isEmpty())
        ui.onNode(hasSetTextAction()).performTextReplacement("Solve 2x + 6 = 14 for x.")
        shot("40-solve")
        tap("Show me how")
        waitFor("What would you do next?")
        shot("40-step")
        tap("Next step")
        tap("Next step")
        waitFor("Say it before you look")
        tap("Show the answer")
        waitFor("x = 4")
        tap("Show the answer")
        waitFor("Answer: x = 5")
        shot("40-solved")
        tap("Report a mistake")
        waitFor("Reported. Thank you.")
        tap("Solve another question")
        waitFor("Solved before")
        waitFor("4 questions left this month")
        back()

        openSet("Cellular Respiration")
        tap("Notes")
        tap("Games and tests")
        tap("Written test")
        shot("41-written")
        tap("Make a written test")
        waitFor("Question 1 of 5")
        ui.onNode(hasSetTextAction()).performTextInput("Glucose is split into smaller parts and the cell keeps its energy as ATP for later use in every cell.")
        shot("41-question")
        // The answer is saved while the student writes, so the test can wait.
        ui.mainClock.advanceTimeBy(1_000)
        ui.waitUntil(5_000) { ui.waitForIdle(); model.study.works.last().writtenTest.answers.first().startsWith("Glucose") }
        back()
        ui.onNodeWithText("Not handed in yet", substring = true).performScrollTo().performClick()
        waitFor("Glucose is split")
        repeat(4) { tap("Next") }
        ui.onNode(hasSetTextAction()).performTextInput("Oxygen takes electrons")
        tap("Hand in")
        waitFor("3 questions without an answer")
        ai.gate = kotlinx.coroutines.CompletableDeferred()
        ui.onAllNodesWithText("Hand in").let { it[it.fetchSemanticsNodes().lastIndex] }.performClick()
        staysHere("Reading your answers")
        ai.gate!!.complete(Unit)
        waitFor("What went well")
        shot("41-graded")
        ui.onAllNodesWithText("Show a full answer")[0].performScrollTo().performClick()
        waitFor("A full answer")
        shot("41-answers")
        tap("Back to the set")
        waitFor("Quick quiz")
        back()
        tap("Listen")
        shot("42-podcast")
        tap("Make a podcast")
        waitFor("Part 1 of")
        shot("42-player")
        press("Next part")
        waitFor("Part 2 of")
        press("Play")
        press("Pause")
        back()
        waitFor("You have used your free podcast")
        shot("42-used")
        tap("See Pro")
        waitFor("Listen to all your study sets")
        shot("42-pro")
        back()
        back()
        back()
        tap("Ask")
        tap("Check work")
        ui.onNodeWithText("Or paste your answer").performTextInput("Respiration needs glucose and oxygen, and it happens in the mitochondria.")
        shot("43-paper")
        tap("Grade my paper")
        waitFor("8 of 12 points")
        shot("43-graded")
        back()
        tap("Graded before")
        waitFor("You have used this month's graded papers")
    }

    @Test
    fun aRecordedLectureBecomesASet() {
        sample()
        back()
        tap("A lecture")
        waitFor("Language of the lecture")
        waitFor("downloads 105 MB")
        shot("44-lecture")
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        tap("Record now")
        waitFor("Stops by itself after 20 minutes")
        clock.advance(Duration.ofSeconds(95))
        waitForLabel("2 minutes recorded")
        shot("44-running")
        tap("Pause")
        waitFor("Paused")
        back()
        tap("Class")
        waitFor("Recording your lecture")
        shot("44-class")
        tap("Recording your lecture")
        tap("Finish")
        waitFor("Your recording is ready")
        shot("44-ready")
        transcriber.length = 30 * 60_000
        tap("Write it down")
        waitFor("It can have up to 20 minutes")
        transcriber.length = 95_000
        transcriber.goesOn.value = false
        tap("Write it down")
        waitFor("Getting English")
        waitForLabel("50 percent done")
        shot("44-download")
        transcriber.goesOn.value = true
        waitFor("words written down")
        ui.onNodeWithText("Topic name").performScrollTo().performTextInput("Photosynthesis lecture")
        shot("44-words")
        tap("Make my lesson")
        waitFor("Ask about this")
        assertEquals(app.learnstead.lecture.Tape.EMPTY, model.recorder!!.state.value.tape)
        back()
        tap("My notes")
        tap("A lecture")
        waitFor("You have used your free lecture")
        shot("44-used")
        back()

        // Without AI lessons left, the phone still makes practice from the pages.
        kotlinx.coroutines.runBlocking { repository.updateProfile { it.copy(setsUsed = 3, usageMonth = java.time.YearMonth.from(repository.today()).toString()) } }
        waitFor("No AI lessons left this month")
        shot("45-notes")
        tap("Type it")
        ui.onNodeWithText("Paste or type your notes").performTextInput(NOTES)
        ui.onNodeWithText("Topic name").performScrollTo().performTextInput("My quick set")
        shot("45-quick")
        ui.onNodeWithText("Explain it").assertDoesNotExist()
        tap("See Pro")
        waitFor("used this month's free AI lessons")
        shot("45-quick-pro")
        back()
        tap("Practise")
        waitFor("Ask about this")
        shot("45-quick-lesson")
        tap("Cards")
        shot("45-quick-cards")
        tap("Quiz")
        shot("45-quick-quiz")
        assertEquals(0, model.screen.value.let { (it as app.learnstead.ui.Screen.Ready).study.setsLeft })
    }

    private fun waitForLabel(text: String) = ui.waitUntil(10_000) { ui.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun swipeCard(right: Boolean) {
        ui.onNodeWithText(model.cards.value!!.card!!.back).performTouchInput { if (right) swipeRight(0f, 500f) else swipeLeft(500f, 0f) }
        ui.waitForIdle()
    }

    private fun back() {
        ui.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    private fun addNotes(title: String, text: String) {
        tap("My notes")
        shot("9-add")
        tap("Type it")
        ui.onNodeWithText("Paste or type your notes").performTextInput(text)
        ui.onNodeWithText("Topic name").performScrollTo().performTextInput(title)
        shot("9-new-set")
        tap("Explain it")
        waitFor("Ask about this")
        shot("10-new-set-made")
        back()
    }

    /** From practice without the AI to the reason for an answer, the lesson about the same pages, and Pro. */
    @Test
    fun practiceLeadsToTheReasonAndTheLesson() {
        onboard()
        tap("My notes")
        tap("Type it")
        ui.onNodeWithText("Paste or type your notes").performTextInput(NOTES)
        ui.onNodeWithText("Topic name").performScrollTo().performTextInput("My practice")
        ui.onNodeWithText("Practise").performScrollTo()
        waitFor("Best for a new page")
        shot("48-two-ways")
        tap("Practise")
        waitFor("Ask about this")
        tap("Quiz")
        fun wrong() = model.quiz.value!!.question!!.let { q -> model.answer((q.correctIndex + 1) % q.choices.size) }
        wrong()
        tap("Explain why")
        waitFor("Answer Pace")
        shot("48-why")
        // The saved data reaches the screen a moment after the reply.
        ui.waitUntil(10_000) { model.study.repliesLeft == 9 && model.study.messages.size == 2 }
        tap("Report")
        waitFor("You reported this answer")
        // The next question starts without the old explanation.
        tap("Next")
        ui.waitForIdle()
        wrong()
        waitFor("9 free explanations left")
        kotlinx.coroutines.runBlocking { repository.updateProfile { it.copy(repliesUsed = 10, usageMonth = java.time.YearMonth.from(repository.today()).toString()) } }
        tap("Explain why with Pro")
        waitFor("Learn the reason behind every answer")
        shot("48-pro")
        tap("Not now, stay free")
        while (model.quiz.value?.finished != true) { if (model.quiz.value!!.chosen == null) wrong(); ui.waitForIdle(); model.nextQuestion(); ui.waitForIdle() }
        waitFor("answers were wrong")
        shot("48-offer")
        tap("Make it an AI lesson")
        waitFor("Ask about this")
        shot("48-lesson")
        ui.waitUntil(10_000) { model.study.setsLeft == 2 && model.study.sets.map { it.set.quick }.sorted() == listOf(false, true) }
        // At most one offer a day, and the practice goes on.
        val practice = model.study.sets.first { it.set.quick }
        back()
        tap("Another quiz".takeIf { ui.onAllNodes(androidx.compose.ui.test.hasText(it)).fetchSemanticsNodes().isNotEmpty() } ?: "Quiz")
        model.startQuiz(practice)
        ui.waitForIdle()
        while (model.quiz.value?.finished != true) { if (model.quiz.value!!.chosen == null) wrong(); ui.waitForIdle(); model.nextQuestion(); ui.waitForIdle() }
        waitFor("Your profile changed")
        ui.onNodeWithText("answers were wrong", substring = true).assertDoesNotExist()
    }

    /** Short handwritten notes, as the camera read them. */
    @Test
    fun whatTheCameraReadIsCheckedFirst() {
        onboard(subject = "Computer Science")
        tap("My notes")
        tap("Photos")
        photograph()
        waitFor("1 page of 20")
        val read = "Computer Networking\nWhat is computer netuork?\nA computer netuork is a group of two or more\ncornputers connected to share data\nTypes of netuork\n1. LAN (Local Area Network)\n2. MAN (Metropolitan Area Network)\n3. WAN (Wide Area Network)\nRouter: a device that conects two or more netuorks\nThe swich is in the office"
        val checked = app.learnstead.core.Spelling.load().check(read, "Computer Networking", setOf("office"))
        model.newSet.value = app.learnstead.ui.NewSet("", "Photo", listOf(app.learnstead.core.SourcePage(1, checked.text)), photographed = listOf(app.learnstead.data.PhotoPage(app.learnstead.core.SourcePage(1, checked.text), checked.fixes, checked.unsure)))
        waitFor("Is this what your page says?")
        waitFor("netuork → network")
        shot("47-check")
        val field = ui.onNode(androidx.compose.ui.test.hasText("group of two or more", substring = true) and androidx.compose.ui.test.hasSetTextAction())
        field.performScrollTo().performTextReplacement(checked.text.replace("swich", "switch").replace("office", "building"))
        waitFor("A wrong word here would be wrong in your cards too")
        shot("47-checked")
        ui.onNodeWithText("Topic name").performScrollTo().performTextInput("Computer Networking")
        tap("Practise")
        waitFor("Ask about this")
        shot("47-lesson")
        tap("Cards")
        waitFor("What is a computer network?")
        shot("47-cards")
        tap("Quiz")
        shot("47-quiz")
        ui.onNodeWithText("too little text", substring = true).assertDoesNotExist()
    }

    @Test
    fun severalPagesArePhotographedForOneSet() {
        onboard()
        tap("My notes")
        tap("Photos")
        // Google's scanner is missing here, so the phone's own camera opens.
        photograph()
        waitFor("1 page of 20")
        tap("Take another page")
        photograph()
        waitFor("2 pages of 20")
        tap("Take another page")
        photograph()
        waitFor("Read 3 pages")
        shot("26-pages")
        press("Remove page 2")
        waitFor("Read 2 pages")
    }

    private fun photograph() {
        lateinit var camera: org.robolectric.shadows.ShadowActivity.IntentForResult
        ui.waitUntil(10_000) { shadowOf(ui.activity).nextStartedActivityForResult?.also { camera = it } != null }
        assertEquals(android.provider.MediaStore.ACTION_IMAGE_CAPTURE, camera.intent.action)
        ui.activityRule.scenario.onActivity { shadowOf(it).receiveResult(camera.intent, android.app.Activity.RESULT_OK, null) }
        ui.waitForIdle()
    }

    @Test
    fun ownNotesBecomeASetAndTheStreakEndsAfterMissedDays() {
        onboard()
        addNotes("Photosynthesis", NOTES)
        openSet("Photosynthesis")
        tap("Cards")
        rateAllCards()
        tap("Now the quiz")
        answerQuiz()
        tap("Back to my class")
        // The first finished quiz on the student's own material is the moment to show Pro, once.
        waitFor("You finished a quiz from your own material")
        shot("11-upgrade")
        back()
        tap("Me")
        waitFor("1 day in a row")
        clock.advance(Duration.ofDays(14))
        model.refresh()
        waitFor("No streak yet")
    }

    /** Leaving in the middle keeps what is done, and the class shows it at once. */
    @Test
    fun theBarsFollowEveryStep() {
        onboard()
        tap("Start")
        waitFor("Ask about this")
        tap("I get it")
        tap("I get it")
        back()
        waitFor("Lesson: 2 of")
        ui.onNode(hasContentDescription("Learn") and hasStateDescription("2 of 4")).assertExists()
        shot("61-class-middle")
        // The lesson goes on where it stopped.
        tap("Go on")
        waitFor("3 of 4")
        tap("Words")
        ui.mainClock.advanceTimeBy(2_000)
        ui.waitForIdle()
        tap("Cards")
        tap("Turn the card"); tap("Easy")
        shot("61-cards")
        back()
        waitFor("Lesson: 2 of")
        assertEquals(model.study.begun!!.words.size, model.study.progress.getValue(model.study.begun!!.set.id).words.done)
        shot("61-class-words")
        tap("Topics")
        shot("61-class-open")
        tap("My notes")
        addNotes("Photosynthesis", NOTES)
        addNotes("Water cycle", NOTES)
        tap("My notes")
        waitFor("Made from my pages")
        shot("61-notes")
        unfold("Water cycle")
        shot("61-notes-other")
    }

    @Test
    fun tutorExamSubjectsAndRewards() {
        onboard()
        addNotes("Photosynthesis", NOTES)
        openSet("Photosynthesis")
        ui.onNodeWithText("Ask about this").performTextInput("What do the light reactions make?")
        press("Send")
        waitFor("Test reply")
        tap("Simpler")
        waitFor("In short")
        shot("12-tutor")

        back()
        back()
        tap("Me")
        tap("My exam")
        tap("New practice exam")
        tap("Make practice exam")
        waitFor("Question 1 of")
        val exam = model.study.exams.single()
        heard.clear()
        tap(exam.questions.first().let { it.choices[it.correctIndex] })
        // The real exam is quiet too.
        assertTrue(heard.isEmpty())
        shot("13-exam")
        tap("Submit exam")
        tap("Submit")
        waitFor("1 of ${exam.questions.size} correct")
        shot("14-exam-result")
        back()
        tap("New practice exam")
        waitFor("You have used your free practice exam")
        tap("Start free trial")
        waitFor("You have Pro")
        back()
        waitFor("Your personal plan")
        shot("15-plan-pro")

        back()
        back() // From any tab, back leads to the class.
        tap("Biology")
        shot("16-subjects")
        tap("Add a subject")
        listOf("History", "Class 11", "nothing yet").forEach(::tap)
        waitFor("Practise") // The new class is open, and not the sentence on the board anymore.
        waitFor("Class 11")
        tap("History")
        tap("Biology")
        waitUntilGone("History")
        tap("Me")
        tap("Badges")
        waitFor("First set")
        shot("17-rewards")

        // The practice exam above gave a rating.
        tap("See your record and share it")
        waitFor("Share your result")
        shot("18-record")
        tap("Share")
        ui.waitUntil(10_000) { shadowOf(ui.activity.application).nextStartedActivity?.action == Intent.ACTION_CHOOSER }
    }

    @Test
    fun aFreeStudentHasTwoSubjectsThatStay() {
        onboard()
        tap("Biology")
        ui.onNodeWithText("Delete").assertDoesNotExist()
        shot("24-subjects-free")
        tap("Add a subject")
        waitFor("History")
        // Biology is there already, and nobody can type another one.
        ui.onNodeWithText("Biology").assertDoesNotExist()
        ui.onNodeWithText("Type another subject").assertDoesNotExist()
        shot("24-add-subject")
        listOf("History", "Class 11", "nothing yet").forEach(::tap)
        waitFor("Practise")
        // The second subject has its own topics and its own free lesson.
        tap("Start")
        waitFor("Ask about this")
        back()
        tap("History")
        shot("24-subjects-full")
        ui.onNodeWithText("Delete").assertDoesNotExist()
        tap("Add a subject")
        waitFor("The free version has 2 subjects. Pro opens all of them.")
        shot("24-upgrade")
        assertEquals(listOf("Biology", "History"), model.study.data.subjects.map { it.name })
    }

    @Test
    fun theTopicsCanBeChangedAndProOpensThemAll() {
        onboard()
        tap("Start")
        tap("Quiz")
        answerQuiz(setOf(0))
        tap("Explain my mistakes")
        tap("Extra lesson on this (Pro)")
        waitFor("Let the AI teach you the whole course")
        back()
        back()
        tap("Back to my class")
        waitFor("Pro opens all topics")
        shot("23-class-locked")
        tap("Open with Pro")
        tap("Start free trial")
        waitFor("You have Pro")
        back()
        tap("Start")
        waitFor("Ask about this")
        back()
        waitForLabel("Learn")
        tap("Topics")
        waitFor("25%")
        shot("23-topics-open")
        tap("Change my topics")
        shot("23-topics")
        tap("Change topics")
        ui.onNodeWithText("New topic").performScrollTo().performTextInput("Immune system")
        tap("Add topic")
        waitFor("Immune system")
        tap("Done")
        assertEquals(13, model.study.path.size)
    }

    /** The first topic is finished, and the AI writes the second one until the gate opens. */
    private fun writeTheSecondTopic() {
        onboard("Class 9", "13 to 15")
        store.pro.value = app.learnstead.store.ProPlan("monthly")
        tap("Start")
        waitFor("Ask about this")
        tap("Cards")
        repeat(model.cards.value!!.total) { tap("Turn the card"); tap("Easy") }
        waitFor("All cards done")
        tap("Now the quiz")
        answerQuiz(setOf(0))
        waitFor("Your profile changed")
        tap("Back to my class")
        ai.gate = kotlinx.coroutines.CompletableDeferred()
        tap("Start")
        waitFor("Writing your lesson")
    }

    /** The arrow again before the page has left. */
    private fun pressBackTwiceQuickly() {
        ui.mainClock.autoAdvance = false
        repeat(2) {
            ui.onAllNodes(hasContentDescription("Back")).let { all -> all.fetchSemanticsNodes().size.let { if (it > 0) all[it - 1].performSemanticsAction(SemanticsActions.OnClick) } }
            repeat(3) { ui.mainClock.advanceTimeByFrame(); shadowOf(android.os.Looper.getMainLooper()).idle() }
        }
        ui.mainClock.autoAdvance = true
        ui.waitForIdle()
    }

    @Test
    fun theSecondTopicOpensAfterItWasWritten() {
        writeTheSecondTopic()
        ai.gate!!.complete(Unit)
        waitFor("Ask about this")
        listOf("Words", "Cards", "Quiz", "Notes", "Learn").forEach(::tap)
        waitFor("Ask about this")
        pressBackTwiceQuickly()
        // The class is still there and not an empty page.
        waitFor("Practise")
        shot("54-class")
    }

    /** While something is being made there is no arrow, and the back button of the phone does nothing. */
    private fun staysHere(title: String) {
        waitFor(title)
        assertTrue(ui.onAllNodes(hasContentDescription("Back")).fetchSemanticsNodes().isEmpty())
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.mainClock.advanceTimeBy(1_000)
        ui.waitForIdle()
        waitFor(title)
        assertTrue(!ui.activity.isFinishing)
    }

    @Test
    fun thereIsNoWayBackWhileALessonIsWritten() {
        writeTheSecondTopic()
        staysHere("Writing your lesson")
        shot("55-writing")
        ai.gate!!.completeExceptionally(app.learnstead.data.StudyException("No internet connection."))
        waitFor("That didn't work.")
        // Now the student can leave, and the class is still there.
        pressBackTwiceQuickly()
        waitFor("Practise")
    }

    @Test
    fun thereIsNoWayOutWhileTheClassIsPlanned() {
        ai.topicsGate = kotlinx.coroutines.CompletableDeferred()
        onboard()
        staysHere("Planning your class")
        shot("56-planning")
        ai.topicsGate!!.complete(Unit)
        waitFor("Your board is empty.")
    }

    @Test
    fun usedUpTopicListsLeadToProAndNotToAnotherTry() {
        ai.listsUsed = true
        onboard()
        waitFor("Your free topic lists are used")
        assertTrue(ui.onAllNodesWithText("Try again").fetchSemanticsNodes().isEmpty())
        shot("53-lists-used")
        tap("Open with Pro")
        waitFor("Restore my plan")
    }

    @Test
    fun oneTapChangesBetweenLightAndDark() {
        onboard()
        fun label(text: String) { waitForLabel(text); ui.onNode(hasContentDescription(text)).performClick(); ui.waitForIdle() }
        label("Switch to dark mode")
        assertEquals(app.learnstead.ui.LightMode.DARK, light.mode)
        val bars = { androidx.core.view.WindowCompat.getInsetsController(ui.activity.window, ui.activity.window.decorView).isAppearanceLightStatusBars }
        assertEquals(false, bars())
        shot("50-dark-class")
        // On Me this corner belongs to the settings.
        tap("Me")
        shot("51-dark-me")
        tap("My notes")
        label("Switch to light mode")
        assertEquals(app.learnstead.ui.LightMode.LIGHT, light.mode)
        assertEquals(true, bars())
        shot("52-light-notes")
        // The next start of the app keeps the choice.
        val saved = ui.activity.getSharedPreferences("screen", 0)
        app.learnstead.ui.LightChoice(saved).choose(app.learnstead.ui.LightMode.DARK)
        assertEquals(app.learnstead.ui.LightMode.DARK, app.learnstead.ui.LightChoice(saved).mode)
    }

    @Test
    fun theTopicsFollowTheBookAndProTestsAllOfThem() {
        store.pro.value = app.learnstead.store.ProPlan("token")
        onboard()
        waitFor("0 of 12 done")
        tap("Topics")
        tap("Change my topics")
        tap("Match them with my book")
        waitFor("Match your own course")
        // A photographed contents page arrives as text that the student can correct.
        model.contents.value = app.learnstead.ui.Contents(text = "The basics\nImportant terms\nHow it works\nCauses and effects\nReview")
        waitFor("Check the text and correct it")
        shot("25-match")
        tap("Match my topics")
        waitFor("0 of 5 topics done")
        assertTrue(model.study.subject.topicsMatched)
        tap("Take the start test")
        repeat(8) { i ->
            waitFor("Question ${i + 1} of 8")
            tap(if (i == 3) "I don't know" else "Right")
        }
        waitFor("7 of 8 correct")
        tap("To my class")
        assertEquals("Causes and effects", model.study.nextTopic!!.title)
        tap("Start this topic")
        waitFor("Ask about this")
        val topic = model.study.sets.single()
        model.startQuiz(topic)
        model.answer((model.quiz.value!!.question!!.correctIndex + 1) % 4)
        ui.waitUntil(10_000) { ui.waitForIdle(); model.study.mistakes.isNotEmpty() }
        back()
        back()
        tap("Ask")
        tap("Write me an extra lesson on this")
        waitFor("5 of 5")
    }

    @Test
    fun errorsAreShownOnTheBoardAndTheSampleHelps() {
        ai.offline = true
        onboard()
        waitFor("That didn't work")
        shot("26-error")
        tap("See a sample")
        waitFor("Ask about this")
        back()
        ai.offline = false
        tap("Try again")
        waitFor("0 of 12 done")
    }

    private val StudyViewModel.study get() = (screen.value as Screen.Ready).study

    private companion object {
        val NOTES = """
            Photosynthesis changes light energy into chemical energy inside the chloroplast.
            The light reactions happen in the thylakoid membrane and release oxygen gas.
            Chlorophyll absorbs mostly blue and red light from the visible spectrum.
            The Calvin cycle builds sugar from carbon dioxide inside the stroma.
            Water molecules are split and their electrons replace those lost by chlorophyll.
            ATP synthase uses the proton gradient to produce energy carriers for the cycle.
            Stomata open during daytime and allow carbon dioxide to enter the leaves.
            Plants store extra glucose as starch, which feeds the roots during winter.
            Bright conditions raise the rate until another factor becomes limiting.
            Warm temperatures help enzymes work faster, while extreme heat destroys their shape.
            Cactus species collect carbon dioxide at night and save precious moisture.
            Respiration later releases the stored energy inside mitochondria of every living cell.
            Farmers increase harvests by controlling greenhouse temperature, humidity and lighting.
        """.trimIndent()
    }
}
