package app.learnstead.core

/**
 * Turns a sentence of the page into real questions: who or what does it, what is done, and when it was.
 *
 * It only moves the words of the sentence, so the answer is as true as the page. Every step gives up when it is not
 * sure how the sentence is built.
 */
internal class Asking(sentences: List<Tagged>, /** Words that are no names. */ known: Set<String> = emptySet()) {
    enum class Answer { PERSON, THING, YEAR }

    /** [short] is the answer without the words that only describe it: "violence" for "horrific violence". */
    class Asked(val text: String, val answer: String, val kind: Answer, val short: String = answer)

    private val written = sentences.flatMap { it.words }.map { it.text }.toSet() + known
    private val usedAsNoun = sentences.flatMap { it.words }.groupBy { it.lower }.filterValues { all -> all.count { it.isNoun } >= all.count { it.isVerb } }.keys
    private val capitals = sentences.flatMap { it.words }.filter { it.start > 0 && it.text[0].isUpperCase() }.map { it.text }.toSet()
    private val people = sentences.flatMap(::namesOfPeople).toSet()

    fun isPerson(answer: String): Boolean = answer.substringBefore(" of ").substringAfterLast(' ').let { it in people || it.first().isLowerCase() && isPersonWord(it.lowercase()) }

    fun ask(sentence: Tagged): List<Asked> {
        val clause = clause(sentence) ?: return emptyList()
        return listOfNotNull(whenWasIt(clause), doneBy(clause), objectOf(clause), subjectOf(clause))
    }

    // How the sentence is built

    /** "During the day, [plants] [make] sugar from water." with "during the day" as [lead]. */
    private class Clause(val lead: List<Word>, val subject: List<Word>, val adverbs: List<Word>, val verb: Word, val rest: List<Word>) {
        val head = subject.indexOfFirst { it.lower == "of" }.let { of -> if (of < 0) subject.last() else subject[of - 1] }
        val plural = head.lower in PLURALS || head.lower.endsWith('s') && !head.lower.endsWith("ss") && !head.lower.endsWith("us") && !head.lower.endsWith("is") && !head.lower.endsWith("ics") && head.lower !in SINGULARS
    }

    private fun clause(sentence: Tagged): Clause? {
        // What stands in brackets is not needed for a question.
        var depth = 0
        val words = corrected(sentence.words).filter { word ->
            if (word.text == "(") depth++
            val inside = depth > 0
            if (word.text == ")") depth--
            !inside
        }.dropLastWhile { it.text == "." || it.text == "!" }
        if ("- " in sentence.text || words.size < 4 || words.any { it.text in "\"“”?=/[]" }) return null

        var at = 0
        var lead = emptyList<Word>()
        if (words[0].tag == "ADP" && words[0].lower != "like" && words[0].lower != "unlike") {
            at = words.indexOfFirst { it.text == "," } + 1
            lead = words.take(maxOf(at - 1, 0))
            if (at == 0 || lead.size !in 2..7 || lead.any { it.isVerb || it.lower in VAGUE || it.tag == "SCONJ" }) return null
        }
        val from = at
        if (words.getOrNull(at)?.tag == "DET") at++
        while (at < words.size && (words[at].tag in NAMING || words[at].lower == "of" && at > from || words[at].tag == "DET" && words[at - 1].lower == "of" || words[at].text == "-")) at++
        val subject = words.subList(from, at)
        if (subject.isEmpty() || !subject.last().isNoun || subject.size > 7 || subject.any { it.lower in VAGUE }) return null
        val afterSubject = at
        while (at < words.size && words[at].tag == "ADV" && words[at].lower != "not" && words[at].lower != "never") at++
        val verb = words.getOrNull(at)?.takeIf { it.isVerb && it.lower.all(Char::isLetter) } ?: return null
        val rest = untilNextStatement(words.drop(at + 1))
        if (verb.tag == "VERB") {
            // "Buyer cooperatives combine": here "cooperatives" was taken for the verb.
            if (verb.lower.endsWith("ing") || verb.lower.endsWith('s') && verb.lower in usedAsNoun) return null
            // "Sugar made in the leaves travels": the first verb only describes the sugar.
            val next = rest.takeWhile { it.text != "," && it.tag != "SCONJ" && it.tag != "PRON" && it.tag != "CCONJ" }
            if (next.withIndex().any { (i, it) -> it.tag == "AUX" || it.tag == "VERB" && !it.lower.endsWith("ing") && next.getOrNull(i - 1)?.lower != "to" && (isPast(verb.lower) || !it.lower.endsWith("ed")) }) return null
        }
        return Clause(lead, subject, words.subList(afterSubject, at), verb, rest)
    }

