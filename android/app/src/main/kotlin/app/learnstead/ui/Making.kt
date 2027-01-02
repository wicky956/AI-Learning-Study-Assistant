package app.learnstead.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.sound.Sound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// What the student sees while the AI or the phone works. Ideas rise in bubbles and become the content on the board, and Pace waits with the student.

/** The subject that is open. It decides what is drawn on the board. */
val LocalSubject = staticCompositionLocalOf { "" }

/** What is being made. [title] stands on the board when the subject does not. [hope] and [joy] are what Pace says at the start and at the end. */
enum class Making(val title: String, val hope: String, val joy: String) {
    TOPICS("", "Ideas are coming! Which topic is first?", "That looks like a good path!"),
    LESSON("", "Ideas are coming! What will we learn?", "That looks like a good lesson!"),
    QUESTIONS("Your questions", "Ideas are coming! What will I ask you?", "Those look like good questions!"),
    READING("Your pages", "I look at every line.", "So many interesting words!"),
    PODCAST("Your podcast", "Two voices! Who speaks first?", "I want to hear it!"),
    SOLVING("Step by step", "One step at a time.", "I like it when it works out!"),
    GRADING("Your answers", "I look at every answer.", "I want to show you!"),
    LECTURE("Your lecture", "I listen to every word.", "So many interesting words!"),
}

/** One round of the scene, in seconds. It starts again until the work is done, and it never claims how far the work is. */
private const val LOOP = 20f
private const val LOOPS = 3
private const val RISE = 3.2f
private const val TAU = 2 * PI.toFloat()

/** The moment that stands still on phones without animations: the board is full. */
private const val STILL = 16.2f

/** The height that the scene is drawn for. On a small phone everything in it gets smaller. */
private const val FULL = 508f

/** Reaches the board at the time [at], at a place in parts of the board. It starts at [from], in parts of the width. */
private class Idea(val nr: Int, val at: Float, val x: Float, val y: Float, val from: Float)

private val STARTS = listOf(0.64f, 0.8f, 0.92f, 0.62f, 0.86f, 0.7f, 0.94f, 0.66f)
private val NODES = listOf(0.13f to 0.7f, 0.315f to 0.42f, 0.5f to 0.7f, 0.685f to 0.42f, 0.87f to 0.7f)
private val CHOICES = listOf(0.27f to 0.57f, 0.73f to 0.57f, 0.27f to 0.81f, 0.73f to 0.81f)
private const val RIGHT_CHOICE = 1

private val Making.ideas: List<Idea> get() {
    fun rows(from: Float, step: Float, count: Int, x: (Int) -> Float, y: (Int) -> Float) = List(count) { Triple(from + it * step, x(it), y(it)) }
    val title = Triple(2.2f, 0.5f, 0.13f)
    return when (this) {
        Making.TOPICS -> NODES.mapIndexed { i, (x, y) -> Triple(2.4f + i * 2.5f, x, y) }
        Making.LESSON -> listOf(
            title, Triple(3.6f, 0.2f, 0.5f), Triple(5.2f, 0.4f, 0.5f), Triple(6.8f, 0.3f, 0.75f),
            Triple(9.6f, 0.68f, 0.38f), Triple(11.2f, 0.68f, 0.52f), Triple(12.8f, 0.68f, 0.66f), Triple(15f, 0.82f, 0.84f),
        )
        Making.QUESTIONS -> listOf(title, Triple(4f, 0.5f, 0.34f)) + CHOICES.mapIndexed { i, (x, y) -> Triple(6f + i * 2f, x, y) } + Triple(15f, 0.6f, CHOICES[RIGHT_CHOICE].second)
        Making.READING -> listOf(title) + rows(4f, 1.9f, 6, { 0.5f }, { lineY(it) })
        Making.PODCAST -> listOf(title) + rows(4f, 2.8f, 4, { if (it % 2 == 0) 0.3f else 0.7f }, { talkY(it) })
        Making.SOLVING -> listOf(title) + rows(4f, 3.6f, 3, { 0.13f }, { stepY(it) }) + Triple(15f, 0.9f, stepY(2))
        Making.GRADING -> listOf(title) + rows(5f, 2.5f, 4, { 0.86f }, { markY(it) })
        Making.LECTURE -> listOf(title) + rows(4f, 2.4f, 5, { 0.68f }, { 0.34f + it * 0.13f })
    }.mapIndexed { i, (at, x, y) -> Idea(i, at, x, y, STARTS[i % STARTS.size]) }
}

private fun lineY(i: Int) = 0.32f + i * 0.115f
private fun talkY(i: Int) = 0.34f + i * 0.17f
private fun stepY(i: Int) = 0.37f + i * 0.23f
private fun markY(i: Int) = 0.36f + i * 0.165f

/** Half the width of the head of Pace, and how many of these Pace stands from the left. The clock needs this much room. */
private fun headOf(small: Float, look: ClassLook) = 66.dp * small * look.pace.coerceAtLeast(0.92f)
private const val PACE_AT = 1.8f

