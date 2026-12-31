package app.learnstead.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

// Every animation here ends at once when the phone's setting "Remove animations" is on.

/** Lets the panels of a page come in one after another, but only the first time the page is seen. */
private class Entrance(private val seen: Boolean) {
    private var next = 0
    var settled = false

    /** Null when there is nothing to animate. */
    fun delay(): Int? = when {
        settled -> 0
        seen -> null
        else -> (next++).coerceAtMost(6) * 60
    }
}

private val LocalEntrance = staticCompositionLocalOf<Entrance?> { null }

@Composable
fun PageEntrance(content: @Composable () -> Unit) {
    var seen by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { Entrance(seen) }
    LaunchedEffect(Unit) {
        delay(400)
        entrance.settled = true
        seen = true
    }
    CompositionLocalProvider(LocalEntrance provides entrance, content = content)
}

/** Things arrive fast and take a long time to settle. They leave in about half of that time. */
val Settle = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

fun <T> arrival(wait: Int = 0) = tween<T>(520, wait, Settle)

/** Rises into place when it first appears. */
@Composable
fun Modifier.rise(): Modifier {
    val entrance = LocalEntrance.current
    val wait = remember { entrance?.delay() }
    val shown = remember { Animatable(if (wait == null) 1f else 0f) }
    LaunchedEffect(Unit) { if (wait != null) shown.animateTo(1f, tween(560, wait, Settle)) }
    return graphicsLayer {
        alpha = (shown.value * 1.6f).coerceAtMost(1f)
        val s = 0.97f + 0.03f * shown.value
        scaleX = s
        scaleY = s
        translationY = (1 - shown.value) * 28.dp.toPx()
    }
}

/** Gives a little under the finger. */
@Composable
fun Modifier.press(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Counts from zero up to [value], and later from the old value to the new one. */
@Composable
fun grow(value: Float, wait: Int = 150): State<Float> {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(value) { shown.animateTo(value, tween(1_000, wait, FastOutSlowInEasing)) }
    return shown.asState()
}

/** A right answer swells softly, a wrong one shakes its head a little. */
@Composable
fun Modifier.react(look: ChoiceLook): Modifier {
    val move = remember { Animatable(0f) }
    LaunchedEffect(look) {
        if (look == ChoiceLook.RIGHT || look == ChoiceLook.WRONG) {
            move.animateTo(
                0f,
                keyframes {
                    durationMillis = 520
                    1f at 120 using FastOutSlowInEasing
                    -0.7f at 240 using FastOutSlowInEasing
                    0.35f at 350 using FastOutSlowInEasing
                    -0.12f at 440 using FastOutSlowInEasing
                },
            )
        }
    }
    return graphicsLayer {
        if (look == ChoiceLook.WRONG) translationX = move.value * 7.dp.toPx()
        if (look == ChoiceLook.RIGHT) (1 + move.value.coerceAtLeast(0f) * 0.045f).let { scaleX = it; scaleY = it }
    }
}

private class Piece(random: Random) {
    val angle = random.nextDouble(-PI * 0.47, -PI * 0.2)
    val speed = 0.45f + random.nextFloat() * 0.75f
    val spin = random.nextFloat() * 900 - 450
    val color = Kind.entries[random.nextInt(Kind.entries.size)].bright
    val shape = random.nextInt(3)
    val fromLeft = random.nextBoolean()
    /** How fast it turns over in the air, which shows its thin side. */
    val flutter = 5 + random.nextFloat() * 6
    val phase = random.nextFloat() * 6.28f
}

/** Confetti from both lower corners of the panel. The air slows it down, then it flutters to the ground. */
@Composable
fun Confetti() {
    val time = remember { Animatable(0f) }
    val pieces = remember { Random(7).let { random -> List(90) { Piece(random) } } }
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!done) time.animateTo(1f, tween(3_600, 200, LinearEasing))
        done = true
    }
    if (done) return
    Canvas(Modifier.fillMaxWidth().height(0.dp)) {
        val t = time.value
        if (t == 0f) return@Canvas
        val reach = 420.dp.toPx()
        val seconds = t * 3.6f
        // Fast at first, then the air has stopped it.
        val thrown = 1 - exp(-2.6f * seconds)
        pieces.forEach { p ->
            val side = if (p.fromLeft) 1 else -1
            val x = (if (p.fromLeft) 0f else size.width) + side * (cos(p.angle) * p.speed * reach * thrown).toFloat() + sin(p.phase + seconds * 2.2f) * 16.dp.toPx() * thrown
            val y = 230.dp.toPx() + (sin(p.angle) * p.speed * reach * thrown).toFloat() + (46.dp.toPx() * seconds * seconds + 30.dp.toPx() * seconds)
            val turned = abs(cos(p.phase + seconds * p.flutter)).coerceAtLeast(0.15f)
            val alpha = ((1 - t) * 4).coerceAtMost(1f)
            rotate(p.spin * thrown, Offset(x, y)) {
                scale(1f, turned, Offset(x, y)) {
                    val w = 9.dp.toPx()
                    when (p.shape) {
                        0 -> drawCircle(p.color, w * 0.5f, Offset(x, y), alpha)
                        1 -> drawRoundRect(p.color, Offset(x - w * 0.3f, y - w), Size(w * 0.6f, w * 2), CornerRadius(w * 0.3f), alpha = alpha)
                        else -> drawRoundRect(p.color, Offset(x - w / 2, y - w / 2), Size(w, w), CornerRadius(w * 0.2f), alpha = alpha)
                    }
                }
            }
        }
    }
}