    /** Mistakes of the model that schoolbooks bring out: "Carbohydrates" as a name, and "contain" as a noun. */
    private fun corrected(words: List<Word>) = words.mapIndexed { i, word ->
        when {
            i == 0 && word.tag != "PROPN" && word.lower in FIRST_NAMES && words.getOrNull(1)?.tag == "PROPN" -> Word(word.text, "PROPN", word.start, word.end)
            // Newton is a person, and the newton is a unit.
            i == 0 && word.lower in UNITS -> Word(word.text, "PROPN", word.start, word.end)
            i == 0 && word.tag == "INTJ" && word.lower.endsWith('s') && word.lower.length > 3 -> Word(word.text, "NOUN", word.start, word.end)
            i == 0 && word.tag == "PROPN" && (word.lower in written || word.lower.endsWith('s') && words.getOrNull(1)?.tag != "PROPN" && word.lower !in FIRST_NAMES) -> Word(word.text, "NOUN", word.start, word.end)
            // "Enslaved people", "the coated part": here the word only describes the next one.
            word.tag == "VERB" && words.getOrNull(i + 1)?.isNoun == true && (word.lower.endsWith("ed") && (i == 0 || words[i - 1].let { it.tag in setOf("DET", "ADJ", "ADP", "PRON") || it.text == "," }) || word.lower.endsWith("ing") && i > 0 && words[i - 1].tag == "DET") ->
                Word(word.text, "ADJ", word.start, word.end)
            i > 0 && word.lower in SURE_VERBS && word.tag != "VERB" && words[i - 1].let { it.isNoun || it.tag == "ADV" } -> Word(word.text, "VERB", word.start, word.end)
            else -> word
        }
    }

    /** Leaves out ", and the empire grew" but keeps ", and oxygen" at the end of a list. */
    private fun untilNextStatement(words: List<Word>): List<Word> {
        for ((i, word) in words.withIndex()) {
            if (word.text in ";:–—") return words.take(i)
            // "... water, and glucose in turn provides energy", also where the comma is missing.
            if (word.tag == "CCONJ" && words.drop(i + 1).takeWhile { it.text != "," }.let { next -> next.firstOrNull()?.let { it.isNoun || it.tag == "DET" || it.tag == "PRON" } == true && next.any { it.isVerb && !it.lower.endsWith("ing") && !it.lower.endsWith("ed") } }) return words.take(i)
            if (word.text != ",") continue
            val next = words.getOrNull(i + 1) ?: return words.take(i)
            val part = words.drop(i + 2).takeWhile { it.text != "," }
            val another = when (next.tag) {
                "CCONJ" -> next.lower != "and" && next.lower != "or" || part.any { it.isVerb || it.tag == "PRON" || it.lower in VAGUE }
                "NOUN", "PROPN", "ADJ", "NUM", "DET" -> next.lower == "which" || part.any { it.isVerb }
                else -> true
            }
            if (another) return words.take(i)
        }
        return words
    }

    // The questions