private fun soft(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun mix(a: Offset, b: Offset, k: Float) = a + (b - a) * k

/** What Pace says, and from when. Nothing is said in the sleep. */
private fun Making.saidAt(t: Float) = when {
    t < 4.6f -> hope
    t < 8.4f -> "Tick, tock. I am waiting too."
    t < 11.4f -> "I want to see it!"
    t < 14f -> ""
    t < 15.6f -> "Oh!"
    t < 18.9f -> joy
    else -> "What comes next?"
}

/** The heading stands in the middle, because this page has one picture and nothing to read from the left. */
@Composable
fun WaitHead(title: String, hint: String) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
    Row(Modifier.semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Art(R.drawable.art_spark, 24.dp)
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
    Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** The dots hop one after another. They have a fixed place, so the word does not move. */
@Composable
private fun Loading() {
    val t by rememberInfiniteTransition(label = "dots").animateFloat(0f, 1f, infiniteRepeatable(tween(1_200, easing = LinearEasing)), label = "dots")
    val color = MaterialTheme.colorScheme.primary
    Row(Modifier.clearAndSetSemantics { contentDescription = "Loading" }, Arrangement.spacedBy(5.dp), Alignment.Bottom) {
        Text("Loading", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Canvas(Modifier.padding(bottom = 4.dp).size(26.dp, 14.dp)) {
            repeat(3) { i ->
                val hop = sin(((t - i * 0.14f).mod(1f) / 0.5f).coerceAtMost(1f) * PI.toFloat())
                drawCircle(color, 2.8.dp.toPx(), Offset((4 + i * 9).dp.toPx(), size.height - 3.dp.toPx() - hop * 7.dp.toPx()), 0.45f + 0.55f * hop)
            }
        }
    }
}

/** The whole scene. [facts] are shown one after another below it. [loading] is false when the page shows real progress. */
@Composable
fun MakingScene(what: Making, vararg facts: String, loading: Boolean = true) {
    val dark = isDark()
    val look = LocalLook.current
    val pace = look.showsPace
    val subject = LocalSubject.current
    val sounds = LocalSounds.current
    val raw by rememberInfiniteTransition(label = "wait").animateFloat(0f, LOOP * LOOPS, infiniteRepeatable(tween((LOOP * LOOPS * 1_000).toInt(), easing = LinearEasing)), label = "wait")
    fun now() = if (raw >= LOOP * LOOPS) STILL else raw
    val round by remember { derivedStateOf { (now() / LOOP).toInt() } }
    val lids by blink()
    val arts = listOf(subjectArt(subject), R.drawable.art_seed, R.drawable.art_atom, R.drawable.art_globe, R.drawable.art_library, R.drawable.art_match, R.drawable.art_spark, R.drawable.art_quiz).map { painterResource(it) }
    val clock = painterResource(R.drawable.art_clock)
    val ideas = remember(what) { what.ideas }
    val sketches = remember(subject) { sketchesOf(subject) }
    val measure = remember { PathMeasure() }
    // The ideas that the student has popped, with the time and the place.
    val popped = remember(what) { mutableStateMapOf<Int, Pair<Float, Offset>>() }
    fun burst(idea: Idea, all: Float) = popped[(all / LOOP).toInt() * 100 + idea.nr]?.takeIf { all - it.first in 0f..RISE + 1 }

    val room = LocalWindowInfo.current.containerSize.height / LocalDensity.current.density - 310f
    val small = room.coerceIn(380f, FULL) / FULL
    // Without Pace there is only the hourglass below the board.
    val high = if (pace) FULL else 404f
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().height((high * small).dp).clip(RoundedCornerShape(26.dp)).semantics { contentDescription = "Please wait" }) {
            val boardWide = maxWidth - 36.dp
            val boardHigh = (222 * small).dp
            Canvas(Modifier.matchParentSize()) {
                sky(dark, now(), 52.dp.toPx() * small)
                // The light behind the board grows when an idea arrives.
                val t = now() % LOOP
                val hit = ideas.maxOf { (1 - abs(t - it.at - 0.12f) / 0.45f).coerceIn(0f, 1f) }
                val done = soft(t, 15f, 15.5f) * (1 - soft(t, 17.6f, 18.2f))
                val c = boardArea(size, density, small).center
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE082).copy(alpha = maxOf(0.25f, 0.55f * hit, 0.75f * done)), Color.Transparent), c, size.width * 0.72f), size.width * 0.72f, c)
            }
            Board(Modifier.padding(start = 18.dp, top = 20.dp).size(boardWide, boardHigh).graphicsLayer { translationY = sin(now() * TAU / 6) * 3 * density }) {
                val first = ideas.first().at
                Text(
                    what.title.ifEmpty { if (what == Making.LESSON || subject.isEmpty()) sketches[round % sketches.size].name else subject },
                    Modifier.align(Alignment.TopCenter).padding(horizontal = 10.dp).padding(top = (12 * small).dp).graphicsLayer { alpha = (now() % LOOP).let { t -> soft(t, first, first + 0.4f) * (1 - soft(t, 18f, 18.8f)) } },
                    style = chalkStyle(24f * small), color = ChalkYellow, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Canvas(Modifier.fillMaxSize()) {
                    val t = now() % LOOP
                    val seen = 1 - soft(t, 18f, 18.8f)
                    when (what) {
                        Making.TOPICS -> path(t, seen, arts, small)
                        Making.LESSON -> lesson(t, seen, sketches[round % sketches.size], measure, small)
                        Making.QUESTIONS -> questions(t, seen, small)
                        Making.READING -> reading(t, seen, ideas)
                        Making.PODCAST -> podcast(t, seen, ideas, small)
                        Making.SOLVING -> solving(t, seen, ideas, small)
                        Making.GRADING -> grading(t, seen, ideas, small)
                        Making.LECTURE -> lecture(t, seen, ideas, small)
                    }
                }
            }
            Canvas(
                Modifier.matchParentSize().pointerInput(what, small) {
                    detectTapGestures { tap ->
                        val all = now()
                        val page = Size(size.width.toFloat(), size.height.toFloat())
                        val area = boardArea(page, density, small)
                        ideas.firstOrNull { idea ->
                            val k = (all % LOOP - idea.at + RISE) / RISE
                            k in 0f..1f && burst(idea, all) == null && (flight(idea, k, area, page) - tap).getDistance() < 40 * density
                        }?.let { idea ->
                            popped[(all / LOOP).toInt() * 100 + idea.nr] = all to tap
                            sounds.play(Sound.POP, idea.nr)
                        }
                    }
                },
            ) {
                val all = now()
                val t = all % LOOP
                val floor = size.height - 52.dp.toPx() * small
                val area = boardArea(size, density, small)
                hourglass(Offset(if (pace) size.width - 66.dp.toPx() else size.width / 2, floor), 1.dp.toPx() * small, all, dark)
                if (pace) {
                    val r = headOf(small, look).toPx()
                    val middle = Offset(r * PACE_AT, floor - r * 1.4f)
                    // Pace looks at the idea that arrives next.
                    val eye = ideas.filter { t in (it.at - RISE + 0.5f)..it.at }.minByOrNull { it.at }?.let { flight(it, (t - it.at + RISE) / RISE, area, size) - middle }
                    val gaze = if (eye == null) Offset(0.3f, -1f) else Offset((eye.x / (size.width * 0.5f)).coerceIn(-1f, 1f), (eye.y / (size.height * 0.35f)).coerceIn(-1.1f, 0.5f))
                    drawOval(Color.Black.copy(alpha = if (dark) 0.3f else 0.13f), Offset(middle.x - r * 0.95f, floor - r * 0.1f), Size(r * 1.9f, r * 0.3f))
                    val (pose, mood, since) = waiting(t, gaze, lids, clock)
                    drawPace(middle, r, pose)
                    signs(mood, since, middle, r)
                }
                ideas.forEach { idea ->
                    val k = (t - idea.at + RISE) / RISE
                    val burst = burst(idea, all)
                    if (burst != null) pop(burst.second, all - burst.first) else {
                        if (k in 0f..1f) bubble(flight(idea, k, area, size), 21.dp.toPx() * (0.55f + 0.45f * soft(k, 0f, 0.2f)) * (1 - 0.25f * soft(k, 0.8f, 1f)), arts[idea.nr % arts.size], all + idea.nr, dark)
                        pop(flight(idea, 1f, area, size), t - idea.at)
                    }
                }
                if (t in 15f..18f) repeat(9) { i ->
                    val light = abs(sin((t - 15f) * 2.6f + i * 1.7f)) * soft(t, 15f, 15.4f) * (1 - soft(t, 17.4f, 18f))
                    spark(Offset(area.left + area.width * ((i * 0.37f) % 1f), if (i % 2 == 0) area.top - 2.dp.toPx() else area.bottom + 6.dp.toPx()), 12.dp.toPx() * light, if (i % 3 == 0) Color.White else Gold, light)
                }
            }
            if (pace) {
                val line by remember(what) { derivedStateOf { what.saidAt(now() % LOOP) } }
                AnimatedContent(
                    line, Modifier.align(Alignment.TopEnd).padding(top = (268 * small).dp, end = 14.dp).width(minOf(150.dp, maxWidth - 14.dp - headOf(small, look) * (PACE_AT + 1.15f))),
                    transitionSpec = { (fadeIn(tween(220, 120)) + scaleIn(tween(260, 120), 0.85f)) togetherWith fadeOut(tween(120)) }, label = "line",
                ) {
                    Box(Modifier.fillMaxWidth()) {
                        if (it.isNotEmpty()) Surface(shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 5.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, shadowElevation = 2.dp) {
                            Text(it, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        if (loading) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Loading()
            RunningBar()
        }
        val hints = facts.toList() + "Tap the bubbles while you wait."
        val hint by remember(what) { derivedStateOf { (now() / 5).toInt() % hints.size } }
        AnimatedContent(hint, transitionSpec = { fadeIn(tween(300, 150)) togetherWith fadeOut(tween(150)) }, label = "hint") {
            Text(hints[it], Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

private fun boardArea(size: Size, density: Float, small: Float) = Rect(18 * density, 20 * density, size.width - 18 * density, (20 + 222 * small) * density)

/** Up from the floor in soft curves, then straight to its place on the board. */
private fun flight(idea: Idea, k: Float, area: Rect, size: Size): Offset {
    val to = Offset(area.left + area.width * idea.x, area.top + area.height * idea.y)
    val from = Offset(size.width * idea.from, size.height * 0.93f)
    val up = k * k * (2 - k)
    // To the side only above the head of Pace, so the face stays free.
    val side = soft(k, 0.66f, 1f)
    return Offset(from.x + (to.x - from.x) * side + sin(k * 9f + idea.nr) * size.width * 0.025f * (1 - up), from.y + (to.y - from.y) * up)
}

/** There is no percent here, because nobody knows how long the AI needs. */
@Composable
private fun RunningBar() {
    val run by rememberInfiniteTransition(label = "run").animateFloat(0f, 1f, infiniteRepeatable(tween(1_700, easing = LinearEasing)), label = "run")
    val rest = if (isDark()) Color(0xFF2C3833) else Color(0xFFDDE7E1)
    Canvas(Modifier.width(170.dp).height(7.dp).clip(RoundedCornerShape(4.dp))) {
        drawRect(rest)
        val w = size.width * 0.42f
        val x = -w + (size.width + w) * (if (run >= 1f) 0.5f else run)
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF1FAE6C), Color(0xFF3FD593)), x, x + w), Offset(x, 0f), Size(w, size.height), CornerRadius(size.height))
    }
}

private fun DrawScope.sky(dark: Boolean, t: Float, ground: Float) {
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF13263A), Color(0xFF1B3B3A)) else listOf(Color(0xFFCDEBFA), Color(0xFFEFF9EC))))
    val floor = size.height - ground
    if (dark) repeat(16) { i -> drawCircle(Color.White, (1 + i % 3 * 0.5f).dp.toPx(), Offset(size.width * ((i * 0.381f) % 1f), floor * ((i * 0.617f) % 1f)), 0.25f + 0.5f * abs(sin(t * TAU * 9 / 60 + i))) }
    else listOf(Triple(0.12f, 0.62f, 1f), Triple(0.72f, 0.56f, 0.8f)).forEachIndexed { i, (x, y, s) ->
        val c = Offset(size.width * x + sin(t * TAU / 30f + i) * 12.dp.toPx(), floor * y)
        listOf(Triple(-22f, 4f, 15f), Triple(0f, -4f, 21f), Triple(23f, 4f, 14f)).forEach { (dx, dy, r) -> drawCircle(Color.White, r.dp.toPx() * s, c + Offset(dx.dp.toPx() * s, dy.dp.toPx() * s), 0.75f) }
    }
    fun hill(x: Float, high: Float, wide: Float, color: Color) = drawOval(color, Offset(size.width * x - wide.dp.toPx() / 2, floor - high.dp.toPx()), Size(wide.dp.toPx(), 300.dp.toPx()))
    hill(0.86f, 44f, 420f, if (dark) Color(0xFF214A44) else Color(0xFFCBEBD0))
    hill(0.15f, 26f, 460f, if (dark) Color(0xFF26564A) else Color(0xFFB4E2C0))
    drawRect(if (dark) Color(0xFF2C6252) else Color(0xFF9BD6AE), Offset(0f, floor - 4.dp.toPx()), Size(size.width, size.height))
}

