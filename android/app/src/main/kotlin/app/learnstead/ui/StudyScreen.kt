package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.ads.Ads
import app.learnstead.core.DayPhase
import app.learnstead.core.StudyRules
import app.learnstead.data.MistakeTopic
import app.learnstead.focus.Focus
import app.learnstead.focus.Phase
import app.learnstead.sound.Sound
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DAYS_AHEAD = 3

/** Where the Study page leads. */
class StudyLinks(
    val cards: () -> Unit,
    val quiz: () -> Unit,
    val step: (FirstStep) -> Unit,
    val add: (AddWay) -> Unit,
    val sample: () -> Unit,
    val path: () -> Unit,
    val plan: () -> Unit,
    val exam: () -> Unit,
    val focus: () -> Unit,
    val solve: () -> Unit,
    val paper: () -> Unit,
    val mistakes: (MistakeTopic) -> Unit,
    /** Null when the student is signed in already, or cannot sign in. */
    val save: (() -> Unit)?,
)

/** One round button on the road. */
private class Stop(
    val title: String,
    val hint: String,
    @param:DrawableRes val art: Int,
    val kind: Kind,
    val done: Boolean = false,
    /** Shown in place of the picture on the days to come. */
    val day: LocalDate? = null,
    val onClick: () -> Unit,
)

/** The first page: a road from today to the exam, with one round button for each thing to do. */
@Composable
fun StudyScreen(
    state: StudyState,
    top: TopLinks,
    links: StudyLinks,
    onChangeMinutes: (Int) -> Unit,
    onRecordExam: (result: String, next: LocalDate?) -> Unit,
    focus: Focus,
    millisLeft: () -> Long,
    recording: Boolean,
    ads: Ads?,
) = TabPage(state, top) {
    val left = state.daysLeft
    val guided = Guide.STEPS_CLOSED !in state.seen
    val basicsDone = guided && FirstStep.entries.all { it in state.stepsDone }
    val stops = if (guided && !basicsDone) firstStops(state, links) else todayStops(state, links)
    val ahead = if (state.sets.isEmpty()) emptyList() else daysAhead(state, links)

    RoadCard(state, stops, links.plan)
    if (recording) PickRow(R.drawable.art_lecture, "Recording your lecture", Modifier.rise(), "Open it to pause or finish", chosen = true) { links.add(AddWay.LECTURE) }
    if (focus.phase != Phase.READY) FocusRow(focus, millisLeft, links.focus)
    if (left != null && left <= 0) ExamPanel(state, onRecordExam)

    if (state.sets.isEmpty()) {
        FirstSet(links)
        if (!guided) return@TabPage
    }
    if (basicsDone) {
        val close = LocalTips.current.markSeen
        Panel {
            PanelHead("You know the basics", "Study a little every day. Your road always shows the next step.", Kind.TUTOR, done = true)
            PaceSays("Well run! \"How Learnstead works\" in your profile explains everything again.", Mood.CHEER)
            MainButton("Got it") { close(Guide.STEPS_CLOSED) }
        }
    }
    if (state.day?.finished == true) {
        Panel {
            PanelHead(
                "Today's plan is done",
                "Your streak is ${count(state.streak, "day")}. Come back tomorrow for the next step.",
                Kind.TUTOR,
                done = true,
            )
            if (!basicsDone) PaceSays("Well done. Rest helps you remember, so I'm taking a nap.", Mood.SLEEP)
        }
    }
    if (!guided) TodayTip(state, links.plan, top.onRewards, links.exam, links.path, links.save)

    if (state.plan.extraMinutesNeededPerDay > 0) {
        val needed = state.subject.dailyMinutes + state.plan.extraMinutesNeededPerDay
        Panel {
            PanelHead("Your topics need more time", "To cover everything before the exam, you need about $needed minutes a day. Your limit is ${state.subject.dailyMinutes}.", Kind.QUIZ, R.drawable.art_clock)
            SecondButton("Change to $needed minutes") { onChangeMinutes(needed) }
        }
    }

    Road(stops, if (state.day?.finished == true) "EXTRA" else "START", if (guided && !basicsDone) "Your first steps" else "Today", ahead)
    if (guided && !basicsDone && state.sets.isNotEmpty()) {
        val close = LocalTips.current.markSeen
        TextButton({ close(Guide.STEPS_CLOSED) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Hide these steps") }
    }
    if (state.sets.isNotEmpty()) {
        PanelTitle("More help")
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).rise(), Arrangement.spacedBy(12.dp)) {
            PickTile(R.drawable.art_solve, "Solve a question", "Step by step", onClick = links.solve)
            PickTile(R.drawable.art_grade, "Grade my paper", "See what to improve", onClick = links.paper)
        }
    }
    if (focus.phase == Phase.READY && state.sets.isNotEmpty()) FocusRow(focus, millisLeft, links.focus)
    ads?.Panel()
}

