package app.exampace.data

import app.exampace.core.SourcePage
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

fun interface StudySetSource {
    suspend fun create(title: String, pages: List<SourcePage>): StudySetContent
}

/**
 * Sends only the text of the chosen pages. The original PDF or photo stays on the phone.
 * [deviceId] lets the server count sets for each phone, and [integrityToken] gets the
 * proof that this app sent the request with the given hash.
 */
class StudySetApi(
    private val serverUrl: String,
    private val deviceId: String,
    private val integrityToken: suspend (requestHash: String) -> String?,
) : StudySetSource {

    override suspend fun create(title: String, pages: List<SourcePage>): StudySetContent = withContext(Dispatchers.IO) {
        if (serverUrl.isEmpty()) {
            throw StudyException("Making sets from your own notes isn't available in this build yet. You can study the sample chapter.")
        }
        val body = JSONObject()
            .put("deviceId", deviceId)
            .put("title", title)
            .put("pages", JSONArray(pages.map { JSONObject().put("pageNumber", it.pageNumber).put("text", it.text) }))
            .toString().toByteArray()
        val token = integrityToken(Digests.requestHash(body))
        val answer = try {
            post("$serverUrl/api/study-sets/generate", body, token)
        } catch (e: IOException) {
            throw StudyException("Couldn't reach the server. Check your connection and try again.", e)
        } catch (e: JSONException) {
            throw StudyException("The server sent an answer the app couldn't read. Try again.", e)
        }
        StudySetContent.parse(answer, pages)
    }

    private fun post(url: String, body: ByteArray, token: String?): JSONObject {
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
                throw StudyException(message?.takeIf { it.isNotBlank() } ?: "The study set couldn't be made. Try again.")
            }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
}
