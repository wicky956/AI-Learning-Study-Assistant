package app.learnstead

import app.learnstead.core.Board
import app.learnstead.core.Drawing
import app.learnstead.core.Learner
import app.learnstead.core.QuizQuestion
import app.learnstead.core.SourcePage
import app.learnstead.data.Course
import app.learnstead.data.DraftCard
import app.learnstead.data.DraftNote
import app.learnstead.data.DraftWord
import app.learnstead.data.GradedAnswer
import app.learnstead.data.Grading
import app.learnstead.data.LessonRequest
import app.learnstead.data.Podcast
import app.learnstead.data.PodcastLine
import app.learnstead.data.ReportKind
import app.learnstead.data.Solution
import app.learnstead.data.SolutionStep
import app.learnstead.data.StartQuestion
import app.learnstead.data.StudyServices
import app.learnstead.data.StudySetContent
import app.learnstead.data.TopicDraft
import app.learnstead.data.TopicList
import app.learnstead.data.TutorMode
import app.learnstead.data.TutorQuestion
import app.learnstead.data.TutorReply
import app.learnstead.data.WrittenQuestion
import app.learnstead.data.WrittenTest
import kotlinx.coroutines.delay

/** Makes fill-in questions from the sentences of a page, so that testers can use every screen without the server. */
class PretendAi(private val delayMillis: Long = 1_000) : StudyServices {
    private class Gap(val page: Int, val sentence: String, val word: String) {
        val text = sentence.replaceFirst(word, "_____")
    }

    override suspend fun makeSet(title: String, pages: List<SourcePage>, learner: Learner): StudySetContent {
        delay(delayMillis)
        val gaps = gaps(pages)
        return StudySetContent(
            title,
            pages,
            notes = pages.mapNotNull { page ->
                val sentences = sentences(page.text).take(3)
                if (sentences.isEmpty()) null else DraftNote("Page ${page.pageNumber}", sentences, page.pageNumber)
            },
            cards = gaps.take(30).map { DraftCard("Fill in: ${it.text}", it.word, it.page) },
            questions = questions(gaps, 20),
            words = gaps.distinctBy { it.word.lowercase() }.take(6).map { DraftWord(it.word.replaceFirstChar(Char::uppercase), it.sentence.take(90), it.page) },
            boards = pages.mapIndexedNotNull { i, page -> board(i, page)?.let { page.pageNumber to it } }.toMap(),
        )
    }

    /** Shows a different shape on each page, with words of that page. */
    private fun board(at: Int, page: SourcePage): Board? {
        val sentences = sentences(page.text).ifEmpty { return null }
        val words = words(page.text).take(6)
        val title = page.text.lineSequence().first().take(28)
        val drawing = when {
            words.size < 6 -> null
            at % 4 == 0 -> Drawing.of("steps", title, emptyList(), words.take(4), emptyList())
            at % 4 == 1 -> Drawing.of("compare", title, words.take(2), words.subList(2, 4), words.subList(4, 6))
            at % 4 == 2 -> Drawing.of("cycle", title, emptyList(), words.take(4), emptyList())
            else -> Drawing.of("graph", title, words.take(2), listOf("peak"), words.subList(2, 3))
        }
        return Board(sentences.take(2).joinToString(" ").take(240), "Test words. In short: ${sentences.minBy { it.length }}", drawing)
    }

    override suspend fun makeExam(title: String, pages: List<SourcePage>, learner: Learner): List<QuizQuestion> {
        delay(delayMillis)
        return questions(gaps(pages).reversed(), 40)
    }

