package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.learnstead.R
import app.learnstead.sound.Sound
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Each activity has one color and one icon, the same on every screen. White is readable on all of them. */
enum class Kind(@param:DrawableRes val icon: Int, @param:DrawableRes val art: Int, val bright: Color, val strong: Color, private val pale: Color) {
    CARDS(R.drawable.ic_cards, R.drawable.art_cards, Color(0xFFF3541A), Color(0xFFB8340A), Color(0xFFFF9A73)),
    QUIZ(R.drawable.ic_quiz, R.drawable.art_quiz, Color(0xFF1083D4), Color(0xFF0A639F), Color(0xFF7CC7FF)),
    TUTOR(R.drawable.ic_spark, R.drawable.art_tutor, Color(0xFF0F9D63), Color(0xFF0B7A4B), Color(0xFF5EE0A8)),
    EXAM(R.drawable.ic_timer, R.drawable.art_exam, Color(0xFF6A46FE), Color(0xFF5430D8), Color(0xFFB3A0FF)),
    STREAK(R.drawable.ic_streak, R.drawable.art_flame, Color(0xFFD73986), Color(0xFFB8246C), Color(0xFFFF94C4)),
    ;

    /** Readable as text on the page. */
    val text @Composable get() = if (isSystemInDarkTheme()) pale else strong

    /** A light wash for backgrounds. */
    val wash @Composable get() = bright.copy(alpha = if (isSystemInDarkTheme()) 0.24f else 0.13f)
}

val Ink = Color(0xFF14213D)

/** Stars, medals and full laps. */
val Gold = Color(0xFFFFC53D)

@Composable
fun IconTile(@DrawableRes icon: Int, color: Color, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = Ink) =
    Box(modifier.size(size).background(color, RoundedCornerShape(size * 0.32f)), Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(size * 0.58f), tint = tint)
    }

/** The top of a panel: a colored picture, a title and one line under it. */
@Composable
fun PanelHead(title: String, hint: String?, kind: Kind, @DrawableRes art: Int = kind.art, done: Boolean = false) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        ArtTile(if (done) R.drawable.art_done else art, if (done) Kind.TUTOR else kind, if (done) Modifier.pop(300) else Modifier)
        Column(Modifier.weight(1f)) {
            PanelTitle(title)
            if (hint != null) Hint(hint)
        }
    }

private val heroColor @Composable get() = MaterialTheme.colorScheme.vivid.darker(0.03f)
private val onHero @Composable get() = MaterialTheme.colorScheme.onTertiary

