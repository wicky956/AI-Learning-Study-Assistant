package app.exampace

import app.exampace.core.Rating
import app.exampace.core.SourcePage
import app.exampace.data.StudyException
import app.exampace.data.StudySetApi
import app.exampace.data.StudySetContent
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StudyRepositoryTest {
    private val clock = TestClock()
    private val repository = repository(RuntimeEnvironment.getApplication(), clock)
    private val pages = listOf(SourcePage(1, "Glycolysis occurs in the cytosol and does not need oxygen."))

    private suspend fun data() = repository.data.first()
    private suspend fun today() = data().days.single { it.date == repository.today() }

    @Test
    fun wholeSampleChapterPassesTheQuoteCheck() = runBlocking {
        repository.saveProfile(profile())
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
    fun dayFinishesOnlyAfterAllDueCardsAndAQuiz() = runBlocking {
        repository.saveProfile(profile())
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
        repository.saveProfile(profile())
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
        repository.saveProfile(profile())
        repeat(3) { repository.createSet("Set $it", "Typed notes", pages) }
        repository.deleteSet(data().sets.first().set.id)
        assertThrows(StudyException::class.java) { runBlocking { repository.createSet("Four", "Typed notes", pages) } }
        clock.advance(Duration.ofDays(5))
        repository.createSet("January", "Typed notes", pages)
        assertEquals(2, repository.setsLeft(data().profile!!))
    }

    @Test
    fun reportedQuestionsAndDeletedSetsAreGone() = runBlocking {
        repository.saveProfile(profile())
        val id = repository.createSet("Cells", "Typed notes", pages)
        repository.reportQuestion(data().sets.single().questions.first().id)
        assertEquals(19, data().sets.single().usableQuestions.size)
        repository.deleteSet(id)
        assertTrue(data().sets.isEmpty())
        assertEquals(0, today().cardTarget)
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
        val error = assertThrows(StudyException::class.java) { runBlocking { StudySetApi("", "") { null }.create("T", pages) } }
        assertTrue(error.message!!.contains("sample chapter"))
    }
}
