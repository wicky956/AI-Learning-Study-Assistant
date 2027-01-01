package app.learnstead.data

import java.util.concurrent.ConcurrentHashMap

/** How much of one part of a topic the student has done. */
data class Count(val done: Int, val all: Int) {
    val part: Float get() = if (all == 0) 0f else done.toFloat() / all
    val finished: Boolean get() = all > 0 && done >= all
}

/** What the student has done in one topic. It counts what was opened and answered, not how well it is known. */
data class SetProgress(val learn: Count, val words: Count, val cards: Count, val quiz: Count) {
    private val parts get() = listOf(learn, words, cards, quiz).filter { it.all > 0 }

    /** From 0 to 1. Each part counts the same, and a part that the topic does not have counts nothing. */
    val part: Float get() = parts.let { if (it.isEmpty()) 0f else it.sumOf { one -> one.part.toDouble() }.toFloat() / it.size }
    val percent: Int get() = percentOf(part)
    val begun: Boolean get() = parts.any { it.done > 0 }
}

/** Never 0 after a start, and never 100 before the end. */
fun percentOf(part: Float): Int = if (part <= 0f) 0 else if (part >= 0.9999f) 100 else Math.round(part * 100).coerceIn(1, 99)

fun progressOf(full: FullSet): SetProgress {
    val steps = stepsOf(full)
    val words = wordsOf(full).size
    return SetProgress(
        learn = Count(full.set.readSteps.count { step -> step.toIntOrNull()?.let { it in 0..<steps } == true }, steps),
        words = Count(full.set.wordsSeen.coerceAtMost(words), words),
        cards = Count(full.cards.count { it.lastReview != null }, full.cards.size),
        quiz = full.usableQuestions.let { all -> Count(all.count { it.timesAnswered > 0 }, all.size) },
    )
}

private val known = ConcurrentHashMap<String, Pair<Int, Int>>()

/** The boards are read again only when the lesson has changed, because this is asked after every tap. */
private fun stepsOf(full: FullSet): Int {
    val print = listOf(full.pages.map { it.number to it.board.length }, full.notes.map { it.bullets.size to it.sourcePage }, full.set.aiWritten).hashCode()
    known[full.set.id]?.let { (old, steps) -> if (old == print) return steps }
    return lessonOf(full).size.also { known[full.set.id] = print to it }
}
