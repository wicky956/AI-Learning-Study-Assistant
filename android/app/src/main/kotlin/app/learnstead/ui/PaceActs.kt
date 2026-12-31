package app.learnstead.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// What Pace does in each mood. An act is a small scene of a few seconds that starts and ends in the same pose.

/** How long an act takes, in seconds, and what follows. */
class Act(
    val seconds: Float,
    /** The rest before it starts again, in milliseconds. Null plays it only once. */
    val pause: Long?,
    /** The moment that is shown when the phone has no animations. */
    val still: Float = 0f,
    /** Milliseconds before the first time. */
    val wait: Long = 500,
)

fun actOf(mood: Mood, doing: Doing) = when {
    doing == Doing.READ -> Act(7.6f, 2_300, wait = 900)
    doing == Doing.WAVE -> Act(2.4f, 2_400)
    else -> when (mood) {
        Mood.CALM, Mood.HAPPY -> Act(4.4f, 1_600)
        Mood.CHEER -> Act(3f, 1_100, wait = 1_700)
        Mood.PROUD -> Act(4f, 900, wait = 900)
        Mood.THINK -> Act(6f, 0, wait = 0)
        Mood.SORRY -> Act(4.8f, null, still = 1.2f, wait = 250)
        Mood.SLEEP -> Act(4f, 0, still = 2f, wait = 0)
        Mood.LISTEN -> Act(3.2f, 0, wait = 0)
        Mood.TEACH -> Act(4.6f, null, wait = 250)
        Mood.WOW -> Act(1.8f, null, still = 0.5f, wait = 60)
    }
}

