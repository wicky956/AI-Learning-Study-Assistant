package app.learnstead

import app.learnstead.core.Board
import app.learnstead.core.Drawing
import app.learnstead.data.Boards
import app.learnstead.data.Card
import app.learnstead.data.FullSet
import app.learnstead.data.Note
import app.learnstead.data.Page
import app.learnstead.data.Samples
import app.learnstead.data.StudySet
import app.learnstead.data.StudySetContent
import app.learnstead.data.Word
import app.learnstead.data.lessonOf
import app.learnstead.data.wordsOf
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the board shows for a set. */
@RunWith(RobolectricTestRunner::class)
class LessonTest {
    private val now = Instant.EPOCH
    private val steps = Drawing.of("steps", "How food moves", emptyList(), listOf("mouth", "stomach", "gut"), emptyList())
    private fun set(ai: Boolean, pages: List<Page>, notes: List<Note> = emptyList(), cards: List<Card> = emptyList(), words: List<Word> = emptyList()) =
        FullSet(StudySet("s", "b", "Digestion", "file", now, aiWritten = ai), pages, notes, cards, emptyList(), words)

    private fun card(i: Int, front: String, back: String) = Card("c$i", "s", i, front, back, 1, now)

    @Test
    fun aBoardIsKeptAsItWasWritten() {
        val board = Board("Food goes down.", "It slides.", steps)
        assertEquals(board, Boards.read(Boards.write(board)))
        assertNull(Boards.read(Boards.write(board.copy(drawing = null)))!!.drawing)
    }

    @Test
    fun everyPageOfAnAiLessonIsOneStep() {
        val lesson = lessonOf(
            set(true, listOf(Page("s", 2, "The gut\nIt takes in water. It is long. It ends."), Page("s", 1, "Eating\nYou chew.", Boards.write(Board("Food goes down.", "", steps))))),
        )
        assertEquals(listOf("How food moves", "The gut"), lesson.map { it.title })
        assertNotNull(lesson[0].drawing)
        assertNull(lesson[0].simpler)
        // Without a board, the first sentences take its place.
        assertEquals("It takes in water. It is long.", lesson[1].say)
        assertEquals(listOf("It takes in water. It is long."), lesson[1].lines)
    }

    @Test
    fun oldSetsShowTheirNotesOnTheBoard() {
        val note = Note("n", "s", 0, "Parts", List(6) { "Point $it" }, 1)
        val lesson = lessonOf(set(false, listOf(Page("s", 1, "Text of the page.")), listOf(note)))
        assertEquals(listOf(4, 2), lesson.map { it.lines.size })
        assertTrue(lessonOf(set(false, listOf(Page("s", 1, "Text of the page.")))).isEmpty())
    }

    @Test
    fun wordsComeFromTheCardsWhenThereAreNone() {
        val cards = listOf(card(0, "What is an enzyme?", "It speeds up a reaction in the body."), card(1, "Which organ makes bile?", "Liver"), card(2, "Why do we chew?", "So that the pieces of food get smaller."))
        assertEquals(listOf("Enzyme", "Liver"), wordsOf(set(false, emptyList(), cards = cards)).map { it.word })
        assertEquals(listOf("Bile"), wordsOf(set(false, emptyList(), cards = cards, words = listOf(Word("w", "s", 0, "Bile", "Breaks up fat", 1)))).map { it.word })
    }

    @Test
    fun everySampleHasDrawingsAndWords() = Samples.all.forEach { file ->
        val json = JSONObject(File("src/main/assets/samples/$file.json").readText())
        val content = StudySetContent.parse(json, StudySetContent.parsePages(json))
        val boards = json.optJSONArray("boards")
        assertTrue(file, content.words.size >= 4)
        assertTrue(file, content.boards.values.count { it.drawing != null } >= 3)
        // None of them is left out, because its words do not fit.
        assertEquals(file, (0 until boards!!.length()).count { boards.getJSONObject(it).opt("drawing") is JSONObject }, content.boards.values.count { it.drawing != null })
        assertTrue(file, content.boards.values.all { it.simpler.isNotBlank() })
    }

    @Test
    fun theTestCourseHasBoardsAsWell() = runBlocking {
        listOf("Characteristics of living things", "Cells and their parts").forEach { name ->
            val lesson = PretendCourse.lesson(name)!!
            assertTrue(name, lesson.boards.values.all { it.drawing != null } && lesson.boards.size == lesson.pages.size)
        }
    }
}
