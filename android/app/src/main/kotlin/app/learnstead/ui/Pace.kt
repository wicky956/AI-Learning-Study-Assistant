package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.learnstead.core.CardLevel
import app.learnstead.sound.Sound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Pace is the runner of the app. The face always says the same as the words next to it. */
enum class Mood { CALM, CHEER, SORRY, THINK, SLEEP }

/** What Pace does while nothing else happens. */
enum class Doing { STAND, READ, WAVE }

/** The small Pace that walks along roads and bars. [lids], [step] and [lift] are as in [Pose]. */
fun DrawScope.drawPace(center: Offset, r: Float, mood: Mood, lids: Float = 0f, step: Float = 0f, lift: Float = 0f, squash: Float = 0f) =
    drawPace(center, r, Pose(mood, lids, step, lift, squash, ears = step * 0.8f, smile = 0.6f))

/** Closes the eyes for a moment every few seconds. Between two blinks nothing is drawn, which saves battery. */
@Composable
fun blink(): State<Float> {
    val lids = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        withInfiniteAnimationFrameNanos { } // Automated tests stop endless animations here.
        while (true) {
            delay(2_600)
            lids.animateTo(0f, keyframes { durationMillis = 240; 1f at 100; 1f at 130 })
        }
    }
    return lids.asState()
}

/** One hop from 0 to 1: down to gather strength, up, and a soft landing. */
private class Hop(t: Float) {
    private val air = ((t - 0.18f) / 0.52f).coerceIn(0f, 1f)
    val lift = 4 * air * (1 - air) * 0.6f
    val squash = when {
        t < 0.18f -> 0.16f * sin(t / 0.18f * PI.toFloat() / 2)
        t < 0.7f -> 0.16f - 0.27f * sin(air * PI.toFloat())
        else -> 0.16f * cos((t - 0.7f) / 0.3f * PI.toFloat() * 2.5f) * (1 - (t - 0.7f) / 0.3f)
    }
}

/** One time through a book, in seconds: two lines, over with the page, one more line, then a smile at the student. */
private const val READING = 7.6f

private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

private fun reading(t: Float, mood: Mood, lids: Float, hop: Float, squash: Float): Pose {
    val down = part(t, 0f, 0.5f) - part(t, 6f, 6.4f)
    val line = when {
        t < 1.9f -> part(t, 0.5f, 1.8f)
        t < 3.4f -> part(t, 2f, 3.3f)
        t < 4.6f -> 1 - part(t, 3.4f, 4.2f)
        else -> part(t, 4.6f, 5.9f)
    }
    val glad = part(t, 6.1f, 6.5f)
    return Pose(
        mood, maxOf(lids, 0.2f * down), reads = true, page = part(t, 3.4f, 4.3f),
        gaze = Offset((line * 1.9f - 0.95f) * down, 1.5f * down),
        smile = 0.75f - 0.75f * down,
        ears = sin((t - 6.2f) * 14f) * glad * (1 - part(t, 6.9f, 7.5f)) + 0.25f * sin(t * 1.65f) * down,
        tilt = (line * 5f - 2.5f) * down + 4f * glad * (1 - part(t, 6.9f, 7.6f)),
        squash = squash,
        lift = hop + 0.05f * glad * (1 - part(t, 6.8f, 7.3f)),
    )
}

