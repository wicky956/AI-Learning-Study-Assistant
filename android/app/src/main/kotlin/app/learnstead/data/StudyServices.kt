package app.learnstead.data

import app.learnstead.account.AccountServer
import app.learnstead.account.SavedProgress
import app.learnstead.account.SignedIn
import app.learnstead.core.Learner
import app.learnstead.core.Material
import app.learnstead.core.QuizQuestion
import app.learnstead.core.SourcePage
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A message that can be shown to the student as it is. */
class StudyException(message: String, cause: Throwable? = null, /** The server's answer, when there was one. */ val status: Int? = null) : Exception(message, cause)

enum class TutorMode { GUIDE, SIMPLER, EXAMPLE, QUIZ, MISTAKES }

data class TutorQuestion(
    val subject: String,
    val learner: Learner,
    val mode: TutorMode,
    /** Asks the stronger model, which only Pro includes. */
    val deep: Boolean,
    /** The chat so far, oldest first. The last message is the student's question. */
    val messages: List<Message>,
    val passages: List<SourcePage>,
    /** Wrong quiz answers about these passages. */
    val mistakes: List<Mistake> = emptyList(),
)

/** [safety] is true when the student may be in danger, and then [text] is empty. */
data class TutorReply(val text: String, val pages: List<Int>, val safety: Boolean = false)

enum class ReportKind { QUESTION, TUTOR, LESSON, SOLUTION, GRADING, PODCAST }

/** What the AI writes a course for. */
data class Course(val subject: String, val examBoard: String, val learner: Learner)

data class TopicDraft(val title: String, val summary: String, /** For a small button. Older servers send none. */ val short: String = "")

/** With [questions] that find the place to begin, when the student knows something already. */
data class TopicList(val topics: List<TopicDraft>, val questions: List<StartQuestion> = emptyList())

/** One question of the test before the first lesson. [topic] is a position in the topic list. */
data class StartQuestion(val topic: Int, val question: String, val choices: List<String>, val correctIndex: Int, val explanation: String)

/** With [mistakes] it asks for a short extra lesson about just those. */
data class LessonRequest(
    val topic: TopicDraft,
    val others: List<String>,
    /** Parts of the student's own material about this topic. */
    val pages: List<SourcePage> = emptyList(),
    val mistakes: List<Mistake> = emptyList(),
)

/** Everything that needs the AI or our server. Practice itself works without it. */
interface StudyServices {
    suspend fun makeSet(title: String, pages: List<SourcePage>, learner: Learner): StudySetContent
    suspend fun makeExam(title: String, pages: List<SourcePage>, learner: Learner): List<QuizQuestion>
    suspend fun askTutor(question: TutorQuestion): TutorReply
    suspend fun makeTopics(course: Course, syllabus: String, check: Boolean = false): TopicList
    suspend fun makeStartTest(course: Course, topics: List<String>): List<StartQuestion>

    /** The pages of the result are the lesson itself. */
    suspend fun makeLesson(course: Course, request: LessonRequest): StudySetContent

    /** The photo is JPEG in base64. One of the two is enough. */
    suspend fun solve(subject: String, learner: Learner, question: String, photo: String?): Solution
    suspend fun makeWrittenTest(title: String, pages: List<SourcePage>, learner: Learner): List<WrittenQuestion>
    suspend fun gradeTest(subject: String, learner: Learner, test: WrittenTest, pages: List<SourcePage>): Grading

    /** Grades work from outside the app, as photos or as text. */
    suspend fun gradePaper(subject: String, learner: Learner, task: String, text: String, photos: List<String>): Grading
    suspend fun makePodcast(title: String, pages: List<SourcePage>, learner: Learner): Podcast

    /** Records that the student watched a rewarded ad. */
    suspend fun addBonusReplies()
    suspend fun report(kind: ReportKind, text: String, sourcePage: Int?)
}

/**
 * Sends only the text of the chosen pages. The original PDF or photo stays on the phone.
 * [deviceId] lets the server count use for each phone, [purchaseToken] shows that the student
 * has Pro, and [integrityToken] gets the proof that this app sent the request with the given hash.
 */
