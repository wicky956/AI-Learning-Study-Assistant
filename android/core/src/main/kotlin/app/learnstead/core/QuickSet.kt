package app.learnstead.core

import kotlin.math.abs
import kotlin.math.ln
import kotlin.random.Random

data class QuickCard(val front: String, val back: String, val page: Int)

data class QuickWord(val word: String, val meaning: String, val page: Int)

data class QuickNote(val heading: String, val lines: List<String>, val page: Int)

data class QuickResult(val notes: List<QuickNote>, val words: List<QuickWord>, val cards: List<QuickCard>, val questions: List<QuizQuestion>, /** What the pages are about. */ val title: String = "")

/**
 * Turns the student's pages into practice on the phone, without the AI. It costs nothing, so it has no limit.
 *
 * It never writes a fact of its own: a card or question is a sentence of the page turned into a question, the sentence
 * with one part taken out, or a meaning that the page gives. It leaves out what it is not sure about, so few good ones win over many poor ones.
 */
object QuickSet {
    private const val MOST = 30
    private const val MOST_WORDS = 12
    private const val LINES_PER_NOTE = 3
    private const val CHOICES = 4
    private const val TIMES_PER_ANSWER = 2
    private const val MOST_PER_ANSWER = 3
    private const val LONGEST_MEANING = 170
    private const val SHORT_TEXT = 40
    private const val GAP = "_____"

    /** A page or two of notes. There every line counts. */
    private const val BRIEF_TEXT = 2_500
    private const val SHORTEST_NOTE = 20

    /** With fewer questions than this, some ask only if a sentence is right. */
    private const val ENOUGH = 8
    private val SENTENCE_LENGTH = 40..230

    /** [first] is the first one after its heading, so "it" there is what the heading names. */
    private class Said(val text: String, val page: Int, val heading: String, val first: Boolean = false)

    /** Wrong choices are of the same kind as the answer, or they would give it away. */
    private enum class Kind { YEAR, NAME, WORD }

    private class Term(val text: String, val kind: Kind, val weight: Double)

    /** [article] is "a", "an", "the" or nothing, as it stands on the page. */
    private class Meaning(val word: QuickWord, val said: Said, val article: String)

    /** [subject] is the one that the student chose. It helps with wrong choices when the notes are short. */
    fun make(pages: List<SourcePage>, random: Random, subject: String = ""): QuickResult {
        // The model and the word list know English only.
        val text = pages.joinToString("\n") { it.text }
        val english = isEnglish(text)
        val grammar = if (english) Grammar.load() else null
        val spelling = if (english) Spelling.load() else null
        val bank = if (english) SubjectWords.of(text, subject) else null
        val times = WORD.findAll(text).groupingBy { it.value.lowercase() }.eachCount()
        val doubtful = mutableMapOf<String, Boolean>()
        // A sentence with a word that was probably read wrongly teaches the mistake, so it is left out.
        fun fine(words: String) = spelling == null || WORD.findAll(words).none { it.value.length >= 4 && it.value.drop(1).all(Char::isLowerCase) && times.getOrDefault(it.value.lowercase(), 0) < 4 && doubtful.getOrPut(it.value.lowercase()) { spelling.isDoubtful(it.value.lowercase()) } }
        val brief = text.length < BRIEF_TEXT
        val read = read(pages, grammar, if (brief) SHORTEST_NOTE else SENTENCE_LENGTH.first).filter { fine(it.text) }
        val tagged = if (grammar == null) emptyMap() else read.associateWith { grammar.read(it.text) }
        // "Advantages of a network" is a title, and nothing can be asked about it.
        val said = read.filter { one -> tagged[one]?.let { isWhole(it) && (':' in one.text || it.words.any(Word::isVerb)) } != false }
        val asking = Asking(said.mapNotNull(tagged::get), bank?.words.orEmpty())
        val terms = terms(said).let { if (grammar == null) it else onlyNouns(it, tagged.values) }
        val meanings = said.mapNotNull { meaning(it, tagged[it], brief) }.filter { fine(it.word.word.lowercase()) }.distinctBy { key(it.word.word) }
        fun wrong(term: Term, from: String, vowel: Boolean? = null): List<String> {
            val own = alike(term, terms, from, vowel, random)
            val other = if (term.kind == Kind.WORD) bank?.wrong(term.text, from, CHOICES - 1, random, vowel).orEmpty() else emptyList()
            // In a few lines everything belongs together, so an own word could be right too.
            return (if (brief && other.size == CHOICES - 1) other else own + other).distinctBy(::key).take(CHOICES - 1)
        }
        val defined = meanings.map { it.said }.toSet()

        val groups = if (english) Listed.groups(pages, ::fine) else emptyList()
        val forms = if (english) Listed.shortForms(pages, ::fine) else emptyList()
        val formulas = if (english) Listed.formulas(pages, ::fine) else emptyList()
        // What a list or a formula says is asked for already.
        val listed = (groups.map { it.quote } + forms.map { it.quote } + formulas.map { it.quote }).joinToString("\n") { it.lowercase() }
        val used = mutableMapOf<String, Int>()
        val clear = said.filter { it !in defined && isClear(it.text) && it.text.trimEnd('.').lowercase() !in listed }
        val asked = clear.associateWith { one -> tagged[one]?.let(asking::ask).orEmpty().mapNotNull { real(one, it, terms, asking, bank, random) } }.filterValues { it.isNotEmpty() }
        val gaps = clear.filter { it !in asked }.mapNotNull { gap(it, terms, tagged[it]) }.sortedByDescending { it.second.weight }
            .filter { (_, term) -> used.merge(key(term.text), 1, Int::plus)!! <= TIMES_PER_ANSWER }

        // The card and the quiz ask for different parts of the same sentence where they can.
        val answers = mutableMapOf<String, Int>()
        val real = asked.values.map { it.sortedBy { one -> answers[key(one.answer)] ?: 0 }.also { one -> answers.merge(key(one.first().answer), 1, Int::plus) } }
            .filter { answers.getValue(key(it.first().answer)) <= MOST_PER_ANSWER || it.first() === it.last() }
        val questions = (meanings.mapNotNull { which(it, meanings, ::wrong, random) } + Listed.questions(groups, bank, random) + Listed.questionsFor(forms, random) + Listed.formulaQuestions(formulas, random) + real.map { it.first().question } +
            gaps.mapNotNull { (from, term) -> missing(from, term, terms, ::wrong, random) }).let { all ->
            val asks = all.map { it.supportingQuote }.toSet()
            all + if (english && all.size < ENOUGH) rightOrWrong(clear.filter { it.text !in asks } + meanings.map { it.said }.filter { it.text !in asks && isClear(it.text) }, terms, tagged, bank, random).take(ENOUGH - all.size) else emptyList()
        }
        val cards = meanings.map { QuickCard(whatIs(it), it.word.meaning, it.word.page) } + (if (brief) answered(said, meanings) else emptyList()) + Listed.cards(groups) + Listed.cardsFor(forms) + Listed.formulaCards(formulas) +
            real.map { it.last() }.map { QuickCard(it.question.question, it.answer, it.question.sourcePage) } +
            gaps.map { (from, term) -> QuickCard(from.text.replaceFirst(term.text, GAP), term.text, from.page) }
        val names = TopicNames(subject)
        val notes = notes(said, terms, defined)
        val title = if (notes.isEmpty() && cards.isEmpty() && questions.isEmpty()) "" else names.of(pages, notes.map { it.heading })
        return QuickResult(
            named(notes, names, title),
            meanings.map { it.word }.take(MOST_WORDS),
            spread(cards) { it.page },
            spread(questions.filter { Material.isUsable(it, pages) }) { it.sourcePage },
            title,
        )
    }