private fun DrawScope.bubble(at: Offset, r: Float, art: Painter, t: Float, dark: Boolean) {
    drawCircle(Color.White, r, at, if (dark) 0.2f else 0.6f)
    val s = r * 1.15f
    translate(at.x - s / 2, at.y - s / 2) { with(art) { draw(Size(s, s)) } }
    drawCircle(Brush.sweepGradient(listOf(Color(0xFF7CC7FF), Color(0xFFFF94C4), Color(0xFFFFD84D), Color(0xFF7CC7FF)), at), r, at, style = Stroke(r * 0.09f))
    drawArc(Color.White, 195f + 6 * sin(t), 60f, false, at - Offset(r * 0.78f, r * 0.78f), Size(r * 1.56f, r * 1.56f), style = Stroke(r * 0.12f, cap = StrokeCap.Round))
}

private fun DrawScope.pop(at: Offset, t: Float) {
    if (t !in 0f..0.55f) return
    val k = t / 0.55f
    drawCircle(Color.White, (14 + 22 * k).dp.toPx(), at, 1 - k, Stroke(3.dp.toPx() * (1 - k)))
    repeat(7) { i -> val a = i * TAU / 7; spark(at + Offset(cos(a), sin(a)) * (34.dp.toPx() * (1 - (1 - k) * (1 - k))), 8.dp.toPx() * (1 - k), if (i % 2 == 0) Gold else Color.White, 1 - k * k) }
}

