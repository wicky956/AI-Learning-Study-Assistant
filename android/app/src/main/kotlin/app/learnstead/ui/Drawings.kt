package app.learnstead.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.learnstead.core.Curve
import app.learnstead.core.Drawing
import app.learnstead.core.Shape
import app.learnstead.sound.Sound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

// The phone draws every picture itself, from the few words that the AI wrote. So a picture costs nothing and is never a photo of something wrong.

/** One line of chalk or one label, with the time when it is drawn. */
internal sealed interface ChalkMark {
    val start: Int
    val time: Int
}

internal class Line(val path: Path, val color: Color, val width: Float, val dashed: Boolean, override val start: Int, override val time: Int) : ChalkMark {
    val length = PathMeasure().apply { setPath(path, false) }.length
}

internal class Label(val text: TextLayoutResult, val at: Offset, val color: Color, val turn: Float, override val start: Int, override val time: Int) : ChalkMark {
    val bounds get() = Rect(at, Size(text.size.width.toFloat(), text.size.height.toFloat()))
}

/** Collects the marks in the order in which a teacher draws them. */
internal class Sketch(private val measurer: TextMeasurer, private val look: ClassLook, density: Density, val w: Float, val h: Float) : Density by density {
    val marks = mutableListOf<ChalkMark>()
    private var now = 0
    val end get() = marks.maxOfOrNull { it.start + it.time } ?: 0

    fun line(color: Color = ChalkWhite, width: Float = 3f, dashed: Boolean = false, time: Int = 320, draw: Path.() -> Unit) {
        marks += Line(Path().apply(draw), color, width.dp.toPx(), dashed, now, time)
        now += time * 3 / 4
    }

    fun arrow(from: Offset, to: Offset, color: Color = ChalkWhite, time: Int = 200) {
        line(color, time = time) { moveTo(from.x, from.y); lineTo(to.x, to.y) }
        head(from, to, color)
    }

    fun head(from: Offset, to: Offset, color: Color) {
        val length = hypot(to.x - from.x, to.y - from.y).coerceAtLeast(1f)
        val along = Offset((to.x - from.x) / length, (to.y - from.y) / length)
        val side = Offset(-along.y, along.x)
        val size = min(7.dp.toPx(), length * 0.6f)
        line(color, time = 90) {
            val a = to - along * size + side * size
            val b = to - along * size - side * size
            moveTo(a.x, a.y); lineTo(to.x, to.y); lineTo(b.x, b.y)
        }
    }

    /** The largest letters with which the words fit, without cutting a word in two. */
    fun fit(text: String, size: Float, wide: Float, high: Float, align: TextAlign = TextAlign.Center): TextLayoutResult {
        val room = Constraints(maxWidth = wide.toInt().coerceAtLeast(1))
        var now = size
        while (true) {
            val style = chalk(now, look.font, look.type, align)
            val fits = text.split(' ').all { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= wide }
            val whole = measurer.measure(text, style, constraints = room)
            if (fits && whole.size.height <= high) return whole
            if (now <= SMALLEST) return measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = max(1, (high / (whole.size.height / whole.lineCount)).toInt()), constraints = room)
            now -= 1f
        }
    }

    /** Writes [text] around the point [at]. */
    fun label(text: String, at: Offset, size: Float, wide: Float, high: Float, color: Color = ChalkWhite, turn: Float = 0f): Label {
        val laid = fit(text, size, wide, high)
        return put(laid, at - Offset(laid.size.width / 2f, laid.size.height / 2f), color, turn)
    }

    fun put(laid: TextLayoutResult, at: Offset, color: Color, turn: Float = 0f): Label {
        val time = writingTime(laid.layoutInput.text.text) * 2 / 3
        // Labels at the edge stay on the board.
        val x = if (turn == 0f) at.x.coerceIn(0f, max(0f, w - laid.size.width)) else at.x
        return Label(laid, Offset(x, at.y), color, turn, now, time).also {
            marks += it
            now += time * 3 / 4
        }
    }

    private companion object { const val SMALLEST = 11f }
}

