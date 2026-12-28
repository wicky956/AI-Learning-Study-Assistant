package app.learnstead.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KeyTermsTest {
    private fun marked(text: String, heading: String = "", answers: List<String> = emptyList()) =
        KeyTerms.find(text, heading, answers).map { text.substring(it) }

    @Test
    fun cardAnswersComeFirstAndInReadingOrder() {
        assertEquals(
            listOf("enzyme rubisco", "carbon dioxide"),
            marked("The enzyme rubisco joins carbon dioxide to RuBP.", answers = listOf("Carbon dioxide.", "Enzyme rubisco")).take(2),
        )
    }

    @Test
    fun marksOnlyWholeWords() {
        assertTrue(marked("The reaction is fast.", answers = listOf("ion", "act")).isEmpty())
    }

    @Test
    fun usesHeadingWordsAndShortNames() {
        assertEquals(listOf("Glycolysis", "ATP", "NADH"), marked("Glycolysis makes ATP and NADH.", heading = "Glycolysis in the cytosol"))
    }

    @Test
    fun marksAtMostThreePlacesWithoutOverlap() {
        val ranges = KeyTerms.find("ATP synthase makes ATP, NADH, FADH2 and GTP.", "", listOf("ATP synthase", "ATP"))
        assertEquals(3, ranges.size)
        assertTrue(ranges.zipWithNext().all { (a, b) -> a.last < b.first })
    }
}
