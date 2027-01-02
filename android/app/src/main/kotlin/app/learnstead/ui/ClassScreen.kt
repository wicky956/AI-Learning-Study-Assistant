package app.learnstead.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.CardLevel
import app.learnstead.core.TopicNames
import app.learnstead.core.Use
import app.learnstead.data.FullSet
import app.learnstead.data.PathTopic
import app.learnstead.data.SetProgress
import app.learnstead.data.percentOf
import app.learnstead.focus.Focus
import app.learnstead.focus.Phase
import app.learnstead.sound.Sound
import kotlinx.coroutines.delay

private const val COLUMNS = 3
private const val TILES = 12

/** Where the class leads. */
class ClassLinks(
    val subjects: () -> Unit,
    val badges: () -> Unit,
    val open: (FullSet) -> Unit,
    val part: (FullSet, TopicTab) -> Unit,
    val start: (PathTopic) -> Unit,
    /** Goes to the lesson that is being written. */
    val making: () -> Unit,
    /** The list of all topics, where it can be changed. */
    val topics: () -> Unit,
    val makeTopics: () -> Unit,
    val tryAgain: () -> Unit,
    val ownPages: () -> Unit,
    val sample: () -> Unit,
    val upgrade: () -> Unit,
    val check: () -> Unit,
    val skipCheck: () -> Unit,
    val cards: () -> Unit,
    val quizzes: () -> Unit,
    val words: () -> Unit,
    val tutor: () -> Unit,
    val books: () -> Unit,
    val exam: () -> Unit,
    val plan: () -> Unit,
    val focus: () -> Unit,
    val lecture: () -> Unit,
)

/** What is written on the board of the class: one thing to do next. */
data class OnBoard(
    val title: String,
    val line: String,
    /** Null while the student can only wait. */
    val button: String? = null,
    val second: String? = null,
    val mood: Mood = Mood.CALM,
    val go: () -> Unit = {},
    val other: () -> Unit = {},
)

/** Decides what comes next. There is always exactly one main button. */
fun onBoard(state: StudyState, path: PathState, links: ClassLinks): OnBoard {
    val name = state.subject.name
    val next = state.nextTopic
    val left = state.daysLeft
    return when {
        path.work == PathWork.TOPICS -> OnBoard("Planning your class", "Topics for $name, ${state.stageText.replaceFirstChar(Char::lowercase)}", mood = Mood.THINK)
        path.work != null -> OnBoard("Writing your lesson", "Every fact is checked a second time", "Look", mood = Mood.THINK, go = links.making)
        path.ready != null -> OnBoard("Your lesson is ready", state.sets.firstOrNull { it.set.id == path.ready.setId }?.set?.title ?: name, "Open it", mood = Mood.WOW, go = links.making)
        path.test.isNotEmpty() && !path.testFinished -> OnBoard("Where do we begin?", "${count(path.test.size, "question")} find your place", "Start", "Skip", go = links.check, other = links.skipCheck)
        path.needsPro && state.path.isEmpty() && !state.isPro -> OnBoard("Your free topic lists are used", "Pro plans every subject. Your own pages work too.", "Open with Pro", "My own pages", go = links.upgrade, other = links.ownPages)
        path.error != null && state.path.isEmpty() -> OnBoard("That didn't work", path.error.text, "Try again", if (state.sets.isEmpty()) "See a sample" else null, Mood.SORRY, links.tryAgain, links.sample)
        left != null && left <= 0 -> OnBoard(if (left == 0L) "Good luck today!" else "How did the exam go?", "Save your result and the next date", "Open my plan", mood = Mood.CHEER, go = links.plan)
        state.begun != null -> OnBoard(topicName(state, state.begun), wayText(state.progress[state.begun.set.id]), goText(state.progress[state.begun.set.id]), go = { links.open(state.begun) })
        next != null && state.canStartTopic -> OnBoard(
            if (state.topicsDone == 0 && state.sets.isEmpty() && next.known != false) "Your board is empty." else "Next: ${topicTitle(next)}",
            when {
                next.known == false -> "The questions showed a gap here"
                state.topicsDone == 0 && state.sets.isEmpty() -> "First: ${topicTitle(next)}"
                else -> "Learn, words, cards, quiz"
            },
            "Start", go = { links.start(next) },
            mood = if (state.topicsDone > 0) Mood.HAPPY else Mood.CALM,
        )
        next != null && state.isPro -> OnBoard("Next: ${topicTitle(next)}", "${Use.TOPICS.pro} topics started. More on the 1st.", "Practise", "My own pages", mood = Mood.HAPPY, go = links.quizzes, other = links.ownPages)
        next != null -> OnBoard("Next: ${topicTitle(next)}", if (state.freeTopicUsed) "Pro opens all topics" else "Your free sets are used", "Open with Pro", "My own pages", go = links.upgrade, other = links.ownPages)
        state.path.isNotEmpty() -> OnBoard("All topics done!", "Now test the whole subject", "Practice exam", mood = Mood.PROUD, go = links.exam)
        // From here on there is no topic list.
        state.ownSets.any { !it.set.covered } -> state.ownSets.last { !it.set.covered }.let { set -> OnBoard(set.set.title, state.progress[set.set.id].let { if (it?.begun == true) wayText(it) else "From your own pages" }, goText(state.progress[set.set.id]), if (state.pathsLeft > 0) "Make my topics" else null, go = { links.open(set) }, other = links.makeTopics) }
        state.pathsLeft > 0 -> OnBoard("Your board is empty.", "I plan the topics, you pick one", "Make my topics", if (state.sets.isEmpty()) "See a sample" else null, go = links.makeTopics, other = links.sample)
        else -> OnBoard("Your board is empty.", "Your own pages become a lesson", "Add my pages", if (state.sets.isEmpty()) "See a sample" else null, go = links.ownPages, other = links.sample)
    }
}