internal fun Sketch.draw(drawing: Drawing) = when (drawing.shape) {
    Shape.COMPARE -> compare(drawing)
    Shape.PARTS -> parts(drawing)
    Shape.STEPS -> steps(drawing.items)
    Shape.CYCLE -> cycle(drawing.items)
    Shape.TIMELINE -> timeline(drawing)
    Shape.GRAPH -> graph(drawing)
    Shape.FORMULA -> formula(drawing)
    Shape.TREE -> tree(drawing)
}

private fun Sketch.compare(d: Drawing) {
    val top = min(h * 0.2f, 46.dp.toPx())
    val row = min((h - top) / d.items.size, 74.dp.toPx())
    val low = top + row * d.items.size
    val gap = 8.dp.toPx()
    label(d.labels[0], Offset(w / 4, top / 2), 27f, w / 2 - gap, top, ChalkGreen)
    label(d.labels[1], Offset(w * 3 / 4, top / 2), 27f, w / 2 - gap, top, ChalkPink)
    line { moveTo(4.dp.toPx(), top); quadraticTo(w / 2, top + 2.dp.toPx(), w - 4.dp.toPx(), top) }
    line { moveTo(w / 2, 6.dp.toPx()); lineTo(w / 2, low - 4.dp.toPx()) }
    d.items.zip(d.details).forEachIndexed { i, (left, right) ->
        val y = top + row * (i + 0.5f) + 2.dp.toPx()
        label(left, Offset(w / 4, y), 23f, w / 2 - 2 * gap, row - 4.dp.toPx())
        label(right, Offset(w * 3 / 4, y), 23f, w / 2 - 2 * gap, row - 4.dp.toPx())
    }
}

private fun Sketch.parts(d: Drawing) {
    val n = d.items.size
    val name = 30.dp.toPx()
    val wide = w * 0.4f
    val body = Rect(3.dp.toPx(), name + 4.dp.toPx(), wide, h - 6.dp.toPx())
    label(d.labels[0], Offset(body.center.x, name / 2), 24f, w * 0.44f, name)
    line(time = 520) { addRoundRect(RoundRect(body, CornerRadius(min(body.width, body.height) * 0.42f))) }
    // One place inside for each part. The first one is the largest.
    val places = when (n) {
        2 -> listOf(Offset(0.5f, 0.33f) to 0.27f, Offset(0.52f, 0.76f) to 0.15f)
        3 -> listOf(Offset(0.42f, 0.28f) to 0.23f, Offset(0.62f, 0.57f) to 0.15f, Offset(0.4f, 0.82f) to 0.12f)
        else -> listOf(Offset(0.4f, 0.24f) to 0.2f, Offset(0.66f, 0.45f) to 0.13f, Offset(0.36f, 0.62f) to 0.13f, Offset(0.62f, 0.84f) to 0.1f)
    }
    val room = (h - 4.dp.toPx()) / n
    places.take(n).forEachIndexed { i, (place, size) ->
        val color = CHALKS[i % CHALKS.size]
        val middle = Offset(body.left + body.width * place.x, body.top + body.height * place.y)
        val r = size * min(body.width, body.height * 1.1f)
        line(color) { addOval(Rect(middle - Offset(r * 1.12f, r * 0.94f), Size(r * 2.24f, r * 1.88f))) }
        if (i % 2 == 0) line(color, 2f, time = 90) { moveTo(middle.x - r * 0.4f, middle.y); quadraticTo(middle.x, middle.y - r * 0.4f, middle.x + r * 0.4f, middle.y + r * 0.1f) }
        val x = w * 0.5f
        val y = room * (i + 0.5f) + 2.dp.toPx()
        line(color, 2f, time = 160) { moveTo(middle.x + r * 1.12f, middle.y); quadraticTo(wide + 2.dp.toPx(), (middle.y + y) / 2, x - 5.dp.toPx(), y) }
        val title = fit(d.items[i], 23f, w - x, room * 0.5f, TextAlign.Start)
        val text = fit(d.details[i], 19f, w - x, room - title.size.height - 2.dp.toPx(), TextAlign.Start)
        val top = y - (title.size.height + text.size.height) / 2f
        put(title, Offset(x, top), color)
        put(text, Offset(x, top + title.size.height), ChalkWhite)
    }
}