    private fun subjectOf(clause: Clause): Asked? {
        val answer = name(clause.subject) ?: return null
        val who = when {
            clause.head.tag == "PROPN" && clause.subject[0].tag != "DET" -> if (clause.head.text in people) "Who" else if (clause.head.lower in THINGS) "What" else return null
            clause.head.tag == "PROPN" -> if (DEMONYM.containsMatchIn(clause.head.text)) return null else "What"
            isPersonWord(clause.head.lower) -> "Who"
            else -> "What"
        }
        var rest = clause.rest.dropWhile { it.lower in LINKING }
        if (clause.plural) {
            // "Plants take in water and store it" would need a second verb changed too.
            rest.withIndex().firstOrNull { (i, it) -> it.tag == "CCONJ" && rest.getOrNull(i + 1)?.isVerb == true }?.let { rest = rest.take(it.index) }
            if (rest.any { it.lower in THEY }) return null
        }
        if (!saysEnough(rest) || shares(answer, rest + clause.lead)) return null
        if (clause.verb.lower in SAYING || clause.verb.tag == "AUX" && rest[0].lower.endsWith("ing")) return null
        val verb = if (clause.plural) singular(clause.verb) ?: return null else clause.verb.text
        val adverbs = clause.adverbs.filter { it.lower !in LINKING }.joinToString("") { it.text + " " }
        return Asked("$who $adverbs$verb ${text(rest)}${after(clause.lead)}?", answer, if (who == "Who") Answer.PERSON else Answer.THING, short(clause.subject))
    }

    private fun objectOf(clause: Clause): Asked? {
        // "Animals can store sugar" asks with "can", "animals store sugar" with "do".
        val modal = clause.verb.lower in ABLE && clause.rest.firstOrNull()?.tag == "VERB"
        val main = if (modal) clause.rest[0] else clause.verb
        if (main.tag != "VERB" || main.lower in LIGHT || clause.adverbs.any { it.lower !in LINKING }) return null
        val (help, verb) = if (modal) clause.verb.lower to main.lower else helped(clause) ?: return null
        val rest = if (modal) clause.rest.drop(1) else clause.rest
        var at = if (rest.firstOrNull()?.tag == "DET") 1 else 0
        val from = at
        while (at < rest.size && (rest[at].tag == "ADJ" || rest[at].isNoun)) at++
        val thing = rest.subList(from, at)
        if (thing.isEmpty() || !thing.last().isNoun || thing.size > 3 || thing.any { it.lower in VAGUE } || rest.take(from).any { it.lower in VAGUE }) return null
        val answer = name(thing) ?: return null
        if (thing.last().text in people || isPersonWord(thing.last().lower) || thing.last().tag == "PROPN" && thing.last().lower !in THINGS) return null
        val after = rest.drop(at)
        // With "of", "and" or a list the answer would be only a part of it.
        if (after.isNotEmpty() && (after[0].tag != "ADP" || after[0].lower in setOf("of", "like", "as")) || after.any { it.lower in THEY || it.lower == "it" } || after.size > 12) return null
        if (!ends(after) && after.isNotEmpty()) return null
        if (after.isEmpty() && clause.subject.size == 1 && clause.lead.isEmpty() && clause.subject[0].lower in PLAIN_SUBJECTS) return null
        if (shares(answer, clause.subject + after + clause.lead)) return null
        return Asked("What $help ${opening(clause.subject)} $verb${if (after.isEmpty()) "" else " " + text(after)}${after(clause.lead)}?", answer, Answer.THING, short(thing))
    }

