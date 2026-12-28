package app.learnstead.core

/** Finds the few words in a line of notes that are worth marking, without asking the AI. */
object KeyTerms {
    private const val MOST = 3
    private val WORD = Regex("""[\p{L}\p{N}][\p{L}\p{N}+'-]*""")
    private val COMMON = setOf(
        "about", "after", "before", "between", "during", "every", "from", "into", "main", "other", "their", "there",
        "these", "those", "through", "under", "what", "when", "where", "which", "while", "with", "without",
    )

    /**
     * The places to mark in [text], in reading order and without overlaps. Short [answers] of the flashcards come
     * first, then words of the [heading], then names such as ATP or CO2.
     */
    fun find(text: String, heading: String, answers: List<String>): List<IntRange> {
        val words = WORD.findAll(text).toList()
        val headingWords = WORD.findAll(heading).map { it.value.lowercase() }.filter { it.length >= 5 && it !in COMMON }.toSet()
        val found = mutableListOf<IntRange>()
        fun add(range: IntRange) {
            if (found.size < MOST && found.none { it.first <= range.last && range.first <= it.last }) found += range
        }
        answers.map { it.trim().trimEnd('.') }
            .filter { it.length >= 3 && it.split(' ').size <= 4 && it.lowercase() !in COMMON }
            .sortedByDescending { it.length }
            .forEach { answer ->
                val at = text.indexOf(answer, ignoreCase = true)
                // Only whole words, so that "ion" is not marked inside "reaction".
                if (at >= 0 && words.any { it.range.first == at } && words.any { it.range.last == at + answer.length - 1 }) {
                    add(at until at + answer.length)
                }
            }
        words.filter { it.value.lowercase() in headingWords }.distinctBy { it.value.lowercase() }.forEach { add(it.range) }
        words.filter { it.value.count(Char::isUpperCase) >= 2 }.distinctBy { it.value }.forEach { add(it.range) }
        return found.sortedBy { it.first }
    }
}