/** Pace as a picture. The words next to it carry the meaning, so it has no description of its own. A calm Pace reads a book. */
@Composable
fun Pace(
    mood: Mood,
    size: Dp,
    modifier: Modifier = Modifier,
    doing: Doing = if (mood == Mood.CALM && size >= 60.dp) Doing.READ else Doing.STAND,
    @DrawableRes prop: Int? = null,
) {
    val scale = LocalLook.current.pace
    if (scale == 0f) return
    val size = size * if (size > 60.dp) scale else 1f
    val lids by blink()
    val held = prop?.let { painterResource(it) }
    val move = remember(mood) { Animatable(0f) }
    LaunchedEffect(mood) {
        when (mood) {
            Mood.CHEER -> repeat(4) { move.animateTo(0f, keyframes { durationMillis = 460; 1f at 210 using FastOutSlowInEasing }) }
            Mood.SORRY -> move.animateTo(0f, keyframes { durationMillis = 700; 1f at 120; -1f at 300; 0.6f at 460 })
            else -> Unit
        }
    }
    // A tap makes Pace hop. It is only for fun, so screen readers do not hear of it.
    val sounds = LocalSounds.current
    val hops = remember { mutableIntStateOf(0) }
    val hop = remember { Animatable(0f) }
    LaunchedEffect(hops.intValue) { if (hops.intValue > 0) { hop.snapTo(0f); hop.animateTo(1f, tween(620, easing = LinearEasing)); hop.snapTo(0f) } }
    val time = remember(doing) { Animatable(0f) }
    LaunchedEffect(doing) {
        if (doing == Doing.STAND) return@LaunchedEffect
        withInfiniteAnimationFrameNanos { }
        val end = if (doing == Doing.READ) READING else 1.8f
        while (true) {
            delay(if (doing == Doing.READ) 900 else 500)
            time.animateTo(end, tween((end * 1_000).toInt(), easing = LinearEasing))
            time.snapTo(0f) // Looks the same as the end.
            delay(if (doing == Doing.READ) 1_400 else 2_600)
        }
    }
    val slow = if (mood == Mood.THINK || mood == Mood.SLEEP) {
        rememberInfiniteTransition(label = "slow").animateFloat(0f, 1f, infiniteRepeatable(tween(1_300), RepeatMode.Reverse), label = "slow")
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val tap = if (size < 60.dp) Modifier else Modifier.pointerInput(sounds) { detectTapGestures { sounds.play(Sound.JUMP, 0); hops.intValue++ } }
    Canvas(modifier.size(size).then(tap)) {
        val r = this.size.minDimension * 0.3f
        val middle = center + Offset(0f, r * 0.14f)
        val jump = Hop(if (hop.value > 0f) hop.value else 0f)
        val lift = maxOf(if (mood == Mood.CHEER) move.value * 0.55f else 0f, jump.lift)
        // Long in the air, flat on the ground between two jumps.
        val squash = if (hop.value > 0f) jump.squash else if (mood == Mood.CHEER && move.isRunning) 0.07f - move.value * 0.13f else 0f
        val ground = Offset(middle.x, middle.y + r * 1.36f)
        drawOval(Color.Black.copy(alpha = 0.14f), ground - Offset(r * (0.8f - lift * 0.5f), 0f), Size(r * (1.6f - lift), r * 0.24f))
        val pose = when (doing) {
            Doing.READ -> reading(time.value, mood, lids, lift, squash)
            Doing.WAVE -> {
                val swing = sin(time.value / 1.8f * 18.85f)
                Pose(mood, lids, lift = lift, squash = squash, smile = 1f, wave = swing, tilt = 4f + swing * 1.5f, ears = swing * 0.4f)
            }
            Doing.STAND -> Pose(
                mood, lids, step = if (mood == Mood.CHEER) move.value * 0.5f else 0f, lift = lift, squash = squash, smile = 0.7f,
                ears = if (mood == Mood.SORRY) move.value else slow.value * 0.5f + move.value * 0.6f,
                tilt = if (mood == Mood.SORRY) move.value * 6f else slow.value * 3f, prop = held,
            )
        }
        drawPace(middle, r, pose)
        if (mood == Mood.SLEEP) {
            repeat(2) { i ->
                val s = r * (0.26f + i * 0.12f)
                val at = center + Offset(r * (1.1f + i * 0.36f), -r * (0.75f + i * 0.5f) - slow.value * r * 0.15f)
                val z = Path().apply { moveTo(at.x, at.y); lineTo(at.x + s, at.y); lineTo(at.x, at.y + s); lineTo(at.x + s, at.y + s) }
                drawPath(z, Kind.CARDS.bright, alpha = 0.5f + 0.4f * slow.value, style = Stroke(r * 0.09f, cap = StrokeCap.Round))
            }
        }
    }
}

/** The face of Pace in a circle, for small places. */
@Composable
fun PaceFace(size: Dp, modifier: Modifier = Modifier, back: Color = Color(0xFFFFE9DC), mood: Mood = Mood.CALM) {
    val lids by blink()
    Canvas(modifier.size(size).clip(CircleShape).background(back)) {
        val r = this.size.minDimension * 0.36f
        drawPace(center + Offset(0f, r * 0.42f), r, Pose(mood, lids, smile = 0.7f))
    }
}

/** Pace says one line. */
@Composable
fun PaceSays(text: String, mood: Mood = Mood.CALM) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Pace(mood, 76.dp)
    Surface(shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), color = Kind.CARDS.wash) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** A progress bar with Pace running at its tip. */
