package app.learnstead.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TopicNamesTest {
    private fun made(text: String, subject: String = "") = QuickSet.make(listOf(SourcePage(1, text)), Random(1), subject)

    @Test
    fun notesWithoutAHeadingAreCalledWhatTheyAreAbout() {
        val notes = mapOf(
            "Page 1\nDate: 12/3/26\nAn operating system manages the hardware of a computer\nIt runs programs and controls the memory\nThe operating system also protects files\nLinux is a free operating system" to "Operating system",
            "a stack is a data structure that works last in first out\na queue is a data structure that works first in first out\na stack uses push and pop\nthe queue uses enqueue and dequeue" to "Stack and queue",
            "The heart pumps blood through the whole body\n- Arteries carry blood away from the heart\n- Veins carry blood back to the heart\nCapillaries connect the arteries with the veins" to "Heart and arteries",
            "Notes\nforce is a push or a pull on an object\nfriction is a force that slows down a moving object\ngravity is the force that pulls objects to the earth" to "Force",
            "In 1914 the First World War began after a crisis in the Balkans. Germany invaded Belgium in August 1914. The war ended in 1918 with an armistice. The Treaty of Versailles punished Germany." to "First World War and Germany",
        )
        for ((text, name) in notes) {
            val result = made(text)
            assertEquals(name, result.title)
            assertEquals(listOf(name), result.notes.map { it.heading })
        }
    }

    @Test
    fun aVerbIsNoPartOfTheName() {
        assertEquals("Cell", made("The cell is the smallest unit of life. The nucleus controls the cell and holds the DNA. Mitochondria release energy from glucose. The cell membrane decides what enters and leaves the cell. Plant cells have a wall made of cellulose.").title.substringBefore(" "))
        assertFalse("release" in made("Mitochondria release energy from glucose. Chloroplasts absorb light in the leaf. Mitochondria release carbon dioxide too.").title)
    }

    @Test
    fun aHeadingOfThePageIsTheName() {
        assertEquals("Computer network", made("What is computer network?\nA computer network is a group of two or more\ncomputers connected to share data\nTypes of network\n1. LAN (Local Area Network)\n2. MAN (Metropolitan Area Network)").title)
        assertEquals("Marketing mix", made("3. MARKETING MIX\nProduct: what the business sells to its customers\nPrice: how much customers pay for the product").title)
        assertEquals("Acids and bases", made("Acids and bases\nAn acid gives away hydrogen ions in water\nA base takes hydrogen ions\nLitmus turns red in an acid").title)
        assertEquals("The second law of Newton", made("The second law of Newton\nF = ma\nSpeed = distance / time\nWork is done when a force moves an object", "Physics").title)
    }

    @Test
    fun aNameOrAFormulaIsNoTopic() {
        val result = made("Name: Ali Khan\nClass: 9\nDemand falls when the price rises\nSupply rises when the price rises\nThe market price is where demand and supply meet", "Business")
        assertFalse((result.notes.map { it.heading } + result.title).any { "Ali" in it || "falls" in it }, result.toString())
        // A misread heading would teach the mistake.
        assertFalse("systm" in TopicNames().of(listOf(SourcePage(1, "Operatng systm\nThe operating system controls the hardware of the computer. The operating system runs programs for the user."))))
    }

    @Test
    fun twoPagesWithoutAHeadingGetTwoNames() {
        val pages = listOf(SourcePage(1, "The nucleus controls the cell. The nucleus holds the chromosomes of the cell."), SourcePage(2, "Queen Victoria ruled the British Empire in the nineteenth century. The British Parliament passed the Factory Act in 1833."))
        val headings = QuickSet.make(pages, Random(1)).notes.map { it.heading }
        assertEquals(2, headings.distinct().size, headings.toString())
        assertTrue(headings.all(TopicNames::isName))
    }

    @Test
    fun otherLanguagesAndPagesWithoutWordsGetAName() {
        assertEquals("Zelle", TopicNames("Biology").of(listOf(SourcePage(1, "Die Zelle ist die kleinste Einheit des Lebens. Der Zellkern steuert die Zelle und enthält die Chromosomen. Die Mitochondrien liefern der Zelle Energie aus Zucker."))))
        assertEquals("Maths notes", TopicNames("Maths").of(listOf(SourcePage(1, "x = 4 + 2\ny = 7"))))
    }

    @Test
    fun knowsNamesThatTellNothing() {
        for (name in listOf("Page 1", "Photo", "3 photographed pages", "Typed notes", "IMG_20270101", "scan 0012", "CamScanner 12-03-2026 10.33", "WhatsApp Image 2026-12-01 at 10.15.30 AM", "Chapter 3", "Notes", "Date: 1/1/27", "Roll no 12")) assertTrue(TopicNames.isEmpty(name), name)
        for (name in listOf("DNA", "Chapter 3 Cells", "pH", "Class struggle", "Newton's laws", "World War 1", "H2O", "Date palms")) assertFalse(TopicNames.isEmpty(name), name)
        assertTrue(TopicNames.isOldDefault("Page 12") && !TopicNames.isOldDefault("Lecture on cells"))
    }

    @Test
    fun aCutNameOnAButtonIsWrittenOut() {
        assertEquals("Data structures", TopicNames.button("DataStruct", "Data structures"))
        assertEquals("Data representation", TopicNames.button("DataRep", "Data representation"))
        assertEquals("Algorithms and flowcharts", TopicNames.button("Algo", "Algorithms and flowcharts"))
        assertEquals("Networks", TopicNames.button("Networks", "Computer networks and the internet"))
        assertEquals("Cell", TopicNames.button("Cell", "Cells and their parts"))
        assertEquals("mRNA", TopicNames.button("mRNA", "How mRNA works"))
        assertEquals("Cells", TopicNames.button("", "Cells"))
    }
}