class ServerServices(
    private val serverUrl: String,
    private val deviceId: () -> String,
    private val purchaseToken: () -> String?,
    /** The account, when the student signed in to save progress. */
    private val session: () -> String? = { null },
    private val integrityToken: suspend (requestHash: String) -> String?,
) : StudyServices, AccountServer {

    override suspend fun makeSet(title: String, pages: List<SourcePage>, learner: Learner): StudySetContent =
        StudySetContent.parse(post("study-sets/generate", material(title, pages, learner)), pages)

    override suspend fun makeExam(title: String, pages: List<SourcePage>, learner: Learner): List<QuizQuestion> =
        StudySetContent.parse(post("practice-exams/generate", material(title, pages, learner)), pages).questions

    override suspend fun askTutor(question: TutorQuestion): TutorReply {
        val answer = post(
            "tutor/reply",
            JSONObject()
                .put("subject", question.subject)
                .put("learner", toJson(question.learner))
                .put("mode", question.mode.name.lowercase())
                .put("deep", question.deep)
                .put("messages", JSONArray(question.messages.map {
                    JSONObject().put("role", if (it.fromStudent) "student" else "tutor").put("text", it.text)
                }))
                .put("passages", toJson(question.passages))
                .put("mistakes", mistakes(question.mistakes)),
        )
        val pages = answer.optJSONArray("pages") ?: JSONArray()
        return TutorReply(answer.optString("reply").trim(), List(pages.length()) { pages.getInt(it) }, answer.optBoolean("safety"))
    }

    override suspend fun makeTopics(course: Course, syllabus: String, check: Boolean): TopicList {
        val answer = post("study-path/topics", toJson(course).put("syllabus", syllabus).put("check", check))
        val topics = answer.objects("topics").map { TopicDraft(it.optString("title").trim(), it.optString("summary").trim(), it.optString("short").trim()) }.filter { it.title.isNotEmpty() }
        return TopicList(topics, startQuestions(answer, topics.size))
    }

    override suspend fun makeStartTest(course: Course, topics: List<String>): List<StartQuestion> =
        startQuestions(post("study-path/start-test", toJson(course).put("topics", JSONArray(topics))), topics.size)

    private fun startQuestions(answer: JSONObject, topics: Int): List<StartQuestion> =
        answer.objects("questions").map { StartQuestion(it.optInt("topic", -1), it.optString("question"), it.strings("choices"), it.optInt("correctIndex", -1), it.optString("explanation")) }
            .filter { it.topic in 0 until topics && it.choices.size == 4 && it.correctIndex in 0..3 }

    override suspend fun makeLesson(course: Course, request: LessonRequest): StudySetContent {
        val answer = post(
            "study-path/lesson",
            toJson(course)
                .put("topic", request.topic.title)
                .put("summary", request.topic.summary)
                .put("others", JSONArray(request.others))
                .put("pages", toJson(request.pages))
                .put("mistakes", mistakes(request.mistakes)),
        )
        return StudySetContent.parse(answer, StudySetContent.parsePages(answer))
    }

    private fun about(subject: String, learner: Learner) = JSONObject().put("subject", subject).put("learner", toJson(learner))

    override suspend fun solve(subject: String, learner: Learner, question: String, photo: String?): Solution =
        Solution.parse(post("solve", about(subject, learner).put("question", question).put("image", photo)))

    override suspend fun makeWrittenTest(title: String, pages: List<SourcePage>, learner: Learner): List<WrittenQuestion> =
        post("written-tests/generate", material(title, pages, learner)).objects("questions").map(WrittenQuestion::parse)
            .filter { it.question.isNotEmpty() && Material.isSupported(it.supportingQuote, it.sourcePage, pages) }

    override suspend fun gradeTest(subject: String, learner: Learner, test: WrittenTest, pages: List<SourcePage>): Grading {
        val answers = test.questions.zip(test.answers) { q, a -> JSONObject().put("question", q.question).put("maxPoints", q.maxPoints).put("answer", a) }
        return Grading.parse(post("written-tests/grade", about(subject, learner).put("answers", JSONArray(answers)).put("pages", toJson(pages))))
    }

    override suspend fun gradePaper(subject: String, learner: Learner, task: String, text: String, photos: List<String>): Grading =
        Grading.parse(post("papers/grade", about(subject, learner).put("task", task).put("text", text).put("images", JSONArray(photos))))

    override suspend fun makePodcast(title: String, pages: List<SourcePage>, learner: Learner): Podcast =
        Podcast.parse(post("podcasts/generate", material(title, pages, learner)))

    private fun toJson(course: Course) =
        JSONObject().put("subject", course.subject).put("examBoard", course.examBoard).put("learner", toJson(course.learner))

    private fun mistakes(all: List<Mistake>) = JSONArray(all.map {
        JSONObject().put("question", it.question).put("rightAnswer", it.rightAnswer).put("chosen", it.chosen)
    })

    override suspend fun addBonusReplies() {
        post("tutor/bonus", JSONObject())
    }

    override suspend fun report(kind: ReportKind, text: String, sourcePage: Int?) {
        post("reports", JSONObject().put("kind", kind.name.lowercase()).put("text", text).put("sourcePage", sourcePage))
    }

    override suspend fun signIn(idToken: String): SignedIn {
        val answer = post("account/sign-in", JSONObject().put("idToken", idToken))
        return SignedIn(answer.getString("session"), answer.optJSONObject("saved")?.let { Instant.parse(it.getString("savedAt")) })
    }

    override suspend fun save(session: String, data: String, base: String?, replace: Boolean): String =
        account("save", JSONObject().put("session", session).put("data", data).put("base", base).put("replace", replace)).getString("revision")

    override suspend fun load(session: String, base: String?): SavedProgress? =
        account("load", JSONObject().put("session", session).put("base", base)).takeIf { it.has("revision") }
            ?.let { SavedProgress(it.getString("revision"), if (it.has("data")) it.getString("data") else null) }

    override suspend fun signOut(session: String) {
        account("sign-out", JSONObject().put("session", session))
    }

    override suspend fun delete(session: String) {
        account("delete", JSONObject().put("session", session))
    }

    /** The session itself proves who asks, so these go without a new proof from Google Play. */
    private suspend fun account(path: String, request: JSONObject) = request(path = "account/$path", request.toString().toByteArray(), proof = false)

    private fun material(title: String, pages: List<SourcePage>, learner: Learner) =
        JSONObject().put("title", title).put("learner", toJson(learner)).put("pages", toJson(pages))

    private fun toJson(learner: Learner) = JSONObject()
        .put("level", learner.level.name.lowercase()).put("skill", learner.skill.name.lowercase()).put("aim", learner.aim.name.lowercase())
        .put("stage", learner.stage?.name?.lowercase()).put("style", learner.style?.name?.lowercase())

    private fun toJson(pages: List<SourcePage>) =
        JSONArray(pages.map { JSONObject().put("pageNumber", it.pageNumber).put("text", it.text) })

    private suspend fun post(path: String, request: JSONObject): JSONObject =
        request(path, request.put("deviceId", deviceId()).put("purchaseToken", purchaseToken()).put("session", session()).toString().toByteArray(), proof = true)

    private suspend fun request(path: String, body: ByteArray, proof: Boolean): JSONObject = withContext(Dispatchers.IO) {
        if (serverUrl.isEmpty()) {
            throw StudyException("This needs the Learnstead server, which isn't set up in this build. You can study the sample chapter.")
        }
        val token = if (proof) integrityToken(Digests.requestHash(body)) else null
        try {
            send("$serverUrl/api/$path", body, token)
        } catch (e: IOException) {
            throw StudyException("Couldn't reach the server. Check your connection and try again.", e)
        } catch (e: JSONException) {
            throw StudyException("The server sent an answer the app couldn't read. Try again.", e)
        }
    }

    private fun send(url: String, body: ByteArray, token: String?): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 100_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            token?.let { connection.setRequestProperty("X-Integrity-Token", it) }
            connection.outputStream.use { it.write(body) }
            val ok = connection.responseCode in 200..299
            val text = (if (ok) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (!ok) {
                if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) throw StudyException("The Learnstead server doesn't have this feature yet. Try again later.", status = connection.responseCode)
                val message = runCatching { JSONObject(text).optString("error") }.getOrNull()
                throw StudyException(message?.takeIf { it.isNotBlank() } ?: "Something went wrong on the server. Try again.", status = connection.responseCode)
            }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
}