/** The part that comes next, and how far it is. */
private fun wayText(progress: SetProgress?): String {
    val (tab, count) = progress?.takeIf { it.begun }?.next() ?: return if (progress?.begun == true) "Take the quiz once more" else "Learn, words, cards, quiz"
    return "${if (tab == TopicTab.LEARN) "Lesson" else tab.label}: ${count.done} of ${count.all}"
}
private fun goText(progress: SetProgress?) = if (progress?.begun == true) "Go on" else "Start"

fun topicTitle(topic: PathTopic) = TopicNames.button(topic.short, topic.title)
fun topicName(state: StudyState, full: FullSet) = state.path.firstOrNull { it.setId == full.set.id }?.let(::topicTitle) ?: full.set.title

/** The first page: a board with the next thing to do, all topics, and the ways to practise. */
@Composable
fun ClassScreen(state: StudyState, path: PathState, links: ClassLinks, focus: Focus, millisLeft: () -> Long, recording: Boolean) =
    TabPage(state.subject.name, state.stageText, links.subjects, { TopPill("Level ${state.level}", "Rating and badges", links.badges) }) {
        val planning = path.work == PathWork.TOPICS
        // Otherwise the back button closes the app in the middle of it.
        BackHandler(planning) { }
        if (planning) {
            val topics = onBoard(state, path, links)
            WaitHead(topics.title, topics.line)
            MakingScene(Making.TOPICS, "The topics fit your level and your aim.", "You can add and remove topics afterwards.", "Each lesson is written when you start it.")
        } else ClassBoard(onBoard(state, path, links), busy = path.work != null)
        if (recording || focus.phase != Phase.READY) Running(focus, millisLeft, recording, links)
        // The scene shows already that the first topics are on their way.
        if (!planning || state.path.isNotEmpty()) TopicTiles(state, path, links)
        NowCard(state, path, links)
        val today = todayText(state)
        GroupHead("Practise", today, if (state.sets.isEmpty()) null else links.plan)
        Row(Modifier.fillMaxWidth().rise(), Arrangement.spacedBy(8.dp)) {
            val any = state.sets.isNotEmpty()
            PracticeTile(R.drawable.art_cards, "Cards", any, state.dueCards.size, links.cards)
            PracticeTile(R.drawable.art_quiz, "Quizzes", any, 0, links.quizzes)
            PracticeTile(R.drawable.art_language, "Words", any, 0, links.words)
            PracticeTile(R.drawable.art_tutor, "Tutor", true, 0, links.tutor)
            PracticeTile(R.drawable.art_library, "Books", true, 0, links.books)
        }
    }

