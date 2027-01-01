package app.learnstead.core

import kotlin.math.ln

/**
 * Names for what comes from the student's own pages. A set or a part of it is called what it is about, never "Page 1" or "Photo".
 * The name is a heading of the pages, or the words that the pages are most about. Nothing is made up.
 */
class TopicNames(private val subject: String = "") {
    private val spelling by lazy { Spelling.load() }
    private val grammar by lazy { Grammar.load() }

    /** The name of a whole set. [headings] are those of its notes, in their order. */
    fun of(pages: List<SourcePage>, headings: List<String> = emptyList()): String {
        val text = pages.joinToString("\n") { it.text }
        val main = phrases(text)
        val top = pages.firstOrNull()?.text?.lines()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() && !isEmpty(it) }?.takeIf(::looksLikeHeading)
        val good = (listOfNotNull(top) + headings).mapNotNull(::clean).distinctBy { it.lowercase() }
        // The title at the top of the first page is what the student or the book calls it.
        good.firstOrNull()?.takeIf { top != null && it == clean(top) }?.let { return it }
        good.firstOrNull { heading -> main.take(3).any { shares(heading, it.text) } }?.let { return it }
        return (if (isEnglish(text)) joined(main) else main.firstOrNull()?.name) ?: good.firstOrNull() ?: if (subject.isBlank()) "My notes" else "$subject notes"
    }

    /** The name of a few lines that have no heading. It is none of [taken], so that two parts are not called the same. */
    fun ofLines(lines: List<String>, taken: Collection<String> = emptyList()): String? {
        val all = phrases(lines.joinToString("\n"))
        return (all.firstOrNull { one -> taken.none { it.equals(one.text, ignoreCase = true) } } ?: all.firstOrNull())?.name
    }

    /** A heading as a name: "1.2 What is a router?" becomes "Router". Null when it says nothing about the topic or was read wrongly. */
    fun clean(heading: String): String? {
        var name = heading.trim().replace(NUMBER, "").replace(ASKS, "").trim(' ', '?', ':', '.', ',', '-', '–', '*', '•', '"')
        if (name != heading.trim() && ASKS.containsMatchIn(heading.trim().replace(NUMBER, ""))) name = name.replace(ARTICLE, "")
        if (name.length < 2 || !isName(name)) return null
        if (isEnglish(name) && name.split(' ').any { spelling.isDoubtful(it.lowercase().trim { c -> !c.isLetter() }) }) return null
        if (name.none(Char::isLowerCase) && name.length > 6) name = name.lowercase()
        return short(name.replaceFirstChar(Char::uppercase))
    }

    private fun looksLikeHeading(line: String): Boolean {
        val words = line.trimEnd(':').split(' ')
        return words.size <= 8 && line.length <= 60 && line.first().let { it.isUpperCase() || it.isDigit() } && line.last() !in ".!,;" && "=" !in line && ": " !in line &&
            (line.last() == '?' || words.size < 3 || !isEnglish(line) || grammar.read(line).words.none { it.isVerb && !it.lower.endsWith("ing") })
    }

    /** What the text is about, the most important first. */
    private fun phrases(text: String): List<Phrase> {
        val lines = text.lines().filter { !isEmpty(it) }.flatMap { it.split(SENTENCE) }.map { it.trim().replace(MARK, "") }.filter { it.any(Char::isLetter) && !isEmpty(it) }.take(MOST_LINES)
        if (lines.isEmpty()) return emptyList()
        val known = SubjectWords.of(text, subject)?.words.orEmpty()
        val weight = linkedMapOf<String, Double>()
        val written = mutableMapOf<String, String>()
        fun add(phrase: String, points: Double) {
            val key = key(phrase)
            weight.merge(key, points, Double::plus)
            val old = written[key]
            if (old == null || phrase.count(Char::isUpperCase) < old.count(Char::isUpperCase)) written[key] = phrase
        }
        val english = isEnglish(text)
        lines.forEachIndexed { i, line ->
            val found = if (english) nouns(line) else LONG_WORD.findAll(line).map { it.value to it.range.first }.toList()
            for ((phrase, at) in found) {
                if (english && phrase.split(' ').any { spelling.isDoubtful(it.lowercase()) }) continue
                // What a sentence starts with is what it tells about.
                add(phrase, 1.0 + (if (at <= 4) 0.8 else 0.0) + (if (i == 0) 0.3 else 0.0) + (if (phrase.lowercase() in known || key(phrase) in known) 0.8 else 0.0))
            }
        }
        // "Router" also counts a little for "wireless router", which says more.
        return weight.entries.map { (key, points) ->
            val parts = key.split(' ')
            val alone = weight[parts.last()] ?: 0.0
            key to ln(1 + points) + if (parts.size > 1 && points * 2 >= alone) 0.25 + 0.3 * ln(1 + alone) else 0.0
        }.sortedByDescending { it.second }.map { Phrase(short(written.getValue(it.first)), it.second) }
    }

    private class Phrase(val text: String, val weight: Double) {
        val name get() = text.replaceFirstChar(Char::uppercase)
    }

    /** Nouns with the nouns and adjectives before them, and where they start. */
    private fun nouns(line: String): List<Pair<String, Int>> {
        val words = grammar.read(line).words
        val found = mutableListOf<Pair<String, Int>>()
        var i = 0
        while (i < words.size) {
            var end = i
            while (end < words.size && (words[end].isNoun || words[end].tag == "ADJ") && words[end].text.first().isLetter() && (end == i || words[end].start == words[end - 1].end + 1)) end++
            val next = end
            // In "the operating system controls the computer" the verb looks like one more noun.
            if (end - i > 1 && words[end - 1].lower.endsWith('s') && words.getOrNull(end)?.tag == "DET") end--
            (i + 1..<end).firstOrNull { k -> words[k].lower in VERBS || "${words[k].lower}s" in VERBS && words[k - 1].lower.let { it.endsWith('s') || it.endsWith("ia") || it in PLURAL } }?.let { end = it }
            if (end - i > 3) end = i + 2
            var from = i
            while (end > from && !words[end - 1].isNoun) end--
            while (end > from && words[from].let { it.lower in EMPTY || it.lower in VAGUE && it.text.first().isLowerCase() }) from++
            if (end > from) {
                val name = line.substring(words[from].start, words[end - 1].end)
                if (words[end - 1].lower !in EMPTY && words[end - 1].lower !in VAGUE && name.length >= 3) found += (if (from == 0 && words[0].tag != "PROPN" && name.drop(1).none(Char::isUpperCase)) name.replaceFirstChar(Char::lowercase) else name) to words[from].start
            }
            i = maxOf(next, i + 1)
        }
        return found
    }

    /** "Heart and blood", when the text is about both alike. */
    private fun joined(main: List<Phrase>): String? {
        val first = main.firstOrNull() ?: return null
        val second = main.drop(1).take(3).firstOrNull { !shares(first.text, it.text) && it.weight >= first.weight * ALIKE } ?: return first.name
        return "${first.name} and ${second.text}".takeIf { it.length <= LONGEST_PAIR } ?: first.name
    }

    private fun shares(one: String, other: String): Boolean = other.split(' ').map(::key).let { words -> one.split(' ').any { key(it) in words && it.lowercase() !in EMPTY && it.length > 2 } }

    private fun short(name: String): String {
        if (name.length <= LONGEST) return name
        return name.take(LONGEST + 1).substringBeforeLast(' ').split(' ').dropLastWhile { it.lowercase() in NO_END }.joinToString(" ").trim(' ', ',', ':', '-', '–', '(')
    }

    companion object {
        private const val LONGEST = 48
        private const val LONGEST_PAIR = 40
        private const val MOST_LINES = 300

        /** Two words share the name when the second counts nearly as much as the first. */
        private const val ALIKE = 0.8
        private val NUMBER = Regex("""^(?:[•●▪◦*–-]\s*)?(?:(?:chapter|unit|section|lecture|topic|lesson|part|module|week)\s*(?:no\.?\s*)?\d+\s*[.:)–-]*\s*|(?:q(?:uestion)?|ans(?:wer)?)\.?\s*\d*\s*[.:)]\s*|(?:topic|title|subject|heading)\s*[:–-]\s*|\(?\d+(?:\.\d+)*\s*[.):]?\s+|\(?\d+[.)])""", RegexOption.IGNORE_CASE)
        private val ASKS = Regex("""^(?:what (?:is|are)(?: meant by)?|what do you (?:mean|understand) by|who (?:is|was)|define|explain|describe|discuss|(?:the )?definition of|(?:the )?meaning of|introduction (?:to|of)|intro to|(?:short |my |class )*notes (?:on|of|about|for))\s+""", RegexOption.IGNORE_CASE)
        private val ARTICLE = Regex("""^(?:the|an?) """, RegexOption.IGNORE_CASE)
        private val MARK = Regex("""^\s*(?:[•●▪◦*–-]|\(?\d{1,2}[.)]|\(?[a-zivx]{1,3}[.)])\s*""")
        private val SENTENCE = Regex("""(?<=[.!?:]) """)
        private val LONG_WORD = Regex("""\p{L}{5,}""")
        private val TOKEN = Regex("""[\p{L}\p{N}]+""")
        private val FORM_FIELD = Regex("""^(?:name|date|day|class|section|roll|teacher|school|student|subject|page|pg)\b(?:\s*(?:no|number|name)\b\.?)?\s*(?:[:.–-]|\d).*$""", RegexOption.IGNORE_CASE)
        private fun words(text: String) = text.split(' ').toSet()

        /** They say nothing about the topic, wherever they stand. */
        private val EMPTY = words(
            "a an the of on in to and or for my new no by with at from page pages pg photo photos photographed picture image images img pic scan scans scanned scanner camscanner adobe doc docs document documents docx pdf pptx ppt file files untitled copy final " +
                "whatsapp screenshot pxl dsc vid note notes typed handwritten quick practice study set sets lecture lectures lesson lessons chapter chapters unit units part parts section topic topics heading title module week class homework assignment question questions answer answers " +
                "introduction intro summary overview contents content index example examples exercise exercises date am pm jan feb mar apr jun jul aug sep sept oct nov dec january february march april june july august september october november december " +
                "monday tuesday wednesday thursday friday saturday sunday download slide slides material text",
        )

        /** As the last word of a name these tell nothing. */
        private val VAGUE = words(
            "thing things way ways type types kind kinds lot number numbers amount name names use uses used people person time times day days year years world place places work group groups other others same many more most such several some all each both " +
                "object objects process step steps part parts two three four five first second third last different important main common good bad big small large high low great best better certain various whole own result results reason reasons case cases point points fact facts idea ideas advantage advantages disadvantage disadvantages " +
                "feature features cause causes effect effects difference differences purpose role process processes form forms order help end start side term terms word words meaning definition formula figure table diagram it this that",
        )
        private val PLURAL = words("people children men women stomata fungi nuclei")

        /** They look like nouns, but after a noun they tell what it does. */
        private val VERBS = words("starts begins ends stops carries makes takes gives runs controls moves forms works stores holds uses turns falls rises flows sends connects pumps releases produces absorbs converts contains eats lives grows breaks joins keeps leaves enters decides supplies helps needs means contains protects allows causes changes")
        /** "Demand falls when the price rises" tells something, so it is no name. */
        private val TELLS = Regex("""^an? (?:\S+ ){2,}\S+$|\b(?:when|because|if|while|that|which)\b""", RegexOption.IGNORE_CASE)
        private val NO_END = words("a an the of on in to and or for by with from at as is are")
        private val COMMON_ENGLISH = words("the of and a an to in is are it that by with for from on as its which or was were be has have")

        private fun isEnglish(text: String): Boolean {
            if (text.any { it.isLetter() && it.code > 0x24F }) return false
            val all = TOKEN.findAll(text.lowercase()).map { it.value }.toList()
            return all.size < 12 || all.count { it in COMMON_ENGLISH } * 9 >= all.size
        }

        private fun key(text: String): String = text.lowercase().let { if (it.length > 4 && it.endsWith("ies")) it.dropLast(3) + "y" else if (it.length > 3 && it.endsWith('s') && !it.endsWith("ss") && !it.endsWith("us") && !it.endsWith("is")) it.dropLast(1) else it }

        /** True for "Page 1", "Photo", "scan_0012" or "Notes": names that do not tell what the topic is. */
        fun isEmpty(name: String): Boolean = FORM_FIELD.matches(name.trim()) || TOKEN.findAll(name.replace('_', ' ')).map { it.value.lowercase() }.none { word ->
            // "H2O" is a topic, "img20270101" is none.
            word.length >= 2 && word !in EMPTY && word.any(Char::isLetter) && (word.none(Char::isDigit) || word.length <= 4 && word.count(Char::isDigit) == 1 && word.filter(Char::isLetter) !in EMPTY)
        }

        /** False for a formula or a whole sentence that stands where a heading could be. */
        fun isName(heading: String): Boolean = !isEmpty(heading) && '=' !in heading && (heading.endsWith('?') || !TELLS.containsMatchIn(heading))

        /** The names that the app itself gave up to 0.28.0. */
        fun isOldDefault(name: String): Boolean = OLD.matches(name.trim())
        private val OLD = Regex("""Page \d+|Photo|\d+ photographed pages|Typed notes|Lecture|Quick practice|Study set""")

        /** A short name for a small button, unless the AI cut its words: "DataStruct" becomes "Data structures". */
        fun button(short: String, title: String): String {
            if (short.isBlank()) return title
            val whole = TOKEN.findAll(title).map { it.value }.toList()
            val cut = TOKEN.findAll(short).map { it.value }.any { word ->
                whole.none { key(it) == key(word) } &&
                    (Regex("""\p{Ll}{2}\p{Lu}""").containsMatchIn(word) || word.length >= 3 && whole.any { it.length > word.length + 2 && it.startsWith(word, ignoreCase = true) })
            }
            return if (cut) title else short
        }
    }
}
