package app.learnstead.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.first

// Whatever the student gets right sends a star into the bar at the top. It is the same on every page, so the bar
// is understood as "what I have collected here".

/** How long a star is on its way. The bar begins to fill when it lands. */
const val STAR_FLIGHT = 620

internal class Star(val id: Int, val from: Offset)

class Stars {
    internal val flying = mutableStateListOf<Star>()
    internal var landed by mutableIntStateOf(0)
    /** The end of the filled part of the bar, on the screen. */
    internal var goal: Offset? = null
    /** While a page changes there are two bars for a moment. */
    internal var owner: Any? = null
    private var next = 0

    /** Lets a star go from a place on the screen. Without a bar on the page there is nowhere to fly to. */
    fun send(from: Offset) {
        if (goal != null) flying += Star(next++, from)
    }
}

val LocalStars = staticCompositionLocalOf { Stars() }

/** Remembers where something is, so that a star can start there. */
class Spot {
    internal var at: LayoutCoordinates? = null
    fun center(): Offset? = at?.takeIf { it.isAttached }?.boundsInRoot()?.center
}

fun Modifier.spot(spot: Spot) = onGloballyPositioned { spot.at = it }

/** The page on which stars can fly. They are drawn above everything and never take a touch. */
@Composable
fun StarPage(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val stars = remember { Stars() }
    CompositionLocalProvider(LocalStars provides stars) {
        Box(modifier.fillMaxSize()) {
            content()
            stars.flying.forEach { star -> key(star.id) { Flight(star, stars) } }
        }
    }
}

@Composable
private fun Flight(star: Star, stars: Stars) {
    val way = remember { Animatable(0f) }
    var corner by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(Unit) {
        way.animateTo(1f, tween(STAR_FLIGHT, easing = LinearEasing))
        stars.landed++
        stars.flying.remove(star)
    }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { corner = it.positionInRoot() }) {
        val t = way.value
        val to = (stars.goal ?: return@Canvas) - corner
        val from = star.from - corner
        // It rises to the side first and then falls into the bar.
        val bend = Offset(from.x + (if (from.x > size.width / 2) -1 else 1) * 90.dp.toPx(), (from.y + to.y) / 2)
        fun place(at: Float): Offset {
            val e = FastOutSlowInEasing.transform(at.coerceIn(0f, 1f))
            return from * ((1 - e) * (1 - e)) + bend * (2 * e * (1 - e)) + to * (e * e)
        }
        repeat(9) { i ->
            val back = t - (i + 1) * 0.035f
            if (back > 0f) drawCircle(Gold, (5f - i * 0.45f).dp.toPx(), place(back), alpha = 0.34f * (1 - i / 9f))
        }
        val grown = (t * 6).coerceAtMost(1f) * (1.15f - 0.45f * t)
        star(place(t), 15.dp.toPx() * grown, t * 300f)
    }
}

/** A star with round corners. */
internal fun DrawScope.star(at: Offset, radius: Float, turn: Float, color: Color = Gold, alpha: Float = 1f) {
    if (radius <= 0f) return
    val path = Path()
    repeat(10) { i ->
        val far = if (i % 2 == 0) radius else radius * 0.52f
        val angle = (turn - 90 + i * 36) * PI.toFloat() / 180
        val point = at + Offset(cos(angle) * far, sin(angle) * far)
        if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
    }
    path.close()
    drawPath(path, color, alpha)
    drawPath(path, color, alpha, androidx.compose.ui.graphics.drawscope.Stroke(radius * 0.28f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

/** Marks the bar that stars fly to: they land where [progress] ends. */
@Composable
fun Modifier.starGoal(progress: Float): Modifier {
    val stars = LocalStars.current
    val me = remember { Any() }
    DisposableEffect(stars) { onDispose { if (stars.owner === me) stars.goal = null } }
    return onGloballyPositioned { stars.owner = me; stars.goal = it.positionInRoot() + Offset(it.size.width * progress.coerceIn(0f, 1f), it.size.height / 2f) }
}

/** The bar of a session. It fills softly, and glows for a moment when a star lands in it. */
@Composable
fun StarBar(progress: Float, modifier: Modifier = Modifier) {
    val stars = LocalStars.current
    val color = MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.surfaceVariant
    val goal = progress.coerceIn(0f, 1f)
    val shown = remember { Animatable(goal) }
    LaunchedEffect(goal) {
        snapshotFlow { stars.flying.isEmpty() }.first { it }
        shown.animateTo(goal, spring(0.68f, Spring.StiffnessLow))
    }
    val glow = remember { Animatable(0f) }
    // A bar that is new on the page does not glow for a star that came before it.
    val before = remember { stars.landed }
    LaunchedEffect(stars.landed) {
        if (stars.landed == before) return@LaunchedEffect
        glow.snapTo(1f)
        glow.animateTo(0f, tween(900))
    }
    Canvas(modifier.fillMaxWidth().height(12.dp).starGoal(goal)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(rest, cornerRadius = round)
        val wide = size.width * shown.value.coerceIn(0f, 1f)
        val light = glow.value
        if (wide > 0f) {
            val filled = Size(maxOf(wide, size.height), size.height)
            drawRoundRect(lerp(color, Gold, light * 0.75f), size = filled, cornerRadius = round)
            // A line of light, as on glass.
            if (filled.width > 16.dp.toPx()) drawRoundRect(Color.White.copy(alpha = 0.32f), Offset(6.dp.toPx(), 2.5.dp.toPx()), Size(filled.width - 12.dp.toPx(), 2.5.dp.toPx()), CornerRadius(2.dp.toPx()))
        }
        if (light > 0f) {
            val end = Offset(maxOf(wide, size.height / 2), center.y)
            drawCircle(Gold, (8 + 20 * sqrt(1 - light)).dp.toPx(), end, alpha = 0.4f * light)
            repeat(6) { i ->
                val angle = i * PI.toFloat() / 3 + 0.4f
                val far = (8 + 18 * sqrt(1 - light)).dp.toPx()
                star(end + Offset(cos(angle) * far, sin(angle) * far), 3.5.dp.toPx() * light, angle * 40, alpha = light)
            }
        }
    }
}