    /** "The cells are destroyed by a virus." */
    private fun doneBy(clause: Clause): Asked? {
        if (clause.verb.lower !in setOf("is", "are", "was", "were") || clause.adverbs.isNotEmpty()) return null
        val by = clause.rest.indexOfFirst { it.lower == "by" }
        val verb = clause.rest.getOrNull(by - 1)?.takeIf { it.tag == "VERB" && !it.lower.endsWith("ing") } ?: return null
        if (clause.rest.take(by - 1).any { it.tag != "ADV" || it.lower == "not" || it.lower == "never" }) return null
        val actor = clause.rest.drop(by + 1)
        if (actor.isEmpty() || actor.size > 5 || !actor.last().isNoun || actor.drop(1).any { it.tag !in NAMING } || actor[0].tag != "DET" && actor[0].tag !in NAMING || actor.any { it.lower in VAGUE }) return null
        val answer = name(actor) ?: return null
        if (shares(answer, clause.subject + clause.lead)) return null
        val person = actor.last().text in people || isPersonWord(actor.last().lower)
        if (!person && actor.last().tag == "PROPN" && actor.last().lower !in THINGS) return null
        val adverbs = clause.rest.take(by - 1).filter { it.lower !in LINKING }.joinToString("") { it.text + " " }
        return Asked("${if (person) "Who" else "What"} ${clause.verb.lower} ${opening(clause.subject)} $adverbs${verb.text} by${after(clause.lead)}?", answer, if (person) Answer.PERSON else Answer.THING, short(actor))
    }

    private fun whenWasIt(clause: Clause): Asked? {
        val all = clause.lead + clause.rest
        val year = all.singleOrNull { it.tag == "NUM" && YEAR.matches(it.text) } ?: return null
        val at = all.indexOf(year)
        if (all.getOrNull(at - 1)?.lower != "in" || at + 1 != clause.lead.size && all.getOrNull(at + 1)?.let { it.isNoun || it.tag == "ADJ" || it.text == "-" } == true) return null
        if (all.any { it !== year && it.text.any(Char::isDigit) }) return null
        val inLead = at < clause.lead.size
        if (inLead && clause.lead.size != 2) return null
        // After the year there may be more about it, which the question does not need.
        val rest = if (inLead) clause.rest else (all.take(at - 1) + all.drop(at + 1).let { if (it.firstOrNull()?.tag == "ADP") it else emptyList() }).drop(clause.lead.size)
        if (rest.size > 18 || rest.any { it.lower == "they" }) return null
        val subject = opening(clause.subject)
        // "When did the war end?" does not say which war.
        if (clause.subject.count { it.tag != "DET" } < 2 && clause.head.tag != "PROPN" || !ends(rest) && rest.isNotEmpty()) return null
        val end = if (inLead) "" else after(clause.lead)
        if (clause.verb.lower == "was" || clause.verb.lower == "were") {
            // "When was the king the leader" is not clear, "When was the law passed" is.
            if (rest.none { it.tag == "VERB" }) return null
            return Asked("When ${clause.verb.lower} $subject ${text(rest)}$end?", year.text, Answer.YEAR)
        }
        val (_, verb) = helped(clause)?.takeIf { it.first == "did" } ?: return null
        return Asked("When did $subject $verb${if (rest.isEmpty()) "" else " " + text(rest)}$end?", year.text, Answer.YEAR)
    }

    // Words

    /** The verb as it stands after "does", "do" or "did". */
    private fun helped(clause: Clause): Pair<String, String>? {
        val verb = clause.verb.lower
        if (clause.verb.tag != "VERB") return null
        BASE_OF_PAST[verb]?.let { return "did" to it }
        if (isPast(verb)) return null
        if (clause.plural) return if (verb.endsWith('s') && !verb.endsWith("ss")) null else "do" to verb
        return if (!verb.endsWith('s') || verb.endsWith("ss")) null else "does" to when {
            verb.endsWith("ies") -> verb.dropLast(3) + "y"
            ES.containsMatchIn(verb) -> verb.dropLast(2)
            else -> verb.dropLast(1)
        }
    }

    private fun singular(verb: Word): String? = when (verb.lower) {
        "are" -> "is"
        "were" -> "was"
        "have" -> "has"
        "do" -> "does"
        else -> when {
            verb.tag == "AUX" -> verb.text.takeIf { it.lowercase() in MODALS }
            isPast(verb.lower) -> verb.text
            verb.lower.endsWith('s') && !verb.lower.endsWith("ss") -> null
            else -> third(verb.lower)
        }
    }

