package app.learnstead.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlanksTest {
    private val notes = listOf(
        StudyLine("Glycolysis splits one glucose into two pyruvate in the cytosol.", "", 2),
        StudyLine("The Calvin cycle happens in the stroma of the chloroplast.", "", 3),
        StudyLine("Water is split in the thylakoid membranes and gives oxygen.", "", 4),
        StudyLine("Too short.", "", 1),
    )
    private val answers = listOf("Cytosol", "In the stroma", "stroma", "Thylakoid membranes", "oxygen", "pyruvate")

    @Test
    fun aBlankPutsTheLineTogetherAgain() {
        repeat(30) { seed ->
            val made = Blanks.make(notes, emptyList(), answers, Random(seed))
            assertEquals(3, made.size)
            made.forEach { b ->
                assertTrue(b.before + b.answer + b.after in notes.map { it.text })
                assertEquals(1, b.choices.count { it == b.answer })
                assertEquals(b.choices.size, b.choices.distinct().size)
                assertTrue(b.choices.size in 2..4)
                // A wrong choice never stands in the line itself.
                b.choices.filter { it != b.answer }.forEach { assertFalse(it.lowercase() in (b.before + b.after).lowercase()) }
            }
        }
    }

    @Test
    fun pagesFillUpTheRound() {
        val page = StudyLine("ATP synthase makes ATP. Each NADH gives about 2.5 molecules of fuel to the cell. Complex I takes electrons from the carrier FADH2 later on.", "", 5)
        assertTrue(Blanks.make(notes.take(1), listOf(page), answers, Random(1)).any { it.page == 5 })
        assertTrue(Blanks.make(emptyList(), emptyList(), answers, Random(1)).isEmpty())
    }

    @Test
    fun typedWordsMayHaveOneSlip() {
        assertTrue(Blanks.matches(" Mitochondria. ", "mitochondria"))
        assertTrue(Blanks.matches("mitocondria", "mitochondria"))
        assertTrue(Blanks.matches("mitohcondria", "mitochondria"))
        assertFalse(Blanks.matches("mitocondrai", "mitochondria"))
        assertFalse(Blanks.matches("NADP", "NADH"))
        assertFalse(Blanks.matches("", "ATP"))
        assertFalse(Blanks.matches("CO3", "CO2"))
    }
}
