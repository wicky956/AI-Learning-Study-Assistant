package app.learnstead.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class StudyRulesTest {
    private val now = Instant.parse("2026-12-28T12:00:00Z")
    private val today = LocalDate.of(2026, 12, 28)

    private fun question(i: Int, answered: Int = 0, correct: Boolean? = null, reported: Boolean = false) =
        QuizQuestion("q$i", "s", "Question $i", listOf("a", "b", "c", "d"), 0, "", 1, "", reported, answered, correct)

    @Test
    fun sessionIsCappedAt40MostOverdueFirst() {
        val due = (1..60).map { now.minus(Duration.ofHours(it.toLong())) } + now.plusSeconds(60)
        val result = StudyRules.dueCards(due, now) { it }
        assertEquals(60, result.totalDue)
        assertEquals(40, result.session.size)
        assertEquals(now.minus(Duration.ofHours(60)), result.session.first())
    }

    @Test
    fun secondQuizUsesTheOtherQuestions() {
        val all = (1..20).map { question(it) }
        val first = StudyRules.pickQuiz(all).map { it.id }
        val afterFirst = all.map { if (it.id in first) it.copy(timesAnswered = 1, lastAnswerCorrect = true) else it }
        val second = StudyRules.pickQuiz(afterFirst).map { it.id }
        assertEquals(20, (first + second).toSet().size)
    }

    @Test
    fun twoStudentsGetDifferentQuizzesFromTheSameSet() {
        val all = (1..20).map { question(it) }
        assertNotEquals(StudyRules.pickQuiz(all, Random(1)).map { it.id }.toSet(), StudyRules.pickQuiz(all, Random(2)).map { it.id }.toSet())
        val q = all.first().copy(choices = listOf("a", "b", "c", "d"), correctIndex = 1)
        val orders = (1..50).map { q.shuffled(Random(it)) }
        assertTrue(orders.all { it.choices[it.correctIndex] == "b" })
        assertEquals(setOf(0, 1, 2, 3), orders.map { it.correctIndex }.toSet())
    }

    @Test
    fun wrongAnswersComeBackFirstAndReportedNever() {
        val all = (1..12).map { question(it, 1, correct = it != 7, reported = it == 1) }
        val quiz = StudyRules.pickQuiz(all)
        assertEquals("q7", quiz.first().id)
        assertFalse(quiz.any { it.id == "q1" })
        // Mistakes come back at once, and still leave room for new questions.
        val fresh = (1..20).map { question(it, if (it <= 8) 1 else 0, correct = if (it <= 8) false else null) }
        assertEquals(5, StudyRules.pickQuiz(fresh).count { it.lastAnswerCorrect == false })
    }

    @Test
    fun dayIsCompleteOnlyWhenAllDueCardsAndAQuizAreDone() {
        assertFalse(TodayProgress(9, 1, true, 1).complete)
        assertFalse(TodayProgress(9, 9, true, 0).complete)
        assertTrue(TodayProgress(9, 9, true, 1).complete)
        assertTrue(TodayProgress(0, 0, true, 1).complete)
        assertFalse(TodayProgress(0, 0, false, 0).complete)
    }

    @Test
    fun streakAllowsOneRestDayAWeekAndThenEnds() {
        fun days(vararg ago: Long) = ago.map { today.minusDays(it) }.toSet()
        assertEquals(3, StudyRules.streak(days(0, 1, 2), today))
        assertEquals(2, StudyRules.streak(days(1, 2), today))
        assertEquals(3, StudyRules.streak(days(0, 2, 3), today))
        assertEquals(1, StudyRules.streak(days(0, 3, 4), today))
        assertEquals(2, StudyRules.streak(days(0, 2, 4, 5), today))
        assertEquals(0, StudyRules.streak(days(14, 15, 16), today))
        assertEquals(0, StudyRules.streak(emptySet(), today))
    }

    @Test
    fun readinessUsesTheDesignWeights() {
        val known = CardMemory(now.plusSeconds(86400), CardPhase.REVIEW, 5.0, 5.0, now)
        val fresh = CardMemory(now)
        val r = StudyRules.readiness(
            cards = listOf(known, fresh),
            quizzes = listOf(QuizResult("s", 8, 10, now)),
            topics = listOf(Topic("a", "A", true), Topic("b", "B", false)),
            now = now,
        )
        assertEquals(Readiness(overall = 59, cards = 50, quizzes = 80, topics = 50), r)
        assertEquals(0, StudyRules.readiness(emptyList(), emptyList(), emptyList(), now).overall)
    }

    @Test
    fun aCardMovesUpThroughTheLevels() {
        assertEquals(CardLevel.NEW, StudyRules.cardLevel(CardMemory(now)))
        listOf(2.0 to CardLevel.LEARNING, 7.0 to CardLevel.FAMILIAR, 20.9 to CardLevel.FAMILIAR, 21.0 to CardLevel.MASTERED).forEach { (days, level) ->
            assertEquals(level, StudyRules.cardLevel(CardMemory(now, CardPhase.REVIEW, days, 5.0, now)))
        }
    }

    @Test
    fun aLongOverdueCardIsNoLongerRemembered() {
        val card = Fsrs().review(CardMemory(now), Rating.GOOD, now)
        assertTrue(StudyRules.isRemembered(card, now))
        assertFalse(StudyRules.isRemembered(card, now.plus(Duration.ofDays(60))))
    }

    @Test
    fun ageRules() {
        assertFalse(StudyRules.isOldEnough(12))
        assertTrue(StudyRules.isOldEnough(13))
        assertTrue(StudyRules.needsNonPersonalizedAds(17))
        assertFalse(StudyRules.needsNonPersonalizedAds(18))
    }
}
