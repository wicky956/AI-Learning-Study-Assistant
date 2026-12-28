package app.learnstead.ui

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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Pace is the runner of the app. The face always says the same as the words next to it. */
enum class Mood { CALM, CHEER, SORRY, THINK, SLEEP }

private val Skin = Color(0xFFFF8A3D)
private val Shade = Color(0xFFF26A1B)
private val Cheek = Color(0xFFFF5D73)

/**
 * Draws Pace around [center]. [lids] closes the eyes from 0 to 1, [step] swings the legs from -1 to 1, and [lift] raises
 * the body from the ground in units of [r].
 */
fun DrawScope.drawPace(center: Offset, r: Float, mood: Mood, lids: Float = 0f, step: Float = 0f, lift: Float = 0f) {
    val c = center - Offset(0f, lift * r)
    val thick = Stroke(r * 0.2f, cap = StrokeCap.Round)

    // Legs and shoes. They swing in opposite directions.
    listOf(-1, 1).forEach { side ->
        val hip = c + Offset(side * r * 0.32f, r * 0.85f)
        val foot = Offset(c.x + side * r * 0.34f + side * step * r * 0.42f, center.y + r * 1.42f - lift * r * 0.8f - (side * step).coerceAtLeast(0f) * r * 0.22f)
        drawLine(Shade, hip, foot, r * 0.17f, StrokeCap.Round)
        drawLine(Kind.CARDS.bright, foot - Offset(r * 0.06f, 0f), foot + Offset(r * 0.2f, 0f), r * 0.26f, StrokeCap.Round)
    }
    // Arms.
    listOf(-1, 1).forEach { side ->
        val shoulder = c + Offset(side * r * 0.9f, r * 0.15f)
        val hand = when (mood) {
            Mood.CHEER -> c + Offset(side * r * 1.38f, -r * 0.62f)
            Mood.THINK -> if (side == 1) c + Offset(r * 0.62f, r * 0.68f) else c + Offset(-r * 1.22f, r * 0.6f)
            else -> c + Offset(side * r * 1.2f, r * (0.55f - side * step * 0.3f))
        }
        if (mood != Mood.THINK || side == -1) drawLine(Shade, shoulder, hand, r * 0.2f, StrokeCap.Round)
    }

    val body = Path().apply { addOval(Rect(c, r)) }
    drawPath(body, Shade)
    clipPath(body) {
        drawCircle(Skin, r, c - Offset(r * 0.07f, r * 0.1f))
        // The headband.
        drawArc(Color.White, 200f, 140f, false, Offset(c.x - r * 1.3f, c.y - r * 0.72f), Size(r * 2.6f, r * 1.9f), style = Stroke(r * 0.26f))
    }
    if (mood == Mood.THINK) {
        drawLine(Shade, c + Offset(r * 0.95f, r * 0.3f), c + Offset(r * 0.42f, r * 0.72f), r * 0.2f, StrokeCap.Round)
    }

    val look = when (mood) {
        Mood.THINK -> Offset(r * 0.1f, -r * 0.1f)
        Mood.SORRY -> Offset(0f, r * 0.05f)
        else -> Offset(r * 0.05f, 0f)
    }
    val open = if (mood == Mood.SLEEP) 0f else 1 - lids
    listOf(-1, 1).forEach { side ->
        val eye = c + Offset(side * r * 0.34f, r * 0.02f) + look
        if (mood == Mood.CHEER || open < 0.15f) {
            // Smiling eyes curve up, sleeping eyes curve down.
            val up = mood == Mood.CHEER
            drawArc(Ink, if (up) 180f else 0f, 180f, false, eye - Offset(r * 0.15f, r * if (up) 0.08f else 0.18f), Size(r * 0.3f, r * 0.26f), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
        } else {
            drawOval(Ink, eye - Offset(r * 0.13f, r * 0.19f * open), Size(r * 0.26f, r * 0.38f * open))
            drawCircle(Color.White, r * 0.055f * open, eye + Offset(r * 0.04f, -r * 0.08f))
        }
        if (mood == Mood.SORRY) {
            drawLine(Ink, eye + Offset(-side * r * 0.14f, -r * 0.36f), eye + Offset(side * r * 0.16f, -r * 0.26f), r * 0.08f, StrokeCap.Round)
        }
        if (mood != Mood.SORRY) drawCircle(Cheek, r * 0.12f, c + Offset(side * r * 0.62f, r * 0.33f), alpha = 0.55f)
    }

    val mouth = c + Offset(look.x, r * 0.42f)
    when (mood) {
        Mood.CHEER -> drawArc(Ink, 0f, 180f, true, mouth - Offset(r * 0.26f, r * 0.24f), Size(r * 0.52f, r * 0.5f))
        Mood.CALM -> drawArc(Ink, 20f, 140f, false, mouth - Offset(r * 0.2f, r * 0.24f), Size(r * 0.4f, r * 0.34f), style = Stroke(thick.width / 2, cap = StrokeCap.Round))
        Mood.SORRY -> drawArc(Ink, 200f, 140f, false, mouth - Offset(r * 0.16f, 0f), Size(r * 0.32f, r * 0.26f), style = Stroke(thick.width / 2, cap = StrokeCap.Round))
        Mood.THINK -> drawCircle(Ink, r * 0.08f, mouth + Offset(-r * 0.06f, 0f))
        Mood.SLEEP -> drawOval(Ink, mouth - Offset(r * 0.08f, r * 0.08f), Size(r * 0.16f, r * 0.2f))
    }
}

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

/** Pace as a picture. The words next to it carry the meaning, so it has no description of its own. */
@Composable
fun Pace(mood: Mood, size: Dp, modifier: Modifier = Modifier) {
    val lids by blink()
    val move = remember(mood) { Animatable(0f) }
    LaunchedEffect(mood) {
        when (mood) {
            Mood.CHEER -> repeat(4) { move.animateTo(0f, keyframes { durationMillis = 460; 1f at 210 using FastOutSlowInEasing }) }
            Mood.SORRY -> move.animateTo(0f, keyframes { durationMillis = 700; 1f at 120; -1f at 300; 0.6f at 460 })
            else -> Unit
        }
    }
    val slow = if (mood == Mood.THINK || mood == Mood.SLEEP) {
        rememberInfiniteTransition(label = "slow").animateFloat(0f, 1f, infiniteRepeatable(tween(1_300), RepeatMode.Reverse), label = "slow")
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension * 0.3f
        val lift = if (mood == Mood.CHEER) move.value * 0.55f else 0f
        val ground = Offset(center.x, center.y + r * 1.42f)
        drawOval(Color.Black.copy(alpha = 0.14f), ground - Offset(r * (0.8f - lift * 0.5f), 0f), Size(r * (1.6f - lift), r * 0.28f))
        val tilt = if (mood == Mood.SORRY) Offset(move.value * r * 0.14f, 0f) else Offset(0f, slow.value * r * 0.08f)
        drawPace(center + tilt, r, mood, lids, step = if (mood == Mood.CHEER) move.value * 0.5f else 0f, lift = lift)
        if (mood == Mood.SLEEP) {
            repeat(2) { i ->
                val s = r * (0.26f + i * 0.12f)
                val at = center + Offset(r * (0.95f + i * 0.42f), -r * (0.75f + i * 0.5f) - slow.value * r * 0.15f)
                val z = Path().apply { moveTo(at.x, at.y); lineTo(at.x + s, at.y); lineTo(at.x, at.y + s); lineTo(at.x + s, at.y + s) }
                drawPath(z, Skin, alpha = 0.5f + 0.4f * slow.value, style = Stroke(r * 0.09f, cap = StrokeCap.Round))
            }
        }
    }
}

/** Pace says one line. */
@Composable
fun PaceSays(text: String, mood: Mood = Mood.CALM) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Pace(mood, 76.dp)
    Surface(shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), color = Kind.STREAK.wash) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** A progress bar with Pace running at its tip. */
