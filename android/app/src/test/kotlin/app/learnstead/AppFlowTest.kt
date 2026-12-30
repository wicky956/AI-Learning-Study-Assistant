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
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        online, repository.backup, ui.activity.getSharedPreferences("account", 0), "phone",
    )

    @Before
    fun open() {
        // The provider remembers the folder of the test before this one.
        androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(ui.activity)
        model = StudyViewModel(repository(ui.activity, clock, PretendAi(delayMillis = 0), store).also { repository = it }, PageReader(ui.activity), store, accounts(), app.learnstead.focus.FocusTimer { clock.time.toEpochMilli() }, FakeRecorder(clock), transcriber)
        newPhone.value = model
        ui.setContent { LearnsteadUi(newPhone.value!!, AppParts(store, sounds = { sound, step -> heard += sound to step })) }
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

    private fun onboard(age: String, button: String) {
        waitFor("Your pages become your lessons")
        shot("0-show")
        tap("Get started")
        ui.onNodeWithText("Your age").performTextInput(age)
        shot("1-age")
        tap("Next")
        waitFor("Subject")
        ui.onNodeWithText("Subject").performTextInput("Biology")
        shot("1-subject")
        tap("Next")
        waitFor("Where do you study it?")
        shot("1-level")
        listOf("College", "Intermediate", "Pass the exam", "I have no date yet").forEach(::tap)
        waitFor("20 minutes")
        shot("1-minutes")
        tap("20 minutes")
        waitFor("Shall I remind you")
        shot("1-reminder")
        tap("Yes, remind me")
        shot("1-begin")
        tap(button)
    }

    @Test
    fun youngerThan13IsStopped() {
        tap("Get started")
        tap("Next")
        waitFor("Enter your age")
        ui.onNodeWithText("Your age").performTextInput("12")
        tap("Next")
        waitFor("aged 13 and older.")
        ui.onNodeWithText("Your age").assertIsDisplayed()
    }

    @Test
    fun progressIsSavedAndComesBackOnANewPhone() {
        onboard("20", "Try a sample chapter")
        waitFor("1 of 5 done")
        press("Profile and settings")
        tap("Sign in with Google")
        waitFor("Your progress is saved")
        waitFor("Last saved")
        shot("account-saved")

        // A new phone has the app's first page and the same account.
        kotlinx.coroutines.runBlocking { repository.deleteEverything() }
        ui.activity.getSharedPreferences("account", 0).edit().clear().commit()
        model = StudyViewModel(repository, PageReader(ui.activity), store, accounts())
        newPhone.value = model
        waitFor("Get started")
        tap("Get started")
        ui.onNodeWithText("Your age").performTextInput("21")
        tap("Next")
        waitFor("Used Learnstead before?")
        shot("account-welcome")
        tap("Sign in with Google")
        waitFor("1 of 5 done")
        assertEquals(21, model.study.profile.age)
        assertEquals("Biology", model.study.subject.name)
        assertEquals("sara@example.com", model.account!!.value.email)

        // Another phone saves, and this one has changed as well.
        kotlinx.coroutines.runBlocking {
            online.save("test-sara", repository.backup.make()!!.data, null, replace = true)
            repository.updateProfile { it.copy(points = 777) }
        }
        press("Profile and settings")
        tap("Save now")
        waitFor("Which progress do you want to keep?")
        tap("Keep what is on this phone")
        waitUntilGone("Which progress do you want to keep?")
        assertEquals(777, model.study.profile.points)
        tap("Delete everything")
        waitFor("and your saved progress from your account")
        tap("Delete")
        waitFor("Your pages become your lessons")
        assertEquals(null, model.account!!.value.email)
        assertEquals(null, kotlinx.coroutines.runBlocking { online.load("test-sara", null) })
    }

    @Test
    fun aNewStudentIsGuidedOnceThroughEverything() {
        onboard("20", "Try a sample chapter")
        waitFor("1 of 5 done")
        assertTrue(model.study.profile.reminderOn)
        shot("1-steps")
        tap("Read the short notes")
        model.study.firstNotes!!.notes.sortedBy { it.position }.forEach { note ->
            waitFor(note.heading)
            repeat(note.bullets.size - 1) { tap("Next point") }
            ui.onAllNodes(hasText("Next note") or hasText("Finish"))[0].performScrollTo().performClick()
            ui.waitForIdle()
        }
        tap("Review the flashcards")
        waitFor("Say the answer in your head")
        tap("Got it")
        waitUntilGone("Say the answer in your head")
        repeat(10) { tap("Show answer"); tap("I knew it") }
        tap("Continue learning")
        waitFor("3 of 5 done")

        tap("Take a short quiz")
        waitFor("Pick one answer")
        repeat(10) { i ->
            val question = model.quiz.value!!.question!!
            tap(question.choices[(question.correctIndex + 1) % 4])
            if (i == 0) waitFor("explains this question from your own page")
            tap(if (i == 9) "Finish" else "Next question")
            if (i == 0) waitUntilGone("Pick one answer")
        }
        tap("Continue learning")
        tap("Ask the tutor")
        waitFor("Ask in your own words")
        ui.onNode(hasSetTextAction()).performTextInput("What is ATP?")
        tap("Send")
        waitFor("Test reply")
        tap("Study")
        waitFor("You know the basics")
        shot("1-steps-done")
        tap("Got it")
        waitFor("Fix your mistakes")

        // Later tips come one at a time.
        waitFor("You have made progress")
        tap("Got it")
        waitFor("Your plan shows what comes next")
        ui.onAllNodesWithText("See plan").let { it[it.fetchSemanticsNodes().lastIndex] }.performScrollTo().performClick()
        waitFor("Readiness combines")
        back()
        waitFor("makes your streak longer")
        tap("Got it")
        waitUntilGone("makes your streak longer")

        press("Profile and settings")
        tap("Open the guide")
        shot("1-guide")
        tap("Show the first steps and tips again")
        waitFor("4 of 5 done")
    }

    private fun waitUntilGone(text: String) = ui.waitUntil(10_000) { ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty() }

    @Test
    fun sampleChapterFromCardsToFinishedDay() {
        onboard("20", "Try a sample chapter")
        waitFor("1 of 5 done")
        shot("2-today")
        tap("Practise with flashcards")
        tap("Show answer")
        shot("3-card")
        tap("Didn't know it")
        // The open card can be swiped as well: left to see it again, right when it was known.
        tap("Show answer")
        swipeCard(right = false)
        assertEquals(0, model.cards.value!!.remembered)
        tap("Show answer")
        swipeCard(right = true)
        assertEquals(1, model.cards.value!!.remembered)
        repeat(9) { tap("Show answer"); tap("I knew it") }
        waitFor("You remembered 10 cards")
        tap("Take a short quiz")
        repeat(10) { i ->
            waitFor("Question ${i + 1} of 10")
            val question = model.quiz.value!!.question!!
            tap(question.choices[if (i == 0) (question.correctIndex + 1) % 4 else question.correctIndex])
            if (i == 0) { waitFor("Not quite"); shot("4-quiz") }
            tap(if (i == 9) "Finish" else "Next question")
        }
        waitFor("9 of 10 correct")
        // One wrong answer first. After that, every right one in a row is a step higher.
        assertEquals(listOf(Sound.WRONG to 0) + (0..8).map { Sound.RIGHT to it }, heard.filter { it.first == Sound.WRONG || it.first == Sound.RIGHT })
        ui.waitUntil(5_000) { heard.any { it.first == Sound.FINISH || it.first == Sound.BADGE } }
        shot("4-quiz-result")
        tap("Explain my mistakes")
        waitFor("You missed 1 question here")
        shot("4-mistakes")
        tap("Explain my mistakes")
        waitFor("You picked")
        waitFor("Got it now?")
        shot("4-explained")
        tap("Try these questions again")
        tap(model.quiz.value!!.question!!.rightAnswer)
        tap("Finish")
        waitFor("off your list")
        shot("4-fixed")
        assertTrue(model.study.mistakes.isEmpty())
        tap("Continue learning")
        waitFor("Today's plan is done")
        shot("5-done")
        tap("Library")
        waitFor("Your study sets")
        assertTrue(ui.onAllNodes(hasContentDescription("Covered")).fetchSemanticsNodes().isNotEmpty())
        shot("6-library")
        ui.onNodeWithText("Cellular Respiration", substring = true).performClick()
        waitFor("Core Equation")
        shot("6-notes")
        val notes = model.study.sets.single().notes.sortedBy { it.position }
        tap("Learn step by step")
        notes.forEachIndexed { i, note ->
            waitFor(note.heading)
            repeat(note.bullets.size - 1) { tap("Next point") }
            waitFor("say it in your own words")
            if (i == 0) shot("6b-learn")
            tap(if (note == notes.last()) "Finish" else "Next note")
        }
        waitFor("You went through ${notes.size} notes")
        shot("6c-learned")
        back()
        ui.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        back()
        tap("Study")
        tap("See plan")
        waitFor("Your days")
        shot("7-plan")
        back()
        press("Profile and settings")
        waitFor("Daily reminder")
        shot("8-settings")
        tap("Listen to one")
        assertEquals(Sound.FINISH, heard.last().first)
        tap("Sounds")
        waitUntilGone("Listen to one")
        tap("Vibration")
        ui.waitUntil(5_000) { ui.waitForIdle(); !model.study.profile.vibrationOn }
        heard.clear()
        back()
        tap("Study")
        tap("Take another quiz")
        waitFor("Question 1 of 10")
        tap(model.quiz.value!!.question!!.rightAnswer)
        waitFor("Correct")
        assertTrue(heard.isEmpty())
    }

    @Test
    fun gamesFoldersSearchAndTheFocusTimer() {
        onboard("20", "Try a sample chapter")
        waitFor("1 of 5 done")
        press("Add material")
        addNotes("Photosynthesis", NOTES)

        tap("Library")
        ui.onNodeWithText("Cellular Respiration", substring = true).performScrollTo().performClick()
        waitFor("Core Equation")
        shot("30-set")
        tap("Fill in the blank")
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

        tap("Match")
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
        waitFor("In Term 1")
        shot("31-library")
        tap("Term 1")
        waitUntilGone("Photosynthesis")
        tap("All")
        ui.onNodeWithText("Search your sets").performTextInput("photo")
        waitUntilGone("Cellular Respiration")
        tap("Clear")
        tap("A to Z")
        waitFor("Cellular Respiration")

        tap("Study")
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
        waitFor("Study without a break, then rest")
    }

    @Test
    fun questionsAreSolvedAndWrittenWorkIsGraded() {
        onboard("20", "Try a sample chapter")
        waitFor("1 of 5 done")
        press("Add material")
        tap("A photo of your homework, step by step")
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

        tap("Library")
        ui.onNodeWithText("Cellular Respiration", substring = true).performScrollTo().performClick()
        waitFor("Core Equation")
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
        ui.onAllNodesWithText("Hand in").let { it[it.fetchSemanticsNodes().lastIndex] }.performClick()
        waitFor("What went well")
        shot("41-graded")
        ui.onAllNodesWithText("Show a full answer")[0].performScrollTo().performClick()
        waitFor("A full answer")
        shot("41-answers")
        tap("Back to the set")
        waitFor("I have covered this topic")

        tap("Podcast")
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
        tap("Study")
        tap("Grade my paper")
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
        onboard("20", "Try a sample chapter")
        waitFor("1 of 5 done")
        press("Add material")
        shot("44-menu")
        tap("Record a lecture")
        waitFor("Language of the lecture")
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
        waitFor("Recording your lecture")
        tap("Recording your lecture")
        tap("Finish")
        waitFor("Your recording is ready")
        shot("44-ready")
        transcriber.length = 30 * 60_000
        tap("Write it down")
        waitFor("It can have up to 20 minutes")
        transcriber.length = 95_000
        tap("Write it down")
        waitFor("words written down")
        ui.onNodeWithText("Topic name").performScrollTo().performTextInput("Photosynthesis lecture")
        shot("44-words")
        tap("Make study set")
        waitFor("Your study set is ready")
        assertEquals(app.learnstead.lecture.Tape.EMPTY, model.recorder!!.state.value.tape)
        back()
        press("Add material")
        tap("Record a lecture")
        waitFor("You have used your free lecture")
        shot("44-used")
    }

    private fun waitForLabel(text: String) = ui.waitUntil(10_000) { ui.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun swipeCard(right: Boolean) {
        ui.onNodeWithText("Answer").performTouchInput { if (right) swipeRight(0f, 500f) else swipeLeft(500f, 0f) }
        ui.waitForIdle()
    }

    private fun back() {
        ui.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    private fun addNotes(title: String, text: String) {
        // The welcome opens this page by itself.
        waitFor("What do you have?")
        shot("9-add")
        tap("Type or paste notes")
        ui.onNodeWithText("Paste or type your notes").performTextInput(text)
        ui.onNodeWithText("Topic name").performScrollTo().performTextInput(title)
        shot("9-new-set")
        tap("Make study set")
        waitFor("I have covered this topic")
        shot("10-new-set-made")
        back()
    }

    @Test
    fun severalPagesArePhotographedForOneSet() {
        onboard("20", "Try a sample chapter")
        waitFor("1 of 5 done")
        press("Add material")
        waitFor("What do you have?")
        shot("26-menu")
        tap("Take photos")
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
        onboard("20", "Add my material")
        addNotes("Photosynthesis", NOTES)
        waitFor("1 of 5 done")
        val cards = model.study.dueCards.size
        tap("Practise with flashcards")
        repeat(cards) { tap("Show answer"); tap("I knew it") }
        tap("Take a short quiz")
        val questions = model.quiz.value!!.questions.size
        repeat(questions) {
            val question = model.quiz.value!!.question!!
            tap(question.choices[question.correctIndex])
            tap(if (it == questions - 1) "Finish" else "Next question")
        }
        tap("Continue learning")
        // The first finished quiz on the student's own material is the moment to show Pro, once.
        waitFor("You finished a quiz from your own material")
        shot("11-upgrade")
        back()
        waitFor("Your streak is 1 day")
        clock.advance(Duration.ofDays(14))
        model.refresh()
        press("Streak: 0 days. See your rewards")
        waitFor("Streak: 0 days")
    }

    @Test
    fun tutorExamSubjectsAndRewards() {
        onboard("20", "Add my material")
        addNotes("Photosynthesis", NOTES)

        tap("Tutor")
        waitFor("Ask about anything")
        ui.onNode(hasSetTextAction()).performTextInput("What do the light reactions make?")
        tap("Send")
        waitFor("Test reply")
        tap("Simpler")
        waitFor("In short")
        shot("12-tutor")

        tap("Study")
        tap("See plan")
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

        back() // From any tab, back leads to Today.
        press("Subject: Biology. Change or add a subject")
        tap("Add a subject")
        ui.onNodeWithText("Subject name").performTextInput("History")
        shot("16-subjects")
        tap("Save subject")
        waitFor("History")
        press("Subject: History. Change or add a subject")
        tap("Biology")
        press("Streak: 0 days. See your rewards")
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
    fun theAiTeachesTheWholeCourse() {
        onboard("20", "Let the AI write my material")
        waitFor("No material? No problem")
        ui.onNodeWithText("Paste your syllabus (optional)").performScrollTo().performTextInput("Cells\nEnergy\nGenes\nPlants")
        shot("20-path-form")
        tap("Make my topic list")
        waitFor("0 of 4 topics done")
        shot("21-path")
        tap("Start this topic")
        waitFor("Page 1 of 4. Written by AI")
        shot("22-lesson")
        repeat(3) { tap("Next page") }
        tap("Finish")
        waitFor("You finished the lesson")
        tap("Take a short quiz")
        val questions = model.quiz.value!!.questions.size
        repeat(questions) { i ->
            val question = model.quiz.value!!.question!!
            tap(question.choices[(question.correctIndex + if (i == 0) 1 else 0) % 4])
            tap(if (i == questions - 1) "Finish" else "Next question")
        }
        tap("Explain my mistakes")
        tap("Extra lesson on this (Pro)")
        waitFor("Let the AI teach you the whole course")
        back()
        back()
        waitFor("Keep going with Pro")
        shot("23-path-locked")
        tap("See Pro")
        tap("Start free trial")
        waitFor("You have Pro")
        back()
        waitFor("Energy")
        tap("Start this topic")
        waitFor("Page 1 of 4. Written by AI")
        back()
        tap("Change topics")
        ui.onNodeWithText("New topic").performScrollTo().performTextInput("Evolution")
        tap("Add topic")
        waitFor("Evolution")
        tap("Done")
        assertEquals(5, model.study.path.size)
        back()
        tap("AI Study Path")
        waitFor("1 of 5 topics done")
    }

    @Test
    fun proFindsOutFirstWhatTheStudentKnows() {
        store.pro.value = app.learnstead.store.ProPlan("token")
        onboard("20", "Let the AI write my material")
        tap("Make my topic list")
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
        shot("24-start-test")
        tap("See my path")
        waitFor("The start test showed that this one needs work")
        assertEquals("Causes and effects", model.study.nextTopic!!.title)
        tap("Start this topic")
        waitFor("Page 1 of 4. Written by AI")
        val topic = model.study.sets.single()
        back()
        back()
        model.startQuiz(topic)
        model.answer((model.quiz.value!!.question!!.correctIndex + 1) % 4)
        ui.waitUntil(10_000) { ui.waitForIdle(); model.study.mistakes.isNotEmpty() }
        tap("Tutor")
        tap("Write me an extra lesson on this")
        waitFor("Page 5 of 5. Written by AI")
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