/** Goes softly from 0 to 1 between two moments. */
private fun ease(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Up at [from] and down again until [to]. */
private fun during(t: Float, from: Float, to: Float, soft: Float = 0.3f) = ease(t, from, from + soft) - ease(t, to - soft, to)

private const val TURN = 2 * PI.toFloat()

/** What changes in every pose, whatever Pace does: a blink, a hop and the landing after it. */
class Body(val lids: Float, val lift: Float, val squash: Float, /** The first joy of a cheer, from 0 to 1. */ val joy: Float = 0f)

/** The pose at the time [t] of the act, in seconds. */
fun poseAt(mood: Mood, doing: Doing, t: Float, body: Body, prop: Painter? = null): Pose = with(body) {
    when {
        doing == Doing.READ -> reading(t, mood, this)
        doing == Doing.WAVE -> {
            val swing = sin(t / 2.4f * TURN * 4) * during(t, 0f, 2.4f)
            Pose(mood, lids, lift = lift + 0.05f * abs(swing), squash = squash, smile = 1f, wave = swing, tilt = 5f + swing * 3f, ears = swing * 0.7f, glow = 0.5f)
        }
        else -> when (mood) {
            Mood.CALM, Mood.HAPPY -> {
                val left = during(t, 0.3f, 1.4f)
                val right = during(t, 1.5f, 2.6f)
                val glad = during(t, 3f, 4.2f)
                Pose(
                    mood, lids, lift = lift + 0.09f * abs(sin((t - 3f) * PI.toFloat() * 1.67f)) * glad, squash = squash, smile = 0.75f + 0.25f * glad,
                    gaze = Offset(right - left, -0.25f * (left + right)), tilt = (right - left) * 5f, ears = sin((t - 3f) * 15f) * glad + (left - right) * 0.35f,
                    wide = if (mood == Mood.HAPPY) 1.05f else 1f, glow = if (mood == Mood.HAPPY) 0.5f else 0f, prop = prop,
                )
            }
            Mood.CHEER -> {
                val dance = sin(t * TURN / 1f) * during(t, 0f, 3f)
                Pose(
                    mood, lids, step = joy * 0.5f + dance * 0.45f, lift = lift + abs(dance) * 0.1f, squash = squash, ears = joy * 0.6f - dance * 0.8f, tilt = dance * 7f, glow = 1f,
                    left = Offset(-222f, 112f + dance * 40f), right = Offset(222f, 112f - dance * 40f), prop = prop,
                )
            }
            Mood.PROUD -> {
                val sway = sin(t / 4f * TURN * 2)
                Pose(
                    mood, lids, lift = lift + 0.04f * abs(sway), squash = squash - 0.02f * abs(sway), smile = 1.1f, tilt = sway * 4f, ears = -sway * 0.5f + joy * 0.6f, glow = 1f,
                    twinkle = sin(t / 4f * TURN * 4), left = Offset(-172f, 262f), right = Offset(222f, 104f - abs(sway) * 26f),
                )
            }
            Mood.THINK -> {
                val over = ease(t, 2.6f, 3.1f) - ease(t, 5.5f, 6f)
                Pose(
                    mood, lids, lift = lift, squash = squash, gaze = Offset(-0.9f + 1.8f * over, -1.1f), tilt = -5f + 10f * over, ears = sin(t / 6f * TURN * 2) * 0.6f,
                    right = Offset(52f, 156f + 9f * abs(sin(t / 6f * TURN * 4))),
                )
            }
            Mood.SORRY -> {
                val hope = ease(t, 3.4f, 4.3f)
                val shake = sin(t * 10f) * during(t, 0.1f, 1.3f, 0.2f)
                Pose(
                    mood, lids, lift = lift + 0.1f * sin(hope * PI.toFloat()), squash = squash, hope = hope, tear = ((t - 0.9f) / 1.9f).coerceIn(0f, 1f), droop = 32f - 27f * hope,
                    gaze = Offset(0f, 0.7f * (1 - hope)), tilt = shake * 6f + 4f * (1 - hope) * ease(t, 0f, 0.4f), ears = shake * 0.8f, smile = 0.55f * hope,
                )
            }
            Mood.SLEEP -> {
                val breath = 0.5f - 0.5f * cos(t / 4f * TURN)
                Pose(mood, 1f, lift = lift, squash = squash + 0.035f * breath, tilt = 6f + 4f * breath, ears = breath * 0.8f, breath = breath)
            }
            Mood.LISTEN -> {
                val beat = sin(t / 3.2f * TURN * 3)
                Pose(
                    mood, lids, step = beat * 0.35f, lift = lift + 0.08f * abs(beat), squash = squash + 0.03f * (1 - abs(beat)), smile = 0.9f, tilt = beat * 7f, ears = -beat * 0.7f, glow = 0.6f,
                    eyes = if (t > 1.6f) Eyes.GLAD else Eyes.OPEN,
                )
            }
            Mood.TEACH -> {
                val talk = during(t, 0.1f, 4.2f, 0.2f)
                val board = during(t, 0.2f, 1.2f) + during(t, 2.4f, 3.4f)
                Pose(
                    mood, lids, lift = lift, squash = squash, smile = 0.5f + 0.5f * talk * sin(t * 13f) * abs(sin(t * 3.3f)), gaze = Offset(0.8f, -1f) * board, tilt = 4f * board - 2f * talk * sin(t * 2.2f),
                    ears = sin(t * 4f) * 0.4f * talk, right = Offset(236f, 150f - 26f * board + 12f * sin(t * 8f) * board), glow = 0.3f, chalk = true,
                )
            }
            Mood.WOW -> {
                val shock = 1 - ease(t, 0.9f, 1.4f)
                val up = ((t - 0.05f) / 0.45f).coerceIn(0f, 1f)
                Pose(
                    mood, lids * (1 - shock), lift = lift + 0.45f * sin(up * PI.toFloat()), squash = squash - 0.07f * sin(up * PI.toFloat()), wide = 1.04f + 0.2f * shock, droop = -9f * shock,
                    mouth = if (shock > 0.5f) Mouth.OH else Mouth.SMILE, smile = 1f - shock, glow = 1f - 0.5f * shock, ears = sin(t * 16f) * 0.3f * shock,
                    left = Offset(-150f - 40f * shock, 262f - 130f * shock), right = Offset(150f + 40f * shock, 262f - 130f * shock),
                )
            }
        }
    }
}

/** One time through a book: two lines, over with the page, one more line, then a smile at the student. */
private fun reading(t: Float, mood: Mood, body: Body): Pose {
    val down = ease(t, 0f, 0.5f) - ease(t, 6f, 6.4f)
    val line = when {
        t < 1.9f -> ease(t, 0.5f, 1.8f)
        t < 3.4f -> ease(t, 2f, 3.3f)
        t < 4.6f -> 1 - ease(t, 3.4f, 4.2f)
        else -> ease(t, 4.6f, 5.9f)
    }
    val glad = ease(t, 6.1f, 6.5f)
    val found = during(t, 5f, 6.1f, 0.2f) // Something in the book is exciting.
    return Pose(
        mood, maxOf(body.lids, 0.2f * down * (1 - found)), reads = true, page = ease(t, 3.4f, 4.3f),
        gaze = Offset((line * 1.9f - 0.95f) * down, 1.5f * down), smile = 0.75f - 0.75f * down + 0.7f * found, wide = 1f + 0.1f * found, glow = 0.7f * maxOf(found, glad * (1 - ease(t, 7f, 7.6f))),
        ears = sin((t - 6.2f) * 14f) * glad * (1 - ease(t, 6.9f, 7.5f)) + 0.25f * sin(t * 1.65f) * down + sin(t * 18f) * 0.5f * found,
        tilt = (line * 5f - 2.5f) * down + 5f * glad * (1 - ease(t, 6.9f, 7.6f)), squash = body.squash, lift = body.lift + 0.07f * glad * (1 - ease(t, 6.8f, 7.3f)),
    )
}

private val Night = Color(0xFF7C8BEA)

/** Small signs in the air around Pace that make the mood clear from far away. [middle] is the middle of the head and [r] half its width. */
fun DrawScope.signs(mood: Mood, t: Float, middle: Offset, r: Float) {
    fun at(x: Float, y: Float) = middle + Offset(x * r, y * r)
    when (mood) {
        Mood.CHEER, Mood.PROUD -> SPARKS.forEachIndexed { i, (x, y) ->
            val light = 0.25f + 0.75f * abs(sin(t * PI.toFloat() * (if (mood == Mood.PROUD) 0.5f else 1f) + i * 1.3f + 0.6f))
            spark(at(x, y), r * (0.13f + 0.13f * light), if (i % 2 == 0) Gold else Color.White, light)
        }
        Mood.THINK -> {
            val grow = 0.94f + 0.06f * sin(t / 6f * TURN * 3)
            val line = Stroke(r * 0.045f)
            listOf(Triple(0.98f, -0.62f, 0.07f), Triple(1.16f, -0.86f, 0.12f), Triple(1.34f, -1.3f, 0.38f * grow)).forEach { (x, y, size) ->
                drawCircle(Color.White, size * r, at(x, y))
                drawCircle(Night, size * r, at(x, y), 0.55f, line)
            }
            val cloud = at(1.34f, -1.3f)
            if (t < 3f) repeat(3) { i ->
                val hop = sin((t * 1.4f - i * 0.16f) * TURN).coerceAtLeast(0f)
                drawCircle(Night, r * 0.062f, cloud + Offset((i - 1) * r * 0.2f, -hop * r * 0.09f))
            } else {
                // A question mark.
                val hook = Path().apply {
                    moveTo(cloud.x - r * 0.1f, cloud.y - r * 0.08f)
                    cubicTo(cloud.x - r * 0.1f, cloud.y - r * 0.27f, cloud.x + r * 0.16f, cloud.y - r * 0.24f, cloud.x + r * 0.11f, cloud.y - r * 0.05f)
                    quadraticTo(cloud.x + r * 0.08f, cloud.y, cloud.x, cloud.y + r * 0.07f)
                }
                rotate(6f * sin(t * 5f), cloud) {
                    drawPath(hook, Night, style = Stroke(r * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawCircle(Night, r * 0.052f, cloud + Offset(0f, r * 0.2f))
                }
            }
        }
        Mood.SLEEP -> repeat(3) { i ->
            val way = (t / 4f + i / 3f) % 1f
            val s = r * (0.16f + way * 0.24f)
            val from = at(1.12f + way * 0.42f, -0.35f - way * 1.2f)
            val z = Path().apply { moveTo(from.x, from.y); lineTo(from.x + s, from.y); lineTo(from.x, from.y + s); lineTo(from.x + s, from.y + s) }
            drawPath(z, Night, alpha = sin(way * PI.toFloat()), style = Stroke(r * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Mood.LISTEN -> repeat(3) { i ->
            val way = (t / 3.2f + i / 3f) % 1f
            val side = if (i == 1) -1 else 1
            note(at(side * (1.22f + 0.14f * sin(way * 9f)) - 0.05f, 0.1f - way * 1.5f), r * 0.24f, listOf(Gold, Color(0xFFFF7FA0), Night)[i], sin(way * PI.toFloat()))
        }
        Mood.WOW -> {
            val out = (t / 0.9f).coerceIn(0f, 1f)
            if (out < 1f) listOf(-78f, -54f, 54f, 78f).forEach { turn ->
                rotate(turn, middle) { drawLine(Gold, middle - Offset(0f, r * (1.3f + 0.2f * out)), middle - Offset(0f, r * (1.44f + 0.3f * out)), r * 0.1f, StrokeCap.Round, alpha = 1 - out) }
            }
        }
        else -> Unit
    }
}

private val SPARKS = listOf(-1.38f to -0.55f, 1.42f to -0.75f, -1.1f to -1.35f, 1.05f to -1.45f, 1.45f to 0.55f)

/** A small star with four points. */
fun DrawScope.spark(at: Offset, size: Float, color: Color, alpha: Float = 1f) = drawPath(
    Path().apply {
        moveTo(at.x, at.y - size)
        quadraticTo(at.x, at.y, at.x + size, at.y)
        quadraticTo(at.x, at.y, at.x, at.y + size)
        quadraticTo(at.x, at.y, at.x - size, at.y)
        quadraticTo(at.x, at.y, at.x, at.y - size)
        close()
    },
    color, alpha,
)

private fun DrawScope.note(at: Offset, size: Float, color: Color, alpha: Float) {
    drawOval(color, at + Offset(-size * 0.45f, size * 0.5f), Size(size * 0.62f, size * 0.46f), alpha)
    drawLine(color, at + Offset(size * 0.12f, size * 0.7f), at + Offset(size * 0.12f, -size * 0.55f), size * 0.15f, StrokeCap.Round, alpha = alpha)
    drawLine(color, at + Offset(size * 0.12f, -size * 0.55f), at + Offset(size * 0.5f, -size * 0.2f), size * 0.17f, StrokeCap.Round, alpha = alpha)
}

/** The place that belongs to Pace: a round room with a floor, or a step on the ledge of the board. */
enum class Seat { ROOM, STEP, NONE }

/** The light in the room fits the mood. */
fun roomOf(mood: Mood) = when (mood) {
    Mood.CHEER, Mood.PROUD, Mood.WOW -> Gold
    Mood.SORRY -> Color(0xFF6FA8F5)
    Mood.THINK -> Color(0xFF9A8CFF)
    Mood.SLEEP -> Color(0xFF5867D8)
    Mood.LISTEN -> Color(0xFFFF8F6B)
    else -> Color(0xFF3FC493)
}

fun DrawScope.room(light: Color, middle: Offset, r: Float) {
    val ground = middle.y + r * 1.3f
    val center = Offset(middle.x, middle.y + r * 0.2f)
    val round = r * 1.36f
    drawCircle(light, round, center, 0.24f)
    val floor = Path().apply { addOval(Rect(center, round)) }
    clipPath(floor) { drawRect(light, Offset(center.x - round, ground), Size(round * 2, round), 0.42f) }
}

/** The room on a board: soft white light, because colors turn muddy on dark green. */
fun DrawScope.spotlight(middle: Offset, r: Float) = room(Color(0xFFE9FFF4), middle, r * 1.02f)

/** The step goes down behind the frame of the board, so it looks like a part of it. */
fun DrawScope.step(wood: Color, middle: Offset, r: Float) {
    val top = middle.y + r * 1.36f
    drawRoundRect(wood.darker(0.25f), Offset(middle.x - r * 1.25f, top + r * 0.14f), Size(r * 2.5f, r * 3f), CornerRadius(r * 0.16f))
    drawRoundRect(wood, Offset(middle.x - r * 1.4f, top), Size(r * 2.8f, r * 0.26f), CornerRadius(r * 0.13f))
    drawLine(Color.White, Offset(middle.x - r * 1.25f, top + r * 0.06f), Offset(middle.x + r * 1.25f, top + r * 0.06f), r * 0.035f, StrokeCap.Round, alpha = 0.35f)
}

/** Hearts that rise when the student taps Pace. */
fun DrawScope.hearts(t: Float, middle: Offset, r: Float) = listOf(-1.05f to 0.05f, 1.1f to 0f, 0.75f to 0.18f).forEachIndexed { i, (x, late) ->
    val way = ((t - late) / (1 - late)).coerceIn(0f, 1f)
    if (way > 0f && way < 1f) {
        val at = middle + Offset(x * r + sin(way * 6f + i) * r * 0.08f, -r * (0.5f + way * 1.1f))
        val s = r * (0.13f + 0.12f * way)
        val heart = Path().apply {
            moveTo(at.x, at.y + s)
            cubicTo(at.x - s * 1.7f, at.y - s * 0.2f, at.x - s * 0.8f, at.y - s * 1.3f, at.x, at.y - s * 0.45f)
            cubicTo(at.x + s * 0.8f, at.y - s * 1.3f, at.x + s * 1.7f, at.y - s * 0.2f, at.x, at.y + s)
            close()
        }
        drawPath(heart, Color(0xFFFF6B8E), 1 - way * way)
    }
}

/** Headphones over the head, in the units of the parts. */
internal fun DrawScope.headphones() {
    drawArc(Color(0xFF2B2F4A), 190f, 160f, false, Offset(-214f, -222f), Size(428f, 440f), style = Stroke(26f, cap = StrokeCap.Round))
    drawArc(Color(0xFF6671A8), 205f, 70f, false, Offset(-219f, -227f), Size(438f, 450f), style = Stroke(6f, cap = StrokeCap.Round))
    listOf(-1, 1).forEach { side ->
        val x = side * 207f
        drawRoundRect(Color(0xFF2B2F4A), Offset(x - 26f - side * 10f, -52f), Size(52f, 126f), CornerRadius(26f))
        drawRoundRect(Color(0xFFFF6A2B), Offset(x - 23f + side * 9f, -44f), Size(46f, 110f), CornerRadius(23f))
        drawRoundRect(Color(0xFFFFB38A), Offset(x - 12f + side * 9f, -32f), Size(11f, 52f), CornerRadius(6f), alpha = 0.9f)
    }
}