/** What Pace does while waiting: watches, looks at a clock, gets impatient, falls asleep, wakes up and is happy. */
private fun waiting(t: Float, look: Offset, lids: Float, clock: Painter): Triple<Pose, Mood, Float> {
    // The face changes behind closed eyes.
    val shut = maxOf(lids, listOf(4.5f, 8.3f, 11.3f, 15.6f, 18.8f).maxOf { (1 - abs(t - it) / 0.16f).coerceIn(0f, 1f) })
    val tap = abs(sin(t * TAU * 1.5f))
    return when {
        t < 4.5f || t >= 18.8f -> Triple(Pose(Mood.HAPPY, shut, gaze = look, tilt = look.x * 5f, ears = sin(t * TAU * 8 / LOOP) * 0.5f, smile = 0.8f, wide = 1.06f, glow = 0.5f, squash = 0.012f * sin(t * TAU * 10 / LOOP)), Mood.HAPPY, t)
        t < 8.3f -> {
            val up = soft(t, 7.2f, 7.5f)
            Triple(Pose(Mood.CALM, shut, gaze = Offset(-0.9f * (1 - up), 0.75f * (1 - up)), tilt = -7f + 7f * up, prop = clock, ears = 0.25f * sin(t * TAU * 1.5f), squash = 0.02f * tap, mouth = if (t < 7.3f) Mouth.HMM else Mouth.SMILE, smile = 0.6f), Mood.CALM, t)
        }
        t < 11.3f -> {
            val sway = sin((t - 8.3f) / 3f * TAU * 3)
            Triple(Pose(Mood.HAPPY, shut, gaze = Offset(look.x, -1f), step = sway * 0.45f, lift = 0.07f * abs(sway), tilt = sway * 7f, ears = -sway * 0.7f, smile = 1f, glow = 0.5f, left = Offset(-150f, 215f), right = Offset(150f, 215f)), Mood.HAPPY, t)
        }
        t < 14f -> poseAt(Mood.SLEEP, Doing.STAND, t - 11.3f, Body(1f, 0f, 0f)).let { Triple(it, Mood.SLEEP, t - 11.3f) }
        t < 15.6f -> Triple(poseAt(Mood.WOW, Doing.STAND, t - 14f, Body(0f, 0f, 0f)), Mood.WOW, t - 14f)
        else -> Triple(poseAt(Mood.CHEER, Doing.STAND, (t - 15.6f).coerceAtMost(3f), Body(shut, 0f, 0f)), Mood.CHEER, t - 15.6f)
    }
}