/** Leads to the focus timer. While it runs, it is at the top of the page with the minutes that are left. */
@Composable
private fun FocusRow(focus: Focus, millisLeft: () -> Long, onOpen: () -> Unit) {
    val minutes by produceState(1, focus) {
        while (true) {
            value = ((millisLeft() + 59_999) / 60_000).toInt()
            delay(10_000)
        }
    }
    val hint = when (focus.phase) {
        Phase.READY -> "Study without a break, then rest"
        Phase.FOCUS_DONE -> "Time is over. Take a break."
        Phase.BREAK_DONE -> "Your break is over"
        else -> (if (focus.phase == Phase.BREAK) "Break: " else "") + "${count(minutes, "minute")} left" + if (focus.endsAt == null) ", paused" else ""
    }
    PickRow(R.drawable.art_timer, "Focus timer", Modifier.rise(), hint, chosen = focus.active, onClick = onOpen)
}

private fun firstStops(state: StudyState, links: StudyLinks) = FirstStep.entries.map { step ->
    val done = step in state.stepsDone
    Stop(step.title, if (done) "Done" else step.text, step.art, step.kind, done) { links.step(step) }
} + listOfNotNull(pathStop(state, links))

/** The AI Study Path, once the student has one. */
private fun pathStop(state: StudyState, links: StudyLinks): Stop? {
    if (state.path.isEmpty()) return null
    val next = state.nextTopic
    return Stop(
        "AI Study Path", pathProgress(state) + if (next != null && state.canStartTopic) " Next: ${next.title}" else "",
        R.drawable.art_spark, Kind.TUTOR, next == null && state.topicsDone == state.path.size, onClick = links.path,
    )
}

private fun todayStops(state: StudyState, links: StudyLinks): List<Stop> = buildList {
    val day = state.day
    val due = state.dueCards.size
    val reviewed = day?.cardsReviewed ?: 0
    if (due > 0) {
        val started = if (day != null && reviewed > 0 && day.cardTarget > reviewed) "$reviewed of ${day.cardTarget} done. " else ""
        add(
            Stop(
                "Flashcards",
                started + if (due == StudyRules.MAX_SESSION_CARDS) "${count(due, "card")} due. A session never has more." else "${count(due, "card")} due",
                R.drawable.art_cards, Kind.CARDS, onClick = links.cards,
            ),
        )
    } else if (reviewed > 0) {
        add(Stop("Flashcards", "Done. ${count(reviewed, "card")} reviewed", R.drawable.art_cards, Kind.CARDS, true, onClick = links.cards))
    }
    state.quizSet?.let { set ->
        val done = (day?.quizzesFinished ?: 0) > 0
        add(
            Stop(
                if (done) "Take another quiz" else "Short quiz", set.set.title + if (set == state.weakestSet) ". Your weakest topic." else "",
                R.drawable.art_quiz, Kind.QUIZ, done, onClick = links.quiz,
            ),
        )
    }
    state.mistakes.firstOrNull()?.let { add(Stop("Fix your mistakes", missedText(it), R.drawable.art_target, Kind.TUTOR) { links.mistakes(it) }) }
    pathStop(state, links)?.let(::add)
    if (state.daysLeft in 1L..14L || state.exams.any { it.exam.finishedAt == null }) {
        add(Stop("Practice exam", "It shows what still needs work.", R.drawable.art_clock, Kind.EXAM, onClick = links.exam))
    }
}

