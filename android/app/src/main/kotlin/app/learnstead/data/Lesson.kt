package app.learnstead.data

import app.learnstead.core.Drawing

/** One stop of a lesson: what is on the board and what Pace says about it. */
data class LessonStep(
    val page: Int,
    val title: String,
    val say: String,
    /** The same in easier words. Null when nobody wrote it. */
    val simpler: String?,
    val drawing: Drawing?,
    /** Written on the board when there is no drawing. */
    val lines: List<String>,
)

private const val MOST_LINES = 4
private val SENTENCE = Regex("""(?<=[.!?])\s+""")

/** What Pace says about notes that nobody explained. Only advice on how to learn them, never a fact. */
private val COACH = listOf(
    "These are the main lines of your page. Read them, then look away and say them in your own words.",
    "Which line is new for you? Read that one twice, and slowly.",
    "Pick one line and tell it to a friend, or to me, as if you were the teacher.",
    "Cover the board with your hand. How many lines do you still know?",
)

/** The first sentences of a page, for lessons without words for the teacher. */
private fun opening(text: String) = text.trim().split(SENTENCE).take(2).joinToString(" ").take(260)

/**
 * The lesson that a set holds. Every page with a board is one step.
 * Sets from before 0.17.0, or from an older server, have no boards: then their notes are written on the board.
 */
fun lessonOf(full: FullSet): List<LessonStep> {
    val notes = full.notes.filter { it.bullets.isNotEmpty() }.sortedBy { it.position }
    val pages = full.pages.sortedBy { it.number }.filter { it.text.isNotBlank() }
    val boards = pages.associate { it.number to Boards.read(it.board) }
    if (boards.values.any { it != null } || full.set.aiWritten) {
        return pages.mapNotNull { page ->
            val board = boards[page.number]
            val note = notes.firstOrNull { it.sourcePage == page.number }
            if (board == null && note == null && !full.set.aiWritten) return@mapNotNull null
            val heading = if (full.set.aiWritten) page.text.substringBefore('\n').trim() else note?.heading ?: full.set.title
            val body = if (full.set.aiWritten) page.text.substringAfter('\n', page.text) else page.text
            LessonStep(
                page.number, board?.drawing?.title?.ifBlank { null } ?: heading, board?.say ?: opening(body), board?.simpler?.ifBlank { null }, board?.drawing,
                note?.bullets.orEmpty().take(MOST_LINES).ifEmpty { listOf(opening(body)) },
            )
        }
    }
    return notes.flatMap { note -> note.bullets.chunked(MOST_LINES).map { note to it } }
        .mapIndexed { i, (note, lines) -> LessonStep(note.sourcePage, note.heading, COACH[i % COACH.size], null, null, lines) }
}

data class Term(val word: String, val meaning: String, val page: Int)

private const val MOST_TERMS = 12
private val ASKS_FOR_MEANING = Regex("""^(?:what (?:is|are)|define)\s+(?:an?\s+|the\s+)?(.{2,30}?)\??$""", RegexOption.IGNORE_CASE)

/** The words of a set. Older sets have none, and then the cards that ask for a term take their place. */
fun wordsOf(full: FullSet): List<Term> {
    if (full.words.isNotEmpty()) return full.words.sortedBy { it.position }.map { Term(it.word, it.meaning, it.sourcePage) }
    val cards = full.cards.sortedBy { it.position }
    val asked = cards.mapNotNull { card -> ASKS_FOR_MEANING.find(card.front.trim())?.let { Term(it.groupValues[1].replaceFirstChar(Char::uppercase), card.back, card.sourcePage) } }
    val answers = cards.filter { it.back.trim().split(' ').size <= 3 && it.back.any(Char::isLetter) && "_____" !in it.front }.map { Term(it.back.trim().trimEnd('.').replaceFirstChar(Char::uppercase), it.front, it.sourcePage) }
    return (asked + answers).distinctBy { it.word.lowercase() }.take(MOST_TERMS)
}
