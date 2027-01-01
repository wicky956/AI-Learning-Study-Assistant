package app.learnstead.core

import kotlin.random.Random

/** What notes say without whole sentences: lists under a title, and what short forms stand for. */
internal object Listed {
    /** "types of network" with LAN, MAN and WAN. [quote] is how it stands on the page. */
    class Group(val kind: String, val of: String, val items: List<String>, val quote: String, val page: Int) {
        val name = "$kind $of"
    }

    class ShortForm(val short: String, val full: String, val quote: String, val page: Int)

    private const val KINDS = "types|kinds|examples|parts|components|layers|stages|steps|phases|branches|states|elements|forms|advantages|disadvantages|uses|functions|causes|effects|features|properties|characteristics|benefits|factors|organs|methods"

    /** An item of these is the name of a thing, so a strange one stands out. */
    private val THINGS = "types kinds examples parts components layers stages phases branches states elements forms organs".split(' ').toSet()
    private val HEAD = Regex("""^(?:there are |following are )?(?:the )?(?:\p{L}+ )?(?:main |basic |different |major |common )?($KINDS) (of|in) ((?:an? |the )?\p{L}[\p{L}\d '’-]{2,40}?)$""", RegexOption.IGNORE_CASE)
    private val INLINE = Regex("""^(.{8,70}?)(?: ?[:–] ?| (?:are|include) )(\p{L}[^.;:]{6,160})[.]?$""")
    private val MARK = Regex("""^\s*(?:[•●▪◦*–-]|\(?\d{1,2}[.)]|\(?[a-zivx]{1,3}[.)])\s*""")
    private val AFTER_NAME = Regex("""\s*(?:[:–(=]| - | is | are ).*$""")
    private const val MOST_ITEMS = 8

    fun groups(pages: List<SourcePage>, fine: (String) -> Boolean): List<Group> = pages.flatMap { page ->
        val lines = page.text.lines().map { it.trim() }
        lines.indices.mapNotNull { i -> inline(lines[i], page.pageNumber) ?: below(lines, i, page.pageNumber) }
    }.filter { group -> group.items.size in 2..MOST_ITEMS && group.items.map { it.lowercase() }.distinct().size == group.items.size && fine(group.quote) }.distinctBy { it.name.lowercase() }

    private fun head(text: String) = HEAD.find(text.replace(MARK, "").trim().trimEnd(':', '–', '-', ' ').removeSuffix(" are"))?.destructured?.let { (kind, link, of) ->
        // "Parts of the body of" and "causes of the war were" are no titles.
        if (of.split(' ').let { it.size > 5 || it.last().lowercase() in NO_END }) null else kind.lowercase() to "$link ${of.trim()}"
    }

    fun isTitle(text: String) = head(text) != null

    private fun inline(line: String, page: Int): Group? {
        val (first, second) = INLINE.find(line.replace(MARK, ""))?.destructured ?: return null
        val (kind, of) = head(first) ?: return null
        val items = second.split(Regex(""",\s*(?:and |or )?| and | & """)).map { it.trim() }.filter { it.isNotEmpty() }
        return if (items.all(::isItem)) Group(kind, of, items.map(::neat), line, page) else null
    }

    private fun below(lines: List<String>, at: Int, page: Int): Group? {
        val (kind, of) = head(lines[at]) ?: return null
        val marked = lines.getOrNull(at + 1)?.let(MARK::containsMatchIn) ?: return null
        val items = mutableListOf<String>()
        var end = at
        for (i in at + 1..lines.lastIndex) {
            val line = lines[i]
            val isNew = if (marked) MARK.containsMatchIn(line) else line.isNotEmpty() && line.length <= 32
            if (isNew) {
                val item = line.replace(MARK, "").replace(AFTER_NAME, "").trim().trimEnd('.', ',', ';')
                // The list is not whole when one of its lines is a sentence.
                if (!isItem(item)) return null
                items += neat(item)
                end = i
            } else if (!marked || line.isEmpty() || !line.first().isLowerCase()) break
        }
        return Group(kind, of, items, lines.subList(at, end + 1).joinToString("\n"), page)
    }

