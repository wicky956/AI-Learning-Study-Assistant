package app.learnstead.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.learnstead.core.CardLevel
import app.learnstead.data.Count
import app.learnstead.data.SetProgress
import app.learnstead.sound.Sound

/** The bars of a part, and the thinner ones of a whole topic. */
private val PART_HIGH = 8.dp
private val WHOLE_HIGH = 6.dp
private val RING = 46.dp

/** With more topics than this the pieces of the bar would be dots. */
private const val MOST_PIECES = 16

private val GREEN = Color(0xFF1FAE6C)
private val GREEN_END = Color(0xFF3FD593)

/** Each bar runs from a full color to a lighter one. */
private val TopicTab.colors get() = when (this) {
    TopicTab.LEARN -> Color(0xFF3B9DF6) to Color(0xFF6BBBFF)
    TopicTab.WORDS -> Color(0xFFA77BF3) to Color(0xFFC9A6FF)
    TopicTab.CARDS -> Color(0xFFFFA31A) to Color(0xFFFFC650)
    else -> Color(0xFFFF6678) to Color(0xFFFF98A4)
}

/** The parts that a topic has, in the order in which they are learned. */
fun SetProgress.parts(): List<Pair<TopicTab, Count>> =
    listOf(TopicTab.LEARN to learn, TopicTab.WORDS to words, TopicTab.CARDS to cards, TopicTab.QUIZ to quiz).filter { it.second.all > 0 }

/** Where the student goes on. Null when everything is done. */
fun SetProgress.next(): Pair<TopicTab, Count>? = parts().firstOrNull { !it.second.finished }

private val doneInk @Composable get() = CardLevel.MASTERED.bright.let { if (isDark()) it else it.darker(0.35f) }
private val track @Composable get() = if (isDark()) Color(0xFF2C3833) else Color(0xFFE6EDE9)

@Composable
fun Percent(percent: Int) = Text("$percent%", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = doneInk, maxLines = 1)

/** The percent of the topic that is open, in a ring. It grows a little with the letters of the phone. */
@Composable
fun PercentRing(percent: Int) {
    val shown by animateFloatAsState(percent / 100f, tween(700), label = "ring")
    val rest = track
    val density = LocalDensity.current
    val larger = density.fontScale.coerceIn(1f, 1.2f)
    Box(Modifier.size(RING * larger), Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val thick = size.minDimension * 0.1f
            val from = Offset(thick / 2, thick / 2)
            val inner = Size(size.width - thick, size.height - thick)
            drawCircle(rest, inner.width / 2, style = Stroke(thick))
            if (shown > 0f) drawArc(Brush.linearGradient(listOf(GREEN, GREEN_END)), -90f, 360f * shown, false, from, inner, style = Stroke(thick, cap = StrokeCap.Round))
        }
        Text("$percent%", fontSize = with(density) { (11.5.dp * larger).toSp() }, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** A thin round bar. What has begun is never shorter than a dot. */
@Composable
private fun ThinBar(part: Float, high: Dp, from: Color, to: Color, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(part, tween(700), label = "part")
    val rest = track
    Canvas(modifier.fillMaxWidth().height(high)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(rest, cornerRadius = round)
        if (shown > 0f) {
            val wide = maxOf(size.height, size.width * shown.coerceAtMost(1f))
            drawRoundRect(Brush.horizontalGradient(listOf(from, to), 0f, wide), size = Size(wide, size.height), cornerRadius = round)
        }
    }
}

/** One green bar for a whole topic. */
@Composable
fun PartBar(part: Float, modifier: Modifier = Modifier) = ThinBar(part, WHOLE_HIGH, GREEN, GREEN_END, modifier)

/** The bar of the whole subject: a piece for each topic, in their order. */
@Composable
fun CourseBar(parts: List<Float>) {
    if (parts.size !in 2..MOST_PIECES) return PartBar(if (parts.isEmpty()) 0f else parts.average().toFloat())
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { parts.forEach { ThinBar(it, WHOLE_HIGH + 1.dp, GREEN, GREEN_END, Modifier.weight(1f)) } }
}

@Composable
fun Arrow(open: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    val turned by animateFloatAsState(if (open) 180f else 0f, tween(260), label = "arrow")
    Canvas(Modifier.size(13.dp, 8.dp).graphicsLayer { rotationZ = turned }) {
        val thick = 2.2.dp.toPx()
        drawLine(color, Offset(thick / 2, thick / 2), Offset(center.x, size.height - thick / 2), thick, StrokeCap.Round)
        drawLine(color, Offset(size.width - thick / 2, thick / 2), Offset(center.x, size.height - thick / 2), thick, StrokeCap.Round)
    }
}

/** A bar for each part of a topic: how much is done, and the way to go on there. */
@Composable
fun ProgressBars(parts: List<Pair<TopicTab, Count>>, onOpen: (TopicTab) -> Unit) = Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp), Arrangement.spacedBy(2.dp)) {
    parts.forEach { (tab, count) -> ProgressBar(tab, count) { onOpen(tab) } }
}

@Composable
private fun ProgressBar(tab: TopicTab, count: Count, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    val (from, to) = if (count.finished) GREEN to GREEN_END else tab.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { sounds.play(Sound.POP, 0); onOpen() }
            .clearAndSetSemantics { contentDescription = tab.label; stateDescription = if (count.all == 0) "Not started" else "${count.done} of ${count.all}" }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).background(tab.colors.first.copy(alpha = 0.15f), RoundedCornerShape(12.dp)), Alignment.Center) { Art(tab.art, 23.dp) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                Text(tab.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                val number = MaterialTheme.typography.bodySmall
                when {
                    count.all == 0 -> Text("Not started", style = number, color = colors.onSurfaceVariant, maxLines = 1)
                    count.finished -> {
                        Text("${count.done} of ${count.all}", style = number, fontWeight = FontWeight.SemiBold, color = doneInk, maxLines = 1)
                        Box(Modifier.size(18.dp).background(GREEN, CircleShape), Alignment.Center) { Mark(true, Color.White, Modifier.size(15.dp)) }
                    }
                    else -> Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.Bold)) { append("${count.done}") }
                            append(" of ${count.all}")
                        },
                        style = number, color = colors.onSurfaceVariant, maxLines = 1,
                    )
                }
            }
            ThinBar(count.part, PART_HIGH, from, to)
        }
    }
}

/** The topic that is open now, with the progress in each of its parts. */
@Composable
fun TopicCard(title: String, progress: SetProgress?, onOpen: (TopicTab) -> Unit) = Column(Modifier.fillMaxWidth().rise().card(18.dp)) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        PercentRing(progress?.percent ?: 0)
    }
    // Before the lesson is written nobody knows how much it will have.
    ProgressBars(progress?.parts() ?: listOf(TopicTab.LEARN, TopicTab.WORDS, TopicTab.CARDS, TopicTab.QUIZ).map { it to Count(0, 0) }, onOpen)
}