@Composable
fun RunBar(progress: Float, color: Color) {
    val shown by grow(progress.coerceIn(0f, 1f), wait = 0)
    val lids by blink()
    val rest = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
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

/** Shown while the AI works: a page is read line by line, and cards come out of it. */
@Composable
fun MakingScene(kind: Kind) {
    val time by rememberInfiniteTransition(label = "making").animateFloat(
        0.5f, 1.5f, infiniteRepeatable(tween(3_200, easing = LinearEasing)), label = "making",
    )
    val paper = MaterialTheme.colorScheme.surfaceContainerLow
    val line = MaterialTheme.colorScheme.outlineVariant
    val wash = kind.wash
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = wash) {
        Canvas(Modifier.fillMaxWidth().height(190.dp)) {
            val t = time % 1f
            val page = Rect(Offset(size.width * 0.27f, size.height * 0.5f) - Offset(48.dp.toPx(), 62.dp.toPx()), Size(96.dp.toPx(), 124.dp.toPx()))
            drawRoundRect(paper, page.topLeft, page.size, CornerRadius(12.dp.toPx()))
            val at = page.top + page.height * (0.1f + 0.8f * t)
            repeat(7) { i ->
                val y = page.top + page.height * (0.16f + i * 0.115f)
                val width = page.width * (if (i % 3 == 2) 0.45f else 0.74f)
                drawLine(if (y < at) kind.bright else line, Offset(page.left + page.width * 0.13f, y), Offset(page.left + page.width * 0.13f + width, y), 5.dp.toPx(), StrokeCap.Round)
            }
            drawLine(Skin, Offset(page.left - 8.dp.toPx(), at), Offset(page.right + 8.dp.toPx(), at), 3.dp.toPx(), StrokeCap.Round)

            // Three cards fly out one after another and land in a fan.
            repeat(3) { i ->
                val p = ((t - 0.12f - i * 0.22f) / 0.28f).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) }
                if (p == 0f) return@repeat
                val gone = ((t - 0.92f) / 0.08f).coerceIn(0f, 1f)
                val from = page.center
                val to = Offset(size.width * 0.63f + i * 30.dp.toPx(), size.height * 0.42f + (i - 1) * 16.dp.toPx())
                val spot = Offset(from.x + (to.x - from.x) * p, from.y + (to.y - from.y) * p - sin(p * 3.14f) * 34.dp.toPx())
                val card = Size(62.dp.toPx() * (0.5f + p / 2), 80.dp.toPx() * (0.5f + p / 2))
                val color = listOf(Kind.CARDS, Kind.QUIZ, Kind.TUTOR)[i].bright
                val corner = spot - Offset(card.width / 2, card.height / 2)
                drawRoundRect(paper, corner, card, CornerRadius(12.dp.toPx()), alpha = (p * 3).coerceAtMost(1f) * (1 - gone))
                drawRoundRect(color, corner, card, CornerRadius(12.dp.toPx()), style = Stroke(3.dp.toPx()), alpha = (p * 3).coerceAtMost(1f) * (1 - gone))
                drawLine(color, corner + Offset(card.width * 0.22f, card.height * 0.35f), corner + Offset(card.width * 0.78f, card.height * 0.35f), 5.dp.toPx(), StrokeCap.Round, alpha = p * (1 - gone))
                drawLine(line, corner + Offset(card.width * 0.22f, card.height * 0.58f), corner + Offset(card.width * 0.6f, card.height * 0.58f), 5.dp.toPx(), StrokeCap.Round, alpha = p * (1 - gone))
            }
            val hop = abs(sin(time * 12.56f))
            drawPace(Offset(size.width * 0.86f, size.height * 0.76f), 17.dp.toPx(), Mood.CALM, step = sin(time * 25.1f), lift = hop * 0.25f)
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