private fun daysAhead(state: StudyState, links: StudyLinks): List<Stop> = buildList {
    val days = state.plan.days.filter { it.date > state.today }
    days.filter { it.phase != DayPhase.EXAM }.take(DAYS_AHEAD).forEach { day ->
        val topics = day.topicIds.mapNotNull { state.topicTitles[it] }
        add(
            Stop(
                if (day.date == state.today.plusDays(1)) "Tomorrow" else day.date.dayOfWeek.getDisplayName(DayStyle.FULL, java.util.Locale.ENGLISH),
                topics.joinToString().ifEmpty { "Review cards and quizzes" }, R.drawable.art_calendar, Kind.QUIZ, day = day.date, onClick = links.plan,
            ),
        )
    }
    val exam = state.subject.examDate
    when {
        exam == null -> add(Stop("Your goal", "Add your exam date to get a day by day plan.", R.drawable.art_exam, Kind.EXAM, onClick = links.plan))
        exam > state.today -> add(Stop("Exam day", exam.pretty(), R.drawable.art_exam, Kind.EXAM, onClick = links.plan))
    }
}

/** The subject, what is done today and three numbers. It opens the plan. */
@Composable
private fun RoadCard(state: StudyState, stops: List<Stop>, onPlan: () -> Unit) {
    val left = state.daysLeft
    val colors = MaterialTheme.colorScheme
    Push(
        onPlan, Modifier.fillMaxWidth().rise(), edge = colors.outlineVariant.darker(0.06f), line = colors.outlineVariant, radius = 24.dp, align = Alignment.CenterStart,
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Art(subjectArt(state.subject.name), 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            left == null -> "Your road in ${state.subject.name}"
                            left > 0 -> "Your road to ${state.subject.examDate?.pretty()}"
                            left == 0L -> "Your exam is today"
                            else -> "Your exam was on ${state.subject.examDate?.pretty()}"
                        },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    )
                    Hint(if (stops.isEmpty()) "Nothing to do yet" else "${stops.count { it.done }} of ${stops.size} done")
                }
                Text("See plan", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.primary)
            }
            if (stops.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
                    // Done parts come first, also when a later step was done early.
                    stops.sortedByDescending { it.done }.forEachIndexed { i, stop -> Bar(if (stop.done) 1f else 0f, Done, Modifier.weight(1f), wait = 150 + i * 140) }
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                if (left != null && left >= 0) Fact("$left", if (left == 1L) "day left" else "days left", Kind.STREAK) else Fact("${state.sets.size}", if (state.sets.size == 1) "set" else "sets", Kind.STREAK)
                Fact("${state.readiness.overall}%", "ready", Kind.TUTOR)
                Fact("${StudyRules.level(state.profile.points)}", "level", Kind.CARDS)
            }
        }
    }
}

private val Done = Color(0xFF22B573)