    /** Puts words together again that a line break cut in two. The set keeps these pages, so that its quotes are found on them. */
    fun repair(pages: List<SourcePage>) = pages.map { it.copy(text = it.text.replace(CUT_WORD, "$1$2")) }

    // Reading

    private val CUT_WORD = Regex("""(\p{L}{2})-\n\s*(\p{Ll}{2})""")

    private val PAGE_NUMBER = Regex("""^\W*(page\s*)?\d{1,4}\W*$""", RegexOption.IGNORE_CASE)
    private val NUMBERED_QUESTION = Regex("""^(?:Q(?:uestion)?|Ans(?:wer)?)\.?\s*\d*\s*[.:)]\s*""")
    private val BULLET = Regex("""^\s*(?:[•●▪◦*–-]|\d{1,2}[.)])\s+""")
    private val NUMBERING = Regex("""^(?:\d+(?:\.\d+)*\.?|(?:chapter|unit|section)\s+\d+[.:]?)\s+""", RegexOption.IGNORE_CASE)
    private val COLON_LINE = Regex("""^\p{L}[\p{L}\p{N} '’-]{2,38}\s?[:–]\s+\S.{20,}""")
    private val FULL_STOP = Regex("""\p{L}[.!?](?:\s|$)""")
    private val ENDS = Regex("""[.!?:]["”’)]*$""")

    /** These parts of a chapter ask and do not explain. */
    private val EXERCISES = Regex("""\b(?:review questions?|critical thinking|exercises?|references|bibliography|further reading|learning (?:objectives|outcomes)|suggested|self[- ]check|questions)\b""", RegexOption.IGNORE_CASE)

    /** Not the end of a sentence, although a full stop and a capital letter follow. */
    private val SHORT_FORM = Regex("""(?:\b(?:Dr|Mr|Mrs|Ms|Prof|St|Fig|No|vs|etc|e\.g|i\.e|approx|ca|Inc|Ltd|Co|Jr|Sr)|\b\p{Lu})\.$""")

    private fun read(pages: List<SourcePage>, grammar: Grammar?, shortest: Int): List<Said> {
        fun plain(line: String) = line.lowercase().filter { it.isLetter() }
        // A line at the edge of many pages is a running header.
        val edges = pages.flatMap { page ->
            val lines = page.text.lines().filter { it.isNotBlank() && !PAGE_NUMBER.matches(it) }
            listOfNotNull(lines.firstOrNull(), lines.lastOrNull()).map(::plain).distinct()
        }.groupingBy { it }.eachCount().filter { it.value >= 3 && it.value * 2 > pages.size }.keys

        val all = mutableListOf<Said>()
        var heading = ""
        var first = false
        for (page in pages) {
            val lines = page.text.lines().map { it.trim() }.filter { !PAGE_NUMBER.matches(it) && (it.isEmpty() || plain(it) !in edges) }
            // A line as long as the others belongs to the text.
            val longest = if (lines.size > 6) lines.maxOf { it.length } * 9 / 10 else Int.MAX_VALUE
            // Notes with one fact on each line and hardly any full stops.
            val loose = lines.count { it.isNotEmpty() } > 4 * FULL_STOP.findAll(page.text).count()
            val part = StringBuilder()
            var joined = 0
            fun close() {
                // A longer text without a full stop is cut off by the end of the page. One line of notes is not.
                if (!EXERCISES.containsMatchIn(heading)) sentences(part.toString().let { if (loose) it.replaceFirstChar(Char::uppercase) else it }, whole = joined > 1 && !loose, shortest).forEach {
                    all += Said(it, page.pageNumber, heading, first)
                    first = false
                }
                part.clear()
                joined = 0
            }
            lines.forEachIndexed { i, raw ->
                val bullet = BULLET.containsMatchIn(raw)
                val line = raw.replace(BULLET, "")
                // A line of notes can go on in the next one.
                val goesOn = part.isNotEmpty() && !ENDS.containsMatchIn(part) && line.isNotEmpty() && !bullet && (line.first().isLowerCase() || part.substring(part.lastIndexOf(" ") + 1).lowercase() in NO_END)
                val fresh = part.isEmpty() || ENDS.containsMatchIn(part) || joined == 1 && COLON_LINE.matches(part) || loose && !goesOn
                if (line.isEmpty() || bullet || loose && !goesOn || fresh && COLON_LINE.matches(line)) close()
                // "Router connects networks" says something, so it is no heading.
                val tells = loose && grammar != null && !line.endsWith('?') && line.count { it == ' ' } >= 2 && grammar.read(line).words.any { it.isVerb && !it.lower.endsWith("ing") }
                if (!bullet && !tells && !(loose && goesOn) && fresh && line.length < (if (loose) SENTENCE_LENGTH.first else longest) && !COLON_LINE.matches(line) && isHeading(line, lines.getOrNull(i + 1))) {
                    close()
                    first = true
                    heading = line.replace(NUMBERING, "").replace(NUMBERED_QUESTION, "").let { if (it.none(Char::isLowerCase)) titleCase(it) else it }
                } else if (line.isNotEmpty()) {
                    // Notes often have one fact on each line and no full stops.
                    if (part.isNotEmpty() && !ENDS.containsMatchIn(part) && line.first().isUpperCase() && lines[i - 1].length < SENTENCE_LENGTH.first) close()
                    joined++
                    part.append(if (part.isEmpty()) "" else " ").append(line)
                }
            }
            close()
        }
        return all.distinctBy { it.text }
    }

