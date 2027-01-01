package app.learnstead.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// The drawings on the board while the AI works. Each subject has its own. First the chalk draws one, then it moves.

class Dot(val at: Offset, val size: Float, val color: Color)

/** [lines] and [dots] get the time since the drawing was finished, in seconds. At 0 nothing has moved yet. */
class BoardSketch(val name: String, val lines: Pen.(Float) -> List<Pair<Path, Color>>, val dots: Pen.(Float) -> List<Dot> = { emptyList() })

private const val ROUND = 2 * PI.toFloat()

/** Measures from the middle of the board. 1 is the height of the drawing, so circles stay round on every phone. */
class Pen(private val area: Rect) {
    fun at(x: Float, y: Float) = Offset(area.center.x + x * area.height, area.center.y + y * area.height)
    fun line(vararg points: Pair<Float, Float>) = Path().apply { points.forEachIndexed { i, (x, y) -> at(x, y).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
    fun shape(vararg points: Pair<Float, Float>) = line(*points, points.first())
    fun box(l: Float, t: Float, r: Float, b: Float) = shape(l to t, r to t, r to b, l to b)
    /** A turn of a circle or an oval. [turn] leans the whole oval. */
    fun oval(x: Float, y: Float, w: Float, h: Float = w, from: Float = 0f, to: Float = 1f, turn: Float = 0f) =
        curve(0f, 1f, 40) { k -> around(x, y, w, h, from + (to - from) * k, turn) }
    fun around(x: Float, y: Float, w: Float, h: Float, part: Float, turn: Float = 0f): Pair<Float, Float> {
        val a = cos(part * ROUND) * w
        val b = sin(part * ROUND) * h
        return x + a * cos(turn) - b * sin(turn) to y + a * sin(turn) + b * cos(turn)
    }
    fun curve(from: Float, to: Float, steps: Int = 32, f: (Float) -> Pair<Float, Float>) = Path().apply {
        for (i in 0..steps) f(from + (to - from) * i / steps).let { (x, y) -> at(x, y) }.let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
    }
    fun arrow(x1: Float, y1: Float, x2: Float, y2: Float) = line(x1 to y1, x2 to y2).apply {
        val length = kotlin.math.hypot(x2 - x1, y2 - y1)
        val ux = (x2 - x1) / length * 0.07f
        val uy = (y2 - y1) / length * 0.07f
        at(x2 - ux - uy * 0.7f, y2 - uy + ux * 0.7f).let { moveTo(it.x, it.y) }
        at(x2, y2).let { lineTo(it.x, it.y) }
        at(x2 - ux + uy * 0.7f, y2 - uy - ux * 0.7f).let { lineTo(it.x, it.y) }
    }
    fun dot(p: Pair<Float, Float>, size: Float, color: Color) = Dot(at(p.first, p.second), size * area.height, color)
    /** A place on a way through [points], from 0 to 1. */
    fun along(part: Float, vararg points: Pair<Float, Float>): Pair<Float, Float> {
        val t = (part.mod(1f)) * (points.size - 1)
        val i = t.toInt().coerceAtMost(points.size - 2)
        val (a, b) = points[i] to points[i + 1]
        return a.first + (b.first - a.first) * (t - i) to a.second + (b.second - a.second) * (t - i)
    }
}

private val cell = BoardSketch("A living cell", { t ->
    val w = 0.02f * sin(t * 2.2f)
    val drift = 0.05f * sin(t * 1.3f)
    listOf(
        oval(0f, 0f, 0.74f + w, 0.46f - w) to ChalkGreen, oval(-0.1f + drift / 2, 0.02f, 0.2f) to ChalkYellow, oval(-0.1f + drift / 2, 0.02f, 0.07f) to ChalkYellow,
        oval(0.38f, -0.16f + drift, 0.17f, 0.08f, turn = 0.4f) to ChalkPink, curve(-0.11f, 0.11f) { x -> 0.38f + x to -0.16f + drift + 0.4f * x + 0.035f * sin(x * 70) } to ChalkPink,
        oval(0.32f, 0.22f - drift, 0.15f, 0.07f, turn = -0.5f) to ChalkPink, oval(-0.48f, -0.12f - drift, 0.08f) to ChalkBlue, oval(-0.44f, 0.18f + drift, 0.06f) to ChalkBlue,
    )
})

private val dna = BoardSketch("DNA", { t ->
    fun strand(side: Int) = curve(-0.85f, 0.85f, 60) { x -> x to side * 0.34f * sin(x * 6.4f + t * 2.4f) }
    listOf(strand(1) to ChalkBlue, strand(-1) to ChalkPink) + (0..12).map { i ->
        val x = -0.78f + i * 0.13f
        val y = 0.34f * sin(x * 6.4f + t * 2.4f)
        line(x to y, x to -y) to if (i % 2 == 0) ChalkYellow else ChalkWhite
    }
})

private val heart = BoardSketch("The heartbeat", { t ->
    val beat = 1f + 0.1f * (sin(t * 7f).coerceAtLeast(0f)).let { it * it }
    fun pulse(x: Float) = when (val k = ((x + 0.9f) * 1.6f).mod(1f)) { in 0.4f..0.47f -> -(k - 0.4f) * 4.5f; in 0.47f..0.57f -> -0.31f + (k - 0.47f) * 5f; in 0.57f..0.64f -> 0.19f - (k - 0.57f) * 2.7f; else -> 0f }
    listOf(
        curve(0f, ROUND, 48) { a -> val s = sin(a); 0.022f * beat * 16 * s * s * s to -0.1f - 0.022f * beat * (13 * cos(a) - 5 * cos(2 * a) - 2 * cos(3 * a) - cos(4 * a)) } to ChalkPink,
        curve(-0.9f, 0.9f, 120) { x -> x to 0.36f + pulse(x) * 0.5f } to ChalkWhite,
    )
}, { t -> listOf(dot((-0.9f + (t * 0.55f).mod(1.8f)) to 0.36f, 0.03f, ChalkYellow)) })

private val atom = BoardSketch("An atom", { _ ->
    listOf(oval(0f, 0f, 0.09f) to ChalkYellow) + listOf(0f, 1.05f, 2.1f).mapIndexed { i, turn -> oval(0f, 0f, 0.48f, 0.17f, turn = turn) to listOf(ChalkBlue, ChalkPink, ChalkGreen)[i] }
}, { t -> listOf(0f, 1.05f, 2.1f).mapIndexed { i, turn -> dot(around(0f, 0f, 0.48f, 0.17f, t * 0.45f + i * 0.33f, turn), 0.04f, ChalkWhite) } + dot(0f to 0f, 0.06f, ChalkYellow) })

private val flask = BoardSketch("A reaction", { t ->
    listOf(
        line(-0.1f to -0.46f, -0.1f to -0.12f, -0.38f to 0.44f, 0.38f to 0.44f, 0.1f to -0.12f, 0.1f to -0.46f) to ChalkWhite, line(-0.15f to -0.46f, 0.15f to -0.46f) to ChalkWhite,
        curve(-0.24f, 0.24f) { x -> x to 0.16f + 0.025f * sin(x * 22 + t * 5) } to ChalkBlue,
    )
}, { t -> List(7) { i -> val k = (t * 0.5f + i / 7f).mod(1f); dot(0.18f * sin(i * 2.4f) * (1 - k * 0.6f) + 0.02f * sin(t * 6 + i) to 0.4f - k * (if (i % 2 == 0) 0.75f else 0.28f), 0.018f + 0.018f * k, listOf(ChalkGreen, ChalkPink, ChalkYellow)[i % 3]) } })

private val water = BoardSketch("Water, H2O", { t ->
    val a = 0.9f + 0.1f * sin(t * 5)
    val r = 0.5f + 0.03f * sin(t * 8)
    val (x, y) = r * sin(a) to r * cos(a)
    listOf(
        oval(0f, -0.14f, 0.2f) to ChalkPink, oval(-x, -0.14f + y, 0.13f) to ChalkBlue, oval(x, -0.14f + y, 0.13f) to ChalkBlue,
        line(-0.2f * sin(a) to -0.14f + 0.2f * cos(a), -x * 0.74f to -0.14f + y * 0.74f) to ChalkWhite, line(0.2f * sin(a) to -0.14f + 0.2f * cos(a), x * 0.74f to -0.14f + y * 0.74f) to ChalkWhite,
        oval(0f, -0.14f, 0.08f, 0.09f) to ChalkWhite,
    )
})

private val pendulum = BoardSketch("A pendulum", { t ->
    val a = 0.75f * cos(t * 3f)
    val (x, y) = 0.72f * sin(a) to -0.42f + 0.72f * cos(a)
    listOf(line(-0.3f to -0.42f, 0.3f to -0.42f) to ChalkWhite, line(0f to -0.42f, x * 0.875f to -0.42f + (y + 0.42f) * 0.875f) to ChalkBlue, oval(x, y, 0.09f) to ChalkYellow, curve(-0.85f, 0.85f) { k -> 0.86f * sin(k) to -0.42f + 0.86f * cos(k) } to ChalkPink)
})

private val wave = BoardSketch("A wave", { t ->
    listOf(
        arrow(-0.88f, 0f, 0.9f, 0f) to ChalkWhite, arrow(-0.88f, 0.42f, -0.88f, -0.44f) to ChalkWhite,
        curve(-0.86f, 0.8f, 80) { x -> x to -0.28f * sin((x + 0.86f) * 9f - t * 4) } to ChalkBlue,
    )
}, { t -> listOf(dot(0.2f to -0.28f * sin(1.06f * 9f - t * 4), 0.04f, ChalkYellow)) })

private val circuit = BoardSketch("A circuit", { t ->
    val glow = 0.17f + 0.02f * abs(sin(t * 5))
    listOf(
        line(-0.08f to 0.38f, -0.7f to 0.38f, -0.7f to -0.3f, -0.12f to -0.3f) to ChalkWhite, line(0.12f to -0.3f, 0.7f to -0.3f, 0.7f to 0.38f, 0.02f to 0.38f) to ChalkWhite,
        line(-0.08f to 0.26f, -0.08f to 0.5f) to ChalkBlue, line(0.02f to 0.31f, 0.02f to 0.45f) to ChalkBlue, oval(0f, -0.3f, 0.12f) to ChalkYellow, line(-0.08f to -0.38f, 0.08f to -0.22f) to ChalkYellow, line(0.08f to -0.38f, -0.08f to -0.22f) to ChalkYellow,
    ) + listOf(0.6f, 0.7f, 0.8f, 0.9f).map { k -> val (c, s) = cos(k * ROUND) to sin(k * ROUND); line(c * glow to -0.3f + s * glow, c * (glow + 0.05f) to -0.3f + s * (glow + 0.05f)) to ChalkYellow }
}, { t -> List(6) { i -> dot(along(t * 0.22f + i / 6f, 0.02f to 0.38f, 0.7f to 0.38f, 0.7f to -0.3f, -0.7f to -0.3f, -0.7f to 0.38f, 0.02f to 0.38f), 0.026f, ChalkPink) } })

private val parabola = BoardSketch("A graph", { _ ->
    listOf(arrow(-0.8f, 0.34f, 0.84f, 0.34f) to ChalkWhite, arrow(0f, 0.48f, 0f, -0.48f) to ChalkWhite, curve(-0.62f, 0.62f) { x -> x to 0.3f - x * x * 1.9f } to ChalkYellow)
}, { t -> val x = 0.6f * sin(t * 1.8f); val y = 0.3f - x * x * 1.9f; listOf(dot(x to y, 0.045f, ChalkPink), dot(x to 0.34f, 0.025f, ChalkBlue), dot(0f to y, 0.025f, ChalkBlue)) })

private val triangle = BoardSketch("a² + b² = c²", { t ->
    val lean = 0.22f * sin(t * 1.4f)
    val (a, b, c) = Triple(-0.4f to 0.36f, 0.5f to 0.36f, -0.4f to -0.34f + lean)
    listOf(shape(a, b, c) to ChalkYellow, line(-0.4f to 0.25f, -0.29f to 0.25f, -0.29f to 0.36f) to ChalkWhite, oval(0.5f, 0.36f, 0.2f, from = 0.5f, to = 0.5f + kotlin.math.atan2(0.7f - lean, 0.9f) / ROUND) to ChalkPink)
}, { t -> listOf(dot(along(t * 0.3f, -0.4f to 0.36f, 0.5f to 0.36f, -0.4f to -0.34f + 0.22f * sin(t * 1.4f), -0.4f to 0.36f), 0.03f, ChalkBlue)) })

private val circle = BoardSketch("Circle and sine", { t ->
    val (x, y) = around(-0.5f, 0f, 0.36f, 0.36f, -t * 0.35f)
    listOf(oval(-0.5f, 0f, 0.36f) to ChalkBlue, line(-0.5f to 0f, x to y) to ChalkYellow, curve(0f, 0.9f, 60) { k -> k to 0.36f * sin((-t * 0.35f + k * 0.8f) * ROUND) } to ChalkPink)
}, { t -> val p = around(-0.5f, 0f, 0.36f, 0.36f, -t * 0.35f); listOf(dot(p, 0.035f, ChalkYellow), dot(0f to p.second, 0.035f, ChalkYellow)) })

private val castle = BoardSketch("Old kingdoms", { t ->
    val teeth = (0..8).flatMap { i -> val x = -0.27f + i * 0.06f; val y = if (i % 2 == 0) -0.06f else 0f; listOf(x to y, x + 0.06f to y) }.toTypedArray()
    listOf(
        line(-0.27f to 0.42f, *teeth, 0.27f to 0.42f) to ChalkWhite, line(-0.27f to 0.42f, -0.5f to 0.42f, -0.5f to -0.18f, -0.27f to -0.18f, -0.27f to 0f) to ChalkBlue, line(0.27f to 0.42f, 0.5f to 0.42f, 0.5f to -0.18f, 0.27f to -0.18f, 0.27f to 0f) to ChalkBlue,
        curve(0.5f, 1f) { k -> around(0f, 0.26f, 0.09f, 0.12f, k) } to ChalkYellow, line(-0.09f to 0.26f, -0.09f to 0.42f, 0.09f to 0.42f, 0.09f to 0.26f) to ChalkYellow,
    ) + listOf(-0.385f, 0.385f).flatMap { x -> listOf(line(x to -0.18f, x to -0.46f) to ChalkWhite, curve(0f, 0.2f) { k -> x + k to -0.45f + 0.02f * sin(k * 30 - t * 8) * k * 8 } to ChalkPink, curve(0f, 0.2f) { k -> x + k to -0.34f + 0.02f * sin(k * 30 - t * 8) * k * 8 } to ChalkPink) }
})

private val timeline = BoardSketch("Through the years", { t ->
    val now = (t * 0.28f).mod(1.15f)
    listOf(arrow(-0.88f, 0.12f, 0.9f, 0.12f) to ChalkWhite) + listOf(-0.66f, -0.24f, 0.18f, 0.6f).mapIndexed { i, x ->
        val pop = if (t > 0 && abs(-0.88f + now * 1.7f - x) < 0.12f) 0.05f else 0f
        oval(x, 0.12f, 0.045f + pop / 2) to ChalkYellow to (box(x - 0.14f - pop / 2, -0.34f - pop, x + 0.14f + pop / 2, -0.1f) to listOf(ChalkBlue, ChalkPink, ChalkGreen, ChalkYellow)[i]) to (line(x - 0.08f to -0.22f - pop / 2, x + 0.08f to -0.22f - pop / 2) to ChalkWhite)
    }.flatMap { (two, c) -> listOf(two.first, two.second, c) }
}, { t -> listOf(dot((-0.88f + (t * 0.28f).mod(1.15f) * 1.7f).coerceAtMost(0.86f) to 0.12f, 0.035f, ChalkPink)) })

private val hourglass = BoardSketch("Time passes", { t ->
    val sand = (t / 4f).mod(1f)
    listOf(
        line(-0.3f to -0.46f, 0.3f to -0.46f) to ChalkYellow, line(-0.3f to 0.46f, 0.3f to 0.46f) to ChalkYellow,
        line(-0.24f to -0.46f, -0.24f to -0.3f, -0.03f to 0f, -0.24f to 0.3f, -0.24f to 0.46f) to ChalkWhite, line(0.24f to -0.46f, 0.24f to -0.3f, 0.03f to 0f, 0.24f to 0.3f, 0.24f to 0.46f) to ChalkWhite,
        (0.16f * (1 - sand) + 0.04f).let { line(-it to -0.3f + 0.16f * sand, it to -0.3f + 0.16f * sand) } to ChalkPink, curve(-0.2f, 0.2f) { x -> x to 0.45f - (0.04f + 0.18f * sand) * (1 - x * x * 25) } to ChalkPink,
    )
}, { t -> List(5) { i -> dot(0f to -0.05f + (t * 1.1f + i / 5f).mod(1f) * 0.36f, 0.014f, ChalkPink) } })

private val globe = BoardSketch("The Earth", { t ->
    listOf(oval(0f, 0f, 0.44f) to ChalkBlue, oval(0f, 0f, 0.44f, 0.1f, 0f, 0.5f) to ChalkWhite, line(-0.38f to -0.22f, 0.38f to -0.22f) to ChalkWhite, line(-0.38f to 0.24f, 0.38f to 0.24f) to ChalkWhite) +
        (0..3).map { i -> val turn = cos((t * 0.5f + i * 0.785f + 0.4f).mod(PI.toFloat())); curve(-0.25f, 0.25f) { k -> 0.44f * turn * cos(k * ROUND) to 0.44f * sin(k * ROUND) } to ChalkGreen }
}, { t ->
    val (x, y) = around(0f, 0f, 0.72f, 0.2f, t * 0.25f, -0.3f)
    // The moon is hidden behind the Earth for a while.
    if ((t * 0.25f).mod(1f) > 0.5f && kotlin.math.hypot(x, y) < 0.47f) emptyList() else listOf(dot(x to y, 0.06f, ChalkYellow))
})

private val rain = BoardSketch("The water cycle", { t ->
    val drift = 0.03f * sin(t * 1.5f)
    listOf(
        line(-0.9f to 0.3f, -0.52f to -0.2f, -0.34f to 0.02f, -0.18f to -0.12f, 0.16f to 0.3f) to ChalkGreen, curve(0.16f, 0.9f) { x -> x to 0.32f + 0.02f * sin(x * 30 + t * 4) } to ChalkBlue,
        curve(0f, 1f, 50) { k -> val a = k * ROUND; val bump = 1 + 0.16f * abs(sin(a * 2.5f)); -0.1f + drift + 0.19f * bump * cos(a) to -0.34f + 0.09f * bump * sin(a) } to ChalkWhite,
        oval(0.66f, -0.3f, 0.1f) to ChalkYellow, arrow(0.46f, 0.2f, 0.34f, -0.16f) to ChalkPink,
    ) + (0..7).map { i -> val a = i / 8f + t * 0.05f; line(around(0.66f, -0.3f, 0.14f, 0.14f, a), around(0.66f, -0.3f, 0.19f, 0.19f, a)) to ChalkYellow }
}, { t -> List(6) { i -> val k = (t * 0.9f + i * 0.37f).mod(1f); dot(-0.22f + i * 0.05f + drift(t) to -0.22f + k * 0.34f, 0.016f, ChalkBlue) } + List(3) { i -> val k = (t * 0.4f + i / 3f).mod(1f); dot(0.56f - 0.1f * k to 0.24f - k * 0.4f, 0.014f, ChalkWhite) } })
private fun drift(t: Float) = 0.03f * sin(t * 1.5f)

private val compass = BoardSketch("Finding the way", { t ->
    val a = 0.5f * sin(t * 1.9f) + 0.5f
    val (s, c) = sin(a) to cos(a)
    listOf(oval(0f, 0f, 0.44f) to ChalkWhite, oval(0f, 0f, 0.37f) to ChalkBlue) + (0..3).map { i -> line(around(0f, 0f, 0.3f, 0.3f, i / 4f), around(0f, 0f, 0.37f, 0.37f, i / 4f)) to ChalkWhite } + listOf(
        line(-0.07f * c to -0.07f * s, 0.29f * s to -0.29f * c, 0.07f * c to 0.07f * s) to ChalkPink, line(-0.07f * c to -0.07f * s, -0.29f * s to 0.29f * c, 0.07f * c to 0.07f * s) to ChalkYellow,
    )
})

private val sales = BoardSketch("Growing sales", { t ->
    val highs = listOf(0.2f, 0.32f, 0.28f, 0.5f, 0.66f)
    fun high(i: Int) = highs[i] * (1 + 0.12f * sin(t * 2.4f - i * 0.8f) - 0.12f * sin(-i * 0.8f))
    listOf(line(-0.74f to -0.46f, -0.74f to 0.42f, 0.8f to 0.42f) to ChalkWhite) + highs.indices.map { i -> box(-0.6f + i * 0.27f, 0.42f - high(i), -0.42f + i * 0.27f, 0.42f) to listOf(ChalkBlue, ChalkGreen)[i % 2] } +
        (arrow(-0.6f, -0.02f, 0.62f, -0.42f) to ChalkYellow)
})

private val market = BoardSketch("Supply and demand", { t ->
    val s = 0.14f * sin(t * 1.6f)
    listOf(
        line(-0.6f to -0.46f, -0.6f to 0.42f, 0.66f to 0.42f) to ChalkWhite, line(-0.46f + s to -0.34f, 0.42f + s to 0.32f) to ChalkPink, line(-0.46f to 0.32f, 0.42f to -0.34f) to ChalkBlue,
    )
}, { t -> val s = 0.14f * sin(t * 1.6f); listOf(dot(-0.02f + s / 2 to -0.01f - s * 0.375f, 0.045f, ChalkYellow)) })

private val trade = BoardSketch("Money moves", { _ ->
    listOf(
        line(-0.84f to -0.06f, -0.84f to 0.34f, -0.44f to 0.34f, -0.44f to -0.06f) to ChalkBlue, line(-0.9f to -0.06f, -0.84f to -0.26f, -0.44f to -0.26f, -0.38f to -0.06f, -0.9f to -0.06f) to ChalkPink, box(-0.7f, 0.1f, -0.58f, 0.34f) to ChalkWhite,
        oval(0.64f, -0.14f, 0.11f) to ChalkYellow, curve(0.5f, 1f) { k -> around(0.64f, 0.34f, 0.2f, 0.34f, k) } to ChalkYellow,
        curve(-0.34f, 0.4f) { x -> x to -0.2f - 0.2f * (1 - ((x - 0.03f) / 0.37f).let { it * it }) } to ChalkWhite, curve(-0.34f, 0.4f) { x -> x to 0.2f + 0.2f * (1 - ((x - 0.03f) / 0.37f).let { it * it }) } to ChalkWhite,
    )
}, { t -> List(2) { i -> val x = 0.4f - (t * 0.4f + i * 0.5f).mod(1f) * 0.74f; dot(x to -0.2f - 0.2f * (1 - ((x - 0.03f) / 0.37f).let { it * it }), 0.045f, ChalkYellow) } + List(2) { i -> val x = -0.34f + (t * 0.4f + i * 0.5f).mod(1f) * 0.74f; dot(x to 0.2f + 0.2f * (1 - ((x - 0.03f) / 0.37f).let { it * it }), 0.045f, ChalkGreen) } })

private val NODES = arrayOf(-0.68f to -0.24f, -0.68f to 0.28f, 0.68f to -0.24f, 0.68f to 0.28f)
private val network = BoardSketch("A network", { _ ->
    NODES.mapIndexed { i, (x, y) -> line((if (x < 0) -0.14f else 0.14f) to y * 0.3f, (if (x < 0) -0.51f else 0.51f) to y) to ChalkWhite to (box(x - 0.17f, y - 0.12f, x + 0.17f, y + 0.1f) to listOf(ChalkBlue, ChalkPink, ChalkGreen, ChalkYellow)[i]) to (line(x - 0.1f to y + 0.16f, x + 0.1f to y + 0.16f) to ChalkWhite) }
        .flatMap { (two, c) -> listOf(two.second, c, two.first) } + (box(-0.14f, -0.12f, 0.14f, 0.12f) to ChalkYellow) + (line(-0.06f to 0f, 0.06f to 0f) to ChalkWhite)
}, { t -> List(4) { i -> val (a, b) = NODES[i] to NODES[3 - i]; dot(along(t * 0.4f + i * 0.25f, a.first * 0.75f to a.second, 0f to 0f, b.first * 0.75f to b.second), 0.032f, listOf(ChalkBlue, ChalkPink, ChalkGreen, ChalkYellow)[i]) } })

private val code = BoardSketch("Writing code", { t ->
    val rows = listOf(0f to 0.5f, 0.12f to 0.62f, 0.24f to 0.44f, 0.12f to 0.36f, 0f to 0.22f)
    val now = if (t == 0f) 5f else (t * 1.5f).mod(6.5f)
    listOf(box(-0.72f, -0.48f, 0.72f, 0.48f) to ChalkWhite, line(-0.72f to -0.32f, 0.72f to -0.32f) to ChalkWhite) + rows.mapIndexedNotNull { i, (from, wide) ->
        val part = (now - i).coerceIn(0f, 1f)
        if (part == 0f) null else line(-0.58f + from to -0.2f + i * 0.14f, -0.58f + from + wide * part to -0.2f + i * 0.14f) to listOf(ChalkPink, ChalkBlue, ChalkYellow, ChalkGreen, ChalkPink)[i]
    }
}, { _ -> listOf(ChalkPink, ChalkYellow, ChalkGreen).mapIndexed { i, c -> dot(-0.64f + i * 0.08f to -0.4f, 0.022f, c) } })

private val flow = BoardSketch("An algorithm", { _ ->
    listOf(
        box(-0.86f, -0.14f, -0.5f, 0.14f) to ChalkBlue, arrow(-0.5f, 0f, -0.28f, 0f) to ChalkWhite, shape(-0.26f to 0f, 0f to -0.26f, 0.26f to 0f, 0f to 0.26f) to ChalkYellow,
        arrow(0.26f, 0f, 0.48f, 0f) to ChalkWhite, box(0.5f, -0.14f, 0.86f, 0.14f) to ChalkGreen, arrow(0f, 0.26f, 0f, 0.44f) to ChalkWhite, line(0f to 0.44f, -0.68f to 0.44f, -0.68f to 0.16f) to ChalkPink,
    )
}, { t -> val k = (t * 0.28f).mod(2f); listOf(dot(if (k < 1f) along(k, -0.68f to 0f, 0f to 0f, 0f to 0.44f, -0.68f to 0.44f, -0.68f to 0f) else along(k - 1, -0.68f to 0f, 0f to 0f, 0.68f to 0f), 0.04f, ChalkPink)) })

private val idea = BoardSketch("A good idea", { t ->
    val glow = 0.05f + 0.03f * sin(t * 4)
    listOf(oval(0f, -0.1f, 0.26f, from = 0.34f, to = 1.16f) to ChalkYellow, line(0.13f to 0.13f, 0.11f to 0.26f, -0.11f to 0.26f, -0.13f to 0.13f) to ChalkYellow, line(-0.09f to 0.34f, 0.09f to 0.34f) to ChalkWhite, line(-0.05f to 0.42f, 0.05f to 0.42f) to ChalkWhite, line(-0.06f to 0.24f, -0.08f to -0.02f, 0f to 0.06f, 0.08f to -0.02f, 0.06f to 0.24f) to ChalkPink) +
        listOf(0.45f, 0.58f, 0.7f, 0.8f, 0.92f, 1.05f).map { a -> line(around(0f, -0.1f, 0.34f, 0.34f, a), around(0f, -0.1f, 0.38f + glow, 0.38f + glow, a)) to ChalkWhite }
})

/** What the board shows for a subject. A subject of an older version that is not in the list gets general drawings. */
fun sketchesOf(subject: String): List<BoardSketch> = when (subject.lowercase()) {
    "biology" -> listOf(cell, dna, heart)
    "chemistry" -> listOf(atom, flask, water)
    "physics" -> listOf(pendulum, circuit, wave)
    "maths" -> listOf(parabola, triangle, circle)
    "history" -> listOf(castle, timeline, hourglass)
    "geography" -> listOf(globe, rain, compass)
    "business" -> listOf(sales, trade, market)
    "computer science" -> listOf(network, code, flow)
    else -> listOf(idea, timeline, flow)
}