@Composable
private fun RowScope.Fact(number: String, name: String, kind: Kind) = Column(
    Modifier.weight(1f).background(kind.wash, MaterialTheme.shapes.medium).padding(vertical = 8.dp).clearAndSetSemantics { contentDescription = "$number $name" },
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(number, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
    Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

/** Every way to get the first study set, one tap each. */
@Composable
private fun FirstSet(links: StudyLinks) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    PaceSays("Let's make your first study set. What do you have?")
    AddWay.entries.forEach { way -> PickRow(way.art, way.title, Modifier.rise(), way.hint) { links.add(way) } }
    PickRow(R.drawable.art_spark, "Let the AI write it", Modifier.rise(), "No material? The AI plans your course.", accent = Kind.TUTOR.bright, onClick = links.path)
    PickRow(R.drawable.art_rocket, "Try a sample chapter", Modifier.rise(), "Ready in a second, to look around.", onClick = links.sample)
}

/** A small title that sits on the road. */
@Composable
private fun RoadSign(text: String, modifier: Modifier) = Row(modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.Center) {
    Text(
        text,
        Modifier.background(MaterialTheme.colorScheme.background, CircleShape).padding(horizontal = 16.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val SIDE = 58.dp
private val LANE = 16.dp

/** The way through [today] and the days [ahead]. Pace stands at the next thing to do and runs on when it is done. */
@Composable
private fun Road(today: List<Stop>, tag: String, title: String, ahead: List<Stop>) {
    val stops = today + ahead
    if (stops.isEmpty()) return
    val next = today.indexOfFirst { !it.done }
    // With everything done, Pace waits at the last stop of today.
    val place = if (next >= 0) next else today.lastIndex
    val middles = remember { mutableStateMapOf<Int, Float>() }
    var last by rememberSaveable { mutableIntStateOf(place) }
    val run = remember { Animatable(last.toFloat()) }
    val land = remember { Animatable(0f) }
    val sounds = LocalSounds.current
    LaunchedEffect(place) {
        if (place > last) {
            launch { delay(480); sounds.play(Sound.JUMP, 0) }
            run.animateTo(place.toFloat(), tween(500 + 700 * (place - last), 500, FastOutSlowInEasing))
            last = place
            sounds.play(Sound.POP, 0)
            land.snapTo(1f)
            land.animateTo(0f, spring(0.28f, 420f))
        } else {
            run.snapTo(place.toFloat())
            last = place
        }
    }
    // A few waves show where to go on. After that the page rests, which saves the battery.
    val glow = remember { Animatable(1f) }
    LaunchedEffect(next) {
        if (next >= 0) repeat(5) { glow.snapTo(0f); glow.animateTo(1f, tween(1_700, easing = LinearEasing)) }
    }
    val lids by blink()
    val colors = MaterialTheme.colorScheme
    val measure = remember { PathMeasure() }

    fun DrawScope.middle(i: Int) = middles[i]?.let { Offset(if (i % 2 == 0) SIDE.toPx() else size.width - SIDE.toPx(), it) }
    fun DrawScope.piece(from: Int): Path? {
        val a = middle(from) ?: return null
        val b = middle(from + 1) ?: return null
        return Path().apply { moveTo(a.x, a.y); cubicTo(a.x, (a.y + b.y) / 2 + 14.dp.toPx(), b.x, (a.y + b.y) / 2 - 14.dp.toPx(), b.x, b.y) }
    }

    Column {
        RoadSign(title, Modifier)
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.matchParentSize()) {
                val dashes = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 9.dp.toPx()))
                for (i in 0 until stops.lastIndex) {
                    val lane = piece(i) ?: continue
                    val walked = i < place || stops[i].done && stops[i + 1].done
                    drawPath(lane, if (walked) Done else colors.surfaceVariant, style = Stroke(LANE.toPx(), cap = StrokeCap.Round))
                    drawPath(lane, Color.White.copy(alpha = if (walked) 0.55f else 0.4f), style = Stroke(2.dp.toPx(), pathEffect = dashes))
                }
                if (next >= 0) middle(next)?.let { at ->
                    drawCircle(stops[next].kind.bright, (42 + 16 * glow.value).dp.toPx(), at, alpha = 0.32f * (1 - glow.value))
                }
            }
            Column {
                stops.forEachIndexed { i, stop ->
                    StopRow(
                        stop, onLeft = i % 2 == 0, now = i == next, tag,
                        Modifier.onPlaced { middles[i] = it.positionInParent().y + it.size.height / 2f },
                    )
                }
            }
            Canvas(Modifier.matchParentSize()) {
                val from = run.value.toInt().coerceIn(0, stops.lastIndex)
                val part = run.value - from
                val at = if (part > 0f) {
                    measure.setPath(piece(from) ?: return@Canvas, false)
                    measure.getPosition(measure.length * part)
                } else {
                    middle(from) ?: return@Canvas
                }
                // On top of a button when standing, on the road when running.
                val up = (1 - sin(part * PI.toFloat())) * 44.dp.toPx() + 10.dp.toPx()
                val step = if (part > 0f) sin(part * measure.length / 9.dp.toPx()) else 0f
                drawPace(at - Offset(0f, up), 17.dp.toPx(), if (next < 0) Mood.CHEER else Mood.CALM, lids, step, abs(step) * 0.2f, land.value * 0.16f)
            }
        }
    }
}