/** The one strong block of color at the top of a page. */
@Composable
fun Hero(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    CompositionLocalProvider(LocalContentColor provides onHero) {
        Column(
            modifier.fillMaxWidth().rise().slab(heroColor, heroColor.darker(), radius = 28.dp, lip = 5.dp).padding(20.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally, content,
        )
    }

/** A stadium around [bounds], from the middle of the bottom straight and against the clock, as on a real running track. */
private fun lap(bounds: Rect): Path = Path().apply {
    val r = bounds.height / 2
    moveTo(bounds.center.x, bounds.bottom)
    lineTo(bounds.right - r, bounds.bottom)
    arcTo(Rect(bounds.right - 2 * r, bounds.top, bounds.right, bounds.bottom), 90f, -180f, false)
    lineTo(bounds.left + r, bounds.top)
    arcTo(Rect(bounds.left, bounds.top, bounds.left + 2 * r, bounds.bottom), 270f, -180f, false)
    lineTo(bounds.center.x, bounds.bottom)
}

/** The running track of Learnstead. One full lap means ready for the exam. */
@Composable
fun Track(progress: () -> Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit = {}) {
    val line = onHero
    val path = remember { Path() }
    val measure = remember { PathMeasure() }
    val lids by blink()
    Box(modifier.fillMaxWidth().height(172.dp), Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val width = 34.dp.toPx()
            val bounds = Rect(Offset(width / 2, width / 2), Size(size.width - width, size.height - width))
            val course = lap(bounds)
            drawPath(course, line.copy(alpha = 0.16f), style = Stroke(width))
            val dashes = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))
            listOf(-width / 6, width / 6).forEach {
                drawPath(lap(bounds.inflate(it)), line.copy(alpha = 0.3f), style = Stroke(1.dp.toPx(), pathEffect = dashes))
            }
            // The finish line is also the start.
            val square = width / 6
            repeat(6) { row ->
                repeat(2) { column ->
                    val color = if ((row + column) % 2 == 0) line else Ink
                    drawRect(color, Offset(bounds.center.x + (column - 1) * square, bounds.bottom - width / 2 + row * square), Size(square, square))
                }
            }
            measure.setPath(course, false)
            val at = measure.length * progress().coerceIn(0f, 1f)
            path.reset()
            measure.getSegment(0f, at, path)
            drawPath(path, Gold, style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
            val runner = if (at == 0f) Offset(bounds.center.x, bounds.bottom) else measure.getPosition(at)
            // The feet move with the distance, so Pace stands still when the progress does.
            val step = if (progress() in 0.001f..0.999f) sin(at / 9.dp.toPx()) else 0f
            drawPace(runner - Offset(0f, 9.dp.toPx()), 14.dp.toPx(), if (progress() >= 1f) Mood.CHEER else Mood.CALM, lids, step, abs(step) * 0.15f)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/** For the welcome screen: the runner keeps doing laps. */
@Composable
fun RunningTrack(content: @Composable ColumnScope.() -> Unit) {
    val lap by rememberInfiniteTransition(label = "lap").animateFloat(
        0.04f, 1f, infiniteRepeatable(tween(5_000, easing = LinearEasing)), label = "lap",
    )
    Track({ lap }, content = content)
}

/** A thick bar that fills up. */
@Composable
fun Bar(progress: Float, color: Color, modifier: Modifier = Modifier, wait: Int = 150) {
    val shown by grow(progress.coerceIn(0f, 1f), wait)
    val rest = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(10.dp).clip(CircleShape)) {
        drawRect(rest)
        if (shown > 0) drawRoundRect(color, size = Size(maxOf(size.width * shown, size.height), size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height))
    }
}

/** A ring with the percentage in the middle. The number is also said in words next to it. */
@Composable
fun Ring(percent: Int, color: Color, size: Dp, modifier: Modifier = Modifier, track: Color = MaterialTheme.colorScheme.surfaceVariant) {
    val shown by grow(percent / 100f)
    Box(modifier.size(size), Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val width = this.size.minDimension * 0.12f
            val inner = Size(this.size.width - width, this.size.height - width)
            drawArc(track, 0f, 360f, false, Offset(width / 2, width / 2), inner, style = Stroke(width))
            if (shown > 0) drawArc(color, -90f, 360f * shown, false, Offset(width / 2, width / 2), inner, style = Stroke(width, cap = StrokeCap.Round))
        }
        Text(
            "${(shown * 100).roundToInt()}%",
            Modifier.clearAndSetSemantics {},
            style = if (size > 80.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** A hero with confetti that flies out over the rest of the page. */
@Composable
fun Celebration(confetti: Boolean, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.zIndex(1f)) {
    Hero(content = content)
    if (confetti) Confetti()
}

/** The end of a session: the score, what it earned, and confetti when it went well. */
@Composable
fun ResultHero(title: String, hint: String, percent: Int?, points: Int, celebrate: Boolean, sound: Sound = if (celebrate) Sound.FINISH else Sound.READY) = Celebration(celebrate) {
    if (percent != null) {
        Row(verticalAlignment = Alignment.Bottom) {
            Ring(percent, Gold, 132.dp, track = onHero.copy(alpha = 0.18f))
            Pace(if (celebrate) Mood.CHEER else Mood.CALM, 84.dp)
        }
    } else {
        Pace(Mood.CHEER, 132.dp)
    }
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(hint, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    if (points > 0) {
        val earned by grow(points.toFloat(), wait = 1_250)
        val sounds = LocalSounds.current
        var counted by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (counted) return@LaunchedEffect
            delay(1_300) // After the melody.
            counted = true
            sounds.play(Sound.COUNT, 0)
        }
        Surface(shape = CircleShape, color = onHero.copy(alpha = 0.16f), contentColor = onHero) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_star), contentDescription = null, Modifier.size(18.dp), tint = Gold)
                Text("+${earned.roundToInt()} points", fontWeight = FontWeight.SemiBold)
            }
        }
    }
    Applause(sound)
}

/** Three dots while the tutor writes. */
@Composable
fun Typing() {
    val time by rememberInfiniteTransition(label = "typing").animateFloat(
        0f, 3f, infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart), label = "typing",
    )
    val color = Kind.TUTOR.text
    Canvas(Modifier.size(52.dp, 24.dp)) {
        repeat(3) { i ->
            val up = (1 - kotlin.math.abs(time - i - 0.5f) * 1.6f).coerceAtLeast(0f)
            drawCircle(color, 4.dp.toPx(), Offset(10.dp.toPx() + i * 16.dp.toPx(), center.y - up * 6.dp.toPx()), alpha = 0.45f + up * 0.55f)
        }
    }
}