    private fun third(verb: String) = when {
        verb.endsWith('y') && verb.dropLast(1).lastOrNull()?.let { it !in "aeiou" } == true -> verb.dropLast(1) + "ies"
        Regex("(?:s|sh|ch|x|z|o)$").containsMatchIn(verb) -> verb + "es"
        else -> verb + "s"
    }

    private fun isPast(verb: String) = verb in BASE_OF_PAST || verb.endsWith("ed") && verb !in NOT_PAST

    /** The answer without "the". Null if it is not worth asking for. */
    private fun name(words: List<Word>): String? {
        val inner = if (words[0].tag == "DET") words.drop(1) else words
        if (inner.isEmpty() || inner.size > 5 || inner[0].tag == "NUM" || inner.any { it.tag == "DET" && it.lower != "the" } || words[0].tag == "DET" && words[0].lower !in ARTICLES) return null
        // "Compound B", or a list of measured values.
        if (inner.last().text.length == 1 || inner.any { word -> word.text.any(Char::isDigit) && word.tag == "NUM" }) return null
        return opening(inner)
    }

    private fun short(words: List<Word>): String {
        val from = words.indexOfFirst { it.isNoun }
        return if (words.take(from).all { it.tag == "ADJ" || it.tag == "DET" }) opening(words.drop(from)) else opening(words)
    }

    private fun opening(subject: List<Word>) = text(subject).let { if (subject[0].start > 0 || keepsCapital(subject)) it else it.replaceFirstChar(Char::lowercase) }

    private fun keepsCapital(words: List<Word>) = words[0].tag == "PROPN" || words[0].text in capitals && words[0].lower !in written || words[0].text.drop(1).any(Char::isUpperCase) || words[0].text.length == 1 && words[0].lower != "a"

    /** After a question like "What releases energy?" many answers would be right. */
    private fun saysEnough(rest: List<Word>) = rest.size in 3..18 && ends(rest) && (rest.size > 9 || rest.none { it.lower in LOOSE }) && rest.none { it.lower in UNCLEAR || it.text.any(Char::isDigit) && '.' in it.text } && rest.count { it.isNoun && it.lower !in EMPTY_NOUNS || it.tag == "NUM" } >= 2

    private fun ends(words: List<Word>) = words.lastOrNull()?.tag !in setOf("SCONJ", "DET", "ADP", "CCONJ", "PART", "AUX", "ADJ+PART") && words.lastOrNull()?.lower != "that"

    private fun shares(answer: String, words: List<Word>): Boolean {
        val parts = answer.lowercase().split(' ', '-').filter { it.length > 3 }.map { it.take(6) }
        return words.any { word -> word.lower.length > 3 && parts.any { word.lower.startsWith(it) || it == word.lower.take(6) } }
    }

    private fun after(lead: List<Word>) = if (lead.isEmpty()) "" else " " + text(lead).replaceFirstChar(Char::lowercase)

    /** The words with the spaces that they have on the page. */
    private fun text(words: List<Word>) = buildString {
        words.forEachIndexed { i, word ->
            if (i > 0 && (words[i - 1].end != word.start) && word.text !in ",.;:") append(' ')
            append(word.text)
        }
    }

    private fun namesOfPeople(sentence: Tagged): List<String> {
        val words = corrected(sentence.words)
        val found = mutableListOf<String>()
        var at = 0
        while (at < words.size) {
            if (words[at].tag != "PROPN") { at++; continue }
            val from = at
            while (at < words.size && words[at].tag == "PROPN") at++
            val name = words.subList(from, at)
            val before = words.getOrNull(from - 1)?.lower
            val titled = name.size > 1 && name[0].lower in TITLES || before in TITLES
            val born = words.getOrNull(at)?.lower == "was" && words.getOrNull(at + 1)?.lower == "born"
            if ((titled || born || name.size in 2..3 && name[0].lower in FIRST_NAMES) && before != "the" && name.last().lower !in THINGS) found += name.last().text
        }
        return found
    }

