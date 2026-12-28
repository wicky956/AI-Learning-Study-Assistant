package app.exampace

import app.exampace.core.SourcePage
import app.exampace.data.Digests
import app.exampace.data.StudyException
import app.exampace.data.StudySetApi
import app.exampace.data.deviceId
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
class StudySetApiTest {
    private val server = MockWebServer()
    private val pages = listOf(SourcePage(4, "Mitochondria release energy from glucose."))
    private val phone = deviceId(RuntimeEnvironment.getApplication())
    private val api by lazy { StudySetApi(server.url("/").toString().trimEnd('/'), phone) { "proof of $it" } }

    @After
    fun stop() = server.shutdown()

    @Test
    fun sendsThePagesWithProofForExactlyThisRequest() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"title":"Cells","notes":[],"quizQuestions":[],"flashcards":[
            {"front":"F","back":"B","sourcePage":4,"supportingQuote":"release energy from glucose"}]}"""))
        val content = api.create("Cells", pages)
        assertEquals("B", content.cards.single().back)

        val request = server.takeRequest()
        val body = request.body.readByteArray()
        assertEquals("/api/study-sets/generate", request.path)
        assertEquals("proof of ${Digests.requestHash(body)}", request.getHeader("X-Integrity-Token"))
        val json = JSONObject(String(body))
        assertTrue(json.getString("deviceId").matches(Regex("[0-9a-f]{64}")))
        assertEquals(4, json.getJSONArray("pages").getJSONObject(0).getInt("pageNumber"))
    }

    @Test
    fun showsTheServersMessageWhenALimitIsReached() {
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":"You can make more from January 1."}"""))
        val error = assertThrows(StudyException::class.java) { runBlocking { api.create("Cells", pages) } }
        assertEquals("You can make more from January 1.", error.message)
    }
}
