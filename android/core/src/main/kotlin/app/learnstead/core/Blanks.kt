package app.learnstead.core

import kotlin.math.abs
import kotlin.random.Random

/** A line of the material with one word or short name taken out. */
data class Blank(val before: String, val answer: String, val after: String, val page: Int, val choices: List<String>)

/** A line that a blank can come from. */
data class StudyLine(val text: String, val heading: String, val page: Int)

/** Fill in the blank, made on the phone from the notes and pages of a set. */
object Blanks {
    const val ROUND = 10
    private const val CHOICES = 4
    private const val LONGEST_LINE = 240
    private const val SHORTEST_LINE = 30

    /** The [notes] come first, because they hold the main points. The [pages] fill up the round. */
    fun make(notes: List<StudyLine>, pages: List<StudyLine>, answers: List<String>, random: Random): List<Blank> {
        fun terms(line: StudyLine) = KeyTerms.find(line.text, line.heading, answers)
            .map { line.text.substring(it) }
            // A word that is there twice would give itself away.
            .filter { term -> term.lowercase().let { line.text.lowercase().split(it).size == 2 } }

        fun usable(lines: List<StudyLine>) = lines.filter { it.text.length in SHORTEST_LINE..LONGEST_LINE }.map { it to terms(it) }.filter { it.second.isNotEmpty() }
        val main = usable(notes)
        val more = usable(pages.flatMap { page -> sentences(page.text).map { page.copy(text = it) } })
        val pool = (main + more).flatMap { it.second }.distinctBy { it.lowercase() }

        val picked = (main.shuffled(random) + more.shuffled(random)).map { (line, all) -> line to all.random(random) }
            .distinctBy { it.second.lowercase() }.take(ROUND)
        return picked.mapNotNull { (line, answer) ->
            val wrong = pool.filter { !line.text.contains(it, ignoreCase = true) && !it.contains(answer, ignoreCase = true) && !answer.contains(it, ignoreCase = true) }
                .shuffled(random).sortedBy { unlike(it, answer) }.take(CHOICES - 1)
            if (wrong.isEmpty()) return@mapNotNull null
            val at = line.text.indexOf(answer)
            Blank(line.text.take(at), answer, line.text.drop(at + answer.length), line.page, (wrong + answer).shuffled(random))
        }.shuffled(random)
    }

    fun sentences(text: String): List<String> =
        text.replace(Regex("\\s+"), " ").split(Regex("(?<=[.!?]) (?=\\p{Lu})")).map { it.trim() }.filter { it.isNotEmpty() }

    /** Words of the same kind make better wrong choices: names with names, and long words with long words. */
    private fun unlike(a: String, b: String): Int {
        fun name(s: String) = s.count { it.isUpperCase() || it.isDigit() } >= 2
        return (if (name(a) != name(b)) 20 else 0) + (if (a.any { it == ' ' } != b.any { it == ' ' }) 5 else 0) + abs(a.length - b.length)
    }

    /** One slip is fine in a longer word, but not in a formula or a number. */
    fun matches(typed: String, answer: String): Boolean {
        fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() || it == '+' || it == '-' }
        val a = plain(typed)
        val b = plain(answer)
        if (a == b) return true
        return b.length >= 6 && b.all { it.isLetter() } && distanceIsOne(a, b)
    }

    private fun distanceIsOne(a: String, b: String): Boolean {
        if (abs(a.length - b.length) > 1) return false
        val same = a.commonPrefixWith(b).length
        val restA = a.drop(same)
        val restB = b.drop(same)
        return when {
            a.length == b.length -> restA.drop(1) == restB.drop(1) || (restA.length >= 2 && restA[0] == restB[1] && restA[1] == restB[0] && restA.drop(2) == restB.drop(2))
            a.length > b.length -> restA.drop(1) == restB
            else -> restA == restB.drop(1)
        }
    }
}
