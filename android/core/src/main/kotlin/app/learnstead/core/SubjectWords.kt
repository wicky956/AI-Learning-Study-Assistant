package app.learnstead.core

import kotlin.random.Random

/**
 * Wrong choices for short notes, which have too few words of their own. They come from the same subject as the page but from another
 * topic than the right answer, so a wrong choice is never right too.
 */
internal class SubjectWords private constructor(private val topics: List<Topic>, private val text: String, private val main: Topic?) {
    private class Topic(val subject: String, val words: List<String>)

    val words: Set<String> = topics.flatMap { it.words }.toSet()

    /** [about] is the sentence or the list, whose topics are left out. */
    fun wrong(answer: String, about: String, count: Int, random: Random, vowel: Boolean? = null): List<String> {
        val near = "$answer $about".lowercase()
        fun isNear(topic: Topic) = topic.words.any { has(near, it) }
        val answerKnown = topics.any { topic -> topic.words.any { has(answer.lowercase(), it) } }
        val plural = answer.endsWith('s') && !answer.endsWith("ss") && !answer.endsWith("sis") && !answer.endsWith("us")
        val parts = answer.lowercase().split(' ', '-').map { it.take(5) }
        return topics.filter { !isNear(it) && (answerKnown || it !== main) }.flatMap { topic -> topic.words.filter { !plural || !MASS.containsMatchIn(it) }.shuffled(random).take(2) }
            .filter { word -> !has(text, word) && word.split(' ').none { it.take(5) in parts } && (vowel == null || (word[0] in "aeiou") == vowel) }
            .shuffled(random).sortedBy { if (answer.none { c -> c == ' ' } && ' ' in it) 1 else 0 }.take(count)
            .map { if (plural) plural(it) else it }
    }

    private fun plural(word: String) = when {
        word in PLURAL -> word
        word.endsWith('y') && word[word.length - 2] !in "aeiou" -> word.dropLast(1) + "ies"
        word.endsWith('s') || word.endsWith('x') || word.endsWith("ch") || word.endsWith("sh") -> word + "es"
        else -> word + "s"
    }

    companion object {
        private val PLURAL = setOf("stomata")

        /** "Fermentations" is no word of a schoolbook. */
        private val MASS = Regex("""(?:tion|sis|ism|ity|ose|ogen|cy|ance|ence|phyll|ure|ing|ship|ware|ery|age|phloem|xylem|starch|gravity|money|supply|demand|pollen|um|us|ion)$""")
        private fun has(text: String, word: String) = Regex("""\b${Regex.escape(word)}(?:s|es)?\b""").containsMatchIn(text)

        private val all by lazy {
            SubjectWords::class.java.getResourceAsStream("/app/learnstead/core/subjects.txt")!!.bufferedReader().readLines().filter { '|' in it && !it.startsWith("#") }
                .map { line -> line.split('|').let { Topic(it[0], it[2].split(',')) } }
        }

        /** Null if the pages are about none of the subjects. [subject] is the one that the student chose. */
        fun of(pages: String, subject: String): SubjectWords? {
            val text = pages.lowercase()
            val found = all.associateWith { topic -> topic.words.count { has(text, it) } }
            val scores = all.map { it.subject }.distinct().associateWith { name -> found.filterKeys { it.subject == name }.values.sum() + if (name == subject.lowercase()) 2 else 0 }
            val best = scores.maxBy { it.value }.takeIf { it.value >= 2 }?.key ?: return null
            val topics = all.filter { it.subject == best }
            return SubjectWords(topics, text, topics.maxBy { found.getValue(it) })
        }
    }
}
