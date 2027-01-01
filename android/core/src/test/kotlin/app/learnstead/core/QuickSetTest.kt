package app.learnstead.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuickSetTest {
    private fun page(number: Int, text: String) = SourcePage(number, "Biology for Class 9\n$text\n$number")

    private val pages = QuickSet.repair(listOf(
        page(
            1,
            "3.1 Cells\nAll living things are made of cells. The nucleus controls the cell and holds the genetic\nmaterial. This makes it very important. Mitochondria release energy from glucose by respira-\ntion. " +
                "The cell membrane controls which substances enter the cell. Figure 3 shows a plant cell.",
        ),
        page(
            2,
            "3.2 Energy\nPhotosynthesis is the process in which plants use light to make glucose. Chloroplasts\ncontain the green pigment chlorophyll. In 1665 Robert Hooke described cells in thin slices of cork. " +
                "Glucose is stored as starch in the leaves. Respiration is the release of energy from glucose in cells.",
        ),
        page(3, "Osmosis: the movement of water through a membrane\nEnzyme: a protein that speeds up a chemical reaction\nReview questions\nThe nucleus controls the whole cell and never the membrane."),
    ))
    private val made = QuickSet.make(pages, Random(7))

    @Test
    fun everyGapComesFromASentenceOfThePage() {
        val gaps = made.cards.filter { "_____" in it.front }
        assertTrue(gaps.isNotEmpty())
        for (card in gaps) assertTrue(Material.isSupported(card.front.replace("_____", card.back), card.page, pages), card.front)
        assertTrue(made.questions.isNotEmpty())
        assertTrue(made.questions.all { Material.isUsable(it, pages) })
    }

    @Test
    fun findsMeaningsInSentencesAndInNotes() {
        val words = made.words.associate { it.word to it.meaning }
        assertEquals("The process in which plants use light to make glucose", words["Photosynthesis"])
        assertEquals("The movement of water through a membrane", words["Osmosis"])
        assertEquals("A protein that speeds up a chemical reaction", words["Enzyme"])
        assertTrue(made.cards.any { it.front == "What is osmosis?" && it.page == 3 })
    }

    @Test
    fun leavesOutWhatMakesNoSenseAlone() {
        val all = (made.cards.map { it.front } + made.questions.map { it.question } + made.notes.flatMap { it.lines }).joinToString("\n")
        assertFalse("This makes it" in all)
        assertFalse("Figure" in all)
        assertFalse("Biology for Class 9" in all, "the header of every page")
        assertFalse("never the membrane" in all, "the questions of the book")
        assertEquals(setOf("Cells", "Energy"), made.notes.map { it.heading }.toSet())
    }

    @Test
    fun aYearIsAskedAmongOtherYears() {
        val question = QuickSet.make(listOf(page(1, "The First World War began in 1914 after a crisis in the Balkans. The war ended in 1918 with an armistice in November.")), Random(3)).questions.first { "Which year" in it.question }
        assertTrue(question.choices.all { it.toIntOrNull() in 1800..2026 })
        assertEquals("The First World War began in 1914 after a crisis in the Balkans.".takeIf { "1914" == question.choices[question.correctIndex] } ?: "The war ended in 1918 with an armistice in November.", question.explanation)
    }

    @Test
    fun readsNotesWithoutFullStops() {
        val notes = "The heart pumps blood through the whole body\n- Arteries carry blood away from the heart\n- Veins carry blood back to the heart\nCapillaries connect the arteries with the veins\nThe left ventricle has the thickest wall"
        val cards = QuickSet.make(listOf(SourcePage(1, notes)), Random(1)).cards
        assertEquals("arteries", cards.firstOrNull { it.front == "What carries blood away from the heart?" }?.back, cards.toString())
        assertTrue(cards.none { "\n" in it.front || it.front.length > 60 })
    }

    private fun notes(text: String, subject: String = "") = QuickSet.make(QuickSet.repair(listOf(SourcePage(1, text))), Random(3), subject)
    private fun QuickResult.answer(question: String) = questions.firstOrNull { it.question == question }?.let { it.choices[it.correctIndex] }

    private val handwritten = "What is computer network?\nA computer network is a group of two or more\ncomputers connected to share data\nTypes of network\n1. LAN (Local Area Network)\n2. MAN (Metropolitan Area Network)\n3. WAN (Wide Area Network)\n" +
        "Router: a device that connects two or more networks\nAdvantages of network\n- File sharing\n- Less cost"

    @Test
    fun aPageOfNotesIsEnoughForAQuiz() {
        val made = notes(handwritten, "Computer Science")
        val cards = made.cards.associate { it.front to it.back }
        assertEquals("A group of two or more computers connected to share data", cards["What is a computer network?"], cards.toString())
        assertEquals("• LAN\n• MAN\n• WAN", cards["Name 3 types of network."])
        assertEquals("• File sharing\n• Less cost", cards["Name 2 advantages of network."])
        assertEquals("Local Area Network", made.answer("What does LAN stand for?"))
        assertTrue(made.answer("Which of these is one of the types of network?") in listOf("LAN", "MAN", "WAN"))
        val strange = made.questions.first { it.question == "Which of these is not one of the types of network?" }
        assertEquals(setOf("LAN", "MAN", "WAN"), strange.choices.toSet() - strange.choices[strange.correctIndex])
        assertEquals("Router", made.answer("Which term fits this meaning? A device that connects two or more networks."))
        assertTrue(made.questions.size >= 6, made.questions.toString())
        assertTrue(made.questions.all { Material.isUsable(it, listOf(SourcePage(1, handwritten))) })
        assertTrue(made.cards.none { "Advantages of _" in it.front })
    }

    @Test
    fun aWordThatWasReadWronglyIsNotAsked() {
        val made = notes("A computer netuork is a group of computers that share data. A router is a device that connects the offices of a company. The firewall protects the server from strangers.", "Computer Science")
        assertTrue(made.cards.isNotEmpty())
        assertTrue((made.cards.map { it.front + it.back } + made.questions.map { it.question + it.choices } + made.notes.flatMap { it.lines }).none { "netuork" in it })
    }

    @Test
    fun aHeadingSaysWhatItIs() {
        val made = notes("Osmosis\nIt is the movement of water through a membrane\nRouter\nA device that connects two or more networks")
        val cards = made.cards.associate { it.front to it.back }
        assertEquals("The movement of water through a membrane", cards["What is osmosis?"], cards.toString())
        assertEquals("A device that connects two or more networks", cards["What is a router?"], cards.toString())
    }

    @Test
    fun formulasAreAsked() {
        val made = notes("The second law of Newton\nF = ma\nSpeed = distance / time\nWork is done when a force moves an object", "Physics")
        assertEquals("distance ÷ time", made.answer("What is the formula for speed?"), made.questions.toString())
        assertEquals(setOf("m × a", "m ÷ a", "a ÷ m", "m + a"), made.questions.first { it.question == "What is the formula for F?" }.choices.toSet())
    }

    @Test
    fun aFalseSentenceIsReallyFalse() {
        val text = "The heart pumps blood to the lungs\nThe skin protects the body from germs\nThe kidneys clean the blood every day\nThe stomach breaks down the food"
        for (seed in 1..12) for (question in QuickSet.make(listOf(SourcePage(1, text)), Random(seed), "Biology").questions.filter { it.choices == Material.RIGHT_OR_WRONG }) {
            val says = question.question.removePrefix("True or false? ")
            assertEquals(says in text.lines(), question.correctIndex == 0, question.toString())
            assertEquals(question, question.shuffled(Random(seed)))
        }
    }

    @Test
    fun textWithoutSentencesMakesNothing() {
        for (text in listOf("", "x = 4 + 2\ny = 7", "one two three", "?!… 12 34")) {
            val empty = QuickSet.make(listOf(SourcePage(1, text)), Random(1))
            assertTrue(empty.cards.isEmpty() && empty.questions.isEmpty() && empty.notes.isEmpty())
        }
    }

    private val lesson = QuickSet.make(
        listOf(
            page(
                1,
                "The nucleus controls the cell. The nucleus holds the chromosomes in most animals. Plants absorb carbon dioxide through the stomata during the day. " +
                    "Chloroplasts convert light energy into chemical energy inside the leaf. The mitochondria release energy from glucose in the cell. The membrane protects the cell from harmful bacteria. " +
                    "The stomata control the loss of water from the leaf. Glucose is stored as starch in the root.",
            ),
            page(
                2,
                "Queen Victoria ruled the British Empire in the nineteenth century. George Stephenson opened the first public railway in 1825. The factory owners employed many children in the cotton mills of Lancashire. " +
                    "The British Parliament passed the Factory Act in 1833. The Great Exhibition was opened by Queen Victoria in 1851. In 1914, the German army invaded Belgium.",
            ),
        ),
        Random(5),
    )
    private val asked = lesson.questions.associate { it.question to it.choices[it.correctIndex] } + lesson.cards.associate { it.front to it.back }

    @Test
    fun asksRealQuestionsAboutTheSentences() {
        assertEquals("stomata", asked["What controls the loss of water from the leaf?"], asked.toString())
        assertEquals("1833", asked["When did the British Parliament pass the Factory Act?"], asked.toString())
        assertEquals("1914", asked["When did the German army invade Belgium?"], asked.toString())
        assertTrue(asked.keys.count { it.startsWith("What ") || it.startsWith("When ") || it.startsWith("Who ") } >= 8, asked.toString())
    }

    @Test
    fun onlyPeopleAreAskedForWithWho() {
        val asking = Asking(listOf("Isaac Newton described gravity in 1687.", "The cell absorbs water from the soil.", "Farmers planted wheat in the valley of the river.").map(Grammar.load()::read))
        assertTrue(asking.isPerson("Isaac Newton") && asking.isPerson("farmers"))
        assertFalse(asking.isPerson("cell") || asking.isPerson("gravity"))
        assertTrue(asking.ask(Grammar.load().read("Farmers planted wheat in the valley of the river.")).any { it.text == "Who planted wheat in the valley of the river?" && it.answer == "farmers" })
    }

    @Test
    fun givesUpWhereTheSentenceIsNotSure() {
        val asking = Asking(emptyList())
        val grammar = Grammar.load()
        // It is not clear who "they" are, that is one of several, and the last has no verb.
        for (text in listOf("They moved the capital to another city in the north.", "Some farmers planted wheat in the valley of the river.", "The long road to the city in the north.")) assertEquals(emptyList(), asking.ask(grammar.read(text)).map { it.text }, text)
    }

    @Test
    fun otherLanguagesStillGetGaps() {
        val german = QuickSet.make(listOf(SourcePage(1, "Die Zelle ist die kleinste Einheit des Lebens. Der Zellkern steuert die Zelle und enthält die Chromosomen. Die Mitochondrien liefern der Zelle Energie aus Zucker. Die Membran schützt die Zelle vor Bakterien.")), Random(2))
        assertTrue(german.cards.isNotEmpty() && german.cards.none { it.front.startsWith("What ") || it.front.startsWith("Who ") }, german.cards.toString())
    }
}
