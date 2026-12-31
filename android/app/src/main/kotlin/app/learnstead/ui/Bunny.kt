package app.learnstead.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.learnstead.R
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Pace, a plush hare with a headband. Soft parts are pictures from tools/pace/make_pace.py. Lines that change are drawn here.
// Sizes are in units of those pictures: (0, 0) is the middle of the head, which is 416 wide.

/** Open eyes, two arcs of joy, or eyes with stars in them. */
enum class Eyes { OPEN, GLAD, STARS }

enum class Mouth { SMILE, SAD, HMM, OH }

/** What one picture of Pace looks like. */
class Pose(
    val mood: Mood = Mood.CALM,
    /** 0 is open, 1 is closed. */
    val lids: Float = 0f,
    /** Swings the feet and arms from -1 to 1. */
    val step: Float = 0f,
    /** Raises the body from the ground. */
    val lift: Float = 0f,
    /** Presses the body flat when above 0, on landing, and long when below 0, in the air. */
    val squash: Float = 0f,
    /** Sits on the ground and holds an open book. */
    val reads: Boolean = false,
    /** Turns a page, from 0 to 1. */
    val page: Float = 0f,
    /** Where the eyes look, from -1 to 1. */
    val gaze: Offset = Offset.Zero,
    /** 0 is a closed smile, 1 an open one. */
    val smile: Float = 0f,
    /** Swings the ears from -1 to 1. */
    val ears: Float = 0f,
    /** Leans the head in degrees. */
    val tilt: Float = 0f,
    /** Waves with one hand, from -1 to 1. Null keeps it down. */
    val wave: Float? = null,
    /** A thing shown in the raised hand. */
    val prop: Painter? = null,
    val eyes: Eyes = when (mood) {
        Mood.CHEER -> Eyes.GLAD
        Mood.PROUD -> Eyes.STARS
        else -> Eyes.OPEN
    },
    val mouth: Mouth = when (mood) {
        Mood.SORRY -> Mouth.SAD
        Mood.THINK -> Mouth.HMM
        else -> Mouth.SMILE
    },
    /** The size of the eyes. */
    val wide: Float = 1f,
    /** How far the ears hang to the sides, in degrees. Below 0 they stand up straight. */
    val droop: Float = if (mood == Mood.SORRY) 30f else if (mood == Mood.SLEEP) 38f else 0f,
    /** Where a hand is. Null leaves it to the mood. */
    val left: Offset? = null,
    val right: Offset? = null,
    /** Warm cheeks, from 0 to 1. */
    val glow: Float = if (mood == Mood.CHEER || mood == Mood.PROUD) 1f else 0f,
    /** A tear on its way down, from 0 to 1. */
    val tear: Float = 0f,
    /** From sad at 0 to a brave smile at 1. */
    val hope: Float = 0f,
    /** Turns and grows the stars in the eyes, from -1 to 1. */
    val twinkle: Float = 0f,
    /** Holds a piece of chalk in the right hand. */
    val chalk: Boolean = false,
    /** One breath in the sleep, from 0 to 1. */
    val breath: Float = 0f,
)

/** The pictures of the parts, with the place of their upper left corner. */
enum class PacePart(@param:DrawableRes private val picture: Int, val x: Int, val y: Int) {
    TAIL(R.drawable.pace_tail, 85, 259),
    EAR_LEFT(R.drawable.pace_ear_left, -173, -337),
    EAR_RIGHT(R.drawable.pace_ear_right, 43, -336),
    BODY(R.drawable.pace_body, -142, 111),
    SOLE_LEFT(R.drawable.pace_sole_left, -163, 262),
    SOLE_RIGHT(R.drawable.pace_sole_right, 45, 261),
    FOOT(R.drawable.pace_foot, -63, -38),
    ARM(R.drawable.pace_arm, -38, -31),
    PAW(R.drawable.pace_paw, -38, -41),
    HEAD(R.drawable.pace_head, -210, -215),
    EYE(R.drawable.pace_eye, -38, -46),
    PAGES(R.drawable.pace_pages, -128, 181),
    COVER(R.drawable.pace_cover, -138, 205),
    ;

    /** The picture in full, half, quarter and eighth size. Small places take a small one, or the edges would flicker. */
    private val sizes: List<ImageBitmap> by lazy {
        val full = BitmapFactory.decodeResource(resources, picture, BitmapFactory.Options().apply { inScaled = false })
        generateSequence(full) { Bitmap.createScaledBitmap(it, (it.width + 1) / 2, (it.height + 1) / 2, true) }.take(4).map { it.asImageBitmap() }.toList()
    }

    val size get() = sizes[0].let { IntSize(it.width, it.height) }

    /** The picture for a drawing at [scale] of the full size. */
    fun at(scale: Float) = sizes[if (scale > 0.5f) 0 else if (scale > 0.25f) 1 else if (scale > 0.125f) 2 else 3]