@Composable
private fun StopRow(stop: Stop, onLeft: Boolean, now: Boolean, tag: String, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val later = stop.day != null
    val source = remember { MutableInteractionSource() }
    val button = @Composable {
        Box(Modifier.size(SIDE * 2, 104.dp), Alignment.Center) {
            val face = when {
                stop.done -> Done
                now -> stop.kind.bright
                else -> colors.surfaceContainerLow
            }
            Push(
                stop.onClick,
                Modifier.size(if (later) 58.dp else if (now) 80.dp else 70.dp, if (later) 62.dp else if (now) 87.dp else 76.dp).clearAndSetSemantics { },
                color = face, edge = if (stop.done || now) face.darker(0.28f) else colors.outlineVariant.darker(0.08f),
                line = if (stop.done || now) null else colors.outlineVariant, radius = 50.dp, lip = if (later) 4.dp else if (now) 7.dp else 6.dp, source = source,
            ) {
                when {
                    stop.done -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(38.dp).pop(200), tint = Color.White)
                    stop.day != null -> Text("${stop.day.dayOfMonth}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariant)
                    now -> Box(Modifier.size(58.dp).background(Color.White.copy(alpha = 0.88f), CircleShape), Alignment.Center) { Art(stop.art, 42.dp) }
                    else -> Art(stop.art, 40.dp)
                }
            }
            if (now) {
                Text(
                    tag,
                    Modifier.align(Alignment.BottomCenter).offset(y = 6.dp).background(colors.surfaceContainerLow, CircleShape).border(2.dp, stop.kind.bright, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp).clearAndSetSemantics { },
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = stop.kind.text,
                )
            }
        }
    }
    val sounds = LocalSounds.current
    Row(modifier.fillMaxWidth().heightIn(min = if (now) 146.dp else if (later) 96.dp else 122.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onLeft) button()
        Column(
            Modifier.weight(1f).clickable(source, null, role = Role.Button) { sounds.play(Sound.TAP, 0); stop.onClick() }
                .semantics { if (now) stateDescription = "Next step" else if (stop.done) stateDescription = "Done" }
                // Large words need room above and below, where the road crosses.
                .padding(vertical = if (LocalDensity.current.fontScale > 1.15f) 34.dp else 6.dp),
            horizontalAlignment = if (onLeft) Alignment.Start else Alignment.End,
        ) {
            val align = if (onLeft) TextAlign.Start else TextAlign.End
            Text(
                stop.title, style = if (now) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = if (now) FontWeight.Bold else FontWeight.SemiBold, textAlign = align,
                color = if (now || !stop.done && !later) colors.onSurface else colors.onSurfaceVariant,
            )
            // The road crosses below the words, so they stay short.
            Text(stop.hint, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = align, maxLines = if (now) 3 else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        if (!onLeft) button()
    }
}

@Composable
private fun ExamPanel(state: StudyState, onRecordExam: (String, LocalDate?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Panel {
        PanelTitle(if (state.daysLeft == 0L) "Good luck today!" else "How did the exam go?")
        Hint("After the exam, save your result and set the next date.")
        MainButton("Record result") { open = true }
    }
    if (!open) return
    var result by rememberSaveable { mutableStateOf("") }
    var next by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var pick by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Exam result") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(result, { result = it }, label = { Text("Score or grade") }, singleLine = true)
                SecondButton(next?.let { "Next exam: ${it.pretty()}" } ?: "Add next exam date") { pick = true }
            }
        },
        confirmButton = {
            TextButton(enabled = result.isNotBlank(), onClick = { onRecordExam(result.trim(), next); open = false }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
    )
    if (pick) ExamDateDialog(next, state.today, { next = it }) { pick = false }
}
