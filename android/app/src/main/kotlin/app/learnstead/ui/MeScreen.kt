package app.learnstead.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.Drawing
import app.learnstead.core.Learner
import app.learnstead.core.TeachStyle
import app.learnstead.data.LessonStep
import kotlin.math.roundToInt

/** Where the student's own page leads. */
class MeLinks(
    val mistakes: () -> Unit,
    val badges: () -> Unit,
    val teaching: () -> Unit,
    val exam: () -> Unit,
    val focus: () -> Unit,
    val settings: () -> Unit,
    val help: () -> Unit,
    val pro: () -> Unit,
    /** Null when the student is signed in already, or cannot sign in. */
    val save: (() -> Unit)?,
)

private const val SHOWN = 4

/** How the student is doing, and everything that is not learning itself. */
@Composable
fun MeScreen(state: StudyState, links: MeLinks) = TabPage("Me", null, trailing = {
    TopPill(if (state.streak == 0) "No streak yet" else "${count(state.streak, "day")} in a row", "See your badges", links.badges, R.drawable.art_flame)
}) {
    ProgressBoard(state)
    val missed = state.mistakes.sumOf { it.questions.size }
    val style = state.profile.teachStyle
    WayList(
        listOfNotNull(
            Way(R.drawable.art_target, "My mistakes", if (missed == 0) "Nothing to fix" else "$missed to practise", missed > 0, onClick = links.mistakes),
            Way(R.drawable.art_medal, "Badges", "${state.record.badges.size} of ${app.learnstead.core.Tier.entries.size} in ${state.subject.name}", onClick = links.badges),
            Way(R.drawable.art_person, "How Pace teaches me", "${state.stageText}. ${style.label} style", onClick = links.teaching),
            Way(R.drawable.art_calendar, "I have an exam", state.subject.examDate?.let { "${it.pretty()}. See my daily plan" } ?: "Add the date, get a daily plan", onClick = links.exam),
            Way(R.drawable.art_timer, "Focus timer", "Study, then a break", onClick = links.focus),
            links.save?.let { Way(R.drawable.art_cloud, "Save my progress", "Sign in with Google", onClick = it) },
            Way(R.drawable.art_bell, "Settings", "Dark mode, reminder, sounds, my data", onClick = links.settings),
            Way(R.drawable.art_crown, if (state.isPro) "Learnstead Pro is active" else "Learnstead Pro", if (state.isPro) "Your plan" else "All topics, more of everything", onClick = links.pro),
            Way(R.drawable.art_lesson, "How Learnstead works", "Every feature in a few words", onClick = links.help),
        ),
    )
}

/** The subject at a glance: the level, and the last topics with their grades. */
@Composable
private fun ProgressBoard(state: StudyState) = Board(Modifier.fillMaxWidth().rise()) {
    val style = LocalLook.current.style
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            Chalk(state.subject.name, 27f, Modifier.weight(1f), wait = 60, lines = 1)
            Chalk("Level ${state.level} of $TOP_LEVEL", 22f, color = ChalkYellow, wait = 200)
        }
        val tested = state.sets.mapNotNull { set -> state.accuracy(set.set.id)?.let { set to it } }
        // The newest ones, with the strongest at the top.
        val shown = tested.takeLast(SHOWN).sortedByDescending { it.second }
        if (shown.isEmpty()) Chalk("Your grades come here after your first quiz.", 21f, color = ChalkWhite.copy(alpha = 0.85f), wait = 320)
        shown.forEachIndexed { i, (set, right) ->
            val percent = (right * 100).roundToInt()
            val name = topicName(state, set)
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$name: ${gradeOf(percent, style)}" }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Text(name, Modifier.width(112.dp), style = chalkStyle(20f), color = ChalkWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val part by grow(right.toFloat(), 250 + i * 120)
                Box(
                    Modifier.weight(1f).height(8.dp).drawBehind {
                        val round = CornerRadius(size.height / 2)
                        drawRoundRect(ChalkWhite.copy(alpha = 0.2f), cornerRadius = round)
                        if (part > 0) drawRoundRect(CHALKS[i % CHALKS.size], size = Size(maxOf(size.height, size.width * part), size.height), cornerRadius = round)
                    },
                )
                Text(gradeOf(percent, style), Modifier.widthIn(min = 22.dp), style = chalkStyle(22f, TextAlign.End), color = CHALKS[i % CHALKS.size])
            }
        }
        val topics = if (state.path.isEmpty()) count(state.sets.size, "study set") else "${state.topicsDone} of ${state.path.size} topics done"
        val weak = state.weakestSet?.let { ". Work on: ${topicName(state, it)}" }.orEmpty()
        Text("$topics$weak", style = chalkStyle(19f), color = ChalkWhite.copy(alpha = 0.85f))
    }
}

/** What a new lesson looks like, before the student picks a style. */
private val EXAMPLES = mapOf(
    TeachStyle.YOUNG to LessonStep(1, "Why do we save water?", "Imagine one bottle for the whole class. Everyone takes a sip, and soon it is empty.", null, Drawing.of("steps", "", emptyList(), listOf("one bottle", "everyone drinks", "it is empty"), emptyList()), emptyList()),
    TeachStyle.STUDENT to LessonStep(1, "Supply and demand", "When fewer goods are for sale, buyers compete for them, and the price goes up.", null, Drawing.of("graph", "", listOf("goods for sale", "price"), listOf("fall"), emptyList()), emptyList()),
    TeachStyle.ADULT to LessonStep(1, "Where the money goes", "Sales alone are not profit. Take off the costs first, then you see what is left.", null, Drawing.of("steps", "", emptyList(), listOf("sales", "minus costs", "profit"), emptyList()), emptyList()),
)

/** The class, the age style, the skill and the aim, with an example of how Pace then explains. */
@Composable
fun TeachScreen(state: StudyState, onStyle: (TeachStyle) -> Unit, onLearner: (Learner) -> Unit, onBack: () -> Unit) = SubPage("How Pace teaches me", onBack) {
    val style = state.profile.teachStyle
    val example = EXAMPLES.getValue(style)
    StepBoard(example, Modifier.height(230.dp))
    Say(example.say, Modifier.heightIn(max = 190.dp))
    GroupHead("Style", null)
    TeachStyle.entries.forEach { PickRow(null, it.label, hint = it.hint, chosen = it == style) { onStyle(it) } }
    Panel { LearnerForm(state.subject.learner, "It changes by itself when your answers show more or less skill.", onLearner) }
    Hint("This changes your next lessons, quizzes and answers. Lessons you already have stay as they are.")
}