    private fun titleCase(text: String) = text.lowercase().split(' ').mapIndexed { i, word -> if (i == 0 || word.length > 3) word.replaceFirstChar(Char::uppercase) else word }.joinToString(" ")

    private fun isHeading(line: String, next: String?): Boolean {
        val words = line.split(' ')
        return line.length in 3..80 && words.size <= 12 && (line.first().isUpperCase() || NUMBERING.containsMatchIn(line)) && line.last().let { it.isLetterOrDigit() || it == ')' || it == '?' } &&
            line.count { it.isLetter() } >= 3 && (next.isNullOrEmpty() || next.first().let { it.isUpperCase() || it.isDigit() || it in "•●▪◦*–-“(" })
    }

    private fun sentences(text: String, whole: Boolean, shortest: Int): List<String> {
        val parts = mutableListOf<String>()
        for (piece in text.replace(Regex("""\s+"""), " ").trim().split(Regex("""(?<=[.!?]|[.!?]["”’)]) (?=["“(]?[\p{Lu}\d])"""))) {
            if (parts.isNotEmpty() && SHORT_FORM.containsMatchIn(parts.last())) parts += parts.removeAt(parts.lastIndex) + " " + piece else parts += piece
        }
        return parts.map { it.trim() }.filter { it.length in shortest..SENTENCE_LENGTH.last && it.first().let { c -> c.isUpperCase() || c.isLowerCase() && ':' in it } && !it.endsWith('?') && !it.endsWith(':') && (!whole || ENDS.containsMatchIn(it)) && "__" !in it && "()" !in it && isBalanced(it) }
    }

    private fun isBalanced(text: String) = text.count { it == '(' } == text.count { it == ')' } && text.count { it == '“' } == text.count { it == '”' } && text.count { it == '"' } % 2 == 0

    // Which sentences make sense alone

    private val POINTS_BACK = words(
        "this that these those it its they their them he she his her we our you your such however therefore thus also instead but and or so then here there another both " +
            "nevertheless moreover furthermore consequently meanwhile similarly likewise otherwise finally still yet neither either once again each one others same " +
            "look consider remember describe explain list visit imagine think suppose notice recall compare discuss use write draw find see read what how why which who if because",
    )
    private val OPENS_WITH = listOf("in other words", "for example", "for instance", "in addition", "as a result", "in contrast", "in fact", "in this", "in these", "at this", "by this", "for this", "after this", "on the other", "in turn", "in that", "of these", "as mentioned", "as we", "in short", "the following", "the latter", "the former", "the other", "the two", "as such", "not all", "not only", "after all", "some of these", "many of these", "most of these", "in some of these", "in many of these", "by the end of", "to do this", "to do so")
    private val ABOUT_THE_BOOK = Regex("""\b(?:we|you|our|your|us|my|I|figure|fig|table|chapter|section|page|diagram|video|website|link|click|above|below|exercise|the following|copyright|https?|www)\b""", RegexOption.IGNORE_CASE)

    /** A worked example that has run together with its title. */
    private val WORKED = Regex("""^(?:Solution|Answer|Example|Hint)\b.{0,4} \p{Lu}""")

    private fun isClear(text: String): Boolean {
        val lower = text.lowercase()
        return text.first().isUpperCase() && !WORKED.containsMatchIn(text) && text.count(Char::isDigit) * 8 < text.length && WORD.find(lower)?.value !in POINTS_BACK && OPENS_WITH.none { lower.startsWith(it) } && !ABOUT_THE_BOOK.containsMatchIn(text) && text.count { it == ':' } < 2 && !POINTS_AWAY.containsMatchIn(text)
    }

    /** These speak about the sentence before, which a card does not show. */
    private val POINTS_AWAY = Regex("""\b(?:[Tt]his|[Tt]hese|[Tt]hose|aforementioned|in reality|[Oo]ther examples?|[Aa] variation of|similar process|same way)\b|^Inc\b""")

    // With the class of each word

    private val ENGLISH = words("the of and is are was were in to a that with for by from")