private fun Sketch.steps(items: List<String>) {
    val n = items.size
    val gap = min(26.dp.toPx(), h * 0.38f / n)
    val box = min((h - gap * (n - 1) - 4.dp.toPx()) / n, 58.dp.toPx())
    var y = max(2.dp.toPx(), (h - box * n - gap * (n - 1)) / 2)
    items.forEachIndexed { i, text ->
        val edge = 6.dp.toPx()
        val top = y
        line(CHALKS[i % CHALKS.size], time = 420) { addRoundRect(RoundRect(Rect(edge, top, w - edge, top + box), CornerRadius(12.dp.toPx()))) }
        label(text, Offset(w / 2, top + box / 2), 24f, w - 4 * edge, box - 6.dp.toPx())
        y += box
        if (i < n - 1) arrow(Offset(w / 2, y + gap * 0.12f), Offset(w / 2, y + gap * 0.88f))
        y += gap
    }
}

private fun Sketch.cycle(items: List<String>) {
    val n = items.size
    val wide = w * 0.36f
    val high = min(h * 0.24f, 58.dp.toPx())
    val middle = Offset(w / 2, h / 2)
    val rx = w / 2 - wide / 2
    val ry = h / 2 - high / 2
    fun at(turn: Double) = middle + Offset((rx * cos(turn)).toFloat(), (ry * sin(turn)).toFloat())
    val turns = List(n) { -PI / 2 + 2 * PI * it / n }
    val spots = items.mapIndexed { i, text -> fit(text, 24f, wide, high).let { laid -> Rect(at(turns[i]) - Offset(laid.size.width / 2f, laid.size.height / 2f), Size(laid.size.width.toFloat(), laid.size.height.toFloat())).inflate(9.dp.toPx()) } }
    items.forEachIndexed { i, text ->
        label(text, at(turns[i]), 24f, wide, high, CHALKS[i % CHALKS.size])
        // The arrow runs along the circle and stops before it touches a word.
        val way = (0..60).map { at(turns[i] + 2 * PI / n * it / 60) }.filter { p -> spots.none { p in it } }
        if (way.size > 6) {
            line(time = 340) { moveTo(way[0].x, way[0].y); way.drop(1).forEach { lineTo(it.x, it.y) } }
            head(way[way.size - 5], way.last(), ChalkWhite)
        }
    }
}

private fun Sketch.timeline(d: Drawing) {
    val n = d.items.size
    val row = min(h / n, 78.dp.toPx())
    val x = w * 0.36f
    val top = max(0f, (h - row * n) / 2)
    line(time = 500) { moveTo(x, top + row * 0.2f); lineTo(x, top + row * (n - 0.2f)) }
    d.items.zip(d.details).forEachIndexed { i, (date, event) ->
        val y = top + row * (i + 0.5f)
        val color = CHALKS[i % CHALKS.size]
        line(color, 4f, time = 160) { addOval(Rect(Offset(x, y), 6.dp.toPx())) }
        val left = fit(date, 24f, x - 16.dp.toPx(), row - 6.dp.toPx(), TextAlign.End)
        put(left, Offset(x - 14.dp.toPx() - left.size.width, y - left.size.height / 2f), color)
        val right = fit(event, 23f, w - x - 16.dp.toPx(), row - 6.dp.toPx(), TextAlign.Start)
        put(right, Offset(x + 16.dp.toPx(), y - right.size.height / 2f), ChalkWhite)
    }
}

/** The height of the curve at [x], both from 0 to 1. */
private fun Curve.at(x: Float): Float = when (this) {
    Curve.LINE, Curve.RISE -> if (this == Curve.LINE) 0.1f + 0.76f * x else 0.08f + 0.8f * x * x * (3 - 2 * x)
    Curve.FALL -> 0.1f + 0.8f * exp(-2.6f * x)
    Curve.PEAK -> 0.08f + 0.82f * exp(-((x - 0.5f) * 3.6f).let { it * it })
    Curve.DIP -> 0.12f + 3f * (x - 0.5f) * (x - 0.5f)
    Curve.LEVEL_OFF -> 0.06f + 0.8f * (1 - exp(-4.5f * x))
    Curve.FASTER -> 0.06f + 0.82f * x * x * x
}

