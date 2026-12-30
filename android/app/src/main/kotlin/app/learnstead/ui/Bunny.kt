package app.learnstead.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Pace, a plush hare with a headband. All sizes are in parts of r, half the width of the head.

private val FurLight = Color(0xFFD9E3FF)
private val Fur = Color(0xFFA9BCFF)
private val FurDark = Color(0xFF7489E6)
private val CreamLight = Color(0xFFFFFFFF)
private val Cream = Color(0xFFFFF3E2)
private val CreamDark = Color(0xFFF3D9BD)
private val Pink = Color(0xFFFF9DB0)
private val PinkDark = Color(0xFFF2708C)
private val Band = Color(0xFFFF5A1F)
private val BandDark = Color(0xFFD93E08)
private val Eye = Color(0xFF2B1B3A)
private val EyeWarm = Color(0xFF7A4A3A)

/** What one picture of Pace looks like. */
class Pose(
    val mood: Mood = Mood.CALM,
    /** 0 is open, 1 is closed. */
    val lids: Float = 0f,
    /** Swings the legs from -1 to 1. */
    val step: Float = 0f,
    /** Raises the body from the ground. */
    val lift: Float = 0f,
    /** Sits on the ground and holds an open book. */
    val reads: Boolean = false,
    /** Turns a page, from 0 to 1. */
    val page: Float = 0f,
    /** Where the eyes look, from -1 to 1. */
    val gaze: Offset = Offset.Zero,
    /** 0 is a small smile, 1 a wide one. */
    val smile: Float = 0f,
    /** Swings the ears from -1 to 1. */
    val ears: Float = 0f,
    /** Leans the head in degrees. */
    val tilt: Float = 0f,
    /** Waves with one hand, from -1 to 1. Null keeps it down. */
    val wave: Float? = null,
    /** A thing shown in the raised hand. */
    val prop: Painter? = null,
)

/** Something round and soft: light from the upper left, darker at the edge. */
private fun DrawScope.plush(at: Offset, w: Float, h: Float, light: Color, main: Color, dark: Color) {
    val size = Size(w * 2, h * 2)
    val big = maxOf(w, h)
    drawOval(
        Brush.radialGradient(0f to light, 0.55f to main, 1f to dark, center = at + Offset(-w * 0.32f, -h * 0.42f), radius = big * 1.75f),
        at - Offset(w, h), size,
    )
}

private fun DrawScope.fur(at: Offset, w: Float, h: Float) = plush(at, w, h, FurLight, Fur, FurDark)
private fun DrawScope.cream(at: Offset, w: Float, h: Float) = plush(at, w, h, CreamLight, Cream, CreamDark)

private fun DrawScope.limb(from: Offset, to: Offset, width: Float) {
    drawLine(FurDark, from + Offset(width * 0.05f, width * 0.07f), to + Offset(width * 0.05f, width * 0.07f), width, StrokeCap.Round)
    drawLine(Fur, from, to, width * 0.94f, StrokeCap.Round)
}