    private fun isEnglish(text: String): Boolean {
        val all = WORD.findAll(text.lowercase()).map { it.value }.toList()
        return all.isNotEmpty() && all.count { it in ENGLISH } * 9 >= all.size
    }

    /** "As shows, every cell": here the number of a figure is missing, so the sentence is not whole. */
    private fun isWhole(sentence: Tagged): Boolean {
        val words = sentence.words
        if (NO_NUMBER.containsMatchIn(sentence.text)) return false
        return ':' in sentence.text || words.withIndex().none { (i, it) -> it.tag == "VERB" && it.lower.endsWith('s') && (i == 0 || words[i - 1].text == "." || i == 1 && words[0].lower == "as") }
    }

    private val NO_NUMBER = Regex("""(?:\bas|^|[.,;:]) (?:illustrates|shows|depicts|lists|summarizes|compares|describes)\b""", RegexOption.IGNORE_CASE)

    private fun onlyNouns(terms: List<Term>, sentences: Collection<Tagged>): List<Term> {
        val seen = mutableMapOf<String, Int>()
        val noun = mutableMapOf<String, Int>()
        val describes = mutableMapOf<String, Int>()
        for (word in sentences.flatMap { it.words }) {
            seen.merge(word.lower, 1, Int::plus)
            if (word.isNoun) noun.merge(word.lower, 1, Int::plus) else if (word.tag == "ADJ") describes.merge(word.lower, 1, Int::plus)
        }
        return terms.filter { term ->
            val parts = term.text.lowercase().split(' ')
            term.kind == Kind.YEAR || !term.text.endsWith('-') && parts.size <= 3 && parts.last().let { (noun[it] ?: 0) * 5 >= (seen[it] ?: 0) * 3 } &&
                (term.kind == Kind.NAME || parts.dropLast(1).all { ((noun[it] ?: 0) + (describes[it] ?: 0)) * 5 >= (seen[it] ?: 0) * 3 })
        }
    }

    /** "Polysaccharides" may be right too where "monosaccharides" is the answer. */
    private fun isKin(a: String, b: String) = key(a).takeLast(7).let { it.length == 7 && it == key(b).takeLast(7) }

    private val TOO_WIDE = words("region regions product products portion portions substance substances compound compounds object objects")
    private val PEOPLE = listOf("farmer", "soldier", "merchant", "sailor", "miner", "tailor", "priest", "pilot")
    private val ANYONE = words("people humans persons men women children")

    private class Real(val question: QuizQuestion, val answer: String)

    private fun real(from: Said, asked: Asking.Asked, terms: List<Term>, asking: Asking, bank: SubjectWords?, random: Random): Real? {
        fun known(text: String) = terms.firstOrNull { key(it.text) == key(text) }
        val answer = if (known(asked.answer) == null && known(asked.short) != null) asked.short else asked.answer
        val wrong = if (asked.kind == Asking.Answer.YEAR) years(answer.toInt(), terms, from.text, random) else {
            val head = answer.substringBefore(" of ").substringAfterLast(' ')
            if (answer in TOO_WIDE) return null
            val known = known(answer) ?: known(head)
            val kind = if (answer.first().isUpperCase()) Kind.NAME else Kind.WORD
            // What the chapter hardly talks about is not worth a question.
            if (known == null && kind == Kind.WORD && ' ' !in answer && (head.length < 5 || head in COMMON)) return null
            val person = asked.kind == Asking.Answer.PERSON
            alike(Term(answer, kind, known?.weight ?: 2.0), terms.filter { asking.isPerson(it.text) == person && it.text.lowercase() !in ANYONE && !isKin(it.text, answer) }, from.text, null, random).let { found ->
                // A chapter names few groups of people, so the rest comes from outside. They are not on the page.
                if (kind == Kind.NAME) found else if (!person) (found + if (found.size < CHOICES - 1) bank?.wrong(answer, from.text, CHOICES - 1, random).orEmpty() else emptyList()).distinctBy(::key).take(CHOICES - 1) else found + PEOPLE.shuffled(random).map { if (isPlural(answer) || answer.substringAfterLast(' ') in ANYONE) it + "s" else it }.filter { key(it) !in from.text.lowercase() && !shareWord(it, answer) && it !in found }.take(CHOICES - 1 - found.size)
            }
        }
        return question(asked.text, answer, wrong, from, random)?.let { Real(it, answer) }
    }

    // Terms

    private val WORD = Regex("""\p{L}[\p{L}\p{N}]*(?:['’-][\p{L}\p{N}]+)*""")
    private val YEAR = Regex("""(?<![\d.,/-])(?:1\d{3}|20\d{2})(?![\d/%°-]|[.,]\d| \p{Ll}*(?:ers|res|ams|les|ts)\b)""")
    private val BEFORE_NOUN = words("the a an of by in from with for into between called and or its their as to")
    private val AFTER_NOUN = words("is are was were of in and or that which to can by on as from has have had for with at when may will into")
    private val NOUN_END = Regex("""(?:tion|sion|ment|ity|ism|isms|ness|ide|ose|ase|logy|graphy|ance|ence|ship|gen|sis|ics|cy|ture|ist|ists|tions|ments|ities|ides|cies|metry|nomy)$""")
    private val NOT_NOUN = Regex("""(?:ly|ing|ed|ful|ous|ive|ible|able|less|ish|est|al|ic|ary)$""")