/** The sand runs for ten seconds, then the glass turns over. */
private fun DrawScope.hourglass(foot: Offset, u: Float, all: Float, dark: Boolean) {
    val t = all % 10f
    val run = (t / 9.2f).coerceAtMost(1f)
    val turn = soft(t, 9.3f, 10f)
    val c = foot - Offset(0f, 46 * u + 10 * u * sin(turn * PI.toFloat()))
    fun at(x: Float, y: Float) = c + Offset(x * u, y * u)
    drawOval(Color.Black.copy(alpha = if (dark) 0.3f else 0.13f), foot + Offset(-32 * u, -5 * u), Size(64 * u, 13 * u))
    rotate(180 * turn, c) {
        val glass = Path().apply {
            at(-22f, -38f).let { moveTo(it.x, it.y) }; at(22f, -38f).let { lineTo(it.x, it.y) }
            cubicTo(c.x + 22 * u, c.y - 12 * u, c.x + 4 * u, c.y - 8 * u, c.x + 4 * u, c.y)
            cubicTo(c.x + 4 * u, c.y + 8 * u, c.x + 22 * u, c.y + 12 * u, c.x + 22 * u, c.y + 38 * u)
            lineTo(c.x - 22 * u, c.y + 38 * u)
            cubicTo(c.x - 22 * u, c.y + 12 * u, c.x - 4 * u, c.y + 8 * u, c.x - 4 * u, c.y)
            cubicTo(c.x - 4 * u, c.y - 8 * u, c.x - 22 * u, c.y - 12 * u, c.x - 22 * u, c.y - 38 * u)
            close()
        }
        drawPath(glass, Color.White, if (dark) 0.25f else 0.8f)
        clipPath(glass) {
            drawRect(Gold, at(-24f, -30f + 27f * run), Size(48 * u, 30 * u * (1 - run) + 0.1f))
            val heap = Path().apply { at(-26f, 39f).let { moveTo(it.x, it.y) }; quadraticTo(c.x, c.y + (39 - 46 * run) * u, c.x + 26 * u, c.y + 39 * u); close() }
            drawPath(heap, Gold)
            if (run < 1f) drawLine(Gold, at(0f, -3f), at(0f, 36f), 2.4f * u)
        }
        drawPath(glass, Color(0xFF8FB7C9), style = Stroke(2.2f * u))
        listOf(-43f, 37f).forEach { y -> drawRoundRect(Color(0xFFC98A4B), at(-28f, y), Size(56 * u, 8 * u), CornerRadius(4 * u)); drawRoundRect(Color(0xFFE9B97E), at(-25f, y + 1.3f), Size(50 * u, 2.4f * u), CornerRadius(2 * u)) }
    }
}

private fun DrawScope.chalkLine(from: Offset, to: Offset, k: Float, color: Color, wide: Float, t: Float) {
    if (k <= 0f) return
    drawLine(color, from, mix(from, to, k), wide, StrokeCap.Round)
    if (k < 1f) chalkTip(mix(from, to, k), color, t * 12)
}