    private fun isItem(text: String) = text.length in 2..34 && text.count { it == ' ' } <= 3 && text.any(Char::isLetter) && text.split(' ').let { it.last().lowercase() !in NO_END && it.first().lowercase() !in NO_START }
    private fun neat(text: String) = text.replaceFirstChar(Char::uppercase)
    private val NO_END = "of in the a an and or to for with by is are was were it that which as on at from".split(' ').toSet()
    private val NO_START = "it they this that these those and or but is are was were which to".split(' ').toSet()

    fun cards(groups: List<Group>) = groups.map { QuickCard("Name ${it.items.size} ${it.name}.", it.items.joinToString("\n") { item -> "• $item" }, it.page) }

    fun questions(groups: List<Group>, words: SubjectWords?, random: Random): List<QuizQuestion> = groups.filter { it.kind in THINGS && words != null }.flatMap { group ->
        val answer = group.items.random(random)
        fun strange(count: Int) = words!!.wrong(answer.removeSuffix("s"), group.quote, count, random).map(::neat)
        fun make(text: String, right: String, wrong: List<String>) = QuizQuestion("", "", text, listOf(right) + wrong, 0, "${neat(group.name)}: ${group.items.joinToString()}.", group.page, group.quote).shuffled(random)
        listOfNotNull(
            strange(3).takeIf { it.size == 3 }?.let { make("Which of these is one of the ${group.name}?", answer, it) },
            strange(1).takeIf { group.items.size >= 3 && it.size == 1 }?.let { make("Which of these is not one of the ${group.name}?", it[0], group.items.shuffled(random).take(3)) },
        )
    }

    // Short forms

    private val STANDS_FOR = Regex("""\b(\p{Lu}{2,6}) (?:stands for|is short for) (?:the )?(\p{L}[\p{L} -]{4,60})(?=[.,;(]|$)""")
    private val FORM_FIRST = Regex("""\b(\p{Lu}{2,6}) ?(?:[:=–-]|\(|stands for|is short for|means|is) ?(?:the )?((?:\p{L}+[ -]){1,8}\p{L}+)""")
    private val FORM_LAST = Regex("""((?:\p{L}+[ -]){1,8}\p{L}+) ?\((\p{Lu}{2,6})\)""")
    private val SMALL = setOf("of", "and", "the", "to", "for", "in")

    fun shortForms(pages: List<SourcePage>, fine: (String) -> Boolean): List<ShortForm> = pages.flatMap { page ->
        page.text.lines().flatMap { line ->
            STANDS_FOR.findAll(line).map { found -> ShortForm(found.groupValues[1], found.groupValues[2].trim(), found.value.trim(), page.pageNumber) } + FORM_FIRST.findAll(line).mapNotNull { found -> spelled(found.groupValues[1], words(found.groupValues[2]))?.let { ShortForm(found.groupValues[1], it, found.value, page.pageNumber) } } +
                FORM_LAST.findAll(line).mapNotNull { found -> spelled(found.groupValues[2].reversed(), words(found.groupValues[1]).asReversed())?.let { ShortForm(found.groupValues[2], it.split(' ').asReversed().joinToString(" "), found.value, page.pageNumber) } }
        }
    }.filter { fine(it.full) }.distinctBy { it.short }

    private fun words(text: String) = text.split(' ', '-').filter { it.isNotEmpty() }

    /** Only when the first letters really make the short form. */
    private fun spelled(short: String, words: List<String>): String? {
        var at = 0
        for (letter in short) {
            while (at > 0 && at < words.size && words[at].lowercase() in SMALL && !words[at].startsWith(letter, ignoreCase = true)) at++
            if (words.getOrNull(at)?.startsWith(letter, ignoreCase = true) != true) return null
            at++
        }
        return words.take(at).joinToString(" ") { if (it in SMALL) it else neat(it) }
    }

    fun cardsFor(forms: List<ShortForm>) = forms.map { QuickCard("What does ${it.short} stand for?", it.full, it.page) }