    /** Words that are never worth asking for. */
    private val COMMON = words(
        "about above across after again against almost along already also although always among amount amounts another answer area areas around because become becomes been before began beginning being " +
            "below best better between both bring called came cannot case cases cause causes certain change changes close come common could course days different difference differences does done down during " +
            "each early either else enough even event events ever every everything example examples face fact facts factor factors feature features find first following form forms found from full function functions further general " +
            "give given gives going good great greater group groups half hand have having help helps here high higher however idea ideas important inside instead into issue issues itself just keep kind kinds know known large larger last late later " +
            "least less level levels life like likely line list little living long longer look lower made main major make makes making manner many material matter mean means member members method methods might moment more most much must name names near need needs never " +
            "next none nothing number numbers often once only open order other others over part particular parts people percent period perhaps person place places point points possible present problem problems process processes product products purpose quite range rate rather reason reasons " +
            "result results role same section sections see seen series several shape short should shown side similar simple since single size small smaller some something sometimes soon special start state step steps still such system systems take taken term terms than that their them then there these they " +
            "thing things this those though thousands three through time times today together topic toward towards turn type types under understanding unit units until upon usually value values various very version ways well were what when where whether which while whole whose will with within without word words work would year years your " +
            "consist consists ones right clear provide provides decide decides divide divides beside purpose propose compose increase decrease release choose action actions source sources body scientists researchers society addition variety majority presence existence importance use uses attention ability effort efforts century centuries decade decades months weeks end ends set sets way day week month man men woman women child children student students practice question questions information hundred million billion " +
            "january february march april may june july august september october november december monday tuesday wednesday thursday friday saturday sunday",
    )

    private fun terms(said: List<Said>): List<Term> {
        val count = mutableMapOf<String, Int>()
        val head = mutableMapOf<String, Int>()
        val afterArticle = mutableSetOf<String>()
        val pairs = mutableMapOf<String, Int>()
        val nounPairs = mutableSetOf<String>()
        val names = mutableMapOf<String, Int>()
        val lowercase = mutableSetOf<String>()
        val inHeadings = said.map { it.heading }.distinct().flatMap { WORD.findAll(it.lowercase()).map { w -> key(w.value) } }.toSet()
        for (one in said) {
            val found = WORD.findAll(one.text).toList()
            found.forEachIndexed { i, match ->
                val word = match.value.lowercase()
                val before = found.getOrNull(i - 1)?.value?.lowercase()
                val after = found.getOrNull(i + 1)
                val joined = after != null && one.text.substring(match.range.last + 1, after.range.first) == " "
                count.merge(word, 1, Int::plus)
                if (match.value.first().isLowerCase()) lowercase += word
                if (before in BEFORE_NOUN) afterArticle += word
                if ((before in BEFORE_NOUN || before != null && before !in COMMON && before.length > 3) && (!joined || after.value.lowercase() in AFTER_NOUN)) head.merge(word, 1, Int::plus)
                if (joined && match.value.first().isLowerCase() && after.value.first().isLowerCase() && isContent(word) && isContent(after.value) && !word.endsWith("ly")) {
                    pairs.merge("${match.value} ${after.value}", 1, Int::plus)
                    if (before in BEFORE_NOUN) nounPairs += "${match.value} ${after.value}"
                }
            }
            NAME.findAll(one.text).forEach { name ->
                val start = name.range.first
                // The first word of a sentence always has a capital letter.
                val opens = start == 0 || one.text.substring(0, start).trimEnd().let { it.isEmpty() || it.last() in "“\"(.:!?" }
                val text = name.value.removePrefix("The ")
                if (POSSESSIVE.containsMatchIn(text) || text.length < 3 || one.text.getOrNull(name.range.last + 2) == '&' || one.text.getOrNull(start - 2) == '&') return@forEach
                if (!opens || text.count(Char::isUpperCase) >= 2 && ' ' !in text) names.merge(text, 1, Int::plus)
            }
        }
        // In a few lines of notes the important words come only once.
        val short = said.size < SHORT_TEXT
        fun isNoun(word: String) = word in afterArticle && (head[word] ?: 0) * 3 >= (count[word] ?: 1) && !NOT_NOUN.containsMatchIn(word) || NOUN_END.containsMatchIn(word)
        fun bonus(word: String) = if (key(word) in inHeadings) 1.6 else 0.0

        val wordTerms = count.filter { (word, times) -> isContent(word) && word in lowercase && isNoun(word) && (times >= 2 || short && word.length >= 5 || NOUN_END.containsMatchIn(word) && word.length >= 8 || bonus(word) > 0) }
            .map { (word, times) -> Term(word, Kind.WORD, 1 + ln(times.toDouble()) + bonus(word) + if (word.length >= 8) 0.4 else 0.0) }
        val pairTerms = pairs.filter { (pair, times) -> times >= 2 && pair in nounPairs && isNoun(pair.substringAfter(' ')) }
            .map { (pair, times) -> Term(pair, Kind.WORD, 1.8 + ln(times.toDouble()) + bonus(pair.substringAfter(' '))) }
        val nameTerms = names.filter { (name, _) -> name.lowercase() !in COMMON && name.lowercase() !in lowercase && name.lowercase() !in POINTS_BACK }
            .map { (name, times) -> Term(name, Kind.NAME, 1.5 + ln(times.toDouble()) + if (' ' in name) 0.5 else 0.0) }
        val years = said.flatMap { YEAR.findAll(it.text).map { y -> y.value } }.distinct().map { Term(it, Kind.YEAR, 3.0) }
        return (pairTerms + nameTerms + wordTerms + years).sortedByDescending { it.weight }
    }

    private val POSSESSIVE = Regex("""['’]s?$""")
    private val NAME = Regex("""\p{Lu}[\p{L}\p{N}'’-]*(?: (?:of (?:the )?)?\p{Lu}[\p{L}\p{N}'’-]*){0,3}""")

    private fun isContent(word: String) = word.length >= 4 && word.lowercase() !in COMMON && word.lowercase() !in POINTS_BACK && word.lowercase() !in BEFORE_NOUN && word.lowercase() !in AFTER_NOUN

    // Gaps