    private fun isPersonWord(word: String) = word !in NO_PERSONS && (word in PERSONS || word.removeSuffix("s") in PERSONS || PERSON_END.containsMatchIn(word))

    private companion object {
        fun words(text: String) = text.split(' ').toSet()

        val YEAR = Regex("""1\d{3}|20\d{2}""")
        val DEMONYM = Regex("""(?:ish|ese|French|Dutch|Swiss|ans?|Greeks?)$""")
        val NO_PERSONS = words("protist protists")
        val PERSON_END = Regex("""(?:ist|cian|tian|rian|holder|owner|keeper|maker)s?$""")
        val ES = Regex("""(?:sh|ch|ss|x|zz|[^aeiou]o|go)es$""")
        val NAMING = words("ADJ NOUN PROPN NUM")
        val ARTICLES = words("the a an")
        val ABLE = words("can could must will would")
        val MODALS = words("can could will would may might must should had did was is has does")
        val THEY = words("they them their themselves theirs")
        val UNCLEAR = words("they them he she him his her it i we you their this these those there here")
        val LOOSE = words("various different other several certain important similar")
        val SAYING = words("mean means meant say says said show shows showed suggest suggests suggested")
        val LINKING = words("also then thus therefore however still now later finally soon")
        val VAGUE = words("this that these those such some many most all few several each every any no both another other others same its his her their our your my certain various different more much less one two first second last next latter former following example examples result results reason reasons number numbers amount type types kind kinds part parts way ways thing things aspect aspects idea fact")
        val EMPTY_NOUNS = words("way ways part parts kind kinds type types number time times place result order example form role people")
        val PLAIN_SUBJECTS = words("people humans companies scientists")
        val UNITS = words("newton joule watt pascal volt ampere kelvin hertz ohm coulomb tesla")
        /** These need more than their object to mean something, or fit with many objects. */
        val LIGHT = words("allow allows allowed enable enables enabled cause causes caused help helps helped let lets force forces forced have has had take takes took make makes made play plays played give gives gave get gets got do does did include includes included become becomes became mean means meant show shows showed remain remains remained seem seems seemed appear appears appeared want wants wanted need needs needed involve involves involved represent represents represented know knows knew say says said see sees saw use uses used")
        val PLURALS = words("people children men women mice feet teeth bacteria mitochondria data phenomena criteria nuclei fungi algae stomata cattle police larvae vertebrae")
        val SINGULARS = words("gas lens news series species diabetes physics united states")
        val THINGS = words("act war wars treaty empire party river city constitution company rebellion revolution congress parliament line court bank ocean sea mountain mountains island church university union league nations organization agreement declaration movement army navy law laws plan system age century conference pact alliance republic kingdom program process cycle theory method corporation commission committee council states battle crisis depression")
        val TITLES = words("king queen president sir dr mr mrs ms professor emperor empress prince princess pope saint general captain colonel minister governor senator chancellor lord lady chemist physicist scientist biologist astronomer mathematician philosopher prophet chief poet leader engineer inventor economist botanist explorer writer author naturalist geologist")
        val FIRST_NAMES = words("george john james william robert thomas charles henry edward richard isaac albert marie louis charlotte mary elizabeth anne jane sarah emma alexander benjamin samuel joseph david daniel michael peter paul adam mark matthew martin simon stephen andrew francis frederick friedrich wilhelm karl carl max otto niels ernest ernst gregor johann johannes galileo leonardo christopher marco vasco ferdinand hernando napoleon julius augustus alfred antoine blaise rene pierre jean jacques michel victor nelson winston franklin theodore abraham ulysses woodrow harry dwight ronald joseph vladimir leon nikita mikhail mao rosa rosalind ada alan grace charles antonie matthias theodor barbara linus dmitri amedeo humphry jonas edwin edward muhammad mohammed ali ibn mahatma jawaharlal indira benazir liaquat allama fatima malala martin malcolm harriet frederick susan florence walt steve bill elon jeff warren milton jonas louis")
        val PERSONS = words("people person man men woman women child children colonist scientist chemist king queen president soldier settler farmer worker leader merchant slave citizen emperor student teacher doctor engineer explorer philosopher writer inventor researcher physicist biologist mathematician astronomer geographer historian economist manager employee employer customer consumer owner entrepreneur investor shareholder trader voter peasant noble nobleman priest monk pope general minister governor prisoner refugee immigrant migrant frontiersman frontiersmen parent patient nurse athlete human victim rebel protester politician lawyer judge official")
        /** They end like a past form and are none. */
        val NOT_PAST = words("need feed breed speed exceed proceed succeed bleed seed embed shed weed heed")
        val SURE_VERBS = words("employs relies allows enters removes expels brings interacts involves includes helps keeps surrounds protects controls consist consists contain contains exist exists occur occurs require requires produce produces absorb absorbs provide provides carry carries convert converts consists united grew ruled")
        val IRREGULAR = mapOf(
            "began" to "begin", "broke" to "break", "brought" to "bring", "built" to "build", "bought" to "buy", "caught" to "catch", "chose" to "choose", "came" to "come", "drew" to "draw", "drove" to "drive",
            "fell" to "fall", "fought" to "fight", "found" to "find", "fled" to "flee", "flew" to "fly", "froze" to "freeze", "went" to "go", "grew" to "grow", "held" to "hold", "kept" to "keep", "led" to "lead", "left" to "leave", "lost" to "lose",
            "met" to "meet", "paid" to "pay", "rose" to "rise", "ran" to "run", "sold" to "sell", "sent" to "send", "spoke" to "speak", "spent" to "spend", "stood" to "stand", "struck" to "strike", "swept" to "sweep", "taught" to "teach", "threw" to "throw",
            "thought" to "think", "understood" to "understand", "won" to "win", "wrote" to "write", "overthrew" to "overthrow", "withdrew" to "withdraw", "gave" to "give", "took" to "take", "made" to "make", "became" to "become", "saw" to "see", "sought" to "seek", "laid" to "lay",
        )
        val REGULAR = words("end start sign pass declare invade defeat found establish publish discover invent introduce launch create open join attack occupy capture sail arrive land die surrender conquer form adopt abolish annex ban issue increase decrease reduce produce develop describe propose demonstrate support reject accept control unite divide expand export import tax raise lower move carry release absorb transfer convert store protect destroy replace remove add combine separate measure observe explain prove test design improve allow prevent cause force require encourage promote organize elect appoint rule govern restrict limit protest boycott oppose resist demand request order offer refuse receive collect distribute supply trade settle cross explore map visit study examine identify name classify discuss present predict calculate estimate record report revise extend enter reach follow succeed trigger intensify regulate enforce repeal approve ratify amend grant deny guarantee secure defend besiege siege bomb liberate free enslave deport banish execute assassinate kill murder crown marry inherit restore reform transform modernize industrialize employ hire fire pioneer patent manufacture assemble market acquire merge purchase finance fund borrow lend invest earn close shift change double triple convince urge persuade warn inspire influence shape dominate challenge weaken strengthen maintain preserve")
        val BASE_OF_PAST: Map<String, String> = IRREGULAR + REGULAR.associateBy { verb ->
            when {
                verb.endsWith('e') -> verb + "d"
                verb.endsWith('y') && verb.dropLast(1).last() !in "aeiou" -> verb.dropLast(1) + "ied"
                verb in setOf("ban", "map") -> verb + verb.last() + "ed"
                else -> verb + "ed"
            }
        }
    }
}