/** What today's plan still asks for, in a few words. */
private fun todayText(state: StudyState): String {
    if (state.sets.isEmpty()) return "Opens with your first topic"
    val day = state.day
    if (day?.finished == true) return "Today is done"
    val due = state.dueCards.size
    val quiz = day?.quizNeeded == true && day.quizzesFinished == 0
    return when {
        due > 0 && quiz -> "Today: ${count(due, "card")} and a quiz"
        due > 0 -> "Today: ${count(due, "card")}"
        quiz -> "Today: a quiz"
        else -> "From topics you opened"
    }
}

/** The topic that is open now. Before the first one is open, the one that comes next. */
@Composable
private fun NowCard(state: StudyState, path: PathState, links: ClassLinks) {
    val next = state.nextTopic?.takeIf { state.begun == null && state.canStartTopic && path.work == null }
    if (next != null) return TopicCard(topicTitle(next), null) { links.start(next) }
    val set = state.begun ?: state.path.mapNotNull { topic -> state.sets.firstOrNull { it.set.id == topic.setId } }.lastOrNull()
        ?: state.ownSets.lastOrNull { !it.set.covered }?.takeIf { state.path.isEmpty() } ?: return
    TopicCard(topicName(state, set), state.progress[set.set.id]) { links.part(set, it) }
}

@Composable
private fun ClassBoard(now: OnBoard, busy: Boolean) = Board(Modifier.fillMaxWidth().rise()) {
    val pace = LocalLook.current.showsPace
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // A small phone has less room for the letters and for Pace.
        val room = (maxWidth / 350.dp).coerceIn(0.78f, 1f)
        // The words are wiped away only when something else is written there.
        Wiped(now.title to now.line) { (title, line) ->
            Column(Modifier.fillMaxWidth().heightIn(min = 186.dp).padding(start = 18.dp, end = if (pace) 124.dp * room else 18.dp, top = 12.dp, bottom = 12.dp), Arrangement.Center) {
                Chalk(title, titleSize(title) * room, wait = 120, lines = 3)
                Chalk(line, if (line.length <= 18) 26f * room else 20f, Modifier.padding(top = 2.dp), ChalkYellow, wait = 120 + writingTime(title), lines = 3)
                Spacer(Modifier.height(14.dp))
                if (now.button != null) {
                    Column(Modifier.width(if (now.button.length <= 9) 150.dp else 200.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        MainButton(now.button, shine = true, icon = signOf(now.button), onClick = now.go)
                        if (now.second != null) TextButton(now.other) { Text(now.second, color = ChalkWhite, fontWeight = FontWeight.SemiBold) }
                    }
                } else {
                    Box(Modifier.fillMaxWidth().height(56.dp), Alignment.CenterStart) { if (busy) ChalkWaiting() }
                }
            }
        }
        // A student look draws Pace smaller, so it asks for more.
        if (pace) Pace(now.mood, (if (LocalLook.current.pace < 1f) 196.dp else 148.dp) * room, Modifier.align(Alignment.BottomEnd).offset(x = 14.dp, y = (-7).dp).semantics { contentDescription = "Pace" }, seat = Seat.STEP)
    }
}

/** A short title is written large, and a long word still fits in one line. */
private fun titleSize(title: String): Float {
    val word = title.split(' ').maxOf { it.length }
    return when {
        title.length <= 10 -> 52f
        title.length <= 14 && word <= 11 -> 44f
        title.length <= 24 && word <= 13 -> 34f
        else -> 28f
    }
}

private fun signOf(button: String) = when (button) {
    "Open with Pro" -> R.drawable.ic_crown
    "Add my pages" -> R.drawable.ic_add
    "Make my topics" -> R.drawable.ic_spark
    "Try again" -> R.drawable.ic_again
    else -> R.drawable.ic_play
}