@Composable
fun RunBar(progress: Float, color: Color) {
    val shown by grow(progress.coerceIn(0f, 1f), wait = 0)
    val lids by blink()
    if (!LocalLook.current.showsPace) return Bar(progress, color, wait = 0)
    val rest = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxWidth().height(40.dp).starGoal(progress)) {
        val r = 11.dp.toPx()
        val thick = 10.dp.toPx()
        val top = size.height - thick
        val tip = r * 1.3f + (size.width - r * 2.6f) * shown
        val round = CornerRadius(thick)
        drawRoundRect(rest, Offset(0f, top), Size(size.width, thick), round)
        if (shown > 0) drawRoundRect(color, Offset(0f, top), Size(tip, thick), round)
        val moving = abs(progress - shown) > 0.002f
        val step = if (moving) sin(shown * size.width / r * 1.6f) else 0f
        drawPace(Offset(tip, top - r * 1.5f), r, if (progress >= 1f) Mood.CHEER else Mood.CALM, lids, step, abs(step) * 0.25f)
    }
}

/** The topics as a track: one dot for each, a flag at the end, and Pace at the last one that is done. After a finished topic Pace runs on to the next dot. */
@Composable
fun TopicRun(done: Int, all: Int) {
    // What the student has seen already. A topic is finished on another page, so the run waits until this one is back.
    var seen by rememberSaveable { mutableIntStateOf(done) }
    val place = remember { Animatable(seen.toFloat()) }
    val party = remember { Animatable(1f) }
    LaunchedEffect(done) {
        if (place.value == done.toFloat()) return@LaunchedEffect
        delay(450)
        place.animateTo(done.toFloat(), tween(1_100, easing = FastOutSlowInEasing))
        seen = done
        party.snapTo(0f)
        party.animateTo(1f, tween(700))
    }
    val colors = MaterialTheme.colorScheme
    val lids by blink()
    val showsPace = LocalLook.current.showsPace
    Canvas(Modifier.fillMaxWidth().height(if (showsPace) 40.dp else 14.dp)) {
        val thick = 6.dp.toPx()
        val r = 11.dp.toPx()
        val line = size.height - 5.dp.toPx()
        val from = if (showsPace) r else thick
        val to = size.width - 14.dp.toPx()
        fun x(topic: Float) = from + (to - from) * topic / all
        val at = place.value
        drawLine(colors.outlineVariant, Offset(from, line), Offset(to, line), thick, StrokeCap.Round)
        if (at > 0f) drawLine(CardLevel.MASTERED.bright, Offset(from, line), Offset(x(at), line), thick, StrokeCap.Round)
        if (all <= 20) for (topic in 1 until all) drawCircle(if (topic <= at) Color.White else colors.onSurfaceVariant.copy(alpha = 0.45f), 1.5.dp.toPx(), Offset(x(topic.toFloat()), line))
        // The flag at the end.
        val pole = Offset(to, line)
        drawLine(colors.onSurfaceVariant, pole, pole - Offset(0f, 21.dp.toPx().coerceAtMost(line)), 2.dp.toPx(), StrokeCap.Round)
        if (showsPace) {
            val top = line - 21.dp.toPx()
            drawPath(Path().apply { moveTo(to, top); lineTo(to + 12.dp.toPx(), top + 4.5.dp.toPx()); lineTo(to, top + 9.dp.toPx()); close() }, if (at >= all) CardLevel.MASTERED.bright else colors.vivid)
            val moving = place.isRunning && at != place.targetValue
            val step = if (moving) sin(x(at) / r * 1.9f) else 0f
            val hop = if (party.value < 1f) abs(sin(party.value * PI.toFloat() * 2)) * (1 - party.value) * 0.5f else 0f
            val center = Offset(x(at).coerceAtMost(to - r * 1.05f), line - r * 1.55f)
            if (party.value < 1f) repeat(8) { i ->
                val turn = i * PI.toFloat() / 4 + 0.4f
                drawCircle(CHALKS[i % CHALKS.size].copy(alpha = 1 - party.value), 2.dp.toPx(), center + Offset(cos(turn), sin(turn) * 0.8f) * (r * (1.1f + party.value * 1.4f)))
            }
            drawPace(center, r, if (at >= all || party.value < 1f) Mood.CHEER else Mood.CALM, lids, step, abs(step) * 0.25f + hop)
        }
    }
}