    companion object {
        private lateinit var resources: Resources

        /** Called once when the app starts. */
        fun use(app: Context) { resources = app.applicationContext.resources }

        /** Reads all pictures, so that the first screen does not wait for them. */
        fun load() = entries.forEach { it.at(1f) }
    }
}

private val OutLine = Color(0xFF22121C)
private val Lip = Color(0xFF3A1C28)
private val Fold = Color(0xFF5F6FD6)

/** Draws Pace. [r] is about half the width of the head, and the feet stand 1.42 [r] below [center]. */
fun DrawScope.drawPace(center: Offset, r: Float, pose: Pose) {
    val unit = r / 222f
    val ground = center.y + r * 1.42f
    val rise = pose.lift * 222f
    withTransform({
        translate(center.x, ground)
        scale(unit * (1 + pose.squash), unit * (1 - pose.squash), Offset.Zero)
        translate(0f, if (pose.reads) -382f else -396f)
    }) { hare(pose, rise, unit) }
}

private fun DrawScope.part(part: PacePart, unit: Float, at: Offset = Offset.Zero) = drawImage(
    part.at(unit), dstOffset = IntOffset(part.x + at.x.toInt(), part.y + at.y.toInt()), dstSize = part.size,
)

/** An arm from the shoulder in the direction of [hand]. */
private fun DrawScope.arm(shoulder: Offset, hand: Offset, unit: Float, length: Float = 1f) {
    val turn = atan2(hand.y - shoulder.y, hand.x - shoulder.x) * 180f / PI.toFloat() - 90f
    withTransform({ translate(shoulder.x, shoulder.y); rotate(turn, Offset.Zero); scale(1f, length, Offset.Zero) }) { part(PacePart.ARM, unit) }
}

private fun DrawScope.hare(pose: Pose, rise: Float, unit: Float) {
    val mood = pose.mood
    if (!pose.reads) listOf(-1, 1).forEach { side ->
        val swing = side * pose.step
        part(PacePart.FOOT, unit, Offset(side * 66f + swing * 62f, 358f - rise * 0.75f - swing.coerceAtLeast(0f) * 46f))
    }
    translate(0f, -rise) {
        part(PacePart.TAIL, unit)
        // The ears stand behind the body and the head.
        rotate(pose.tilt, Offset(0f, 150f)) {
            val droop = pose.droop
            rotate(-droop + pose.ears * 6f, Offset(-92f, -110f)) { part(PacePart.EAR_LEFT, unit) }
            rotate(droop + pose.ears * 6f, Offset(92f, -110f)) { part(PacePart.EAR_RIGHT, unit) }
        }
        part(PacePart.BODY, unit)
        if (pose.reads) {
            part(PacePart.SOLE_LEFT, unit)
            part(PacePart.SOLE_RIGHT, unit)
        } else {
            listOf(-1, 1).forEach { side ->
                val shoulder = Offset(side * 104f, 196f)
                when {
                    pose.prop != null && side == -1 -> arm(shoulder, Offset(-226f, 206f), unit)
                    pose.wave != null && side == 1 -> arm(shoulder, Offset(212f + pose.wave * 26f, 92f + pose.wave * 10f), unit)
                    mood == Mood.THINK && side == 1 -> Unit
                    side == 1 && pose.right != null -> {
                        arm(shoulder, pose.right, unit)
                        if (pose.chalk) chalk(shoulder, pose.right)
                    }
                    side == -1 && pose.left != null -> arm(shoulder, pose.left, unit)
                    mood == Mood.CHEER -> arm(shoulder, Offset(side * 196f, 92f), unit)
                    else -> arm(shoulder, Offset(side * 138f - pose.step * 60f, 320f), unit, 0.86f)
                }
            }
        }
        rotate(pose.tilt, Offset(0f, 150f)) {
            part(PacePart.HEAD, unit)
            face(pose, unit)
            if (mood == Mood.LISTEN) headphones()
        }
        if (mood == Mood.THINK && !pose.reads) arm(Offset(118f, 262f), pose.right ?: Offset(52f, 156f), unit)
        pose.prop?.let { painter ->
            rotate(-8f + pose.ears * 3f, Offset(-226f, 206f)) {
                translate(-352f, 36f) { with(painter) { draw(Size(224f, 224f)) } }
            }
            part(PacePart.PAW, unit, Offset(-212f, 238f))
        }
        if (pose.reads) {
            part(PacePart.PAGES, unit)
            if (pose.page > 0f && pose.page < 1f) leaf(pose.page)
            part(PacePart.COVER, unit)
            listOf(-1, 1).forEach { side ->
                part(PacePart.PAW, unit, Offset(side * 140f, 252f))
                listOf(240f, 254f).forEach { y -> drawLine(Fold, Offset(side * 112f, y), Offset(side * 125f, y), 4f, StrokeCap.Round, alpha = 0.6f) }
            }
        }
    }
}