    override suspend fun askTutor(question: TutorQuestion): TutorReply {
        delay(delayMillis)
        val page = question.passages.first()
        val sentences = sentences(page.text).ifEmpty { listOf(page.text) }
        val text = when (question.mode) {
            TutorMode.GUIDE -> "Test reply. Page ${page.pageNumber} says: ${sentences.first()} What do you think that means for your question?"
            TutorMode.SIMPLER -> "Test reply. In short: ${sentences.minBy { it.length }}"
            TutorMode.EXAMPLE -> "Test reply. Look at this part of page ${page.pageNumber}: ${sentences.last()}"
            TutorMode.MISTAKES -> question.mistakes.first().let { missed ->
                "Test reply. You were asked: ${missed.question} " + (missed.chosen?.let { "You picked \"$it\". " } ?: "") +
                    "The right answer is \"${missed.rightAnswer}\". Page ${page.pageNumber} says: ${sentences.first()} Can you say it in your own words?"
            }
            TutorMode.QUIZ -> "Test reply. " + (gaps(listOf(page)).firstOrNull()?.let { "Which word is missing? ${it.text}" } ?: "What is this page about?")
        }
        return TutorReply(text, listOf(page.pageNumber))
    }

    override suspend fun makeTopics(course: Course, syllabus: String, check: Boolean): TopicList {
        delay(delayMillis)
        val own = syllabus.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val topics = when {
            own.isNotEmpty() -> own.map { TopicDraft(it.take(120), "Test topic for ${course.subject}.") }
            course.subject.equals("Biology", ignoreCase = true) -> PretendCourse.topics
            else -> TOPICS.map { TopicDraft(it, "Test topic for ${course.subject}.", it) }
        }
        val questions = if (topics == PretendCourse.topics) PretendCourse.questions else questionsFor(topics.map { it.title }, 5)
        return TopicList(topics, if (check) questions else emptyList())
    }

    private fun questionsFor(topics: List<String>, count: Int) = List(count) { i ->
        StartQuestion(i % topics.size, "Test question ${i + 1} about ${topics[i % topics.size]}", listOf("Right", "Wrong", "Not this", "Nor this"), 0, "This is a test.")
    }

    override suspend fun makeStartTest(course: Course, topics: List<String>): List<StartQuestion> {
        delay(delayMillis)
        return questionsFor(topics, 8)
    }

    override suspend fun makeLesson(course: Course, request: LessonRequest): StudySetContent {
        val name = request.topic.title
        PretendCourse.lesson(name)?.takeIf { request.mistakes.isEmpty() }?.let { delay(delayMillis); return it }
        val pages = List(if (request.mistakes.isEmpty()) 4 else 1) { i ->
            SourcePage(
                i + 1,
                "Part ${i + 1} of $name\nThis test lesson stands in for the real one about ${course.subject}. The server writes the actual explanation with worked examples. " +
                    "Every important statement becomes a flashcard or a question afterwards. Students read one section, repeat it aloud and then continue. " +
                    "Section ${i + 1} covers another aspect of the chosen subject.",
            )
        }
        return makeSet(name, pages, course.learner)
    }

    override suspend fun solve(subject: String, learner: Learner, question: String, photo: String?): Solution {
        delay(delayMillis)
        return Solution(
            question.ifBlank { "Solve 2x + 6 = 14 for x." },
            listOf(
                SolutionStep("Test answer: move the number", "This example stands in for the real AI. Take 6 away from both sides: 2x = 14 - 6, so 2x = 8."),
                SolutionStep("Divide by the number in front of x", "Divide both sides by 2: x = 8 / 2."),
                SolutionStep("Check it", "Put the result back in: 2 · 4 + 6 = 14. It fits."),
            ),
            "x = 4", "Solve 3x + 5 = 20 for x.", "x = 5",
        )
    }

    override suspend fun makeWrittenTest(title: String, pages: List<SourcePage>, learner: Learner): List<WrittenQuestion> {
        delay(delayMillis)
        return pages.flatMap { page -> sentences(page.text).take(1).map { page to it } }.take(5).mapIndexed { i, (page, sentence) ->
            WrittenQuestion("Explain in your own words: $sentence", if (i % 2 == 0) 4 else 2, page.pageNumber, sentence)
        }
    }

