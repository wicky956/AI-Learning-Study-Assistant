package app.learnstead.data

import app.learnstead.core.PassageSearch

/** Questions about one topic whose last answer was wrong. One right answer takes a question out again. */
data class MistakeTopic(val setId: String, val page: Int, val title: String, val questions: List<Question>) {
    val key get() = "$setId:$page:$title"
}

/**
 * The topics with mistakes, most mistakes first. A topic is the note that fits the question best,
 * because one page often holds several notes.
 */
fun mistakeTopics(sets: List<FullSet>): List<MistakeTopic> = sets.flatMap { full ->
    val notes = full.notes.sortedBy { it.position }
    full.usableQuestions.filter { it.lastAnswerCorrect == false }.sortedBy { it.position }
        .groupBy { question ->
            val onPage = notes.filter { it.sourcePage == question.sourcePage }
            val words = "${question.question} ${question.rightAnswer} ${question.explanation}"
            val note = PassageSearch.closest(words, onPage.map { "${it.heading} ${it.bullets.joinToString(" ")}" })?.let { onPage[it] }
            question.sourcePage to (note?.heading ?: full.set.title)
        }
        .map { (topic, questions) -> MistakeTopic(full.set.id, topic.first, topic.second, questions) }
}.sortedByDescending { it.questions.size }

/** What the tutor learns about one wrong answer. */
data class Mistake(val question: String, val rightAnswer: String, val chosen: String?)

fun Question.toMistake() = Mistake(question, rightAnswer, lastChoice?.takeIf { it != correctIndex }?.let(choices::getOrNull))
