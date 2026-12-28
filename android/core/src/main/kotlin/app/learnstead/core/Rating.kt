package app.learnstead.core

import kotlin.math.roundToInt

/** A badge in one subject. It needs enough different questions and a good enough rating, and it is never taken away. */
enum class Tier(val questions: Int, val percent: Int) {
    BRONZE(8, 50),
    SILVER(40, 60),
    GOLD(100, 70),
    PLATINUM(200, 80),
    DIAMOND(400, 90),
}

/**
 * How well a student does in one subject: the share of right answers in the last [RECENT] quizzes and practice exams.
 * It goes up and down, so it always shows the present.
 */
data class SubjectRating(val percent: Int) {
    /** From 0 to 5 in steps of 0.1. */
    val stars get() = percent / 2 / 10.0

    /** All badges that this rating and this many different questions are good for. */
    fun earned(questions: Int) = Tier.entries.filter { questions >= it.questions && percent >= it.percent }

    companion object {
        const val RECENT = 10

        /** Null until there are enough answers to say something fair. [results] come oldest first. */
        fun of(results: List<QuizResult>): SubjectRating? {
            val recent = results.takeLast(RECENT)
            val total = recent.sumOf { it.total }
            if (total < Tier.BRONZE.questions) return null
            return SubjectRating((recent.sumOf { it.correct } * 100.0 / total).roundToInt())
        }
    }
}