/** A drawing on the left, lines of text on the right, and a check mark at the end. */
private fun DrawScope.lesson(t: Float, seen: Float, sketch: BoardSketch, measure: PathMeasure, small: Float) {
    val w = size.width
    val h = size.height
    val high = minOf(h * 0.62f, w * 0.52f / 1.86f)
    val center = Offset(w * 0.3f, h * 0.58f)
    val pen = Pen(Rect(center.x - w * 0.26f, center.y - high / 2, center.x + w * 0.26f, center.y + high / 2))
    val live = (t - 9f).coerceAtLeast(0f)
    val lines = sketch.lines(pen, live)
    val stroke = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val part = ((t - 3.6f) / 5.2f).coerceIn(0f, 1f)
    if (part >= 1f) lines.forEach { (p, c) -> drawPath(p, c, seen, stroke) } else if (part > 0f) {
        val lengths = lines.map { (p, _) -> lengthOf(p, measure) }
        var left = lengths.sum() * part
        for ((i, line) in lines.withIndex()) {
            if (left <= 0f) break
            drawPart(line.first, left, line.second, stroke, measure)?.let { chalkTip(it, line.second, t * 12) }
            left -= lengths[i]
        }
    }
    if (t > 8.8f) sketch.dots(pen, live).forEach { drawCircle(it.color, it.size, it.at, seen) }
    listOf(Triple(9.6f, 0.95f, ChalkWhite), Triple(11.2f, 0.88f, ChalkWhite), Triple(12.8f, 0.92f, ChalkBlue)).forEachIndexed { i, (from, end, color) ->
        val y = h * (0.37f + i * 0.145f)
        chalkLine(Offset(w * 0.63f, y), Offset(w * end, y), ((t - from) / 0.7f).coerceIn(0f, 1f), color.copy(alpha = 0.9f * seen), 4.dp.toPx(), t)
        chalkLine(Offset(w * 0.63f, y + h * 0.065f), Offset(w * (end - 0.1f), y + h * 0.065f), ((t - from - 0.7f) / 0.6f).coerceIn(0f, 1f), color.copy(alpha = 0.5f * seen), 3.dp.toPx(), t)
    }
    tick(Offset(w * 0.83f, h * 0.84f), 13.dp.toPx() * small, t, seen)
}

private fun DrawScope.tick(at: Offset, r: Float, t: Float, seen: Float, from: Float = 15f) {
    val grow = soft(t, from, from + 0.3f)
    if (grow <= 0f) return
    val size = r * (grow + 0.35f * sin(grow * PI.toFloat()))
    drawCircle(Color(0xFF3FD593), size, at, seen)
    drawPath(Path().apply { moveTo(at.x - r * 0.42f, at.y); lineTo(at.x - r * 0.1f, at.y + r * 0.34f); lineTo(at.x + r * 0.46f, at.y - r * 0.32f) }, Color(0xFF10201A), grow * seen, Stroke(r * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** One topic after another lands on a path, and a flag stands at the end. */
private fun DrawScope.path(t: Float, seen: Float, arts: List<Painter>, small: Float) {
    val w = size.width
    val h = size.height
    val r = 20.dp.toPx() * small
    val at = NODES.map { (x, y) -> Offset(w * x, h * (y + 0.01f)) }
    val dash = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()))
    at.indices.forEach { i ->
        val from = 2.4f + i * 2.5f
        if (i > 0) { val k = soft(t, from - 1.2f, from - 0.1f); if (k > 0f) drawLine(ChalkWhite, at[i - 1], mix(at[i - 1], at[i], k), 3.dp.toPx(), StrokeCap.Round, dash, 0.65f * seen) }
    }
    at.indices.forEach { i ->
        val from = 2.4f + i * 2.5f
        val k = soft(t, from, from + 0.3f)
        if (k <= 0f) return@forEach
        val size = r * (k + 0.3f * sin(k * PI.toFloat()))
        val hop = if (t in 15f..18f) abs(sin((t - 15f) * 5f - i * 0.6f)) * 5.dp.toPx() else 0f
        val c = at[i] - Offset(0f, hop)
        drawCircle(listOf(Color(0xFFFFC53D), Color(0xFF7CC7FF), Color(0xFFFF94C4), Color(0xFF86D9B4), Color(0xFFB3A0FF))[i], size, c, seen)
        drawCircle(Color.White, size * 0.84f, c, seen)
        val s = size * 1.15f
        if (seen > 0.5f) translate(c.x - s / 2, c.y - s / 2) { with(arts[i]) { draw(Size(s, s), alpha = seen) } }
        val y = at[i].y + r + 9.dp.toPx() * small
        val half = w * 0.06f
        chalkLine(Offset(at[i].x - half, y), Offset(at[i].x + half, y), ((t - from - 0.3f) / 0.5f).coerceIn(0f, 1f), ChalkWhite.copy(alpha = 0.9f * seen), 3.5.dp.toPx(), t)
        chalkLine(Offset(at[i].x - half * 0.7f, y + 7.dp.toPx()), Offset(at[i].x + half * 0.7f, y + 7.dp.toPx()), ((t - from - 0.8f) / 0.4f).coerceIn(0f, 1f), ChalkWhite.copy(alpha = 0.5f * seen), 3.dp.toPx(), t)
    }
    val flag = soft(t, 14.7f, 15.1f)
    if (flag > 0f) {
        val foot = at.last() - Offset(0f, r + 2.dp.toPx())
        val top = foot - Offset(0f, 34.dp.toPx() * flag)
        drawLine(ChalkWhite, foot, top, 3.dp.toPx(), StrokeCap.Round, alpha = seen)
        val wave = sin(t * 7f) * 3.dp.toPx()
        drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(top.x - 12.dp.toPx(), top.y - wave, top.x - 24.dp.toPx() * flag, top.y + 7.dp.toPx() + wave); lineTo(top.x, top.y + 16.dp.toPx()); close() }, Color(0xFFFF7A8A), seen)
    }
}