/** A piece of chalk in the paw at the end of an arm. */
private fun DrawScope.chalk(shoulder: Offset, hand: Offset) {
    val way = (hand - shoulder).let { it / it.getDistance() }
    val paw = shoulder + way * 150f
    drawLine(Color(0xFFE0A23A), paw + Offset(2f, 0f), paw + Offset(34f, -84f), 28f, StrokeCap.Round)
    drawLine(Color(0xFFFFE08A), paw + Offset(-1f, -2f), paw + Offset(31f, -86f), 18f, StrokeCap.Round)
}

/** The page that goes over, from right to left. */
private fun DrawScope.leaf(page: Float) {
    val x = cos(page * PI.toFloat()) * 119f
    val up = sin(page * PI.toFloat()) * 62f
    val leaf = Path().apply {
        moveTo(0f, 212f)
        quadraticTo(x * 0.45f, 188f - up, x, 194f - up)
        lineTo(x, 280f - up)
        lineTo(0f, 306f)
        close()
    }
    drawPath(leaf, Color.White)
    drawPath(leaf, Color(0xFFE4CFAE), style = Stroke(3f, join = StrokeJoin.Round))
}

private val Blush = Color(0xFFFF5F86)
private val Lid = Color(0xFFBECAFB)
private val Tear = Color(0xFF6FC3FF)

