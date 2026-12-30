package app.learnstead.core

import java.time.Duration
import java.time.Instant
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

/**
 * The app shows three buttons: Forgot (AGAIN), Hard and Easy (GOOD). [grade] is the FSRS grade.
 * A new card that was hard comes back on the next day, because the student did know it.
 */
enum class Rating(val grade: Int) { AGAIN(1), HARD(2), GOOD(3), EASY(4) }

enum class CardPhase { LEARNING, REVIEW, RELEARNING }

data class CardMemory(
    val due: Instant,
    val phase: CardPhase = CardPhase.LEARNING,
    val stability: Double? = null,
    val difficulty: Double? = null,
    val lastReview: Instant? = null,
)

/**
 * FSRS-6 with its published default parameters, one 10-minute learning step and
 * one 10-minute relearning step. Results are checked against the open-source
 * reference implementation (py-fsrs 6.3.4) in FsrsTest.
 */
class Fsrs(
    private val desiredRetention: Double = 0.9,
    private val maximumIntervalDays: Int = 36500,
    private val step: Duration = Duration.ofMinutes(10),
) {
    private val decay = -W[20]
    private val factor = 0.9.pow(1 / decay) - 1

    fun review(card: CardMemory, rating: Rating, now: Instant): CardMemory {
        val oldStability = card.stability
        val oldDifficulty = card.difficulty
        val daysSince = card.lastReview?.let { Duration.between(it, now).toDays() }

        val stability: Double
        val difficulty: Double
        if (oldStability == null || oldDifficulty == null) {
            stability = max(W[rating.grade - 1], MIN_STABILITY)
            difficulty = initialDifficulty(rating).coerceIn(1.0, 10.0)
        } else {
            stability = if (daysSince != null && daysSince < 1) {
                shortTermStability(oldStability, rating)
            } else {
                longTermStability(oldStability, oldDifficulty, retrievability(card, now), rating)
            }
            difficulty = nextDifficulty(oldDifficulty, rating)
        }

        val phase = when {
            rating != Rating.AGAIN -> CardPhase.REVIEW
            card.phase == CardPhase.LEARNING -> CardPhase.LEARNING
            else -> CardPhase.RELEARNING
        }
        val wait = if (rating == Rating.AGAIN) step else Duration.ofDays(intervalDays(stability).toLong())
        return CardMemory(now.plus(wait), phase, stability, difficulty, now)
    }

    /** Chance, from 0 to 1, that the student still remembers the card. */
    fun retrievability(card: CardMemory, now: Instant): Double {
        val stability = card.stability ?: return 0.0
        val last = card.lastReview ?: return 0.0
        val days = max(0, Duration.between(last, now).toDays())
        return (1 + factor * days / stability).pow(decay)
    }

    fun intervalDays(stability: Double): Int {
        val days = stability / factor * (desiredRetention.pow(1 / decay) - 1)
        return round(days).toInt().coerceIn(1, maximumIntervalDays)
    }

    private fun initialDifficulty(rating: Rating) = W[4] - exp(W[5] * (rating.grade - 1)) + 1

    private fun nextDifficulty(difficulty: Double, rating: Rating): Double {
        val delta = -(W[6] * (rating.grade - 3))
        val damped = difficulty + (10.0 - difficulty) * delta / 9.0
        return (W[7] * initialDifficulty(Rating.EASY) + (1 - W[7]) * damped).coerceIn(1.0, 10.0)
    }

    private fun shortTermStability(stability: Double, rating: Rating): Double {
        var increase = exp(W[17] * (rating.grade - 3 + W[18])) * stability.pow(-W[19])
        if (rating >= Rating.GOOD) increase = max(increase, 1.0)
        return max(stability * increase, MIN_STABILITY)
    }

    private fun longTermStability(s: Double, d: Double, r: Double, rating: Rating): Double {
        val next = if (rating == Rating.AGAIN) {
            val longTerm = W[11] * d.pow(-W[12]) * ((s + 1).pow(W[13]) - 1) * exp((1 - r) * W[14])
            min(longTerm, s / exp(W[17] * W[18]))
        } else {
            val bonus = if (rating == Rating.EASY) W[16] else if (rating == Rating.HARD) W[15] else 1.0
            s * (1 + exp(W[8]) * (11 - d) * s.pow(-W[9]) * (exp((1 - r) * W[10]) - 1) * bonus)
        }
        return max(next, MIN_STABILITY)
    }

    private companion object {
        const val MIN_STABILITY = 0.001
        val W = doubleArrayOf(
            0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
            1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
        )
    }
}