/** Two lines of writing. The second one is shorter and fainter. */
private fun DrawScope.writing(x: Float, to: Float, y: Float, from: Float, t: Float, seen: Float, color: Color = ChalkWhite, second: Boolean = true) {
    val w = size.width
    chalkLine(Offset(w * x, size.height * y), Offset(w * to, size.height * y), ((t - from) / 0.7f).coerceIn(0f, 1f), color.copy(alpha = 0.9f * seen), 4.dp.toPx(), t)
    val low = size.height * (y + 0.06f)
    if (second) chalkLine(Offset(w * x, low), Offset(w * (x + (to - x) * 0.66f), low), ((t - from - 0.7f) / 0.5f).coerceIn(0f, 1f), color.copy(alpha = 0.5f * seen), 3.dp.toPx(), t)
}

/** A question with four choices. At the end the right one is marked. */
private fun DrawScope.questions(t: Float, seen: Float, small: Float) {
    val w = size.width
    val h = size.height
    writing(0.16f, 0.84f, 0.34f, 4f, t, seen, ChalkBlue, second = false)
    CHOICES.forEachIndexed { i, (x, y) ->
        val from = 6f + i * 2f
        val k = soft(t, from, from + 0.3f)
        if (k <= 0f) return@forEachIndexed
        val box = Size(w * 0.41f * (0.8f + 0.2f * k), h * 0.18f)
        val corner = Offset(w * x - box.width / 2, h * y - box.height / 2)
        val right = if (i == RIGHT_CHOICE) soft(t, 15f, 15.3f) else 0f
        if (right > 0f) drawRoundRect(ChalkGreen, corner, box, CornerRadius(9.dp.toPx()), alpha = 0.25f * right * seen)
        drawRoundRect(if (right > 0f) ChalkGreen else ChalkWhite, corner, box, CornerRadius(9.dp.toPx()), Stroke(2.dp.toPx()), 0.8f * k * seen)
        val dot = Offset(w * (x - 0.145f), h * y)
        drawCircle(ChalkWhite, 6.dp.toPx() * small, dot, 0.9f * k * seen, Stroke(2.dp.toPx()))
        writing(x - 0.08f, x + 0.15f - i % 3 * 0.03f, y, from + 0.3f, t, seen, second = false)
        if (i == RIGHT_CHOICE) tick(dot, 9.dp.toPx() * small, t, seen)
    }
}

/** The lines of a page, and a light that goes over them. */
private fun DrawScope.reading(t: Float, seen: Float, ideas: List<Idea>) {
    val w = size.width
    val h = size.height
    val light = 0.6f - 0.34f * cos(t * TAU / 5)
    drawRoundRect(ChalkGreen, Offset(w * 0.07f, h * (light - 0.05f)), Size(w * 0.86f, h * 0.1f), CornerRadius(8.dp.toPx()), alpha = 0.16f * seen)
    ideas.drop(1).forEachIndexed { i, idea ->
        val near = (1 - abs(lineY(i) - light) / 0.1f).coerceIn(0f, 1f)
        writing(0.12f, if (i % 3 == 2) 0.62f else 0.88f - i % 2 * 0.06f, lineY(i), idea.at, t, seen, lerp(ChalkWhite, ChalkGreen, near), second = false)
    }
}

/** Two voices take turns. */
private fun DrawScope.podcast(t: Float, seen: Float, ideas: List<Idea>, small: Float) {
    val w = size.width
    val h = size.height
    ideas.drop(1).forEachIndexed { i, idea ->
        val k = soft(t, idea.at, idea.at + 0.3f)
        if (k <= 0f) return@forEachIndexed
        val color = if (i % 2 == 0) ChalkPink else ChalkBlue
        val left = if (i % 2 == 0) 0.07f else 0.45f
        val y = h * talkY(i)
        val high = h * 0.145f
        drawRoundRect(color, Offset(w * left, y - high / 2), Size(w * 0.48f, high), CornerRadius(high / 2), alpha = 0.2f * k * seen)
        drawRoundRect(color, Offset(w * left, y - high / 2), Size(w * 0.48f, high), CornerRadius(high / 2), Stroke(2.dp.toPx()), 0.9f * k * seen)
        // Only the newest voice speaks.
        val speaks = 1 - soft(t, idea.at + 2.6f, idea.at + 2.9f)
        repeat(12) { n ->
            val x = w * (left + 0.05f + n * 0.0345f)
            val up = (2 + 7 * small * abs(sin(t * (5 + n % 3) + n * 1.1f)) * speaks + 2 * (n % 3) * (1 - speaks)).dp.toPx() * k
            drawLine(color, Offset(x, y - up), Offset(x, y + up), 3.dp.toPx(), StrokeCap.Round, alpha = seen)
        }
    }
}

