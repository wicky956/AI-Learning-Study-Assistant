package app.learnstead.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// What the student sees while the AI or the phone works: the board with drawings of the subject, and a big Pace who is busy with the same job.

/** The subject that is open. It decides what is drawn on the board. */
val LocalSubject = staticCompositionLocalOf { "" }

/** What is being made. [mood] and [doing] are what Pace does meanwhile. */
enum class Making(val mood: Mood, val doing: Doing = Doing.STAND) {
    TOPICS(Mood.THINK), LESSON(Mood.TEACH), QUESTIONS(Mood.THINK), READING(Mood.CALM, Doing.READ), PODCAST(Mood.LISTEN), SOLVING(Mood.THINK), GRADING(Mood.CALM, Doing.READ), LECTURE(Mood.LISTEN)
}

/** The whole scene. It never claims how far the work is. [facts] are read one after another. */
@Composable
fun MakingScene(what: Making, vararg facts: String) {
    var fact by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        withInfiniteAnimationFrameNanos { } // Automated tests stop endless animations here.
        while (true) {
            delay(5_200)
            fact++
        }
    }
    SketchBoard()
    val look = LocalLook.current
    val pace = look.showsPace
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
            if (pace) Pace(what.mood, 196.dp * (look.pace.coerceAtLeast(0.9f) / look.pace), Modifier.semantics { contentDescription = "Pace" }, what.doing, scene = fact)
            Job(what)
        }
        if (facts.isNotEmpty()) AnimatedContent(fact % facts.size, transitionSpec = { fadeIn(tween(300, 150)) togetherWith fadeOut(tween(150)) }, label = "fact") {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Surface(shape = if (pace) RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp) else RoundedCornerShape(12.dp), color = Kind.CARDS.wash) {
                    Text(facts[it], Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

// The board

/** Seconds for one drawing: the chalk draws it, it moves, then it is wiped away. */
private const val DRAW = 2.4f
private const val LIVE = 4.6f
private const val WIPE = 0.7f
private const val ROUND = DRAW + LIVE + WIPE

@Composable
private fun SketchBoard() {
    val subject = LocalSubject.current
    val sketches = remember(subject) { sketchesOf(subject) }
    val time by rememberInfiniteTransition(label = "board").animateFloat(
        0f, sketches.size * ROUND, infiniteRepeatable(tween((sketches.size * ROUND * 1_000).toInt(), easing = LinearEasing)), label = "board",
    )
    // A phone without animations stands at the end of the time. It gets a finished drawing.
    val at by remember(sketches) { derivedStateOf { (time / ROUND).toInt().let { if (it >= sketches.size) 0 else it } } }
    val measure = remember { PathMeasure() }
    Board(Modifier.fillMaxWidth().semantics { contentDescription = "Please wait" }) {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(sketches[at].name, style = chalkStyle(23f), color = ChalkYellow, maxLines = 1)
            Canvas(Modifier.fillMaxWidth().height(176.dp)) {
                val t = if (time >= sketches.size * ROUND) DRAW else time % ROUND
                val sketch = sketches[at]
                val area = Rect(18.dp.toPx(), 12.dp.toPx(), size.width - 18.dp.toPx(), size.height - 10.dp.toPx())
                // Narrow boards get a smaller drawing. The widest one reaches 0.92 to each side.
                val high = minOf(area.height, area.width / 1.86f)
                val pen = Pen(Rect(area.left, area.center.y - high / 2, area.right, area.center.y + high / 2))
                val live = (t - DRAW).coerceAtLeast(0f)
                val lines = sketch.lines(pen, live)
                val wiped = ((t - DRAW - LIVE) / WIPE).coerceIn(0f, 1f)
                val edge = area.left - 30.dp.toPx() + (area.width + 60.dp.toPx()) * wiped
                val width = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                clipRect(left = if (wiped > 0f) edge else 0f) {
                    if (t >= DRAW) lines.forEach { (path, color) -> drawPath(path, color, style = width) } else {
                        val lengths = lines.map { (path, _) -> lengthOf(path, measure) }
                        var left = lengths.sum() * (t / DRAW)
                        for ((i, line) in lines.withIndex()) {
                            if (left <= 0f) break
                            drawPart(line.first, left, line.second, width, measure)?.let { chalkTip(it, line.second, t * 12) }
                            left -= lengths[i]
                        }
                    }
                    val seen = ((t - DRAW + 0.3f) / 0.3f).coerceIn(0f, 1f)
                    if (seen > 0f) sketch.dots(pen, live).forEach { drawCircle(it.color, it.size * seen, it.at) }
                }
                if (wiped > 0f && wiped < 1f) {
                    val y = area.center.y - 30.dp.toPx() + sin(wiped * 12f) * area.height * 0.3f
                    drawRoundRect(Color(0xFF3B4A53), Offset(edge - 14.dp.toPx(), y), Size(16.dp.toPx(), 60.dp.toPx()), CornerRadius(4.dp.toPx()))
                    drawRoundRect(Color(0xFFE3B071), Offset(edge, y), Size(12.dp.toPx(), 60.dp.toPx()), CornerRadius(4.dp.toPx()))
                }
            }
        }
    }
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

// The job next to Pace

/** A small moving picture of the work: a list, a page, question cards. Nothing in it is a measure of progress. */
@Composable
private fun Job(what: Making) {
    val time by rememberInfiniteTransition(label = "job").animateFloat(0f, 1f, infiniteRepeatable(tween(JOB, easing = LinearEasing)), label = "job")
    val ink = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val sheet = MaterialTheme.colorScheme.surfaceContainerLow
    val edge = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.size(146.dp, 156.dp)) {
        // At the end of the time everything is there, for phones that show no animations.
        JobPen(this, time, ink, sheet, edge).run {
            when (what) {
                Making.TOPICS -> list()
                Making.LESSON -> page()
                Making.QUESTIONS -> cards()
                Making.READING -> scan()
                Making.PODCAST, Making.LECTURE -> sound()
                Making.SOLVING -> steps()
                Making.GRADING -> marks()
            }
        }
    }
}

private const val JOB = 5_200
private val Colors = listOf(Color(0xFFFF9F1C), Color(0xFF1083D4), Color(0xFFD73986), Color(0xFF15875A))

/** Measures in parts of a field that is 146 wide and 156 high. */
private class JobPen(private val on: DrawScope, private val t: Float, private val ink: Color, private val sheet: Color, private val edge: Color) {
    private val u = on.size.width / 146f
    private fun at(x: Float, y: Float) = Offset(x * u, y * u)
    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color = ink, wide: Float = 5f) = on.drawLine(color, at(x1, y1), at(x2, y2), wide * u, StrokeCap.Round)
    private fun part(from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** Everything fades at the end, so that the start does not jump. The last moment itself is the finished picture. */
    private val seen = if (t >= 1f) 1f else 1 - ((t - 0.93f) / 0.07f).coerceIn(0f, 1f)
    private fun paper(l: Float, top: Float, r: Float, b: Float) {
        on.drawRoundRect(edge, at(l, top + 3), Size((r - l) * u, (b - top) * u), CornerRadius(12 * u))
        on.drawRoundRect(sheet, at(l, top), Size((r - l) * u, (b - top) * u), CornerRadius(12 * u))
        on.drawRoundRect(edge, at(l, top), Size((r - l) * u, (b - top) * u), CornerRadius(12 * u), Stroke(1.5f * u))
    }
    private fun tick(x: Float, y: Float, size: Float, grow: Float, color: Color) {
        if (grow <= 0f) return
        on.drawCircle(color.copy(alpha = seen), size * u * (grow + 0.3f * sin(grow * PI.toFloat())), at(x, y))
        on.drawPath(Path().apply { at(x - size * 0.42f, y).let { moveTo(it.x, it.y) }; at(x - size * 0.1f, y + size * 0.34f).let { lineTo(it.x, it.y) }; at(x + size * 0.46f, y - size * 0.32f).let { lineTo(it.x, it.y) } },
            Color.White.copy(alpha = grow * seen), style = Stroke(size * 0.24f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    private fun pencil(x: Float, y: Float) = on.rotate(32f, at(x, y)) {
        on.drawPath(Path().apply { at(x, y).let { moveTo(it.x, it.y) }; at(x - 5, y - 11).let { lineTo(it.x, it.y) }; at(x + 5, y - 11).let { lineTo(it.x, it.y) }; close() }, Color(0xFFF2C9A0))
        on.drawRoundRect(Gold, at(x - 5, y - 46), Size(10 * u, 35 * u), CornerRadius(2 * u))
        on.drawRoundRect(Color(0xFFFF7FA0), at(x - 5, y - 53), Size(10 * u, 9 * u), CornerRadius(3 * u))
    }

    /** The topics come one after another and find their place on a path. */
    fun list() {
        paper(8f, 8f, 138f, 148f)
        repeat(4) { i ->
            val y = 32f + i * 31f
            val come = part(0.06f + i * 0.19f, 0.2f + i * 0.19f)
            if (i < 3) line(28f, y + 13, 28f, y + 18, ink.copy(alpha = 0.3f * seen * part(0.2f + i * 0.19f, 0.28f + i * 0.19f)), 3f)
            if (come > 0) {
                on.drawCircle(Colors[i].copy(alpha = come * seen), (9f + 3f * sin(come * PI.toFloat())) * u, at(28f, y))
                val x = 48f + 26f * (1 - come)
                line(x, y - 4, x + 62f - i % 2 * 16f, y - 4, ink.copy(alpha = ink.alpha * come * seen))
                line(x, y + 7, x + 40f + i % 2 * 12f, y + 7, ink.copy(alpha = ink.alpha * 0.5f * come * seen), 4f)
            }
        }
    }

    /** A page is written line by line. */
    fun page() {
        paper(12f, 8f, 134f, 148f)
        val rows = listOf(Triple(28f, 92f, 8f), Triple(28f, 118f, 5f), Triple(28f, 110f, 5f), Triple(28f, 118f, 5f), Triple(28f, 84f, 5f))
        var tip = 28f to 32f
        rows.forEachIndexed { i, (from, to, wide) ->
            val y = 32f + i * 24f
            val done = ((t - 0.04f - i * 0.17f) / 0.15f).coerceIn(0f, 1f)
            if (done > 0) {
                val end = from + (to - from) * done
                line(from, y, end, y, (if (i == 0) Colors[3] else if (i == 3) Gold else ink).let { it.copy(alpha = it.alpha * seen) }, wide)
                tip = end to y
            }
        }
        if (t < 1f) pencil(tip.first + 2, tip.second + 2 * sin(t * 160f))
    }

    /** Question cards turn over, and the right answer lights up. */
    fun cards() {
        paper(30f, 20f, 138f, 140f)
        val turn = part(0.3f, 0.44f) - part(0.9f, 1f).let { if (t >= 1f) 0f else it }
        val wide = abs(cos(turn * PI.toFloat())).coerceAtLeast(0.04f)
        on.scale(wide, 1f, at(70f, 84f)) {
            paper(12f, 30f, 128f, 148f)
            if (turn < 0.5f) {
                val y = 78f + 3f * sin(t * 30f)
                on.drawPath(Path().apply { at(54f, y - 8).let { moveTo(it.x, it.y) }; cubicTo(54 * u, (y - 34) * u, 90 * u, (y - 32) * u, 86 * u, (y - 7) * u); quadraticTo(84 * u, (y + 4) * u, 70 * u, (y + 12) * u) }, Colors[1], style = Stroke(10 * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                on.drawCircle(Colors[1], 6.5f * u, at(70f, y + 31))
            } else repeat(3) { i ->
                val y = 56f + i * 32f
                val right = i == 1
                val found = if (right) part(0.56f, 0.66f) else 0f
                on.drawRoundRect(if (found > 0) Colors[3].copy(alpha = 0.2f * found) else ink.copy(alpha = 0.1f), at(24f, y - 12), Size(92 * u, 24 * u), CornerRadius(8 * u))
                line(56f, y, 100f - i * 7f, y)
                on.drawCircle(ink, 7 * u, at(39f, y), style = Stroke(2 * u))
                if (right) tick(39f, y, 9f, found, Colors[3])
            }
        }
    }

    /** A light goes down the page and up again. */
    fun scan() {
        paper(12f, 8f, 134f, 148f)
        val way = 0.5f - 0.5f * cos(t * 4 * PI.toFloat())
        val y = 18f + 120f * way
        repeat(6) { i ->
            val row = 30f + i * 21f
            val near = (1 - abs(row - y) / 16f).coerceIn(0f, 1f)
            line(28f, row, if (i % 3 == 2) 86f else 118f, row, androidx.compose.ui.graphics.lerp(ink, Colors[3], near), if (i == 0) 8f else 5f)
        }
        on.drawRoundRect(Colors[3].copy(alpha = 0.16f), at(6f, y - 11), Size(134 * u, 22 * u), CornerRadius(8 * u))
        line(8f, y, 138f, y, Colors[3], 4f)
    }

    /** A microphone with the waves of a voice. */
    fun sound() {
        on.drawRoundRect(Colors[2], at(56f, 8f), Size(34 * u, 62 * u), CornerRadius(17 * u))
        repeat(3) { line(64f, 26f + it * 12f, 76f, 26f + it * 12f, Color.White.copy(alpha = 0.6f), 3f) }
        on.drawArc(ink, 0f, 180f, false, at(44f, 26f), Size(58 * u, 58 * u), style = Stroke(5 * u, cap = StrokeCap.Round))
        line(73f, 84f, 73f, 96f)
        line(58f, 97f, 88f, 97f)
        repeat(11) { i ->
            // Whole turns in one round, so the end fits the start.
            val high = 5f + 15f * abs(sin(t * 2 * PI.toFloat() * (3 + i % 3) + i * 1.1f)) * (1 - abs(i - 5) / 8f)
            line(13f + i * 12f, 128f - high, 13f + i * 12f, 128f + high, Colors[i % 4], 6f)
        }
    }

    /** One step leads to the next, and the last one is the answer. */
    fun steps() {
        repeat(3) { i ->
            val y = 30f + i * 47f
            val come = part(0.05f + i * 0.27f, 0.17f + i * 0.27f)
            if (i < 2) line(28f, y + 18, 28f, y + 18 + 11f * part(0.2f + i * 0.27f, 0.3f + i * 0.27f).coerceAtLeast(0.01f), ink.copy(alpha = ink.alpha * seen * part(0.2f + i * 0.27f, 0.22f + i * 0.27f)), 4f)
            on.drawCircle(ink.copy(alpha = 0.16f), 15 * u, at(28f, y))
            if (come <= 0f) return@repeat
            if (i == 2) tick(28f, y, 16f, come, Colors[3]) else {
                on.drawCircle(Colors[i].copy(alpha = seen), 15 * u * (come + 0.25f * sin(come * PI.toFloat())), at(28f, y))
                if (i == 0) line(28f, y - 6, 28f, y + 6, Color.White.copy(alpha = come * seen), 4f)
                else listOf(listOf(22f, -4f, 28f, -7f), listOf(28f, -7f, 33f, -3f), listOf(33f, -3f, 23f, 7f), listOf(23f, 7f, 34f, 7f)).forEach { (a, b, c, d) -> line(a, y + b, c, y + d, Color.White.copy(alpha = come * seen), 3.5f) }
            }
            val end = 56f + (if (i == 2) 54f else 78f - i * 12f) * ((t - 0.12f - i * 0.27f) / 0.15f).coerceIn(0f, 1f)
            line(56f, y - 5, end, y - 5, (if (i == 2) Colors[3] else ink).let { it.copy(alpha = it.alpha * seen) }, if (i == 2) 8f else 5f)
            if (i < 2) line(56f, y + 8, 56f + (end - 56f) * 0.6f, y + 8, ink.copy(alpha = ink.alpha * 0.5f * seen), 4f)
        }
    }

    /** Ticks appear next to the answers. */
    fun marks() {
        paper(12f, 8f, 134f, 148f)
        repeat(4) { i ->
            val y = 32f + i * 31f
            line(28f, y - 4, 92f - i % 2 * 14f, y - 4)
            line(28f, y + 7, 74f + i % 2 * 12f, y + 7, ink.copy(alpha = ink.alpha * 0.5f), 4f)
            tick(114f, y, 11f, part(0.1f + i * 0.19f, 0.2f + i * 0.19f), Colors[3])
        }
    }
}