    private fun gap(from: Said, terms: List<Term>, tagged: Tagged?): Pair<Said, Term>? {
        val text = from.text
        return terms.firstOrNull { term -> stands(term.text, text) && WORD.findAll(text).count { key(it.value) == key(term.text.substringAfterLast(' ')) } <= 1 && isWhole(term, text) && fits(term, tagged) && tellsEnough(text.replaceFirst(term.text, "")) }?.let { from to it }
    }

    /** "The _____ is in the building" fits with everything. */
    private fun tellsEnough(rest: String) = WORD.findAll(rest).count { isContent(it.value) || it.value.drop(1).any(Char::isUpperCase) } >= 2

    /** "1764" in "the 1764 act" and "British" in "uniquely British" are no names here. */
    private fun fits(term: Term, tagged: Tagged?): Boolean {
        val words = tagged?.words ?: return true
        val at = tagged.text.indexOf(term.text) + term.text.length
        val last = words.indexOfFirst { it.end == at }.takeIf { it >= 0 } ?: return true
        return if (term.kind == Kind.YEAR) words.getOrNull(last + 1)?.let { it.isNoun || it.tag == "ADJ" } != true else words[last].isNoun
    }

    private fun stands(term: String, text: String): Boolean {
        val at = text.indexOf(term)
        return at >= 0 && text.indexOf(term, at + 1) < 0 && !text.getOrElse(at - 1) { ' ' }.let { it.isLetterOrDigit() || it == '-' } && !text.getOrElse(at + term.length) { ' ' }.let { it.isLetterOrDigit() || it == '-' || it == '’' || it == '\'' }
    }

    /** "Triple" alone is no good gap in "Triple Entente", and neither is "sugars" in "simple sugars" when both belong together. */
    private fun isWhole(term: Term, text: String): Boolean {
        val at = text.indexOf(term.text)
        val next = Regex("""^ ([\p{L}'’-]+)""").find(text.substring(at + term.text.length))?.groupValues?.get(1)
        if (term.kind == Kind.YEAR) return true
        // "British" in "British colonists", or "carbon" in "carbon number".
        val describes = next != null && next.first().isLowerCase() && next.lowercase() !in AFTER_NOUN && next.lowercase() !in BEFORE_NOUN && next.lowercase() !in COMMON
        if (term.kind == Kind.WORD) return !describes || next!!.endsWith("ed") || next.endsWith("es")
        // "French" in "the French and Indian War".
        if (Regex("""^ and \p{Lu}""").containsMatchIn(text.substring(at + term.text.length))) return false
        if (next?.first()?.isLowerCase() == true && ADJECTIVE.containsMatchIn(term.text) && next.lowercase() !in AFTER_NOUN) return false
        return NAME.findAll(text).any { it.range.first <= at && it.range.last == at + term.text.length - 1 && it.value.removePrefix("The ").length == term.text.length }
    }

    private val ADJECTIVE = Regex("""(?:an|ish|ese|French|Dutch|Greek|Swiss|ic)$""")

    private fun vowelAfter(from: Said, term: Term): Boolean? = from.text.substringBefore(term.text).trimEnd().substringAfterLast(' ').lowercase().let { if (it == "a" || it == "an") it == "an" else null }

    /** "True or false?" needs no other words of the page. What is false gets a word from another topic, and the answer shows the right sentence. */
    private fun rightOrWrong(from: List<Said>, terms: List<Term>, tagged: Map<Said, Tagged>, bank: SubjectWords?, random: Random): List<QuizQuestion> = from.filter { it.text.length <= 170 }.shuffled(random).mapIndexedNotNull { i, one ->
        val term = if (i % 2 == 0) gap(one, terms.filter { it.kind != Kind.NAME }, tagged[one])?.second else null
        val other = when (term?.kind) {
            null, Kind.NAME -> null
            Kind.YEAR -> years(term.text.toInt(), emptyList(), one.text, random).firstOrNull()
            Kind.WORD -> bank?.wrong(term.text, one.text, 1, random, vowelAfter(one, term))?.firstOrNull()
        }
        val says = if (other == null) one.text else one.text.replaceFirst(term!!.text, other)
        QuizQuestion("", "", "True or false? $says", RIGHT_OR_WRONG, if (other == null) 0 else 1, one.text, one.page, one.text)
    }

    private fun missing(from: Said, term: Term, terms: List<Term>, wrong: (Term, String, Boolean?) -> List<String>, random: Random): QuizQuestion? {
        val others = when (term.kind) {
            Kind.YEAR -> years(term.text.toInt(), terms, from.text, random)
            else -> wrong(term, from.text, vowelAfter(from, term))
        }
        return question("Which word is missing? ${from.text.replaceFirst(term.text, GAP)}".replace("Which word", if (term.kind == Kind.YEAR) "Which year" else if (' ' in term.text) "Which words" else "Which word").replace("words is", "words are"), term.text, others, from, random)
    }

    /** Other years of the pages first. Too few of them are filled up with years close by. */
    private fun years(year: Int, terms: List<Term>, text: String, random: Random): List<String> {
        val own = terms.filter { it.kind == Kind.YEAR && it.text !in text && abs(it.text.toInt() - year) in 1..120 }.map { it.text }.shuffled(random).take(CHOICES - 1)
        val near = listOf(-11, -7, -4, 3, 6, 9).map { (year + it) }.filter { it <= 2026 }.map(Int::toString).filter { it !in own && it !in text }.shuffled(random)
        return (own + near).take(CHOICES - 1)
    }