/** One step leads to the next, and the last one is the answer. */
private fun DrawScope.solving(t: Float, seen: Float, ideas: List<Idea>, small: Float) {
    val w = size.width
    val h = size.height
    val r = 14.dp.toPx() * small
    repeat(3) { i ->
        val from = ideas[i + 1].at
        val c = Offset(w * 0.13f, h * stepY(i))
        val color = listOf(ChalkYellow, ChalkBlue, ChalkGreen)[i]
        val k = soft(t, from, from + 0.3f)
        if (i < 2) chalkLine(c + Offset(0f, r + 4.dp.toPx()), Offset(c.x, h * stepY(i + 1) - r - 4.dp.toPx()), soft(t, from + 2.2f, from + 3f), ChalkWhite.copy(alpha = 0.5f * seen), 2.5.dp.toPx(), t)
        if (k > 0f) {
            drawCircle(color, r * (k + 0.25f * sin(k * PI.toFloat())), c, seen)
            // The numbers 1, 2 and 3 as lines.
            val number = listOf(
                listOf(-0.2f to -0.25f, 0.05f to -0.5f, 0.05f to 0.5f),
                listOf(-0.3f to -0.25f, 0f to -0.5f, 0.3f to -0.2f, -0.3f to 0.5f, 0.35f to 0.5f),
                listOf(-0.3f to -0.5f, 0.3f to -0.5f, 0f to -0.1f, 0.32f to 0.2f, 0f to 0.5f, -0.3f to 0.35f),
            )[i]
            drawPath(Path().apply { number.forEachIndexed { n, (x, y) -> if (n == 0) moveTo(c.x + x * r, c.y + y * r) else lineTo(c.x + x * r, c.y + y * r) } }, Color(0xFF10201A), k * seen, Stroke(r * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        writing(0.25f, listOf(0.82f, 0.7f, 0.66f)[i], stepY(i) - 0.02f, from + 0.2f, t, seen, if (i == 2) ChalkGreen else ChalkWhite)
    }
    tick(Offset(w * 0.9f, h * stepY(2)), 13.dp.toPx() * small, t, seen)
}

/** The answers are there, and a mark comes to each of them. */
private fun DrawScope.grading(t: Float, seen: Float, ideas: List<Idea>, small: Float) = repeat(4) { i ->
    writing(0.1f, 0.7f - i % 2 * 0.1f, markY(i) - 0.02f, 2.5f + i * 0.4f, t, seen)
    val at = Offset(size.width * 0.86f, size.height * markY(i))
    drawCircle(ChalkWhite, 11.dp.toPx() * small, at, 0.5f * soft(t, 2.5f + i * 0.4f, 3.2f + i * 0.4f) * seen, Stroke(2.dp.toPx()))
    tick(at, 11.dp.toPx() * small, t, seen, ideas[i + 1].at)
}

/** A microphone, and next to it the words that were said. */
private fun DrawScope.lecture(t: Float, seen: Float, ideas: List<Idea>, small: Float) {
    val w = size.width
    val h = size.height
    val u = h / 200
    val c = Offset(w * 0.25f, h * 0.5f)
    val line = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
    drawRoundRect(ChalkPink, c + Offset(-17 * u, -40 * u), Size(34 * u, 62 * u), CornerRadius(17 * u), alpha = 0.3f * seen)
    drawRoundRect(ChalkPink, c + Offset(-17 * u, -40 * u), Size(34 * u, 62 * u), CornerRadius(17 * u), line, seen)
    drawArc(ChalkWhite, 0f, 180f, false, c + Offset(-28 * u, -22 * u), Size(56 * u, 56 * u), style = line, alpha = seen)
    drawLine(ChalkWhite, c + Offset(0f, 34 * u), c + Offset(0f, 52 * u), line.width, StrokeCap.Round, alpha = seen)
    drawLine(ChalkWhite, c + Offset(-15 * u, 53 * u), c + Offset(15 * u, 53 * u), line.width, StrokeCap.Round, alpha = seen)
    repeat(3) { i ->
        val way = (t * 0.6f + i / 3f) % 1f
        val r = (34 + 26 * way) * u
        listOf(-35f, 145f).forEach { drawArc(ChalkYellow, it, 70f, false, c + Offset(-r, -10 * u - r), Size(r * 2, r * 2), style = line, alpha = sin(way * PI.toFloat()) * seen) }
    }
    ideas.drop(1).forEachIndexed { i, idea -> writing(0.5f, listOf(0.92f, 0.84f, 0.9f, 0.78f, 0.86f)[i], idea.y, idea.at, t, seen, if (i == 2) ChalkBlue else ChalkWhite, second = false) }
}

/** A path can have several pieces, such as an arrow with its head. */
private fun lengthOf(path: Path, measure: PathMeasure): Float = pieces(path).sumOf { measure.setPath(it, false); measure.length.toDouble() }.toFloat()

/** Draws the first [length] of the path. Gives the place of the chalk, or null when the path is finished. */
private fun DrawScope.drawPart(path: Path, length: Float, color: Color, stroke: Stroke, measure: PathMeasure): Offset? {
    var left = length
    for (piece in pieces(path)) {
        measure.setPath(piece, false)
        val all = measure.length
        drawPath(Path().also { measure.getSegment(0f, left.coerceAtMost(all), it) }, color, style = stroke)
        if (left < all) return measure.getPosition(left)
        left -= all
    }
    return null
}

private fun pieces(path: Path): List<Path> = buildList {
    path.iterator().forEach { part ->
        val p = part.points
        when (part.type) {
            androidx.compose.ui.graphics.PathSegment.Type.Move -> add(Path().apply { moveTo(p[0], p[1]) })
            androidx.compose.ui.graphics.PathSegment.Type.Line -> last().lineTo(p[2], p[3])
            else -> Unit // The drawings have only straight pieces.
        }
    }
}