/** A chalk line that is drawn again and again while the AI works. */
@Composable
fun ChalkWaiting(modifier: Modifier = Modifier) {
    val run by rememberInfiniteTransition(label = "chalk").animateFloat(0.15f, 1f, infiniteRepeatable(tween(1_500), RepeatMode.Restart), label = "chalk")
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(44.dp).semantics { contentDescription = "Please wait" }) {
        val y = size.height * 0.75f
        val end = size.width * 0.86f * run
        var last = Offset(0f, y)
        var x = 0f
        while (x < end) {
            x = (x + 5.dp.toPx()).coerceAtMost(end)
            val to = Offset(x, y - kotlin.math.abs(kotlin.math.sin(x / 13.dp.toPx())) * 13.dp.toPx())
            drawLine(ChalkBlue, last, to, 3.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round, alpha = (1.4f - run).coerceIn(0f, 1f))
            last = to
        }
        chalkTip(last, ChalkBlue, run * 30)
    }
}

/** A timer or a recording that goes on while the student is here. */
@Composable
private fun Running(focus: Focus, millisLeft: () -> Long, recording: Boolean, links: ClassLinks) {
    val minutes by produceState(1, focus) {
        while (true) {
            value = ((millisLeft() + 59_999) / 60_000).toInt()
            delay(10_000)
        }
    }
    WayList(
        listOfNotNull(
            if (recording) Way(R.drawable.art_lecture, "Recording your lecture", "Open it to pause or finish", onClick = links.lecture) else null,
            if (focus.phase == Phase.READY) null else Way(
                R.drawable.art_timer, "Focus timer",
                when (focus.phase) {
                    Phase.FOCUS_DONE -> "Time is over. Take a break."
                    Phase.BREAK_DONE -> "Your break is over"
                    else -> (if (focus.phase == Phase.BREAK) "Break: " else "") + "${count(minutes, "minute")} left" + if (focus.endsAt == null) ", paused" else ""
                },
                onClick = links.focus,
            ),
        ),
    )
}

private enum class TileLook { DONE, NOW, OPEN, LOCKED }

private class Tile(val name: String, val title: String, val look: TileLook, val percent: Int?, val onClick: () -> Unit)

@Composable
private fun TopicTiles(state: StudyState, path: PathState, links: ClassLinks) {
    val tiles = if (state.path.isNotEmpty()) {
        state.path.map { topic ->
            val set = state.sets.firstOrNull { it.set.id == topic.setId }
            val free = state.canStartTopic && (state.isPro || topic == state.nextTopic) && path.work == null
            Tile(
                topicTitle(topic), topic.title,
                when {
                    set?.set?.covered == true -> TileLook.DONE
                    set != null && set == state.begun || set == null && state.begun == null && topic == state.nextTopic && state.canStartTopic -> TileLook.NOW
                    set != null || free -> TileLook.OPEN
                    else -> TileLook.LOCKED
                },
                set?.let { state.progress[it.set.id]?.percent },
            ) { if (set != null) links.open(set) else if (free) links.start(topic) else if (path.work != null) links.making() else if (!state.isPro) links.upgrade() }
        }
    } else {
        state.ownSets.reversed().map { set -> Tile(set.set.title, set.set.title, if (set.set.covered) TileLook.DONE else TileLook.OPEN, state.progress[set.set.id]?.percent) { links.open(set) } }
    }
    val waiting = path.work == PathWork.TOPICS
    val status = when {
        state.path.isNotEmpty() -> "${state.topicsDone} of ${state.path.size} done"
        waiting -> "Coming soon"
        tiles.isNotEmpty() -> "From my own pages"
        else -> "None yet"
    }
    if (tiles.isEmpty()) {
        GroupHead("Topics", status)
        return EmptyTiles(waiting)
    }
    var open by rememberSaveable(state.subject.id) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    Column(Modifier.fillMaxWidth().rise().card(18.dp).clip(RoundedCornerShape(18.dp))) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close the list" else "Show all topics", role = Role.Button) { sounds.play(Sound.TAP, 0); open = !open }
                .semantics { stateDescription = if (open) "Open" else "Closed" }.padding(horizontal = 16.dp, vertical = 13.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Topics", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(status, Modifier.padding(end = 10.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Percent(percentOf(state.courseDone))
                }
                CourseBar(state.courseParts)
            }
            Arrow(open)
        }
        AnimatedVisibility(open, enter = expandVertically(tween(280)) + fadeIn(tween(280)), exit = shrinkVertically(tween(220)) + fadeOut(tween(140))) {
            Column {
                tiles.forEachIndexed { i, tile -> TopicLine(i + 1, tile) }
                if (state.path.isNotEmpty()) {
                    TextButton(links.topics, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 2.dp)) { Text("Change my topics") }
                }
            }
        }
    }
}

