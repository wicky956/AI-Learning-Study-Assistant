package app.learnstead

import app.learnstead.core.Learner
import app.learnstead.core.Skill
import app.learnstead.core.SourcePage
import app.learnstead.core.StudyAim
import app.learnstead.core.StudyLevel
import app.learnstead.data.Course
import app.learnstead.data.Digests
import app.learnstead.data.LessonRequest
import app.learnstead.data.Message
import app.learnstead.data.Mistake
import app.learnstead.data.ReportKind
import app.learnstead.data.ServerServices
import app.learnstead.data.StudyException
import app.learnstead.data.TopicDraft
import app.learnstead.data.TutorMode
import app.learnstead.data.TutorQuestion
import app.learnstead.data.deviceId
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ServerServicesTest {
    private val server = MockWebServer()
    private val pages = listOf(SourcePage(4, "Mitochondria release energy from glucose."))
    private val learner = Learner(StudyLevel.MASTERS, Skill.ADVANCED, StudyAim.TOP_GRADE)
    private val phone = deviceId(RuntimeEnvironment.getApplication())
    private val api by lazy { ServerServices(server.url("/").toString().trimEnd('/'), { phone }, { "play-token" }) { "proof of $it" } }

    @After
    fun stop() = server.shutdown()

    @Test
    fun aSignedInPhoneSendsItsSessionAndUnderstandsTheAnswers() = runBlocking {
        val signedIn = ServerServices(server.url("/").toString().trimEnd('/'), { phone }, { null }, { "s1" }) { "proof" }
        server.enqueue(MockResponse().setBody("{\"ok\":true}"))
        signedIn.addBonusReplies()
        assertEquals("s1", JSONObject(server.takeRequest().body.readUtf8()).getString("session"))

        server.enqueue(MockResponse().setBody("{\"session\":\"s2\",\"saved\":{\"revision\":\"r1\",\"savedAt\":\"2026-12-29T10:00:00.000Z\"}}"))
        val answer = signedIn.signIn("token")
        assertEquals("s2" to java.time.Instant.parse("2026-12-29T10:00:00Z"), answer.session to answer.savedAt)
        val request = server.takeRequest()
        assertEquals("/api/account/sign-in", request.path)
        assertEquals("proof", request.getHeader("X-Integrity-Token"))

        server.enqueue(MockResponse().setBody("{\"revision\":\"r1\"}"))
        assertEquals(null, signedIn.load("s2", "r1")!!.data)
        assertEquals(null, server.takeRequest().getHeader("X-Integrity-Token"))
        server.enqueue(MockResponse().setBody("{}"))
        assertEquals(null, signedIn.load("s2", null))
        server.enqueue(MockResponse().setResponseCode(409).setBody("{\"error\":\"Another phone\"}"))
        val conflict = runCatching { signedIn.save("s2", "AAAA", "r1", false) }.exceptionOrNull() as StudyException
        assertEquals(409, conflict.status)
    }

    @Test
    fun sendsThePagesWithProofForExactlyThisRequest() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"title":"Cells","notes":[],"quizQuestions":[],"flashcards":[
            {"front":"F","back":"B","sourcePage":4,"supportingQuote":"release energy from glucose"}]}"""))
        val content = api.makeSet("Cells", pages, learner)
        assertEquals("B", content.cards.single().back)

        val request = server.takeRequest()
        val body = request.body.readByteArray()
        assertEquals("/api/study-sets/generate", request.path)
        assertEquals("proof of ${Digests.requestHash(body)}", request.getHeader("X-Integrity-Token"))
        val json = JSONObject(String(body))
        assertTrue(json.getString("deviceId").matches(Regex("[0-9a-f]{64}")))
        assertEquals("""{"level":"masters","skill":"advanced","aim":"top_grade"}""", json.getJSONObject("learner").toString())
        assertEquals("play-token", json.getString("purchaseToken"))
        assertEquals(4, json.getJSONArray("pages").getJSONObject(0).getInt("pageNumber"))
    }

    @Test
    fun showsTheServersMessageWhenALimitIsReached() {
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":"You can make more from January 1."}"""))
        val error = assertThrows(StudyException::class.java) { runBlocking { api.makeSet("Cells", pages, learner) } }
        assertEquals("You can make more from January 1.", error.message)
    }

    @Test
    fun asksTheTutorWithTheChatAndThePassages() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"topics":[{"title":"Cells","short":"Cells","summary":"Parts"},{"title":" ","summary":""}]}"""))
        val course = Course("Biology", "AQA", learner)
        assertEquals(listOf(TopicDraft("Cells", "Parts", "Cells")), api.makeTopics(course, "Unit 1").topics)
        val asked = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("AQA" to "Unit 1", asked.getString("examBoard") to asked.getString("syllabus"))

        server.enqueue(MockResponse().setBody("""{"title":"Cells","pages":[{"pageNumber":1,"text":"Cells\nEvery cell has a thin membrane."}],"flashcards":[{"front":"What?","back":"It","sourcePage":1,"supportingQuote":"cell has a thin membrane"}]}"""))
        val lesson = api.makeLesson(course, LessonRequest(TopicDraft("Cells", "Parts"), listOf("Energy")))
        assertEquals(1 to 1, lesson.pages.size to lesson.cards.size)
        assertEquals("/api/study-path/lesson", server.takeRequest().path)

        server.enqueue(MockResponse().setBody("""{"safety":false,"reply":" Look at page 4. ","pages":[4]}"""))
        val chat = listOf(Message(subjectId = "s", fromStudent = false, text = "Hello"), Message(subjectId = "s", fromStudent = true, text = "Why?"))
        val reply = api.askTutor(TutorQuestion("Biology", learner, TutorMode.SIMPLER, deep = true, chat, pages, listOf(Mistake("Where?", "Stroma", null))))
        assertEquals("Look at page 4.", reply.text)
        assertEquals(listOf(4), reply.pages)
        val request = server.takeRequest()
        assertEquals("/api/tutor/reply", request.path)
        val json = JSONObject(request.body.readUtf8())
        assertEquals("simpler", json.getString("mode"))
        assertTrue(json.getBoolean("deep"))
        assertEquals("""[{"question":"Where?","rightAnswer":"Stroma"}]""", json.getJSONArray("mistakes").toString())
        assertEquals("""[{"role":"tutor","text":"Hello"},{"role":"student","text":"Why?"}]""", json.getJSONArray("messages").toString())
        assertEquals(1, json.getJSONArray("passages").length())
    }

    @Test
    fun examsBonusesAndReportsUseTheirOwnAddresses() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"title":"B","quizQuestions":[{"question":"Q","choices":["a","b","c","d"],"correctIndex":1,
            "explanation":"E","sourcePage":4,"supportingQuote":"release energy from glucose"}]}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setBody("{}"))
        assertEquals(1, api.makeExam("B", pages, learner).single().correctIndex)
        api.addBonusReplies()
        api.report(ReportKind.TUTOR, "Wrong", null)
        assertEquals("/api/practice-exams/generate", server.takeRequest().path)
        assertEquals("/api/tutor/bonus", server.takeRequest().path)
        val report = server.takeRequest()
        assertEquals("/api/reports", report.path)
        assertEquals("tutor", JSONObject(report.body.readUtf8()).getString("kind"))
    }

    @Test
    fun questionsTestsPapersAndPodcastsGoToTheirOwnAddresses() = runBlocking {
        fun sent() = server.takeRequest().let { it.path to JSONObject(it.body.readUtf8()) }
        server.enqueue(MockResponse().setBody("""{"question":"2x=4","steps":[{"title":"Divide","text":"x = 2"}],"answer":"2","practice":"3x=9","practiceAnswer":"3"}"""))
        assertEquals("Divide", api.solve("Maths", learner, "", "/9j/abc").steps.single().title)
        sent().let { (path, body) -> assertEquals("/api/solve" to "/9j/abc", path to body.getString("image")) }

        // A question without a real quote from the page is left out.
        server.enqueue(MockResponse().setBody("""{"questions":[{"question":"Why?","maxPoints":4,"sourcePage":4,"supportingQuote":"release energy from glucose"},{"question":"No","maxPoints":4,"sourcePage":9,"supportingQuote":"nowhere"}]}"""))
        val questions = api.makeWrittenTest("Cells", pages, learner)
        assertEquals(listOf("Why?"), questions.map { it.question })
        assertEquals("/api/written-tests/generate", sent().first)

        val grading = """{"answers":[{"question":"Why?","answer":"ATP","points":9,"maxPoints":4,"feedback":"Good","modelAnswer":"Full"}],"strengths":"s","improve":"i"}"""
        server.enqueue(MockResponse().setBody(grading))
        assertEquals(4, api.gradeTest("Biology", learner, app.learnstead.data.WrittenTest(questions, listOf("ATP")), pages).points)
        sent().let { (path, body) ->
            assertEquals("/api/written-tests/grade", path)
            assertEquals("ATP", body.getJSONArray("answers").getJSONObject(0).getString("answer"))
        }
        server.enqueue(MockResponse().setBody(grading))
        api.gradePaper("Biology", learner, "Essay", "", listOf("/9j/a", "/9j/b"))
        sent().let { (path, body) -> assertEquals("/api/papers/grade" to 2, path to body.getJSONArray("images").length()) }

        server.enqueue(MockResponse().setBody("""{"lines":[{"speaker":0,"text":"Hello"},{"speaker":1,"text":" "}]}"""))
        assertEquals(1, api.makePodcast("Cells", pages, learner).lines.size)
        assertEquals("/api/podcasts/generate", sent().first)

        // A server that was not updated yet.
        server.enqueue(MockResponse().setResponseCode(404).setBody("{}"))
        val error = assertThrows(StudyException::class.java) { runBlocking { api.makePodcast("Cells", pages, learner) } }
        assertTrue(error.message!!.contains("doesn't have this feature yet"))
    }
}