/** Draws Pace around [center], with the feet at 1.42 [r] below it. */
fun DrawScope.drawPace(center: Offset, r: Float, pose: Pose) {
    val mood = pose.mood
    val c = center - Offset(0f, pose.lift * r)
    val sits = pose.reads
    fun at(x: Float, y: Float) = c + Offset(x * r, y * r)
    // A small picture needs fewer details.
    val fine = r > 14f * density

    cream(at(0.6f, 0.98f), r * 0.24f, r * 0.24f) // The tail.

    if (!sits) listOf(-1, 1).forEach { side ->
        val swing = side * pose.step
        val foot = Offset(c.x + side * r * 0.3f + swing * r * 0.36f, center.y + r * 1.28f - pose.lift * r * 0.7f - swing.coerceAtLeast(0f) * r * 0.24f)
        limb(at(side * 0.27f, 1f), foot - Offset(0f, r * 0.06f), r * 0.3f)
        fur(foot + Offset(r * 0.05f, 0f), r * 0.29f, r * 0.17f)
    }

    fur(at(0f, 0.82f), r * 0.58f, r * 0.55f)
    cream(at(0f, 0.88f), r * 0.38f, r * 0.4f)

    if (sits) listOf(-1, 1).forEach { side ->
        val sole = at(side * 0.55f, 1.2f)
        rotate(side * 14f, sole) {
            fur(sole, r * 0.25f, r * 0.29f)
            drawOval(Pink, sole + Offset(-r * 0.12f, -r * 0.02f), Size(r * 0.24f, r * 0.21f))
            listOf(-0.13f, 0f, 0.13f).forEach { x -> drawCircle(Pink, r * 0.05f, sole + Offset(x * r, -r * (0.15f - x * x * 2f))) }
        }
    }

    // Arms that hang or wave are behind the head. Hands that hold something come last.
    if (!sits) listOf(-1, 1).forEach { side ->
        val shoulder = at(side * 0.46f, 0.62f)
        val wave = pose.wave
        val hand = when {
            pose.prop != null && side == -1 -> at(-0.98f, 0.62f)
            wave != null && side == 1 -> at(1.06f + wave * 0.12f, 0.1f - 0.05f * wave * wave)
            mood == Mood.CHEER -> at(side * 1.08f, 0.02f)
            mood == Mood.THINK && side == 1 -> null
            else -> at(side * (0.74f + 0.03f * pose.step), 0.98f - side * pose.step * 0.22f)
        }
        if (hand != null) {
            limb(shoulder, hand, r * 0.25f)
            fur(hand, r * 0.16f, r * 0.16f)
        }
    }

    rotate(pose.tilt, at(0f, 0.45f)) { head(c, r, pose, fine) }

    if (mood == Mood.THINK && !sits) {
        limb(at(0.5f, 0.75f), at(0.3f, 0.46f), r * 0.24f)
        fur(at(0.27f, 0.42f), r * 0.17f, r * 0.15f)
    }
    pose.prop?.let { painter ->
        val s = r * 1.05f
        val spot = at(-1.06f, 0.5f) - Offset(s / 2, s / 2)
        rotate(-8f + pose.ears * 3, at(-0.98f, 0.62f)) { translate(spot.x, spot.y) { with(painter) { draw(Size(s, s)) } } }
        fur(at(-0.8f, 0.86f), r * 0.16f, r * 0.15f)
    }
    if (sits) book(c, r, pose.page)
}