    private fun alike(term: Term, terms: List<Term>, text: String, vowel: Boolean?, random: Random): List<String> {
        val lower = text.lowercase()
        val size = term.text.count { it == ' ' }
        return terms.asSequence()
            .filter { it.kind == term.kind && key(it.text) != key(term.text) && !shareWord(it.text, term.text) }
            .filter { it.text.split(' ').none { word -> key(word) in lower } }
            .filter { it.kind == Kind.NAME || isPlural(it.text) == isPlural(term.text) }
            .filter { vowel == null || (it.text.first().lowercaseChar() in "aeiou") == vowel }
            .toList().shuffled(random)
            .sortedBy { abs(it.text.count { c -> c == ' ' } - size) * 6 + abs(it.weight - term.weight) * 2 + abs(it.text.length - term.text.length) / 4.0 }
            .map { it.text }.distinctBy(::key).take(CHOICES - 1)
    }

    private fun shareWord(a: String, b: String) = a.split(' ').any { one -> b.split(' ').any { key(one) == key(it) || key(one).take(6) == key(it).take(6) } }

    // Meanings

    private const val NAMED = """([\p{L}\p{N}][\p{L}\p{N}'’-]*(?: [\p{L}\p{N}][\p{L}\p{N}'’-]*){0,3})"""
    private val IS_A = Regex("""^(?:The |An? )?$NAMED(?: \([^)]*\))? (?:is|are) ((?:an?|the|any|one|when|where|substances?|molecules?|compounds?|people|materials?) .+?)[.!]?$""")
    private val MEANS = Regex("""^(?:The |An? )?$NAMED(?: \([^)]*\))? (?:means|refers? to|(?:is|are) defined as|occurs? when|happens? when) (.+?)[.!]?$""")
    private val IS_CALLED = Regex("""^((?:An?|The|Any) .+?) (?:is|are) (?:called|known as|termed) (?:an? |the )?$NAMED[.!]?$""")
    private val COLON = Regex("""^$NAMED ?[:–] (.{20,}?)[.!]?$""")
    private val NO_NAME = words("reason result example examples purpose difference goal first second third most main number type types kind part use way answer problem key one two there here who what which that this it aim best only other rest following if when where while although because and but or not is are was were be been has have had can may will than also")

    /** Here a second statement begins, which is not part of the meaning. */
    private val MORE_FOLLOWS = Regex(""", (?:and|but|so) (?=.* (?:is|are|was|were|has|have|can|may|will|\p{L}{3,}ed) )|; | and (?:is|are|was|were|can|has|have) |, (?:whereas|while|although) """)

    /** "What is a router?" and "Router" name the same thing. */
    private val ASKED_FOR = Regex("""^(?:what (?:is|are|do you mean by|is meant by)|define|definition of|meaning of) |\?$""", RegexOption.IGNORE_CASE)
    private val POINTS_TO_HEADING = Regex("""^(?:It|They|This) (is|are|means|refers to) (?=\p{Ll})""")

    private val LY_NOUNS = words("supply family assembly monopoly oligopoly anomaly reply")

    private fun meaning(from: Said, tagged: Tagged?, brief: Boolean): Meaning? {
        val text = from.text
        val title = if (from.first) from.heading.replace(ASKED_FOR, "").trim() else ""
        val names = title.split(' ').size in 1..4 && title.isNotEmpty() && !title.endsWith('?')
        val colon = COLON.find(text)
        val (name, full) = when {
            colon != null -> colon.destructured.let { (a, b) -> a to b }
            // "Router. It is a device that connects networks."
            names && POINTS_TO_HEADING.containsMatchIn(text) -> title to text.replace(POINTS_TO_HEADING, "").trimEnd('.', '!')
            // "Router. A device that connects networks"
            names && tagged != null && NO_VERB_YET.containsMatchIn(text) && tagged.words.takeWhile { it.lower !in RELATES }.none { it.isVerb } -> title to text.trimEnd('.', '!')
            !isClear(text) -> return null
            else -> IS_CALLED.find(text)?.destructured?.let { (a, b) -> b to a }
                ?: MEANS.find(text)?.destructured?.let { (a, b) -> a to b.removePrefix("that ") }
                ?: IS_A.find(text)?.destructured?.let { (a, b) -> a to b }
                ?: return null
        }.let { (a, b) -> a.replace(ARTICLE, "") to b }
        val written = ARTICLE.find(title)?.value ?: ARTICLE.find(text)?.value?.takeIf { text.startsWith(it + name) }
        val parts = name.lowercase().split(' ')
        val meant = full.split(MORE_FOLLOWS).first()
        if (parts.any { it in NO_NAME || it in POINTS_BACK } || parts.last() in COMMON || parts.last() in BEFORE_NOUN || parts.last() in AFTER_NOUN || parts.any { it.endsWith("ly") && it !in LY_NOUNS } || Listed.isTitle(name) || name.length < 3 || name.last().isDigit()) return null
        if (meant.length !in (if (colon == null && !brief) 30 else 15)..LONGEST_MEANING || ABOUT_THE_BOOK.containsMatchIn(meant) || !isBalanced(meant)) return null
        if (Regex("""^(?:the|an?) (?:result|reason|same|similar|variation|another|most|best|first|only|part|example|key|main|good|great|very|important|major|common)\b""").containsMatchIn(meant)) return null
        return Meaning(QuickWord(name.replaceFirstChar(Char::uppercase), meant.replaceFirstChar(Char::uppercase), from.page), from, written?.trim()?.lowercase() ?: article(name, meant))
    }

    private val ARTICLE = Regex("""^(?:The|An?) """, RegexOption.IGNORE_CASE)
    private val NO_VERB_YET = Regex("""^An? .*\b(?:that|which|who|used|made|where|of)\b""")
    private val RELATES = words("that which who used made where whose called")