/** The small drawings that Pace makes while the AI works. Each one is a list of lines, in the order of drawing. */
private fun DrawScope.doodle(at: Int, area: Rect): List<Pair<Path, Color>> {
    val w = area.width
    val h = area.height
    fun x(part: Float) = area.left + w * part
    fun y(part: Float) = area.top + h * part
    fun line(vararg points: Pair<Float, Float>) = Path().apply { points.forEachIndexed { i, (a, b) -> if (i == 0) moveTo(x(a), y(b)) else lineTo(x(a), y(b)) } }
    fun box(l: Float, t: Float, r: Float, b: Float) = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(x(l), y(t), x(r), y(b)), CornerRadius(9.dp.toPx()))) }
    fun words(l: Float, r: Float, t: Float) = line(l to t, r to t)
    return when (at) {
        // Three steps
        0 -> listOf(
            box(0f, 0.28f, 0.26f, 0.72f) to ChalkYellow, words(0.06f, 0.2f, 0.5f) to ChalkWhite, line(0.28f to 0.5f, 0.35f to 0.5f) to ChalkWhite,
            box(0.37f, 0.28f, 0.63f, 0.72f) to ChalkBlue, words(0.43f, 0.57f, 0.5f) to ChalkWhite, line(0.65f to 0.5f, 0.72f to 0.5f) to ChalkWhite,
            box(0.74f, 0.28f, 1f, 0.72f) to ChalkPink, words(0.8f, 0.94f, 0.5f) to ChalkWhite,
        )
        // Two things next to each other
        1 -> listOf(
            line(0.5f to 0.02f, 0.5f to 0.98f) to ChalkWhite, line(0.06f to 0.26f, 0.94f to 0.26f) to ChalkWhite,
            words(0.14f, 0.36f, 0.12f) to ChalkGreen, words(0.64f, 0.86f, 0.12f) to ChalkPink,
            words(0.12f, 0.4f, 0.46f) to ChalkWhite, words(0.12f, 0.33f, 0.66f) to ChalkWhite, words(0.12f, 0.38f, 0.86f) to ChalkWhite,
            words(0.6f, 0.86f, 0.46f) to ChalkWhite, words(0.6f, 0.9f, 0.66f) to ChalkWhite, words(0.6f, 0.8f, 0.86f) to ChalkWhite,
        )
        // A graph
        2 -> listOf(
            line(0.14f to 0.04f, 0.14f to 0.92f, 0.92f to 0.92f) to ChalkWhite,
            Path().apply { moveTo(x(0.16f), y(0.86f)); cubicTo(x(0.42f), y(0.82f), x(0.44f), y(0.12f), x(0.6f), y(0.12f)); cubicTo(x(0.72f), y(0.12f), x(0.72f), y(0.6f), x(0.9f), y(0.7f)) } to ChalkYellow,
            line(0.6f to 0.2f, 0.6f to 0.9f) to ChalkBlue,
        )
        // A tree
        else -> listOf(
            box(0.36f, 0.02f, 0.64f, 0.32f) to ChalkYellow, line(0.5f to 0.34f, 0.17f to 0.62f) to ChalkWhite, line(0.5f to 0.34f, 0.5f to 0.62f) to ChalkWhite, line(0.5f to 0.34f, 0.83f to 0.62f) to ChalkWhite,
            box(0.04f, 0.64f, 0.3f, 0.94f) to ChalkBlue, box(0.37f, 0.64f, 0.63f, 0.94f) to ChalkPink, box(0.7f, 0.64f, 0.96f, 0.94f) to ChalkGreen,
        )
    }
}

