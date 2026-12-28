package app.learnstead.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RatingTest {
    private fun quiz(correct: Int, total: Int = 10) = QuizResult("s", correct, total, Instant.EPOCH)

    @Test
    fun aFewAnswersGiveNoRating() = assertNull(SubjectRating.of(listOf(quiz(7, 7))))

    @Test
    fun onlyTheLastTenResultsCount() {
        assertEquals(91, SubjectRating.of(List(5) { quiz(0) } + List(9) { quiz(9) } + quiz(11, 11))!!.percent)
        assertEquals(4.6, SubjectRating(92).stars)
        assertEquals(5.0, SubjectRating(100).stars)
    }

    @Test
    fun aBadgeNeedsBothQuestionsAndRating() {
        assertEquals(listOf(Tier.BRONZE), SubjectRating(100).earned(39))
        assertEquals(listOf(Tier.BRONZE, Tier.SILVER), SubjectRating(69).earned(500))
        assertEquals(Tier.entries.toList(), SubjectRating(90).earned(400))
        assertEquals(emptyList(), SubjectRating(49).earned(400))
    }
}
