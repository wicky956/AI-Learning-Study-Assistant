package app.learnstead.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.learnstead.core.CardLevel
import app.learnstead.data.Count
import app.learnstead.data.SetProgress
import app.learnstead.sound.Sound

/** Dark letters are readable on every bright bar, in light and in dark mode. */
private val ON_BAR = Color(0xFF10201A)
private val BAR = RoundedCornerShape(10.dp)

/** A bar that has begun is never shorter than its name. */
private val SHORTEST_BAR = 104.dp

private val TopicTab.color get() = when (this) {
    TopicTab.LEARN -> Color(0xFF3B9DF6)
    TopicTab.WORDS -> Color(0xFFB98AF7)
    TopicTab.CARDS -> Color(0xFFFFB020)
    else -> Color(0xFFFF7A8A)
}

/** The parts that a topic has, in the order in which they are learned. */
fun SetProgress.parts(): List<Pair<TopicTab, Count>> =
    listOf(TopicTab.LEARN to learn, TopicTab.WORDS to words, TopicTab.CARDS to cards, TopicTab.QUIZ to quiz).filter { it.second.all > 0 }

/** Where the student goes on. Null when everything is done. */
fun SetProgress.next(): Pair<TopicTab, Count>? = parts().firstOrNull { !it.second.finished }

@Composable
fun Percent(percent: Int, big: Boolean = false) {
    val green = CardLevel.MASTERED.bright
    Text("$percent%", style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (isDark()) green else green.darker(0.35f), maxLines = 1)
}

/** One green bar for a whole topic or the whole subject. */
@Composable
fun PartBar(part: Float, high: Dp, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(part, tween(700), label = "part")
    Box(modifier.fillMaxWidth().height(high).clip(RoundedCornerShape(8.dp)).background(if (isDark()) Color(0xFF34403C) else Color(0xFFDDE5E1))) {
        if (shown > 0f) Box(Modifier.fillMaxWidth(shown).fillMaxHeight().background(CardLevel.MASTERED.bright, RoundedCornerShape(8.dp)))
    }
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
fun ProgressBars(parts: List<Pair<TopicTab, Count>>, onOpen: (TopicTab) -> Unit) = Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
    parts.forEach { (tab, count) -> ProgressBar(tab, count) { onOpen(tab) } }
}

@Composable
private fun ProgressBar(tab: TopicTab, count: Count, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    val shown by animateFloatAsState(count.part, tween(700), label = "bar")
    val text = if (count.all == 0) "0" else "${count.done}/${count.all}"
    Row(
        Modifier.fillMaxWidth().clip(BAR).clickable(role = Role.Button) { sounds.play(Sound.POP, 0); onOpen() }
            .clearAndSetSemantics { contentDescription = tab.label; stateDescription = if (count.all == 0) "Not started" else "${count.done} of ${count.all}" },
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(62.dp, 40.dp).background(colors.surfaceVariant, BAR), Alignment.Center) {
            Text(text, style = if (text.length > 6) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
        BoxWithConstraints(Modifier.weight(1f).height(40.dp).clip(BAR).background(tab.color.copy(alpha = if (isDark()) 0.16f else 0.2f))) {
            if (count.done > 0) Box(Modifier.width(maxOf(SHORTEST_BAR, maxWidth * shown)).fillMaxHeight().background(if (count.finished) CardLevel.MASTERED.bright else tab.color, BAR))
            Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Art(tab.art, 24.dp)
                Text(tab.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (count.done > 0) ON_BAR else colors.onSurface, maxLines = 1)
                if (count.finished) Mark(true, ON_BAR, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun ThinLine(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))

/** The topic that is open now, with the progress in each of its parts. */
@Composable
fun TopicCard(title: String, progress: SetProgress?, onOpen: (TopicTab) -> Unit) = Column(Modifier.fillMaxWidth().rise().card(18.dp)) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Percent(progress?.percent ?: 0, big = true)
    }
    ThinLine()
    // Before the lesson is written nobody knows how much it will have.
    ProgressBars(progress?.parts() ?: listOf(TopicTab.LEARN, TopicTab.WORDS, TopicTab.CARDS, TopicTab.QUIZ).map { it to Count(0, 0) }, onOpen)
}
