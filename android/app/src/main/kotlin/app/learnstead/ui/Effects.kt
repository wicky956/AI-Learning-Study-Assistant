package app.learnstead.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Springs up from nothing after [wait] milliseconds. */
@Composable
fun Modifier.pop(wait: Int = 0): Modifier {
    var seen by rememberSaveable { mutableStateOf(false) }
    val scale = remember { Animatable(if (seen) 1f else 0f) }
    LaunchedEffect(Unit) {
        delay(wait.toLong())
        scale.animateTo(1f, spring(0.62f, 320f))
        seen = true
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = (scale.value * 2).coerceIn(0f, 1f) }
}

/** Slides in from the right after [wait] milliseconds. */
@Composable
fun Modifier.arrive(wait: Int): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, arrival(wait)) }
    return graphicsLayer { alpha = (shown.value * 1.5f).coerceAtMost(1f); translationX = (1 - shown.value) * 48.dp.toPx() }
}

/** Light runs over the button twice, to show where to go next. */
@Composable
fun Modifier.shine(on: Boolean): Modifier {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        repeat(2) {
            delay(900)
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    return drawWithContent {
        drawContent()
        if (sweep.value > 0f && sweep.value < 1f) {
            val band = 90.dp.toPx()
            val x = -band + (size.width + 2 * band) * sweep.value
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent), Offset(x - band / 2, 0f), Offset(x + band / 2, size.height / 2),
                ),
            )
        }
    }
}

/** A soft ring of light and small sparks leave the edge when [on] turns true. */
@Composable
fun Modifier.burst(on: Boolean): Modifier {
    val time = remember { Animatable(0f) }
    LaunchedEffect(on) { if (on) time.animateTo(1f, tween(900, 60, LinearEasing)) }
    return drawWithContent {
        drawContent()
        val t = time.value
        if (t <= 0f || t >= 1f) return@drawWithContent
        val out = 1 - (1 - t) * (1 - t)
        val wide = 16.dp.toPx() * out
        drawRoundRect(
            Gold, Offset(-wide, -wide), Size(size.width + 2 * wide, size.height + 2 * wide), CornerRadius(14.dp.toPx() + wide), Stroke(3.dp.toPx() * (1 - t) + 0.5f), alpha = 0.6f * (1 - t),
        )
        repeat(18) { i ->
            val angle = 2 * PI * i / 18
            val edge = Offset(center.x + cos(angle).toFloat() * size.width / 2, center.y + sin(angle).toFloat() * size.height / 2)
            val far = (if (i % 2 == 0) 30 else 18).dp.toPx() * out
            val spot = edge + Offset(cos(angle).toFloat() * far * 0.7f, sin(angle).toFloat() * far)
            drawCircle(Kind.entries[i % Kind.entries.size].bright, (if (i % 2 == 0) 5 else 3.5f).toFloat().dp.toPx() * (1 - t * 0.6f), spot, alpha = ((1 - t) * 2).coerceAtMost(1f))
        }
    }
}