private const val DOODLES = 4

/** Shown while the AI works: Pace gets the board ready, one drawing after the other. It never claims how far the AI is. */
@Composable
fun MakingScene() {
    // It begins in the middle of a drawing, for phones that show no animations.
    val time by rememberInfiniteTransition(label = "making").animateFloat(
        0.6f, DOODLES + 0.6f, infiniteRepeatable(tween(DOODLES * 3_400, easing = LinearEasing)), label = "making",
    )
    val measure = remember { PathMeasure() }
    val pace = LocalLook.current.showsPace
    Board(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(206.dp)) {
            val part = time % 1f
            val side = if (pace) 92.dp.toPx() else 22.dp.toPx()
            val area = Rect(22.dp.toPx(), 26.dp.toPx(), size.width - side, size.height - 26.dp.toPx())
            val lines = doodle(time.toInt() % DOODLES, area)
            val drawn = (part / 0.78f).coerceAtMost(1f)
            val wiped = ((part - 0.88f) / 0.12f).coerceIn(0f, 1f)
            val lengths = lines.map { (path, _) -> measure.setPath(path, false); measure.length }
            var left = lengths.sum() * drawn
            val edge = area.left - 30.dp.toPx() + (area.width + 60.dp.toPx()) * wiped
            clipRect(left = if (wiped > 0f) edge else 0f) {
                lines.forEachIndexed { i, (path, color) ->
                    if (left <= 0f) return@forEachIndexed
                    measure.setPath(path, false)
                    val now = left.coerceAtMost(lengths[i])
                    drawPath(Path().also { measure.getSegment(0f, now, it) }, color, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
                    if (now < lengths[i]) chalkTip(measure.getPosition(now), color, part * 40)
                    left -= lengths[i]
                }
            }
            if (wiped > 0f && wiped < 1f) {
                val y = area.center.y - 30.dp.toPx() + sin(wiped * 12f) * area.height * 0.3f
                drawRoundRect(Color(0xFF3B4A53), Offset(edge - 14.dp.toPx(), y), Size(16.dp.toPx(), 60.dp.toPx()), CornerRadius(4.dp.toPx()))
                drawRoundRect(Color(0xFFE3B071), Offset(edge, y), Size(12.dp.toPx(), 60.dp.toPx()), CornerRadius(4.dp.toPx()))
            }
            if (pace) drawPace(Offset(size.width - 46.dp.toPx(), size.height * 0.64f), 25.dp.toPx(), Mood.CALM, step = 0f, lift = abs(sin(time * 9.42f)) * 0.1f)
        }
    }
}

/** Facts to read during a wait, one after another. */
@Composable
fun Waiting(vararg facts: String) {
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        withInfiniteAnimationFrameNanos { }
        while (true) {
            delay(4_000)
            shown = (shown + 1) % facts.size
        }
    }
    AnimatedContent(shown, transitionSpec = { fadeIn(tween(300, 150)) togetherWith fadeOut(tween(150)) }, label = "fact") { PaceSays(facts[it]) }
}