    /** What can be counted needs "a": "What is a router?", but "What is osmosis?" */
    private val COUNTED = Regex("""^(?:an?|the) (?:\p{L}+ ){0,2}(?:device|machine|tool|instrument|group|set|collection|person|place|program|system|organ|unit|number|line|shape|network|structure|building|company|business|area|piece|computer|animal|plant|word|document|graph|diagram|figure|triangle)\b""", RegexOption.IGNORE_CASE)
    private val NOT_COUNTED = Regex("""(?:tion|sis|ism|ity|ing|ance|ence|ment|ness|phy|gy|ics|ware|age|ure|cy)$""")
    private fun article(name: String, meant: String) = if (isPlural(name) || name.drop(1).any(Char::isUpperCase) || !COUNTED.containsMatchIn(meant) || NOT_COUNTED.containsMatchIn(name.lowercase())) "" else if (name.first().lowercaseChar() in "aeiou") "an" else "a"

    private fun whatIs(one: Meaning): String {
        val name = inside(one.word.word, one.said)
        return "What ${if (isPlural(one.word.word)) "are" else "is"} ${if (one.article.isEmpty() || isPlural(one.word.word) && one.article != "the") "" else one.article + " "}$name?"
    }

    /** A question that the notes ask themselves, with the lines that answer it. */
    private fun answered(said: List<Said>, meanings: List<Meaning>): List<QuickCard> {
        val defined = meanings.map { it.said }.toSet()
        return said.filter { it.heading.endsWith('?') && it.heading.length >= 12 }.groupBy { it.heading to it.page }.mapNotNull { (at, lines) ->
            if (lines.any { it in defined }) return@mapNotNull null
            val answer = lines.map { it.text }.runningReduce { all, next -> "$all $next" }.lastOrNull { it.length <= LONGEST_ANSWER } ?: return@mapNotNull null
            QuickCard(at.first, answer, at.second)
        }
    }
    private const val LONGEST_ANSWER = 260

    /** A name keeps its capital letter in the middle of a question. */
    private fun inside(word: String, from: Said): String =
        if (word.drop(1).any(Char::isUpperCase) || Regex("""[^.] ${Regex.escape(word)}\b""").containsMatchIn(from.text)) word else word.replaceFirstChar(Char::lowercase)

    private fun which(one: Meaning, all: List<Meaning>, wrong: (Term, String, Boolean?) -> List<String>, random: Random): QuizQuestion? {
        val word = one.word.word
        // "A group of connected computers" may stand for "computer network", but "a network of computers" gives it away.
        if (word.split(' ').let { if (it.size > 1) it.takeLast(1) else it }.any { it.length > 3 && key(it) in one.word.meaning.lowercase() }) return null
        val plural = isPlural(word)
        val others = all.map { it.word.word }.filter { it != word && isPlural(it) == plural && !shareWord(it, word) }.shuffled(random)
        val more = wrong(Term(word.lowercase(), Kind.WORD, 2.0), one.said.text, null).map { it.replaceFirstChar(Char::uppercase) }
        return question("Which term fits this meaning? ${one.word.meaning}.", word, (others + more).distinctBy(::key).take(CHOICES - 1), one.said, random)
    }

    private fun question(text: String, answer: String, wrong: List<String>, from: Said, random: Random): QuizQuestion? {
        if (wrong.size < CHOICES - 1) return null
        return QuizQuestion("", "", text, listOf(answer) + wrong, 0, from.text, from.page, from.text).shuffled(random)
    }

    // Notes

    private fun notes(said: List<Said>, terms: List<Term>, defined: Set<Said>): List<QuickNote> {
        val best = terms.take(40)
        return said.filter { it.text.length <= 190 && (isClear(it.text) || COLON.matches(it.text)) }.groupBy { it.heading to it.page }.mapNotNull { (at, all) ->
            val (heading, page) = at
            val lines = all.sortedByDescending { one -> best.filter { stands(it.text, one.text) }.sumOf { it.weight } + if (one in defined) 4.0 else 0.0 }.take(LINES_PER_NOTE).toSet()
            all.filter { it in lines }.map { it.text }.takeIf { it.isNotEmpty() }?.let { QuickNote(heading, it, page) }
        }
    }

    /** Lines without a useful heading are called what they are about. */
    private fun named(notes: List<QuickNote>, names: TopicNames, title: String): List<QuickNote> {
        val taken = notes.map { it.heading }.toMutableSet()
        return notes.map { note ->
            if (TopicNames.isName(note.heading)) note else note.copy(heading = (if (title in taken) names.ofLines(note.lines, taken) else null) ?: title).also { taken += it.heading }
        }
    }

    // Helpers

    private val RIGHT_OR_WRONG = Material.RIGHT_OR_WRONG
    private val NO_END = words("a an the of in to and or for with by from on at is are as that which more")
    private val ONE_WITH_S = words("diabetes species series lens")
    private fun words(text: String) = text.split(' ').toSet()
    private val MANY = words("mitochondria bacteria stomata fungi nuclei criteria phenomena vertebrae algae people children")
    private fun isPlural(word: String) = word.substringAfterLast(' ').lowercase() in MANY || word !in ONE_WITH_S && word.endsWith('s') && !word.endsWith("ss") && !word.endsWith("us") && !word.endsWith("is") && !word.endsWith("ics")

    /** The same for "cell" and "Cells". */
    private fun key(word: String): String = word.lowercase().let { if (it.length > 4 && it.endsWith("ies")) it.dropLast(3) else if (it.length > 3 && isPlural(it)) it.dropLast(1) else it }

    /** The best ones, taken in turn from every page, so that the end of the chapter counts as much as its start. */
    private fun <T> spread(all: List<T>, page: (T) -> Int): List<T> {
        val byPage = all.groupBy(page).toSortedMap().values.map { it.toMutableList() }
        val chosen = mutableListOf<T>()
        while (chosen.size < MOST && byPage.any { it.isNotEmpty() }) byPage.forEach { if (it.isNotEmpty() && chosen.size < MOST) chosen += it.removeAt(0) }
        return chosen.sortedBy(page)
    }
}
