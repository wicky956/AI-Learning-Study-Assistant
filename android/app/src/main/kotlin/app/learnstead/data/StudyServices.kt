package app.learnstead.data

import app.learnstead.core.Learner
import app.learnstead.core.QuizQuestion
import app.learnstead.core.SourcePage
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A message that can be shown to the student as it is. */
class StudyException(message: String, cause: Throwable? = null) : Exception(message, cause)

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

enum class ReportKind { QUESTION, TUTOR }

/** Everything that needs the AI or our server. Practice itself works without it. */
interface StudyServices {
    suspend fun makeSet(title: String, pages: List<SourcePage>, learner: Learner): StudySetContent
    suspend fun makeExam(title: String, pages: List<SourcePage>, learner: Learner): List<QuizQuestion>
    suspend fun askTutor(question: TutorQuestion): TutorReply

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
    private val deviceId: String,
    private val purchaseToken: () -> String?,
    private val integrityToken: suspend (requestHash: String) -> String?,
) : StudyServices {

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
                .put("mistakes", JSONArray(question.mistakes.map {
                    JSONObject().put("question", it.question).put("rightAnswer", it.rightAnswer).put("chosen", it.chosen)
                })),
        )
        val pages = answer.optJSONArray("pages") ?: JSONArray()
        return TutorReply(answer.optString("reply").trim(), List(pages.length()) { pages.getInt(it) }, answer.optBoolean("safety"))
    }

    override suspend fun addBonusReplies() {
        post("tutor/bonus", JSONObject())
    }

    override suspend fun report(kind: ReportKind, text: String, sourcePage: Int?) {
        post("reports", JSONObject().put("kind", kind.name.lowercase()).put("text", text).put("sourcePage", sourcePage))
    }

    private fun material(title: String, pages: List<SourcePage>, learner: Learner) =
        JSONObject().put("title", title).put("learner", toJson(learner)).put("pages", toJson(pages))

    private fun toJson(learner: Learner) = JSONObject()
        .put("level", learner.level.name.lowercase()).put("skill", learner.skill.name.lowercase()).put("aim", learner.aim.name.lowercase())

    private fun toJson(pages: List<SourcePage>) =
        JSONArray(pages.map { JSONObject().put("pageNumber", it.pageNumber).put("text", it.text) })

    private suspend fun post(path: String, request: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        if (serverUrl.isEmpty()) {
            throw StudyException("This needs the Learnstead server, which isn't set up in this build. You can study the sample chapter.")
        }
        val body = request.put("deviceId", deviceId).put("purchaseToken", purchaseToken()).toString().toByteArray()
        val token = integrityToken(Digests.requestHash(body))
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
                val message = runCatching { JSONObject(text).optString("error") }.getOrNull()
                throw StudyException(message?.takeIf { it.isNotBlank() } ?: "Something went wrong on the server. Try again.")
            }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
}