/** One topic in the open list. */
@Composable
private fun TopicLine(number: Int, tile: Tile) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    val now = tile.look == TileLook.NOW
    val locked = tile.look == TileLook.LOCKED
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(colors.outlineVariant.copy(alpha = 0.7f)))
    Row(
        Modifier.fillMaxWidth().background(if (now) colors.vivid.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(role = Role.Button) { sounds.play(Sound.POP, 0); tile.onClick() }
            .semantics(mergeDescendants = true) {
                contentDescription = tile.title
                stateDescription = when (tile.look) { TileLook.DONE -> "Done"; TileLook.NOW -> "Next"; TileLook.OPEN -> "Open"; TileLook.LOCKED -> "Locked" }
            }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 7.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val done = tile.look == TileLook.DONE
        Box(Modifier.size(24.dp).background(if (done) CardLevel.MASTERED.bright.darker(0.35f) else if (now) colors.vivid else colors.outlineVariant.copy(alpha = 0.6f), CircleShape), Alignment.Center) {
            if (done) Mark(true, Color.White, Modifier.size(17.dp))
            else Text("$number", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (now) colors.onTertiary else colors.onSurfaceVariant)
        }
        Text(
            tile.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = if (now) FontWeight.Bold else FontWeight.Medium,
            color = if (locked) colors.onSurfaceVariant else colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (locked) Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(14.dp), tint = colors.outline)
        else if (tile.percent != null) Percent(tile.percent)
        else if (now) Text("Next", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.primary)
    }
}

/** Shows where the topics will be. */
@Composable
private fun EmptyTiles(waiting: Boolean) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val glow = if (waiting) rememberInfiniteTransition(label = "tiles").animateFloat(0f, 1f, infiniteRepeatable(tween(1_600)), label = "tiles") else null
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(if (waiting) TILES / COLUMNS else 2) { r ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                repeat(COLUMNS) { c ->
                    Box(
                        Modifier.weight(1f).height(44.dp).drawBehind {
                            val at = (r * COLUMNS + c) / TILES.toFloat()
                            val part = glow?.let { 1 - (kotlin.math.abs(it.value - at) * 3).coerceAtMost(1f) } ?: 0f
                            drawRoundRect(line, cornerRadius = CornerRadius(12.dp.toPx()), alpha = 0.45f + 0.55f * part)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.PracticeTile(art: Int, name: String, enabled: Boolean, badge: Int, onClick: () -> Unit) = Box(Modifier.weight(1f)) {
    val colors = MaterialTheme.colorScheme
    Push(
        onClick, Modifier.fillMaxWidth().semantics { if (badge > 0) stateDescription = "$badge due" }, edge = colors.outlineVariant.darker(0.06f), line = colors.outlineVariant, enabled = enabled, radius = 14.dp, lip = 3.dp,
    ) {
        Column(Modifier.heightIn(min = 62.dp).padding(vertical = 8.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f }, Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Art(art, 26.dp)
            Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
    if (badge > 0) {
        Text(
            "$badge", Modifier.align(Alignment.TopEnd).offset(3.dp, (-5).dp).pop(500).background(colors.error, CircleShape).padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = colors.onError,
        )
    }
}
