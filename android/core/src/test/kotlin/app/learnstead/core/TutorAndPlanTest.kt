package app.learnstead.core

import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TutorAndPlanTest {
    private val today = LocalDate.of(2026, 12, 28)

    private fun page(set: String, number: Int, text: String) = SetPage(set, SourcePage(number, text))

    @Test
    fun findsThePageThatAnswersTheQuestion() {
        val pages = listOf(
            page("a", 1, "Plants use light to make sugar in the chloroplast."),
            page("a", 2, "Enzymes lower the activation energy of a reaction."),
            page("b", 2, "An enzyme works best at one temperature. The enzyme can lose its shape."),
        )
        val found = PassageSearch.find("Can you explain what enzymes do?", pages)
        // Page 2 of both sets matches, and only the better one is used.
        assertEquals(listOf("b" to 2), found.map { it.setId to it.page.pageNumber })
        assertTrue(PassageSearch.find("why is that", pages).isEmpty())
        assertTrue(PassageSearch.find("Napoleon", pages).isEmpty())
    }

    @Test
    fun longPagesAreCutAroundTheAnswer() {
        val text = "filler words here ".repeat(200) + "The mitochondrion releases energy." + " more filler text".repeat(200)
        val found = PassageSearch.find("mitochondrion energy", listOf(page("a", 1, text))).single()
        assertEquals(1400, found.page.text.length)
        assertTrue("mitochondrion" in found.page.text)
    }

    @Test
    fun dangerIsNoticedButSchoolQuestionsPass() {
        listOf("I want to die", "i’m thinking about killing myself", "There is no reason to live").forEach { assertTrue(Safety.mentionsDanger(it), it) }
        listOf("Why did Cleopatra die?", "What does an overdose of paracetamol do?", "How do cells die?").forEach { assertFalse(Safety.mentionsDanger(it), it) }
    }

    @Test
    fun personalPlanStartsWithTheWeakestTopicAndNamesReviewTopics() {
        val goal = StudyGoal("Biology", today.plusDays(10), 25, today)
        val topics = listOf(Topic("strong", "Strong", covered = false), Topic("weak", "Weak", covered = false), Topic("known", "Known", covered = true))
        val plan = Planner.personalPlan(goal, topics, mapOf("strong" to 0.6, "weak" to 0.1, "known" to 0.9), today)
        assertEquals("weak", plan.days.first().topicIds.first())
        val learning = plan.days.filter { it.phase == DayPhase.LEARN }
        assertTrue(learning.count { "weak" in it.topicIds } > learning.count { "strong" in it.topicIds })
        assertTrue(plan.days.filter { it.phase == DayPhase.REVIEW }.all { it.topicIds == listOf("weak", "strong") })
        assertEquals(DayPhase.EXAM, plan.days.last().phase)
    }

    @Test
    fun readinessIsPredictedFromThePace() {
        val steady = (0..4).associate { today.minusDays(it.toLong()) to 50 - 2 * it }
        assertEquals(70, StudyRules.predictReadiness(steady, today, today.plusDays(10)))
        assertEquals(100, StudyRules.predictReadiness(steady, today, today.plusDays(90)))
        assertNull(StudyRules.predictReadiness(mapOf(today to 50, today.minusDays(1) to 40), today, today.plusDays(10)))
    }

    @Test
    fun masteryCountsUntriedQuestionsAsUnknown() {
        fun question(id: Int, right: Boolean?) =
            QuizQuestion("$id", "s", "Q", listOf("a", "b", "c", "d"), 0, "", 1, "", lastAnswerCorrect = right)
        val questions = listOf(question(1, true), question(2, true), question(3, false), question(4, null))
        assertEquals(0.5, StudyRules.mastery(emptyList(), questions, Instant.EPOCH))
        assertEquals(0.0, StudyRules.mastery(emptyList(), emptyList(), Instant.EPOCH))
    }

    @Test
    fun examPagesCoverTheWholeSubject() {
        val pages = (1..200).map { page("a", it, "x".repeat(1000)) }
        val chosen = Material.examPages(pages)
        assertEquals(60, chosen.size)
        assertTrue(chosen.last().page.pageNumber > 190)
        assertTrue(Material.examPages((1..50).map { page("a", it, "x".repeat(4000)) }).sumOf { it.page.text.length } <= 90_000)
        assertFalse(Material.hasEnoughForExam(listOf(page("a", 1, "short"))))
    }

    @Test
    fun hardTopicsComeFirstAndKnownOnesLast() {
        val steps = listOf(PathStep("a", made = false, known = true), PathStep("b", made = false, known = null), PathStep("c", made = true, known = false), PathStep("d", made = false, known = false), PathStep("e", made = false, known = null))
        assertEquals(listOf("d", "b", "e", "a"), StudyPath.order(steps).map { it.id })
    }
}