    /** The wrong choices have the same first letters and the same last word, so only who knows it finds it. */
    fun questionsFor(forms: List<ShortForm>, random: Random): List<QuizQuestion> = forms.mapNotNull { form ->
        val words = form.full.split(' ')
        val places = words.indices.toList().dropLast(1).filter { words[it][0].lowercaseChar() in OTHER_WORDS && words[it] !in SMALL }
        val wrong = places.flatMap { at -> OTHER_WORDS.getValue(words[at][0].lowercaseChar()).filter { !it.equals(words[at], ignoreCase = true) }.map { words.toMutableList().also { all -> all[at] = it }.joinToString(" ") } }.shuffled(random).take(3)
        if (wrong.size < 3 || form.full[0].isLowerCase()) null else QuizQuestion("", "", "What does ${form.short} stand for?", listOf(form.full) + wrong, 0, "${form.short} stands for ${form.full}.", form.page, form.quote).shuffled(random)
    }.filter { it.supportingQuote.split(' ').size >= 3 }

    private val OTHER_WORDS = ("Active Automatic Applied Basic Broad Binary Central Common Control Digital Direct Dual Electric External Extended Final Formal Fixed General Global Graphic High Hybrid Heavy " +
        "Internal Integrated Instant Joint Junior Judicial Key Known Kinetic Linked Logical Light Main Mobile Modern Natural Normal Numeric Open Optical Original Public Primary Parallel Quick Quality Quiet " +
        "Random Rapid Remote Simple Serial Standard Total Timed Technical Universal Unified Upper Virtual Visual Variable Weekly Whole Written").split(' ').groupBy { it[0].lowercaseChar() }

    // Formulas

    /** "Profit = revenue - cost" */
    class Formula(val name: String, val says: String, val quote: String, val page: Int)

    private val FORMULA = Regex("""^(\p{L}[\p{L} ]{0,40}?)(?: ?\([^)]*\))? ?= ?([^=]{2,60}?)[.]?$""")
    private val TWO = Regex("""^(\p{L}[\p{L} ]*?) ?([+\-−–×x*/÷]) ?(\p{L}[\p{L} ]*)$""")
    private val TWO_LETTERS = Regex("""^(\p{L})(\p{L})$""")

    fun formulas(pages: List<SourcePage>, fine: (String) -> Boolean): List<Formula> = pages.flatMap { page ->
        val lines = page.text.lines().map { it.trim() }
        lines.indices.mapNotNull { i ->
            val (name, says) = FORMULA.find(lines[i].replace(MARK, ""))?.destructured ?: return@mapNotNull null
            if (says.none(Char::isLetter) || says.count(Char::isDigit) > 3 || name.split(' ').size > 5 || !fine(lines[i])) return@mapNotNull null
            // A quote needs three words, and "F = ma" has two.
            val from = (i downTo 0).firstOrNull { from -> lines.subList(from, i + 1).sumOf { it.split(Regex("""[^\p{L}\p{N}]+""")).count(String::isNotEmpty) } >= 3 } ?: return@mapNotNull null
            Formula(name.trim(), says.trim(), lines.subList(from, i + 1).joinToString("\n"), page.pageNumber)
        }
    }.distinctBy { it.name.lowercase() }

    private fun ask(formula: Formula) = "What is the formula for ${if (formula.name.length <= 2) formula.name else formula.name.replaceFirstChar(Char::lowercase)}?"
    fun formulaCards(formulas: List<Formula>) = formulas.map { QuickCard(ask(it), "${it.name} = ${it.says}", it.page) }

    /** The same two things, put together in another way. */
    fun formulaQuestions(formulas: List<Formula>, random: Random): List<QuizQuestion> = formulas.mapNotNull { formula ->
        val (a, sign, b) = TWO.find(formula.says)?.destructured?.toList() ?: TWO_LETTERS.find(formula.says)?.destructured?.toList()?.let { listOf(it[0], "×", it[1]) } ?: return@mapNotNull null
        if (a.equals(b, ignoreCase = true)) return@mapNotNull null
        val all = when (sign) {
            "+" -> listOf("$a + $b", "$a − $b", "$a × $b", "$a ÷ $b")
            "-", "−", "–" -> listOf("$a − $b", "$a + $b", "$a × $b", "$b − $a")
            "/", "÷" -> listOf("$a ÷ $b", "$b ÷ $a", "$a × $b", "$a − $b")
            else -> listOf("$a × $b", "$a ÷ $b", "$b ÷ $a", "$a + $b")
        }
        QuizQuestion("", "", ask(formula), all, 0, "${formula.name} = ${formula.says}", formula.page, formula.quote).shuffled(random)
    }
}