    override suspend fun gradeTest(subject: String, learner: Learner, test: WrittenTest, pages: List<SourcePage>): Grading {
        delay(delayMillis)
        return Grading(
            test.questions.zip(test.answers) { q, answer ->
                // More words give more points here. The real AI looks at the ideas.
                val points = (answer.split(' ').count { it.isNotBlank() } / 4).coerceIn(if (answer.isBlank()) 0 else 1, q.maxPoints)
                GradedAnswer(q.question, answer, points, q.maxPoints, if (points == q.maxPoints) "All important ideas are there." else "Good start. Say more about how and why.", q.supportingQuote)
            },
            "You use the right terms.", "Read the page again and explain each step.",
        )
    }

    override suspend fun gradePaper(subject: String, learner: Learner, task: String, text: String, photos: List<String>): Grading {
        delay(delayMillis)
        return Grading(
            listOf(
                GradedAnswer("1. What does the cell need for respiration?", "Glucose and oxygen", 4, 4, "Test grading. Both parts are right.", "The cell needs glucose and oxygen."),
                GradedAnswer("2. Where does glycolysis happen?", "In the mitochondria", 1, 4, "Respiration goes on there, but glycolysis comes before it, outside the mitochondria.", "Glycolysis takes place in the cytosol."),
                GradedAnswer("3. Why is oxygen important?", "It takes the electrons at the end", 3, 4, "Right idea. Also name what is formed.", "Oxygen takes up the electrons at the end of the chain and forms water."),
            ),
            "You know what respiration needs.", "Practise where each step happens.",
        )
    }

    override suspend fun makePodcast(title: String, pages: List<SourcePage>, learner: Learner): Podcast {
        delay(delayMillis)
        val facts = pages.flatMap { sentences(it.text).take(2) }.take(8)
        return Podcast(
            listOf(PodcastLine(0, "Welcome. Today we talk about $title."), PodcastLine(1, "Good. What should I remember at the end?")) +
                facts.flatMap { listOf(PodcastLine(0, it), PodcastLine(1, "So that is one of the important points.")) } + PodcastLine(0, "Now say the three most important points aloud. Well done."),
        )
    }

    override suspend fun addBonusReplies() = Unit
    override suspend fun report(kind: ReportKind, text: String, sourcePage: Int?) = Unit

    private fun sentences(text: String): List<String> =
        text.split(Regex("""(?<=[.!?])\s+|\n+""")).map { it.trim() }.filter { it.split(' ').size >= 5 }

    /** Long words come first, because they are mostly the terms of the subject. */
    private fun gaps(pages: List<SourcePage>): List<Gap> {
        val perSentence = pages.flatMap { page ->
            sentences(page.text).map { sentence ->
                words(sentence).sortedByDescending { it.length }.take(3).map { Gap(page.pageNumber, sentence, it) }
            }
        }
        return (0 until 3).flatMap { i -> perSentence.mapNotNull { it.getOrNull(i) } }
    }

    private fun words(text: String) = Regex("""\p{L}{5,}""").findAll(text).map { it.value }.distinctBy { it.lowercase() }.toList()

    private fun questions(gaps: List<Gap>, most: Int): List<QuizQuestion> {
        val allWords = gaps.map { it.word }.distinctBy { it.lowercase() }
        return gaps.take(most).mapIndexedNotNull { i, gap ->
            val others = List(allWords.size) { allWords[(it + i * 3) % allWords.size] }.filterNot { it.equals(gap.word, ignoreCase = true) }.take(3)
            if (others.size < 3) return@mapIndexedNotNull null
            val correct = i % 4
            QuizQuestion(
                id = "",
                setId = "",
                question = "Which word is missing? ${gap.text}",
                choices = others.toMutableList().apply { add(correct, gap.word) },
                correctIndex = correct,
                explanation = "The page says: ${gap.sentence}",
                sourcePage = gap.page,
                supportingQuote = gap.sentence,
            )
        }
    }

    private companion object {
        val TOPICS = listOf("Basics", "Key terms", "How it works", "Causes", "Problems", "Examples", "Methods", "History", "People", "Numbers", "Future", "Review")
    }
}