private fun DrawScope.face(pose: Pose, unit: Float) {
    val mood = pose.mood
    val sad = if (mood == Mood.SORRY) 1f - pose.hope else 0f
    if (pose.glow > 0f) listOf(-1, 1).forEach { side ->
        val cheek = Offset(side * 146f, 84f)
        drawCircle(Brush.radialGradient(listOf(Blush, Blush.copy(alpha = 0f)), cheek, 50f), 50f, cheek, alpha = 0.75f * pose.glow)
    }
    listOf(-1, 1).forEach { side ->
        val x = side * 94f
        val closed = if (mood == Mood.SLEEP) 1f else pose.lids
        val eye = Offset(x + pose.gaze.x * 12f, 20f + pose.gaze.y * 8f + closed * 23f)
        when {
            pose.eyes == Eyes.GLAD -> drawPath(Path().apply { moveTo(x - 39f, 34f); quadraticTo(x, -34f, x + 39f, 34f) }, OutLine, style = Stroke(15f, cap = StrokeCap.Round))
            closed > 0.8f -> drawPath(Path().apply { moveTo(x - 37f, 26f); quadraticTo(x, 62f, x + 37f, 26f) }, OutLine, style = Stroke(13f, cap = StrokeCap.Round))
            else -> withTransform({
                translate(eye.x, eye.y)
                scale(pose.wide, pose.wide * (1f - closed * 0.75f), Offset.Zero)
            }) {
                part(PacePart.EYE, unit)
                if (pose.eyes == Eyes.STARS) star(30f + 4f * pose.twinkle, 9f * pose.twinkle)
                if (sad > 0f) {
                    // The lid hangs down on the outer side, and the eye is wet.
                    clipPath(Path().apply { addOval(Rect(-40f, -48f, 40f, 48f)) }) {
                        drawPath(Path().apply { moveTo(-side * 44f, -52f); lineTo(side * 48f, -54f); lineTo(side * 48f, 4f); quadraticTo(side * 8f, -22f, -side * 44f, -40f); close() }, Lid, alpha = sad)
                    }
                    drawPath(Path().apply { moveTo(side * 38f, -1f); quadraticTo(side * 8f, -22f, -side * 28f, -34f) }, OutLine, sad, Stroke(8f, cap = StrokeCap.Round))
                    drawPath(Path().apply { moveTo(-27f, 26f); quadraticTo(0f, 48f, 27f, 26f); quadraticTo(0f, 32f, -27f, 26f); close() }, Color(0xFFBFE6FF), alpha = 0.9f * sad)
                }
            }
        }
        val brow = Stroke(15f, cap = StrokeCap.Round)
        when {
            mood == Mood.SORRY -> drawLine(Fold, Offset(side * 58f, -62f + 8f * pose.hope), Offset(side * 112f, -38f - 14f * pose.hope), 15f, StrokeCap.Round)
            mood == Mood.THINK -> drawLine(Fold, Offset(side * 68f, if (side == 1) -62f else -40f), Offset(side * 118f, if (side == 1) -70f else -46f), 15f, StrokeCap.Round)
            mood == Mood.WOW -> drawPath(Path().apply { moveTo(side * 66f, -66f); quadraticTo(side * 94f, -92f, side * 122f, -64f) }, Fold, alpha = ((pose.wide - 1.04f) * 6f).coerceIn(0f, 1f), style = brow)
            mood == Mood.TEACH || mood == Mood.HAPPY -> drawPath(Path().apply { moveTo(side * 70f, -52f); quadraticTo(side * 94f, -68f, side * 118f, -48f) }, Fold, alpha = 0.85f, style = Stroke(11f, cap = StrokeCap.Round))
        }
    }
    if (pose.tear > 0f && pose.tear < 1f) {
        val y = 62f + pose.tear * 96f
        val size = 11f + 9f * (pose.tear * 3f).coerceAtMost(1f)
        val drop = Path().apply {
            moveTo(-116f, y - size * 1.9f)
            cubicTo(-116f + size * 0.4f, y - size, -116f + size, y - size * 0.4f, -116f + size, y)
            cubicTo(-116f + size, y + size * 1.3f, -116f - size, y + size * 1.3f, -116f - size, y)
            cubicTo(-116f - size, y - size * 0.4f, -116f - size * 0.4f, y - size, -116f, y - size * 1.9f)
            close()
        }
        val fade = ((1 - pose.tear) * 5f).coerceAtMost(1f)
        drawPath(drop, Tear, alpha = fade)
        drawCircle(Color.White, size * 0.28f, Offset(-116f - size * 0.35f, y - size * 0.1f), 0.9f * fade)
    }

    val line = Stroke(7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when {
        pose.mouth == Mouth.SAD && pose.hope < 0.5f -> drawPath(Path().apply { moveTo(-27f, 108f); cubicTo(-16f, 80f, 14f, 82f, 27f, 108f) }, Lip, style = Stroke(9f, cap = StrokeCap.Round))
        pose.mouth == Mouth.HMM -> drawPath(Path().apply { moveTo(-24f, 96f); quadraticTo(-4f, 84f, 10f, 93f); quadraticTo(18f, 98f, 26f, 88f) }, Lip, style = Stroke(9f, cap = StrokeCap.Round))
        pose.mouth == Mouth.OH -> {
            drawOval(Lip, Offset(-19f, 82f), Size(38f, 46f))
            drawOval(Color(0xFFFF7F95), Offset(-11f, 106f), Size(22f, 17f))
        }
        else -> {
            val joy = pose.eyes != Eyes.OPEN
            val wide = if (mood == Mood.CHEER) 1.25f else pose.smile
            // A big laugh is wider, not only deeper.
            withTransform({ if (joy) scale(1.3f, 1.15f, Offset(0f, 78f)) }) {
                if (wide > 0.05f) {
                    val low = 78f + 42f * wide
                    drawPath(Path().apply { moveTo(-21f, 80f); quadraticTo(0f, 91f, 21f, 80f); cubicTo(20f, low, -20f, low, -21f, 80f); close() }, Color(0xFF8E1F38))
                    val tongue = 78f + 27f * wide
                    drawPath(
                        Path().apply { moveTo(-12.4f, tongue); quadraticTo(0f, 78f + 13f * wide, 12.4f, tongue); quadraticTo(0f, 78f + 40f * wide, -12.4f, tongue); close() },
                        Color(0xFFFF7F95), alpha = (wide * 3f).coerceAtMost(1f),
                    )
                }
                val lips = Path().apply {
                    moveTo(-26f, 78f)
                    quadraticTo(-22f, 90f, -11f, 89f)
                    quadraticTo(-1f, 87f, 0f, 76f)
                    quadraticTo(1f, 87f, 11f, 89f)
                    quadraticTo(22f, 90f, 26f, 78f)
                }
                drawPath(lips, Lip, style = line)
            }
        }
    }
    if (mood == Mood.SLEEP && pose.breath > 0.05f) {
        val size = 12f + 30f * pose.breath
        drawCircle(Color(0xFFCDE9FF), size, Offset(20f + size * 0.75f, 66f + size * 0.35f), 0.7f)
        drawCircle(Color.White, size * 0.2f, Offset(20f + size * 0.45f, 66f), 0.95f)
    }
}

/** A star with five points in the middle of an eye. */
private fun DrawScope.star(size: Float, turn: Float) {
    val star = Path().apply {
        repeat(10) { i ->
            val far = if (i % 2 == 0) size else size * 0.5f
            val angle = (i * 36f - 90f + turn) * PI.toFloat() / 180f
            if (i == 0) moveTo(cos(angle) * far, sin(angle) * far) else lineTo(cos(angle) * far, sin(angle) * far)
        }
        close()
    }
    drawPath(star, Color(0xFFFFD84D))
    drawPath(star, Color(0xFFFFD84D), style = Stroke(6f, join = StrokeJoin.Round))
    drawCircle(Color.White, 7f, Offset(-13f, -24f))
}
