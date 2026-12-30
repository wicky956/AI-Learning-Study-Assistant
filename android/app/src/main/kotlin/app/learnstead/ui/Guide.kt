package app.learnstead.ui

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.FREE_LECTURE_MINUTES
import app.learnstead.core.PRO_LECTURE_MINUTES
import app.learnstead.core.Use

// Everything that explains the app: the first steps on Today, tips at the moment they help, and the page in your profile.

/** The first session, in the order that works best for learning. */
enum class FirstStep(val title: String, val text: String, val button: String, val kind: Kind, @param:DrawableRes val art: Int = kind.art) {
    MATERIAL("Add your material", "Photos of pages, a file or your notes become a study set.", "Add material", Kind.STREAK, R.drawable.art_pdf),
    NOTES("Read the short notes", "One point at a time, with the important words marked.", "Read step by step", Kind.TUTOR, R.drawable.art_notes),
    CARDS("Practise with flashcards", "Turn each card and say how well you knew it.", "Open the flashcards", Kind.CARDS),
    QUIZ("Take a short quiz", "It shows what you know and what needs more work.", "Open the quiz", Kind.QUIZ),
    TUTOR("Ask the tutor", "Something is not clear? The tutor explains your own pages.", "Open the tutor", Kind.TUTOR, R.drawable.art_tutor),
}

/** What the guide remembers in the profile, next to the moments when the upgrade screen has opened. */
object Guide {
    const val NOTES_READ = "GUIDE_NOTES_READ"
    const val STEPS_CLOSED = "GUIDE_STEPS_CLOSED"
}

/** One short explanation each, shown once. */
enum class Tip(val text: String) {
    NEW_SET("Start with \"Learn step by step\". After that, the cards and the quiz help you remember it."),
    CARDS("Say the answer in your head before you turn the card. Then be honest: \"Didn't know it\" brings it back now, \"I knew it\" brings it back later."),
    QUIZ("Pick one answer. You see at once if it is right, and why. Wrong ones come back in your next quiz."),
    WRONG_ANSWER("Still not clear? \"Ask the tutor\" explains this question from your own page."),
    TUTOR("Ask in your own words. Under a reply you can ask for a simpler one, an example or a small test."),
    MISTAKES("The tutor knows which quiz questions you missed. It explains them, and then you try them again. A right answer takes a question off the list."),
    PATH("Start one topic at a time. The AI writes its lesson then, and your cards, quizzes and practice exams use it. You can add or remove topics below."),
    PATH_NEW("Some topics have no material yet? The AI can plan your whole course and write the lessons. The first topic is free."),
    PLAN("Your first day is done. Your plan shows what comes next, day by day, and how ready you are."),
    READINESS("Readiness combines your cards, quizzes and topics. It grows when you study a little every day."),
    SAVE("You have made progress. Sign in with Google to save it, and get everything back if you change your phone."),
    REWARDS("Each day with a finished plan makes your streak longer. Points open new colors, and every subject has its own badges."),
    EXAM("You have enough material for a practice exam. It has a timer and no hints, like the real one."),
    ;

    val key get() = "TIP_$name"
}

class Tips(private val seen: List<String>, val markSeen: (String) -> Unit) {
    fun isNew(tip: Tip) = tip.key !in seen
}

val LocalTips = staticCompositionLocalOf { Tips(Tip.entries.map { it.key }) {} }

/**
 * Pace explains one thing. The tip is gone after "Got it" and, unless it [stays], also after the page is left.
 * With an [action] it leads to the feature.
 */
