package app.learnstead.core

import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

data class SourcePage(val pageNumber: Int, val text: String)

data class QuizQuestion(
    val id: String,
    val setId: String,
    val question: String,
    val choices: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val sourcePage: Int,
    val supportingQuote: String,
    val reported: Boolean = false,
    /** How often the student has answered it, so that quizzes rotate through the whole set. */
    val timesAnswered: Int = 0,
    val lastAnswerCorrect: Boolean? = null,
) {
    /** The same question with its choices in another order. */
    fun shuffled(random: Random): QuizQuestion {
        if (choices == Material.RIGHT_OR_WRONG) return this
        val order = choices.indices.shuffled(random)
        return copy(choices = order.map { choices[it] }, correctIndex = order.indexOf(correctIndex))
    }
}

data class QuizResult(
    val setId: String,
    val correct: Int,
    val total: Int,
    val finishedAt: Instant,
    val practiceExam: Boolean = false,
)

/** One study set counts as one topic in the plan and in the readiness score. */
data class Topic(
    val id: String,
    val title: String,
    val covered: Boolean,
    val studyMinutes: Int = DEFAULT_TOPIC_MINUTES,
) {
    companion object {
        const val DEFAULT_TOPIC_MINUTES = 25
    }
}

data class StudyGoal(
    val subject: String,
    /** Null means studying without a fixed exam. */
    val examDate: LocalDate?,
    val dailyMinutes: Int,
    val startedOn: LocalDate,
)
