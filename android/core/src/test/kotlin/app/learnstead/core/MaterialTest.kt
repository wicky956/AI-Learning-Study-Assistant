package app.learnstead.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MaterialTest {
    private fun pages(n: Int, headings: Map<Int, String> = emptyMap()) =
        (1..n).map { SourcePage(it, (headings[it]?.plus("\n") ?: "") + "Body text of page $it.") }

    @Test
    fun splitsAtChaptersAndNeverOver20Pages() {
        val parts = Material.split(pages(50, mapOf(4 to "Chapter 1 Cells", 15 to "CHAPTER 2: Energy")))
        assertEquals(
            listOf(
                DocumentPart("Introduction", 1, 3),
                DocumentPart("Chapter 1 Cells", 4, 14),
                DocumentPart("CHAPTER 2: Energy, part 1", 15, 34),
                DocumentPart("CHAPTER 2: Energy, part 2", 35, 50),
            ),
            parts,
        )
    }

    @Test
    fun documentsWithoutHeadings() {
        assertEquals(listOf(DocumentPart("Full document", 1, 20)), Material.split(pages(20)))
        assertEquals(listOf(1 to 20, 21 to 40, 41 to 45), Material.split(pages(45)).map { it.firstPage to it.lastPage })
        assertTrue(Material.split(emptyList()).isEmpty())
    }

    @Test
    fun runningHeadersAreNotNewChapters() {
        val same = (1..6).associateWith { "Chapter 3 Genetics" }
        assertEquals(listOf(DocumentPart("Chapter 3 Genetics", 1, 6)), Material.split(pages(6, same)))
    }

    @Test
    fun onlyQuotesFromTheNamedPageAreSupported() {
        val source = listOf(SourcePage(1, "Glycolysis occurs in the\ncytosol, and does not need oxygen."), SourcePage(2, "Other."))
        assertTrue(Material.isSupported("glycolysis occurs in the cytosol", 1, source))
        assertFalse(Material.isSupported("Napoleon was born on Mars", 1, source))
        assertFalse(Material.isSupported("glycolysis occurs in the cytosol", 2, source))
        assertFalse(Material.isSupported("the", 1, source))
    }

    @Test
    fun brokenQuestionsAreRejected() {
        val source = listOf(SourcePage(1, "Glycolysis occurs in the cytosol."))
        val good = QuizQuestion("q", "s", "Where?", listOf("a", "b", "c", "d"), 0, "", 1, "occurs in the cytosol")
        assertTrue(Material.isUsable(good, source))
        assertFalse(Material.isUsable(good.copy(correctIndex = 4), source))
        assertFalse(Material.isUsable(good.copy(choices = listOf("a", "A", "c", "d")), source))
        assertFalse(Material.isUsable(good.copy(choices = listOf("a", "b", "c")), source))
    }
}