@Composable
fun TipCard(tip: Tip, stays: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
    val tips by rememberUpdatedState(LocalTips.current)
    if (!tips.isNew(tip)) return
    val activity = LocalActivity.current
    if (!stays) {
        // Turning the phone also ends the page, but the student has not left it.
        DisposableEffect(tip) { onDispose { if (activity?.isChangingConfigurations != true) tips.markSeen(tip.key) } }
    }
    Row(Modifier.fillMaxWidth().rise(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Pace(Mood.CALM, 76.dp)
        Surface(shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), color = Kind.CARDS.wash) {
            Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp)) {
                Text(tip.text, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.align(Alignment.End)) {
                    TextButton({ tips.markSeen(tip.key) }) { Text("Got it") }
                    if (action != null) TextButton({ tips.markSeen(tip.key); onAction() }) { Text(action, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/** The tip for Today. There is one at a time, and only after the first steps. */
@Composable
fun TodayTip(state: StudyState, onPlan: () -> Unit, onRewards: () -> Unit, onExam: () -> Unit, onPath: () -> Unit, onSave: (() -> Unit)?) {
    val tips = LocalTips.current
    val dayDone = state.data.days.any { it.finished }
    when {
        dayDone && onSave != null && tips.isNew(Tip.SAVE) -> TipCard(Tip.SAVE, stays = true, "Save my progress", onSave)
        dayDone && tips.isNew(Tip.PLAN) -> TipCard(Tip.PLAN, stays = true, "See plan", onPlan)
        dayDone && tips.isNew(Tip.REWARDS) -> TipCard(Tip.REWARDS, stays = true, "See rewards", onRewards)
        dayDone && state.path.isEmpty() && state.pathsLeft > 0 && tips.isNew(Tip.PATH_NEW) -> TipCard(Tip.PATH_NEW, stays = true, "See how", onPath)
        state.canMakeExam && tips.isNew(Tip.EXAM) -> TipCard(Tip.EXAM, stays = true, "Practice exam", onExam)
    }
}

private class HelpTopic(val title: String, val text: String, val kind: Kind, @param:DrawableRes val art: Int = kind.art)

private val HelpTopics = listOf(
    "Study every day" to listOf(
        HelpTopic("Your road", "The Study page shows what to do today as round buttons, one after the other. Pace stands at the next one. You can press any of them, in any order.", Kind.CARDS, R.drawable.art_target),
        HelpTopic("Material", "Press + to add a PDF, Word or PowerPoint file, photos of pages or typed notes. You can also use old .doc files after saving them as .docx. You can photograph up to 20 pages one after the other. The app writes short notes, flashcards and questions from it. Every item names its page, so you can check it.", Kind.STREAK, R.drawable.art_pdf),
        HelpTopic("AI Study Path", "No material? The AI lists the topics of your course for your level and aim, and writes a lesson for each topic you start. A photo of your book's contents page makes the list follow your own course. Cards, quizzes, exams and the tutor then use it. The lessons are checked by AI, but they can still be wrong.", Kind.TUTOR, R.drawable.art_spark),
        HelpTopic("Step by step notes", "Open a set in Library and read one point at a time. Say each note in your own words before you go on.", Kind.TUTOR, R.drawable.art_notes),
        HelpTopic("Flashcards", "Say the answer first, then turn the card. Each card comes back shortly before you would forget it.", Kind.CARDS),
        HelpTopic("New, Learning, Familiar, Mastered", "Every card moves up through these four levels when you know it. Familiar means you will most likely remember it for a week, and Mastered for three weeks.", Kind.CARDS, R.drawable.art_bars),
        HelpTopic("Quizzes", "Up to 10 questions with an explanation for each. The ones you missed come back in the next quiz.", Kind.QUIZ),
        HelpTopic("Fill in the blank and Match", "Open a set in Library for two quick games. In one you put the missing word back into a line of your notes. In the other you find the pairs of questions and answers against the clock.", Kind.EXAM, R.drawable.art_match),
        HelpTopic("Solve a question", "Take a photo of one homework question or type it. You see one step at a time, so you can think first. At the end there is a similar question to try alone. The AI can be wrong, so check the steps.", Kind.EXAM, R.drawable.art_solve),
        HelpTopic("Record a lecture", "Press + and choose \"Record a lecture\". Your phone writes down the words, and they become a study set. Free recordings can have $FREE_LECTURE_MINUTES minutes, Pro ones $PRO_LECTURE_MINUTES. It needs Android 12 or newer and works best in English. Ask your teacher first.", Kind.QUIZ, R.drawable.art_lecture),
        HelpTopic("Podcast", "Open a set in Library and let two voices talk about it. The voices are the ones of your phone, so they can sound different on each phone.", Kind.STREAK, R.drawable.art_podcast),
        HelpTopic("Focus timer", "Study for 15 to 60 minutes without a break, then rest. You find it at the end of the Study page. It can play rain, waves or a deep hum while it is open.", Kind.TUTOR, R.drawable.art_timer),
        HelpTopic("Folders", "Open a set, press the three dots and choose \"Move to a folder\". Library then shows your folders, a search and three ways to sort.", Kind.QUIZ, R.drawable.art_folder),
        HelpTopic("Tutor", "Ask about anything in your own material. The tutor is an AI and can be wrong, so check the page it names.", Kind.TUTOR, R.drawable.art_tutor),
        HelpTopic("Fix your mistakes", "The tutor sees which quiz and practice exam questions you missed, sorted by topic. Let it explain them, then try them again. A right answer takes a question off the list.", Kind.TUTOR, R.drawable.art_target),
    ),
    "Get ready for the exam" to listOf(
        HelpTopic("Plan and readiness", "Your plan shows your days up to the exam. Readiness is made of remembered cards (50%), quizzes (30%) and covered topics (20%).", Kind.QUIZ, R.drawable.art_calendar),
        HelpTopic("Practice exam", "Up to 40 new questions with a timer and no hints. You can pause it. At the end you see your weak topics.", Kind.EXAM),
        HelpTopic("Written test", "Open a set in Library for five questions that you answer in your own words. The AI gives points and shows what was missing.", Kind.EXAM, R.drawable.art_written),
        HelpTopic("Grade my paper", "Take photos of a past paper or an essay you wrote. You find it at the end of the Study page. The AI can be wrong, so your teacher's grade is the one that counts.", Kind.QUIZ, R.drawable.art_grade),
        HelpTopic("Level, skill and aim", "New material fits these three. Your skill changes by itself with your answers. You can change all of them in your plan.", Kind.CARDS, R.drawable.art_medal),
    ),
    "See your progress" to listOf(
        HelpTopic("Rating and badges", "Each subject has a rating out of 5 from your last 10 results, and badges from Bronze to Diamond. You can share them as a picture without your name.", Kind.CARDS, R.drawable.art_exam),
        HelpTopic("Save your progress", "Sign in with Google in your profile. Learnstead then saves your subjects, sets and results each time you leave the app. On a new phone, sign in with the same account to get everything back.", Kind.QUIZ, R.drawable.art_cloud),
        HelpTopic("Sounds", "Short sounds go with buttons, cards and chat. Answers, finished steps and new badges have their own. Exam answers stay silent, so a sound never tells you if you were right. They use the media volume of your phone and stay off on silent. You can turn sounds and vibration off in your profile.", Kind.TUTOR, R.drawable.art_bell),
        HelpTopic("Streak and points", "Finish your plan every day to keep your streak. One rest day a week is fine. Points open new app colors.", Kind.STREAK),
    ),
    "Free and Pro" to listOf(
        HelpTopic(
            "What is included",
            "Free: ${Use.SETS.free} study sets and ${Use.REPLIES.free} tutor replies a month, ${Use.SOLVES.free} solved questions, ${Use.PAPERS.free} written tests or graded papers, one podcast, one short lecture, one practice exam, one subject and the first topic of an AI Study Path, with ads. " +
                "Pro: ${Use.SETS.pro} sets, ${Use.REPLIES.pro} replies and ${Use.EXAMS.pro} exams a month, ${Use.SOLVES.pro} solved questions, ${Use.PAPERS.pro} written tests or graded papers, ${Use.PODCASTS.pro} podcasts, lectures up to $PRO_LECTURE_MINUTES minutes, ${Use.TOPICS.pro} AI topics a month with a start test and extra lessons, more subjects, a personal plan and no ads.",
            Kind.CARDS, R.drawable.art_crown,
        ),
    ),
)

/** Everything about the app in one place, opened from the profile. */
@Composable
fun HelpScreen(onShowAgain: () -> Unit, onBack: () -> Unit) = SubPage("How Learnstead works", onBack) {
    PaceSays("Add material, learn it, test yourself, and come back tomorrow. That is all you need to know to start.")
    HelpTopics.forEach { (group, topics) ->
        PanelTitle(group)
        topics.forEach { topic -> Panel { PanelHead(topic.title, topic.text, topic.kind, topic.art) } }
    }
    SecondButton("Show the first steps and tips again", onClick = onShowAgain)
}