/** A check or a cross that is drawn as if by hand. */
@Composable
fun Mark(right: Boolean, color: Color, modifier: Modifier = Modifier, wait: Int = 0) {
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(360, wait, FastOutSlowInEasing)) }
    val measure = remember { PathMeasure() }
    Canvas(modifier) {
        val s = size.minDimension
        val strokes = if (right) {
            listOf(Path().apply { moveTo(s * 0.22f, s * 0.53f); lineTo(s * 0.42f, s * 0.72f); lineTo(s * 0.79f, s * 0.3f) })
        } else {
            listOf(
                Path().apply { moveTo(s * 0.28f, s * 0.28f); lineTo(s * 0.72f, s * 0.72f) },
                Path().apply { moveTo(s * 0.72f, s * 0.28f); lineTo(s * 0.28f, s * 0.72f) },
            )
        }
        strokes.forEachIndexed { i, stroke ->
            val part = (drawn.value * strokes.size - i).coerceIn(0f, 1f)
            if (part == 0f) return@forEachIndexed
            measure.setPath(stroke, false)
            val visible = Path().also { measure.getSegment(0f, measure.length * part, it) }
            drawPath(visible, color, style = Stroke(s * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Text with a marker pen going over the important words, one after another. */
@Composable
fun MarkedText(text: String, places: List<IntRange>, color: Color, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, wait: Int = 0) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var seen by rememberSaveable(text) { mutableStateOf(false) }
    val pen = remember(text) { Animatable(if (seen) places.size.toFloat() else 0f) }
    LaunchedEffect(text, places.size) {
        pen.animateTo(places.size.toFloat(), tween(420 * places.size, wait, LinearEasing))
        seen = true
    }
    val marked = remember(text, places) {
        buildAnnotatedString {
            append(text)
            places.forEach { addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), it.first, it.last + 1) }
        }
    }
    Text(
        marked,
        modifier.drawBehind {
            // For one frame after an edit the layout can still belong to the old text.
            val result = layout?.takeIf { it.layoutInput.text == marked } ?: return@drawBehind
            places.forEachIndexed { i, place ->
                val done = (pen.value - i).coerceIn(0f, 1f)
                if (done == 0f) return@forEachIndexed
                val lines = result.getLineForOffset(place.first)..result.getLineForOffset(place.last)
                lines.forEach { line ->
                    val from = result.getBoundingBox(maxOf(place.first, result.getLineStart(line)))
                    val to = result.getBoundingBox(minOf(place.last, result.getLineEnd(line, visibleEnd = true) - 1))
                    val pad = 3.dp.toPx()
                    val top = from.top + from.height * 0.12f
                    drawRoundRect(color, Offset(from.left - pad, top), Size((to.right - from.left + 2 * pad) * done, from.height * 0.82f), CornerRadius(5.dp.toPx()))
                }
            }
        },
        style = style,
        onTextLayout = { layout = it },
    )
}

/** A title that comes in word by word. The words do not move, so it can be read from the first moment. */
@Composable
fun WordsIn(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, fontWeight: FontWeight? = null, color: Color = LocalContentColor.current, textAlign: TextAlign? = null) {
    var seen by rememberSaveable(text) { mutableStateOf(false) }
    val words = remember(text) { Regex("\\S+").findAll(text).map { it.range }.toList() }
    val shown = remember(text) { Animatable(if (seen) words.size + 1f else 0f) }
    LaunchedEffect(text) {
        shown.animateTo(words.size + 1f, tween(70 * (words.size + 2), 120, LinearEasing))
        seen = true
    }
    val part = shown.value
    Text(
        buildAnnotatedString {
            append(text)
            words.forEachIndexed { i, word ->
                val alpha = ((part - i) / 2f).coerceIn(0f, 1f)
                if (alpha < 1f) addStyle(SpanStyle(color = color.copy(alpha = color.alpha * alpha)), word.first, word.last + 1)
            }
        },
        modifier, color, style = style, fontWeight = fontWeight, textAlign = textAlign,
    )
}

/** Text that appears as if it was being said. It takes its full space from the start, so nothing jumps. */
@Composable
fun SpokenText(text: String, speak: Boolean, color: Color, modifier: Modifier = Modifier) {
    var done by rememberSaveable { mutableStateOf(!speak) }
    val shown = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!done) shown.animateTo(1f, tween((text.length * 9).coerceIn(300, 2_400), easing = LinearEasing))
        done = true
    }
    val end = (text.length * shown.value).roundToInt()
    Text(
        if (done || end >= text.length) {
            buildAnnotatedString { append(text) }
        } else {
            buildAnnotatedString {
                append(text)
                addStyle(SpanStyle(color = Color.Transparent), end, text.length)
            }
        },
        modifier,
        color = color,
    )
}