private fun Sketch.graph(d: Drawing) {
    val curve = d.curve ?: return
    val side = 30.dp.toPx()
    val area = Rect(side, 8.dp.toPx(), w - 8.dp.toPx(), h - side)
    arrow(Offset(area.left, area.bottom), Offset(area.left, area.top), time = 260)
    arrow(Offset(area.left, area.bottom), Offset(area.right, area.bottom), time = 260)
    label(d.labels[1], Offset(side * 0.42f, area.center.y), 22f, area.height, side * 0.95f, ChalkBlue, turn = -90f)
    label(d.labels[0], Offset(area.center.x, h - side * 0.42f), 22f, area.width, side * 0.95f, ChalkBlue)
    val left = area.left + 8.dp.toPx()
    val wide = area.width - 26.dp.toPx()
    val high = area.height - 14.dp.toPx()
    fun point(x: Float) = Offset(left + wide * x, area.bottom - high * curve.at(x))
    line(ChalkYellow, 4f, time = 900) { point(0f).let { moveTo(it.x, it.y) }; (1..60).forEach { i -> point(i / 60f).let { lineTo(it.x, it.y) } } }
    d.details.firstOrNull()?.let { remark ->
        // The remark goes where the curve leaves the most room.
        val (x, middle) = when (curve) {
            Curve.PEAK -> 0.5f to Offset(area.center.x + area.width * 0.3f, area.top + area.height * 0.14f)
            Curve.DIP -> 0.5f to Offset(area.center.x, area.top + area.height * 0.24f)
            Curve.FALL -> 0.22f to Offset(area.left + area.width * 0.64f, area.top + area.height * 0.2f)
            Curve.LEVEL_OFF -> 0.8f to Offset(area.left + area.width * 0.64f, area.top + area.height * 0.6f)
            else -> 0.8f to Offset(area.left + area.width * 0.36f, area.top + area.height * 0.2f)
        }
        val at = point(x)
        if (curve == Curve.PEAK || curve == Curve.DIP) line(ChalkPink, 2f, dashed = true, time = 260) { moveTo(at.x, at.y); lineTo(at.x, area.bottom) }
        line(ChalkPink, 4f, time = 140) { addOval(Rect(at, 5.dp.toPx())) }
        label(remark, middle, 21f, area.width * 0.52f, area.height * 0.28f, ChalkPink)
    }
}

private fun Sketch.formula(d: Drawing) {
    val top = h * 0.4f
    label(d.labels[0], Offset(w / 2, top * 0.46f), 46f, w - 12.dp.toPx(), top * 0.8f, ChalkYellow).bounds.let { box ->
        line(ChalkYellow, time = 300) { moveTo(box.left, box.bottom + 5.dp.toPx()); quadraticTo(box.center.x, box.bottom + 9.dp.toPx(), box.right, box.bottom + 4.dp.toPx()) }
    }
    val row = min((h - top) / d.items.size, 44.dp.toPx())
    val laid = d.items.map { fit(it, 25f, w - 20.dp.toPx(), row, TextAlign.Start) }
    // The symbols stand below each other, and the whole block is in the middle.
    val left = (w - laid.maxOf { it.size.width }) / 2
    laid.forEachIndexed { i, text -> put(text, Offset(left, top + row * i + (row - text.size.height) / 2 + 4.dp.toPx()), if (d.items.size == 1) ChalkWhite else listOf(ChalkWhite, ChalkBlue, ChalkPink, ChalkGreen)[i % 4]) }
}

private fun Sketch.tree(d: Drawing) {
    val n = d.items.size
    val wide = w / n
    val head = min(h * 0.2f, 44.dp.toPx())
    val root = label(d.labels[0], Offset(w / 2, head / 2), 27f, w * 0.8f, head, ChalkWhite)
    val fork = root.bounds.bottom + (h * 0.12f).coerceAtMost(26.dp.toPx())
    val tips = fork + (h * 0.12f).coerceAtMost(26.dp.toPx())
    line(time = 120) { moveTo(w / 2, root.bounds.bottom + 2.dp.toPx()); lineTo(w / 2, fork) }
    d.items.zip(d.details).forEachIndexed { i, (item, detail) ->
        val color = CHALKS[i % CHALKS.size]
        val x = wide * (i + 0.5f)
        line(color, time = 260) { moveTo(w / 2, fork); if (abs(x - w / 2) > 1f) { lineTo(x, fork) }; lineTo(x, tips) }
        val room = h - tips - 6.dp.toPx()
        val title = fit(item, 23f, wide - 6.dp.toPx(), room * 0.5f)
        val text = fit(detail, 20f, wide - 8.dp.toPx(), room - title.size.height - 6.dp.toPx())
        put(title, Offset(x - title.size.width / 2f, tips + 4.dp.toPx()), color)
        put(text, Offset(x - text.size.width / 2f, tips + 8.dp.toPx() + title.size.height), ChalkWhite)
    }
}