private fun DrawScope.head(c: Offset, r: Float, pose: Pose, fine: Boolean) {
    val mood = pose.mood
    fun at(x: Float, y: Float) = c + Offset(x * r, y * r)

    // Long ears. The right one folds over, which makes Pace easy to know.
    listOf(-1, 1).forEach { side ->
        val droop = if (mood == Mood.SORRY) 34f else if (mood == Mood.SLEEP) 46f else 0f
        val root = at(side * 0.36f, -0.72f)
        rotate(side * (11f + droop) + pose.ears * 7f, root) {
            fur(root + Offset(0f, -r * 0.46f), r * 0.235f, r * 0.62f)
            drawOval(Brush.verticalGradient(listOf(Pink, PinkDark), root.y - r * 0.95f, root.y), root + Offset(-r * 0.115f, -r * 0.93f), Size(r * 0.23f, r * 0.9f))
            if (side == 1) {
                val bend = root + Offset(0f, -r * 0.82f)
                rotate(112f - pose.ears * 16f, bend) { fur(bend + Offset(0f, -r * 0.2f), r * 0.225f, r * 0.37f) }
            }
        }
    }

    fur(at(0f, -0.2f), r * 0.98f, r * 0.8f)
    val face = Path().apply { addOval(Rect(at(-0.98f, -1f), Size(r * 1.96f, r * 1.6f))) }
    clipPath(face) {
        // The headband.
        val top = at(-1.25f, -0.93f)
        drawArc(BandDark, 200f, 140f, false, top + Offset(0f, r * 0.05f), Size(r * 2.5f, r * 1.7f), style = Stroke(r * 0.2f))
        drawArc(Band, 200f, 140f, false, top, Size(r * 2.5f, r * 1.7f), style = Stroke(r * 0.2f))
        if (fine) drawArc(Color.White.copy(alpha = 0.85f), 200f, 140f, false, top, Size(r * 2.5f, r * 1.7f), style = Stroke(r * 0.045f))
        cream(at(0f, 0.36f), r * 0.6f, r * 0.42f)
        listOf(-1, 1).forEach { side ->
            drawCircle(Brush.radialGradient(listOf(PinkDark.copy(alpha = 0.6f), PinkDark.copy(alpha = 0f)), at(side * 0.68f, 0.16f), r * 0.22f), r * 0.22f, at(side * 0.68f, 0.16f))
        }
    }
    if (fine) {
        // A tuft of hair over the band.
        val hair = Path().apply {
            moveTo(at(-0.16f, -0.96f).x, at(0f, -0.96f).y)
            quadraticTo(at(-0.2f, -1.24f).x, at(0f, -1.24f).y, at(0.02f, -1.2f).x, at(0f, -1.2f).y)
            quadraticTo(at(-0.03f, -1.1f).x, at(0f, -1.1f).y, at(0.02f, -1.08f).x, at(0f, -1.08f).y)
            quadraticTo(at(0.12f, -1.2f).x, at(0f, -1.2f).y, at(0.24f, -1.12f).x, at(0f, -1.12f).y)
            quadraticTo(at(0.14f, -1.04f).x, at(0f, -1.04f).y, at(0.16f, -0.94f).x, at(0f, -0.94f).y)
            close()
        }
        drawPath(hair, Fur)
    }

    listOf(-1, 1).forEach { side ->
        eye(at(side * 0.42f, -0.1f), r, side, pose)
        if (mood == Mood.SORRY || mood == Mood.THINK && side == 1) {
            val y = if (mood == Mood.THINK) -0.5f else -0.46f
            drawLine(FurDark, at(side * 0.3f, y - if (mood == Mood.SORRY) 0.06f else 0f), at(side * 0.52f, y + if (mood == Mood.SORRY) 0.05f else -0.05f), r * 0.075f, StrokeCap.Round)
        }
    }

    // The nose and the mouth.
    val nose = Path().apply {
        moveTo(at(-0.1f, 0.1f).x, at(0f, 0.1f).y)
        quadraticTo(at(0f, 0.04f).x, at(0f, 0.04f).y, at(0.1f, 0.1f).x, at(0f, 0.1f).y)
        quadraticTo(at(0.08f, 0.2f).x, at(0f, 0.2f).y, at(0f, 0.22f).x, at(0f, 0.22f).y)
        quadraticTo(at(-0.08f, 0.2f).x, at(0f, 0.2f).y, at(-0.1f, 0.1f).x, at(0f, 0.1f).y)
    }
    drawPath(nose, PinkDark)
    val line = Stroke(r * 0.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val wide = if (mood == Mood.CHEER) 1f else pose.smile
    when {
        mood == Mood.SORRY -> drawArc(Eye, 205f, 130f, false, at(-0.13f, 0.32f), Size(r * 0.26f, r * 0.2f), style = line)
        mood == Mood.THINK -> drawOval(Eye, at(-0.09f, 0.3f), Size(r * 0.13f, r * 0.12f))
        else -> {
            if (wide > 0.05f) {
                val mouth = Path().apply {
                    moveTo(at(-0.2f, 0.29f).x, at(0f, 0.29f).y)
                    quadraticTo(at(0f, 0.33f).x, at(0f, 0.33f).y, at(0.2f, 0.29f).x, at(0f, 0.29f).y)
                    cubicTo(at(0.19f, 0.29f + 0.34f * wide).x, at(0f, 0.29f + 0.34f * wide).y, at(-0.19f, 0f).x, at(0f, 0.29f + 0.34f * wide).y, at(-0.2f, 0f).x, at(0f, 0.29f).y)
                }
                drawPath(mouth, Color(0xFF7A1E35))
                clipPath(mouth) {
                    drawOval(PinkDark, at(-0.13f, 0.29f + 0.14f * wide), Size(r * 0.26f, r * 0.22f))
                    drawRoundRect(Color.White, at(-0.075f, 0.27f), Size(r * 0.15f, r * 0.1f), CornerRadius(r * 0.02f))
                }
            }
            // Two small curves, as every hare has.
            drawArc(Eye, 10f, 150f, false, at(-0.21f, 0.2f), Size(r * 0.21f, r * 0.13f), style = line)
            drawArc(Eye, 20f, 150f, false, at(0f, 0.2f), Size(r * 0.21f, r * 0.13f), style = line)
        }
    }
}

private fun DrawScope.eye(at: Offset, r: Float, side: Int, pose: Pose) {
    val open = if (pose.mood == Mood.SLEEP) 0f else 1 - pose.lids
    val line = Stroke(r * 0.075f, cap = StrokeCap.Round)
    if (pose.mood == Mood.CHEER || open < 0.18f) {
        // Happy eyes curve up, closed ones curve down.
        val up = pose.mood == Mood.CHEER
        drawArc(Eye, if (up) 195f else 15f, 150f, false, at - Offset(r * 0.17f, r * if (up) 0.1f else 0.14f), Size(r * 0.34f, r * 0.26f), style = line)
        return
    }
    val w = r * 0.175f
    val h = r * 0.225f * open
    val spot = at + Offset(pose.gaze.x * r * 0.07f, pose.gaze.y * r * 0.055f + r * 0.02f)
    drawOval(Brush.verticalGradient(0f to Eye, 0.5f to Eye, 1f to EyeWarm, startY = spot.y - h, endY = spot.y + h), spot - Offset(w, h), Size(w * 2, h * 2))
    drawOval(Color.White, spot + Offset(-r * 0.095f + pose.gaze.x * r * 0.035f, -h * 0.72f), Size(r * 0.125f, r * 0.14f * open))
    drawCircle(Color.White, r * 0.034f * open, spot + Offset(r * 0.07f, h * 0.42f), alpha = 0.9f)
    // One lash gives the eye its shape.
    drawArc(Eye, if (side == 1) 262f else 188f, 90f, false, spot - Offset(w * 1.04f, h * 1.05f), Size(w * 2.08f, h * 2.1f), style = Stroke(r * 0.045f, cap = StrokeCap.Round))
}

/** An open book with its cover to the front. A page goes over from right to left. */
private fun DrawScope.book(c: Offset, r: Float, page: Float) {
    fun at(x: Float, y: Float) = c + Offset(x * r, y * r)
    fun side(way: Int, wide: Float, top: Float, low: Float, bow: Float) = Path().apply {
        at(0f, top).let { moveTo(it.x, it.y) }
        val a = at(way * wide * 0.5f, top - bow); val b = at(way * wide, top - bow * 0.55f)
        quadraticTo(a.x, a.y, b.x, b.y)
        at(way * wide, low - bow * 0.55f).let { lineTo(it.x, it.y) }
        val d = at(way * wide * 0.5f, low - bow); val e = at(0f, low)
        quadraticTo(d.x, d.y, e.x, e.y)
        close()
    }
    // The paper stands out over the cover.
    listOf(-1, 1).forEach { way ->
        drawPath(side(way, 0.66f, 0.6f, 1.1f, 0.13f), CreamDark)
        drawPath(side(way, 0.62f, 0.63f, 1.1f, 0.12f), Color(0xFFFFFCF5))
    }
    if (page > 0f && page < 1f) {
        val angle = page * PI.toFloat()
        val x = cos(angle) * 0.62f
        val up = sin(angle) * 0.34f
        val leaf = Path().apply {
            at(0f, 0.63f).let { moveTo(it.x, it.y) }
            val a = at(x * 0.45f, 0.5f - up); val b = at(x, 0.56f - up)
            quadraticTo(a.x, a.y, b.x, b.y)
            at(x, 0.95f - up).let { lineTo(it.x, it.y) }
            at(0f, 1.05f).let { lineTo(it.x, it.y) }
            close()
        }
        drawPath(leaf, Color.White)
        drawPath(leaf, CreamDark, style = Stroke(r * 0.025f, join = StrokeJoin.Round))
    }
    listOf(-1, 1).forEach { way ->
        drawPath(side(way, 0.7f, 0.74f, 1.22f, 0.12f), if (way == -1) Band else BandDark)
        val mark = at(way * 0.36f, 0.88f)
        drawCircle(Color.White, r * 0.1f, mark, alpha = 0.9f)
        drawCircle(if (way == -1) Band else BandDark, r * 0.045f, mark)
    }
    drawLine(Color(0xFFAF2E02), at(0f, 0.74f), at(0f, 1.22f), r * 0.05f, StrokeCap.Round)
    listOf(-1, 1).forEach { way ->
        fur(at(way * 0.7f, 0.94f), r * 0.17f, r * 0.19f)
        listOf(-0.05f, 0.05f).forEach { y -> drawLine(FurDark, at(way * 0.62f, 0.94f + y), at(way * 0.55f, 0.94f + y), r * 0.03f, StrokeCap.Round) }
    }
}
