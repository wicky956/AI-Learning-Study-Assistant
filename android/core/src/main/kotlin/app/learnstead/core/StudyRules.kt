package app.learnstead.core

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.random.Random

data class Readiness(val overall: Int, val cards: Int, val quizzes: Int, val topics: Int)

data class DueCards<T>(val session: List<T>, val totalDue: Int)

/** What the student had to do today, fixed when the day starts, and what is done. */
data class TodayProgress(val cardTarget: Int, val cardsReviewed: Int, val quizNeeded: Boolean, val quizzesFinished: Int) {
    val complete: Boolean
        get() = (cardTarget > 0 || quizNeeded) &&
            cardsReviewed >= cardTarget && (!quizNeeded || quizzesFinished > 0)
}

/** How well one card is known, from never seen to safe for weeks. */
enum class CardLevel { NEW, LEARNING, FAMILIAR, MASTERED }

object StudyRules {
    const val MAX_SESSION_CARDS = 40
    const val QUIZ_LENGTH = 10
    const val MIN_AGE = 13
    const val POINTS_PER_LEVEL = 500
    const val MASTERED = 0.85
    private const val REMEMBERED_STABILITY_DAYS = 1.0
    private const val FAMILIAR_STABILITY_DAYS = 7.0
    private const val MASTERED_STABILITY_DAYS = 21.0
    private const val REMEMBERED_CHANCE = 0.9
    private const val RECENT_QUIZZES = 10

    /** Counts the days for which the student will most likely remember the card. */
    fun cardLevel(card: CardMemory): CardLevel {
        val days = card.stability ?: 0.0
        return when {
            card.lastReview == null -> CardLevel.NEW
            days >= MASTERED_STABILITY_DAYS -> CardLevel.MASTERED
            days >= FAMILIAR_STABILITY_DAYS -> CardLevel.FAMILIAR
            else -> CardLevel.LEARNING
        }
    }

    fun isOldEnough(age: Int) = age >= MIN_AGE

    fun needsNonPersonalizedAds(age: Int) = age < 18

    /** The most overdue cards first, never more than 40, so a missed week stays manageable. */
    fun <T> dueCards(cards: List<T>, now: Instant, due: (T) -> Instant): DueCards<T> {
        val all = cards.filter { !due(it).isAfter(now) }.sortedBy(due)
        return DueCards(all.take(MAX_SESSION_CARDS), all.size)
    }

    /**
     * Up to half are missed questions, so that a mistake comes back in the very next quiz. Unseen ones
     * follow, then the other missed ones, then the least practised. Reported ones never return.
     * Equal ones come in a random order, so two students with the same set get different quizzes.
     */
    fun pickQuiz(questions: List<QuizQuestion>, random: Random = Random.Default): List<QuizQuestion> {
        val usable = questions.filterNot { it.reported }.shuffled(random)
        val missed = usable.filter { it.lastAnswerCorrect == false }
        val others = (usable - missed.toSet()).sortedBy { it.timesAnswered }
        val (unseen, known) = others.partition { it.timesAnswered == 0 }
        return (missed.take(QUIZ_LENGTH / 2) + unseen + missed.drop(QUIZ_LENGTH / 2) + known).take(QUIZ_LENGTH)
    }

    /** Half from remembered cards, 30% from recent quizzes, 20% from topics covered. */
    fun readiness(cards: List<CardMemory>, quizzes: List<QuizResult>, topics: List<Topic>, now: Instant, fsrs: Fsrs = Fsrs()): Readiness {
        val remembered = cards.count { isRemembered(it, now, fsrs) }
        val recent = quizzes.sortedBy { it.finishedAt }.takeLast(RECENT_QUIZZES)
        val cardShare = share(remembered, cards.size)
        val quizShare = share(recent.sumOf { it.correct }, recent.sumOf { it.total })
        val topicShare = share(topics.count { it.covered }, topics.size)
        return Readiness(
            overall = ((cardShare * 0.5 + quizShare * 0.3 + topicShare * 0.2) * 100).roundToInt(),
            cards = (cardShare * 100).roundToInt(),
            quizzes = (quizShare * 100).roundToInt(),
            topics = (topicShare * 100).roundToInt(),
        )
    }

    /** A card stops counting once it is overdue, so readiness falls when reviews are skipped. */
    fun isRemembered(card: CardMemory, now: Instant, fsrs: Fsrs = Fsrs()): Boolean =
        card.phase == CardPhase.REVIEW &&
            (card.stability ?: 0.0) >= REMEMBERED_STABILITY_DAYS &&
            (card.due.isAfter(now) || fsrs.retrievability(card, now) >= REMEMBERED_CHANCE)

    private fun share(part: Int, whole: Int) = if (whole == 0) 0.0 else part.toDouble() / whole

    /**
     * Finished days in a row, with one free rest day in any 7 days. It is worked out from the
     * dates each time, so it falls to zero by itself after missed days.
     */
    fun streak(finishedDays: Set<LocalDate>, today: LocalDate): Int {
        // Today still counts as open until it ends.
        var day = if (today in finishedDays) today else today.minusDays(1)
        val earliest = finishedDays.minOrNull() ?: return 0
        var count = 0
        var lastRest: LocalDate? = null
        while (!day.isBefore(earliest)) {
            if (day in finishedDays) {
                count++
            } else {
                val previousRest = lastRest
                if (previousRest != null && ChronoUnit.DAYS.between(day, previousRest) < 7) break
                lastRest = day
            }
            day = day.minusDays(1)
        }
        return count
    }

    /**
     * How well a topic is known, from 0 to 1: half from remembered cards and half from questions
     * whose last answer was right. Questions not tried yet count as not known.
     */
    fun mastery(cards: List<CardMemory>, questions: List<QuizQuestion>, now: Instant): Double {
        val usable = questions.filterNot { it.reported }
        val parts = listOfNotNull(
            if (cards.isEmpty()) null else share(cards.count { isRemembered(it, now) }, cards.size),
            if (usable.isEmpty()) null else share(usable.count { it.lastAnswerCorrect == true }, usable.size),
        )
        return if (parts.isEmpty()) 0.0 else parts.average()
    }

    /**
     * Readiness on the exam day if the student keeps the pace of the last two weeks.
     * Null while there are too few days to see a pace.
     */
    fun predictReadiness(history: Map<LocalDate, Int>, today: LocalDate, examDate: LocalDate): Int? {
        val recent = history.filterKeys { !it.isBefore(today.minusDays(14)) && !it.isAfter(today) }
            .map { (date, value) -> ChronoUnit.DAYS.between(today, date).toDouble() to value.toDouble() }
        if (recent.size < 3 || !examDate.isAfter(today)) return null
        val meanDay = recent.map { it.first }.average()
        val meanValue = recent.map { it.second }.average()
        val slope = recent.sumOf { (d, v) -> (d - meanDay) * (v - meanValue) } / recent.sumOf { (d, _) -> (d - meanDay) * (d - meanDay) }
        val now = recent.maxBy { it.first }.second
        return (now + slope * ChronoUnit.DAYS.between(today, examDate)).roundToInt().coerceIn(0, 100)
    }

    fun level(points: Int) = points.coerceAtLeast(0) / POINTS_PER_LEVEL + 1
}
