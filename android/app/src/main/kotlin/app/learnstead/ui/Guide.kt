package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import app.learnstead.R
import app.learnstead.core.FREE_LECTURE_MINUTES
import app.learnstead.core.FREE_SUBJECTS
import app.learnstead.core.PRO_LECTURE_MINUTES
import app.learnstead.core.Use

// The page that explains the app.

private class HelpTopic(val title: String, val text: String, val kind: Kind, @param:DrawableRes val art: Int = kind.art)

private val HelpTopics = listOf(
    "Your class" to listOf(
        HelpTopic("The board", "The first page always shows one thing to do next. Press Topics below it to open the list of all topics. A green tick means done, and the yellow one comes next.", Kind.TUTOR, R.drawable.art_target),
        HelpTopic("One topic", "Every topic has five parts on one page: Learn, Words, Cards, Quiz and Notes. You can open them in any order. Tap a drawing to see it drawn again, and \"Simpler\" for easier words.", Kind.TUTOR, R.drawable.art_lesson),
        HelpTopic("Topics and lessons", "The AI plans the topics for your class, or for your reason to learn. It writes a lesson when you start a topic, and a second check goes over every fact and drawing. It can still be wrong, so report anything that looks wrong.", Kind.TUTOR, R.drawable.art_spark),
        HelpTopic("Match my book", "With Pro, open Topics and press \"Change my topics\", or open Notes in a topic. A photo of your book's contents page makes the list follow your own course.", Kind.QUIZ, R.drawable.art_library),
        HelpTopic("How Pace teaches", "Your class decides what is taught, and your age group decides how. There are three styles: School, Student and Adult. You can change everything in the settings.", Kind.CARDS, R.drawable.art_person),
        HelpTopic("Cards", "Say the answer first, then turn the card. Forgot, Hard or Easy decides when it comes back. You can also swipe: right for Easy, left for Forgot.", Kind.CARDS),
        HelpTopic("Quizzes", "Up to 10 questions with an explanation for each. The ones you missed come back in the next quiz. \"See the board\" shows the drawing again, and \"Explain why\" lets Pace explain a wrong answer. That counts as one question to Pace.", Kind.QUIZ),
        HelpTopic("Grade and level", "A quiz ends with a grade: A from 85%, B from 70%, C from 55%, D from 40%. Adults see the percent. Each badge takes you one level up in the subject, up to level 5.", Kind.CARDS, R.drawable.art_medal),
        HelpTopic("Fill the blank and Match", "Two quick games under Quizzes. In one you put the missing word back into a line of your notes. In the other you find the pairs against the clock.", Kind.EXAM, R.drawable.art_match),
        HelpTopic("Listen", "In the Notes of a topic, two voices talk about it. The voices are the ones of your phone, so they can sound different on each phone.", Kind.STREAK, R.drawable.art_podcast),
    ),
    "Ask" to listOf(
        HelpTopic("Ask Pace", "Every topic has a line at the end where you can ask about what you see. The answers come from your class and your own pages. The tutor is an AI and can be wrong, so check the page it names.", Kind.TUTOR, R.drawable.art_tutor),
        HelpTopic("Fix your mistakes", "The tutor sees which quiz and practice exam questions you missed, sorted by topic. Let it explain them, then try them again. A right answer takes a question off the list.", Kind.TUTOR, R.drawable.art_target),
        HelpTopic("Solve photo", "Take a photo of one homework question or type it. You see one step at a time, so you can think first. At the end there is a similar question to try alone. The AI can be wrong, so check the steps.", Kind.EXAM, R.drawable.art_solve),
        HelpTopic("Check work", "Take photos of a past paper or an essay you wrote. The AI can be wrong, so your teacher's grade is the one that counts.", Kind.QUIZ, R.drawable.art_grade),
    ),
    "My notes" to listOf(
        HelpTopic("Your progress", "Each topic and each of your own sets has four bars: Learn, Words, Cards and Quiz. They show how much you have read, seen and answered, also when you stop in the middle. Tap a bar to go on right there. The bar at the top adds up all topics. Under the bars of your own sets you see how well you know the cards.", Kind.CARDS, R.drawable.art_target),
        HelpTopic("Your own pages", "Photos of up to 20 pages, a PDF, Word or PowerPoint file, or typed notes become a lesson with cards and a quiz. After a photo you see the text that was read, and you can correct it. Leave the topic name empty, and the app names the lesson after what your pages are about. Every item names its page, so you can check it. Save old .doc files as .docx first.", Kind.STREAK, R.drawable.art_pdf),
        HelpTopic("Quick practice, no limit", "Your phone turns your own pages into cards and a quiz, as often as you like and without the internet. It asks for meanings, lists, short forms, formulas and who, what and when from your page, or leaves out a word. With photos, read the text once before you start: words that look misread are marked. It works best with English pages. It is made without AI, so some questions can be too easy or a little off. An AI lesson asks better questions and explains more, and its number is limited.", Kind.CARDS, R.drawable.art_quiz),
        HelpTopic("Record a lecture", "Your phone writes down the words, and they become a lesson. Free recordings can have $FREE_LECTURE_MINUTES minutes, Pro ones $PRO_LECTURE_MINUTES. The first time, your phone downloads the language (about 105 MB for English, 208 MB for the others). After that it works without internet. It works best in English. Ask your teacher first.", Kind.QUIZ, R.drawable.art_lecture),
        HelpTopic("You can leave while it works", "Start a lesson, a quiz or a practice exam and use another app if you like. It goes on, and you find it ready when you come back. Long lectures pause after about three minutes and go on when you return.", Kind.TUTOR, R.drawable.art_rocket),
        HelpTopic("The bar under each set", "It shows how well you know the cards: green is mastered, blue is familiar, yellow is learning and gray is new. The percent counts the green and blue ones. It grows when you practise the cards.", Kind.CARDS, R.drawable.art_bars),
        HelpTopic("Folders", "Open a set, then Notes and \"Notes, cards and questions\". Press the three dots and choose \"Move to a folder\". My notes then shows your folders.", Kind.QUIZ, R.drawable.art_folder),
    ),
    "Get ready for an exam" to listOf(
        HelpTopic("Plan and readiness", "Add your exam date under Me. Your plan shows your days up to the exam. Readiness is made of remembered cards (50%), quizzes (30%) and covered topics (20%).", Kind.QUIZ, R.drawable.art_calendar),
        HelpTopic("Practice exam", "Up to 40 new questions with a timer and no hints. You can pause it. At the end you see your weak topics.", Kind.EXAM),
        HelpTopic("Written test", "Under Quizzes there are five questions that you answer in your own words. The AI gives points and shows what was missing.", Kind.EXAM, R.drawable.art_written),
        HelpTopic("Focus timer", "Study for 15 to 60 minutes without a break, then rest. You find it under Me. It can play rain, waves or a deep hum while it is open.", Kind.TUTOR, R.drawable.art_timer),
    ),
    "See your progress" to listOf(
        HelpTopic("Rating and badges", "Each subject has a rating out of 5 from your last 10 results, and badges from Bronze to Diamond. You can share them as a picture without your name.", Kind.CARDS, R.drawable.art_exam),
        HelpTopic("Save your progress", "Sign in with Google in the settings, which open with the gear at the top of Me. Learnstead then saves your subjects, sets and results each time you leave the app. On a new phone, sign in with the same account to get everything back.", Kind.QUIZ, R.drawable.art_cloud),
        HelpTopic("Light and dark", "Press the moon or the sun at the top of Class or My notes. In the settings you can also choose \"As phone\", so that Learnstead changes together with your phone.", Kind.TUTOR, R.drawable.art_moon),
        HelpTopic("Sounds", "Short sounds go with the board, buttons, cards and chat. Answers, finished steps and new badges have their own. Exam answers stay silent, so a sound never tells you if you were right. They use the media volume of your phone and stay off on silent. You can turn sounds and vibration off in the settings.", Kind.TUTOR, R.drawable.art_bell),
        HelpTopic("Streak and points", "Finish your plan every day to keep your streak. One rest day a week is fine. Points open new colors for your board.", Kind.STREAK),
    ),
    "Free and Pro" to listOf(
        HelpTopic(
            "What is included",
            "Free: quick practice from your own pages without a limit, ${Use.SETS.free} AI study sets and ${Use.REPLIES.free} tutor replies a month, ${Use.SOLVES.free} solved questions, ${Use.PAPERS.free} written tests or graded papers, one podcast, one short lecture, one practice exam and $FREE_SUBJECTS subjects that stay the same, each with a topic list and its first topic. " +
                "Nobody sees ads. Pro: ${Use.SETS.pro} AI sets, ${Use.REPLIES.pro} replies and ${Use.EXAMS.pro} exams a month, ${Use.SOLVES.pro} solved questions, ${Use.PAPERS.pro} written tests or graded papers, ${Use.PODCASTS.pro} podcasts, lectures up to $PRO_LECTURE_MINUTES minutes, ${Use.TOPICS.pro} AI topics a month with a start test and extra lessons, all ${SUBJECTS.size} subjects, topic lists from your own book and a personal plan.",
            Kind.CARDS, R.drawable.art_crown,
        ),
    ),
)

/** Everything about the app in one place, opened from the profile. */
@Composable
fun HelpScreen(onBack: () -> Unit) = SubPage("How Learnstead works", onBack) {
    PaceSays("Pick a topic and I teach it on the board. Then the words, the cards and a quiz make it stay.")
    HelpTopics.forEach { (group, topics) ->
        PanelTitle(group)
        topics.forEach { topic -> Panel { PanelHead(topic.title, topic.text, topic.kind, topic.art) } }
    }
}
