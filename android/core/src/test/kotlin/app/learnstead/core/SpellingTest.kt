package app.learnstead.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpellingTest {
    private val spelling = Spelling.load()

    @Test
    fun wordsThatTheCameraReadWronglyArePutRight() {
        val read = spelling.check("Computer netuork is a group of cornputers that share dala\nProtocal is a set of rules for commumication\nPho tosynthesis is in the leaf", "Computer Networking")
        assertEquals("Computer network is a group of computers that share data\nProtocol is a set of rules for communication\nPhotosynthesis is in the leaf", read.text)
        assertTrue(CheckedText.Fix("netuork", "network") in read.fixes)
        assertTrue(read.unsure.isEmpty(), read.unsure.toString())
    }

    @Test
    fun rightWordsStay() {
        for (text in listOf(
            "Mendel studied peas, and the Krebs cycle needs oxygen from the air.", "LAN, MAN and WAN are types of network. CO2 and H2O are molecules.",
            "The colour and the color of sulfur and sulphur.", "Chemiosmosis and endocytosis are processes in the cell.", "The student's self-made notes weren't long.",
        )) assertEquals(CheckedText(text, emptyList(), emptyList()), spelling.check(text))
    }

    @Test
    fun otherLanguagesStay() {
        val german = "Die Zelle ist die kleinste Einheit des Lebens. Der Zellkern steuert die Zelle."
        assertEquals(german, spelling.check(german).text)
    }

    @Test
    fun whatIsNotClearIsShown() {
        // It may be "cot", "cat" and many more.
        val read = spelling.check("The qzrat of the cell is in the middle and the cell is small", doubted = setOf("middle"))
        assertTrue("middle" in read.unsure)
        assertEquals("The qzrat of the cell is in the middle and the cell is small", read.text)
        assertTrue(spelling.isDoubtful("netuork"))
        assertFalse(spelling.isDoubtful("network") || spelling.isDoubtful("endocytosis"))
    }
}
