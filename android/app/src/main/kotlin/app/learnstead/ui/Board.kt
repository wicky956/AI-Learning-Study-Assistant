package app.learnstead.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnstead.core.TeachStyle
import app.learnstead.sound.Sound
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// The blackboard: the one place in the app where things are taught.

val ChalkWhite = Color(0xFFF6F4EA)
val ChalkYellow = Color(0xFFFFDC66)
val ChalkPink = Color(0xFFFFB9CB)
val ChalkBlue = Color(0xFFAFE0F6)
val ChalkGreen = Color(0xFF9BE7BE)

/** The colors of parts, steps and branches, in this order. */
val CHALKS = listOf(ChalkYellow, ChalkBlue, ChalkPink, ChalkGreen)

/** A board with chalk on it. School has a wooden frame, the others are plain. */
@Composable
fun Board(modifier: Modifier = Modifier, radius: Dp = 16.dp, content: @Composable BoxScope.() -> Unit) {
    val look = LocalLook.current
    val wood = if (look.wood != null) 7.dp else 0.dp
    val lip = if (look.wood != null) 4.dp else 0.dp
    Box(
        modifier.drawBehind {
            val round = CornerRadius(radius.toPx())
            val face = Size(size.width, size.height - lip.toPx())
            look.wood?.let {
                drawRoundRect(it.darker(0.22f), Offset(0f, lip.toPx()), face, round)
                drawRoundRect(it, size = face, cornerRadius = round)
                // The light falls on the upper edge of the wood.
                drawRoundRect(Color.White.copy(alpha = 0.28f), Offset(5.dp.toPx(), 1.5.dp.toPx()), Size(face.width - 10.dp.toPx(), 1.5.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
            val w = wood.toPx()
            val inner = Size(face.width - 2 * w, face.height - 2 * w)
            drawRoundRect(look.board, Offset(w, w), inner, CornerRadius((radius.toPx() - w * 0.7f).coerceAtLeast(6.dp.toPx())))
            smudges(Offset(w, w), inner)
        }.padding(start = wood, end = wood, top = wood, bottom = wood + lip).clip(androidx.compose.foundation.shape.RoundedCornerShape(radius - wood * 0.7f)),
    ) {
        CompositionLocalProvider(LocalContentColor provides ChalkWhite, LocalTextStyle provides chalkStyle(24f)) { content() }
    }
}

/** What an eraser leaves behind. It is very faint, so that words stay easy to read. */
private fun DrawScope.smudges(at: Offset, area: Size) = clipRect(at.x, at.y, at.x + area.width, at.y + area.height) {
    listOf(Triple(0.18f, 0.72f, -14f), Triple(0.66f, 0.3f, -9f), Triple(0.84f, 0.86f, -18f)).forEach { (x, y, turn) ->
        val middle = at + Offset(area.width * x, area.height * y)
        rotate(turn, middle) {
            repeat(3) { i ->
                val wide = area.width * (0.42f - i * 0.1f)
                val high = 30.dp.toPx() - i * 7.dp.toPx()
                drawRoundRect(Color.White.copy(alpha = 0.012f), middle - Offset(wide / 2, high / 2), Size(wide, high), CornerRadius(high / 2))
            }
        }
    }
}

/** Letters on the board. [size] is meant for the chalk font, and other fonts are made to look as large. */
@Composable
fun chalkStyle(size: Float, align: TextAlign = TextAlign.Start): TextStyle = LocalLook.current.let { chalk(size, it.font, it.type, align) }

/** All letters on the board follow this. */
private const val CHALK_SIZE = 0.86f

internal fun chalk(size: Float, font: FontFamily, type: Float, align: TextAlign = TextAlign.Start) = TextStyle(
    fontFamily = font, fontSize = (size * CHALK_SIZE * type).sp, lineHeight = (size * CHALK_SIZE * type * if (type == 1f) 1.18f else 1.34f).sp, textAlign = align,
    fontWeight = if (type == 1f) FontWeight.Normal else FontWeight.Medium,
)

/** Words that are written on the board, letter by letter. They take their space from the start, so nothing jumps. */
@Composable
fun Chalk(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    color: Color = ChalkWhite,
    align: TextAlign = TextAlign.Start,
    /** When to begin, in milliseconds. Null for words that are there already. */
    wait: Int? = null,
    lines: Int = Int.MAX_VALUE,
) {
    var done by rememberSaveable(text) { mutableStateOf(wait == null) }
    val written = remember(text) { Animatable(if (done) 1f else 0f) }
    val sounds = LocalSounds.current
    LaunchedEffect(text) {
        if (!done) {
            delay((wait ?: 0).toLong())
            sounds.play(Sound.CHALK, text.length % 5)
            written.animateTo(1f, tween(writingTime(text), easing = LinearEasing))
            done = true
        }
    }
    val end = (text.length * written.value).roundToInt()
    val style = chalkStyle(size, align)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        remember(text, end) {
            buildAnnotatedString {
                append(text)
                if (end < text.length) addStyle(SpanStyle(color = Color.Transparent), end, text.length)
            }
        },
        modifier.drawWithContent {
            drawContent()
            val part = written.value
            if (part <= 0f || part >= 1f) return@drawWithContent
            val box = layout?.takeIf { end < it.layoutInput.text.length }?.let { runCatching { it.getBoundingBox(end) }.getOrNull() } ?: return@drawWithContent
            chalkTip(Offset(box.left, box.center.y + box.height * 0.15f), color, part * text.length)
        },
        color = color, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis, onTextLayout = { layout = it },
    )
}

/** Long lines are written faster, so nobody waits for them. */
internal fun writingTime(text: String) = (text.length * 24).coerceIn(180, 900)

/** The piece of chalk at the place where it writes, with a little dust below it. */
internal fun DrawScope.chalkTip(at: Offset, color: Color, beat: Float) {
    rotate(38f, at) {
        drawRoundRect(Color.White, at + Offset(-3.5.dp.toPx(), -25.dp.toPx()), Size(7.dp.toPx(), 25.dp.toPx()), CornerRadius(2.5.dp.toPx()))
        drawRoundRect(color, at + Offset(-3.5.dp.toPx(), -5.dp.toPx()), Size(7.dp.toPx(), 5.dp.toPx()), CornerRadius(2.dp.toPx()))
    }
    repeat(4) { i ->
        val fall = (beat * 0.37f + i * 0.27f) % 1f
        drawCircle(color, (1.6f - fall).dp.toPx().coerceAtLeast(0.4f), at + Offset(((i * 7) % 11 - 5).dp.toPx(), (4 + fall * 20).dp.toPx()), alpha = 0.55f * (1 - fall))
    }
}

/**
 * Shows [target] on the board. When it changes, an eraser wipes the old content away first.
 * The words of a page change only while the board is empty, as with a real teacher.
 */
@Composable
fun <T> Wiped(target: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    var shown by remember { mutableStateOf(target) }
    val wipe = remember { Animatable(0f) }
    val sounds = LocalSounds.current
    LaunchedEffect(target) {
        if (target == shown) return@LaunchedEffect
        sounds.play(Sound.WIPE, 0)
        wipe.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        shown = target
        wipe.snapTo(0f)
    }
    Box(
        modifier.drawWithContent {
            val part = wipe.value
            if (part == 0f) {
                drawContent()
                return@drawWithContent
            }
            val block = Size(46.dp.toPx(), 96.dp.toPx())
            val x = -block.width + (size.width + 2 * block.width) * part
            clipRect(left = x.coerceIn(0f, size.width)) { this@drawWithContent.drawContent() }
            drawRect(Color.White.copy(alpha = 0.05f * (1 - part)), size = Size(x.coerceIn(0f, size.width), size.height))
            // Up and down while it goes along, so that one block can clean the whole board.
            val y = (size.height - block.height).coerceAtLeast(0f) * (0.5f + 0.42f * kotlin.math.sin(part * 12f))
            // The dust that it takes off sinks slowly.
            repeat(16) { i ->
                val born = i / 18f
                val age = part - born
                if (age > 0f) {
                    val from = Offset(size.width * (born + 0.04f), size.height * (0.5f + 0.4f * kotlin.math.sin(born * 12f + i)))
                    drawCircle(ChalkWhite, (1.2f + i % 3 * 0.7f).dp.toPx(), from + Offset(kotlin.math.sin(i * 2f + age * 5) * 8.dp.toPx(), age * 60.dp.toPx()), alpha = 0.5f * (1 - age) * (1 - part))
                }
            }
            rotate(-10f, Offset(x, y + block.height / 2)) {
                drawRoundRect(Color(0xFF3B4A53), Offset(x, y), Size(block.width * 0.62f, block.height), CornerRadius(6.dp.toPx()))
                drawRoundRect(Color(0xFFE3B071), Offset(x + block.width * 0.5f, y), Size(block.width * 0.5f, block.height), CornerRadius(6.dp.toPx()))
            }
        },
    ) { androidx.compose.runtime.key(shown) { content(shown) } }
}

/** Where Pace is drawn. Adults learn without the picture. */
val ClassLook.showsPace get() = pace > 0f && style != TeachStyle.ADULT