private fun DrawScope.chalkMark(mark: ChalkMark, now: Float, measure: PathMeasure) {
    val part = ((now - mark.start) / mark.time).coerceIn(0f, 1f)
    if (part == 0f) return
    when (mark) {
        is Line -> {
            measure.setPath(mark.path, false)
            val visible = if (part == 1f) mark.path else Path().also { measure.getSegment(0f, mark.length * part, it) }
            val dashes = if (mark.dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx())) else null
            drawPath(visible, mark.color, 0.94f, Stroke(mark.width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dashes))
            // A thinner, shifted second stroke makes the edge look like chalk.
            drawPath(visible, mark.color, 0.28f, Stroke(mark.width * 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dashes ?: PathEffect.dashPathEffect(floatArrayOf(2f, 5f, 4f, 3f))))
            if (part < 1f) measure.getPosition(mark.length * part).let { chalkTip(it, mark.color, now / 60f) }
        }
        is Label -> rotate(mark.turn, mark.bounds.center) {
            if (part == 1f) {
                drawText(mark.text, mark.color, mark.at)
            } else {
                // Line by line, from the left.
                val lines = mark.text.lineCount
                val written = part * lines
                repeat(lines) { i ->
                    val share = (written - i).coerceIn(0f, 1f)
                    if (share == 0f) return@repeat
                    val left = mark.at.x + mark.text.getLineLeft(i)
                    val right = left + (mark.text.getLineRight(i) - mark.text.getLineLeft(i)) * share
                    val top = mark.at.y + mark.text.getLineTop(i)
                    val bottom = mark.at.y + mark.text.getLineBottom(i)
                    clipRect(left - 4, top, right, bottom) { drawText(mark.text, mark.color, mark.at) }
                    if (share < 1f) chalkTip(Offset(right, top + (bottom - top) * 0.65f), mark.color, now / 60f)
                }
            }
        }
    }
}

/** Draws the picture line by line, with the sound of the chalk. Once it was seen, it is there at once. */
@Composable
fun DrawingView(drawing: Drawing, modifier: Modifier = Modifier, /** Another number draws it again. */ again: Int = 0, wait: Int = 0, onDone: () -> Unit = {}) {
    val measurer = rememberTextMeasurer(64)
    val look = LocalLook.current
    val density = LocalDensity.current
    val sounds = LocalSounds.current
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = drawing.inWords }) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val sketch = remember(drawing, w, h, look, density) { Sketch(measurer, look, density, w, h).apply { draw(drawing) } }
        var seen by rememberSaveable(drawing, again) { mutableStateOf(false) }
        val now = remember(drawing, again) { Animatable(if (seen) 1f else 0f) }
        LaunchedEffect(drawing, again) {
            if (!seen) now.animateTo(1f, tween(sketch.end, wait, LinearEasing))
            seen = true
            onDone()
        }
        LaunchedEffect(sketch, again) {
            // One scratch for each new line, but never more than four in a second.
            var last = -1_000f
            snapshotFlow { (now.value * sketch.end).let { t -> if (t <= 0f || t >= sketch.end) null else sketch.marks.lastOrNull { it.start <= t } } }
                .distinctUntilChanged().filter { it != null }.collect { mark ->
                    if (mark!!.start - last >= 250) {
                        last = mark.start.toFloat()
                        sounds.play(Sound.CHALK, sketch.marks.indexOf(mark) % 5)
                    }
                }
        }
        val measure = remember { PathMeasure() }
        Canvas(Modifier.fillMaxSize()) { sketch.marks.forEach { chalkMark(it, now.value * sketch.end, measure) } }
    }
}
