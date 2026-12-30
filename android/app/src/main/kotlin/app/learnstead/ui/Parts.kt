package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.CardLevel
import app.learnstead.core.StudyRules
import app.learnstead.data.Card
import app.learnstead.sound.Sound
import kotlin.math.roundToInt

// The building blocks of every page: things with an edge that can be pressed down, and pictures in color.

fun Color.darker(by: Float = 0.24f) = lerp(this, Color.Black, by).copy(alpha = alpha)

/** A flat body with a darker edge below it. The space of the edge is part of the size. */
fun Modifier.slab(color: Color, edge: Color, radius: Dp = 22.dp, lip: Dp = 3.dp, line: Color? = null) = drawBehind {
    val r = CornerRadius(minOf(radius.toPx(), size.minDimension / 2))
    val face = Size(size.width, size.height - lip.toPx())
    if (lip > 0.dp) drawRoundRect(edge, Offset(0f, lip.toPx()), face, r)
    drawRoundRect(color, size = face, cornerRadius = r)
    if (line != null) {
        val w = 1.5.dp.toPx()
        drawRoundRect(line, Offset(w / 2, w / 2), Size(face.width - w, face.height - w), r, Stroke(w))
    }
}.padding(bottom = lip)

@Composable
fun Modifier.card(radius: Dp = 22.dp): Modifier {
    val colors = MaterialTheme.colorScheme
    return slab(colors.surfaceContainerLow, colors.outlineVariant.darker(0.06f), radius, 3.dp, colors.outlineVariant)
}

/** Anything that can be pressed: it goes down onto its edge under the finger and springs back. */
@Composable
fun Push(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    edge: Color = color.darker(),
    content: Color = LocalContentColor.current,
    enabled: Boolean = true,
    /** Without it the button looks the same when it cannot be pressed. */
    fades: Boolean = true,
    radius: Dp = 18.dp,
    lip: Dp = 4.dp,
    line: Color? = null,
    align: Alignment = Alignment.Center,
    role: Role = Role.Button,
    face: Modifier = Modifier,
    /** Null for a button whose work has a sound of its own. */
    sound: Sound? = Sound.TAP,
    source: MutableInteractionSource = remember { MutableInteractionSource() },
    inside: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val pressed by source.collectIsPressedAsState()
    val down by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(0.5f, 1_800f), label = "push")
    val alive = enabled || !fades
    val sounds = LocalSounds.current
    val click = { if (sound != null) sounds.play(sound, 0); onClick() }
    val body = if (alive) color else colors.surfaceVariant
    val shape = RoundedCornerShape(radius)
    Box(
        modifier.clip(shape).clickable(source, LocalIndication.current, enabled, role = role, onClick = click)
            .drawBehind {
                val r = CornerRadius(minOf(radius.toPx(), size.minDimension / 2))
                drawRoundRect(if (alive) edge else body, Offset(0f, lip.toPx()), Size(size.width, size.height - lip.toPx()), r)
            }
            .padding(bottom = lip)
            .graphicsLayer { translationY = down.coerceIn(-0.3f, 1f) * lip.toPx() }
            .slab(body, body, radius, 0.dp, line.takeIf { alive })
            .clip(shape).then(face),
        align,
        propagateMinConstraints = false,
    ) { CompositionLocalProvider(LocalContentColor provides if (alive) content else colors.outline) { inside() } }
}

@Composable
fun Art(@DrawableRes art: Int, size: Dp, modifier: Modifier = Modifier) = Image(painterResource(art), null, modifier.size(size))

/** A picture on a light square in the color of its activity. */
@Composable
fun ArtTile(@DrawableRes art: Int, kind: Kind, modifier: Modifier = Modifier, size: Dp = 48.dp) =
    Box(modifier.size(size).background(kind.wash, RoundedCornerShape(size * 0.3f)), Alignment.Center) { Art(art, size * 0.7f) }

/** A wide answer or way to go, with its picture on the left. */
@Composable
fun PickRow(
    @DrawableRes art: Int?,
    title: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    chosen: Boolean = false,
    enabled: Boolean = true,
    accent: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Push(
        onClick, modifier.fillMaxWidth().semantics { if (chosen) selected = true },
        edge = if (chosen) accent else colors.outlineVariant.darker(0.06f), line = if (chosen) accent else colors.outlineVariant,
        enabled = enabled, align = Alignment.CenterStart, sound = Sound.POP,
    ) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (art != null) Art(art, 36.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (hint != null) Hint(hint)
            }
            if (chosen) Art(R.drawable.art_done, 24.dp, Modifier.pop())
        }
    }
}

/** A square answer with its picture on top. Two of them share a row. */
@Composable
fun RowScope.PickTile(
    @DrawableRes art: Int,
    title: String,
    hint: String? = null,
    chosen: Boolean = false,
    enabled: Boolean = true,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Push(
        onClick, modifier.weight(1f).fillMaxHeight().semantics { if (chosen) selected = true },
        edge = if (chosen) accent else colors.outlineVariant.darker(0.06f), line = if (chosen) accent else colors.outlineVariant,
        enabled = enabled, sound = Sound.POP,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 112.dp).padding(12.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Art(art, 42.dp)
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** A small round-ended button, such as the streak at the top of a page. */
@Composable
fun Pill(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onClick, modifier, edge = colors.outlineVariant.darker(0.06f), radius = 24.dp, lip = 3.dp, line = colors.outlineVariant) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically, content)
    }
}

/** The ways to study one set, as a row of tabs with pictures. */
@Composable
fun ArtTabs(tabs: List<Pair<String, Int>>, selected: Int, onSelect: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    val colors = MaterialTheme.colorScheme
    tabs.forEachIndexed { i, (name, art) ->
        val on = i == selected
        Push(
            { onSelect(i) }, Modifier.weight(1f).semantics { this.selected = on }, color = if (on) colors.surfaceContainerLow else colors.background,
            edge = if (on) colors.primary else colors.background, line = if (on) colors.primary else null, lip = 3.dp, role = Role.Tab,
        ) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Art(art, 24.dp)
                Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

val CardLevel.label
    get() = when (this) {
        CardLevel.NEW -> "New"
        CardLevel.LEARNING -> "Learning"
        CardLevel.FAMILIAR -> "Familiar"
        CardLevel.MASTERED -> "Mastered"
    }

val CardLevel.bright
    get() = when (this) {
        CardLevel.NEW -> Color(0xFFFF5D73)
        CardLevel.LEARNING -> Color(0xFFFFB020)
        CardLevel.FAMILIAR -> Color(0xFF3B9DF6)
        CardLevel.MASTERED -> Color(0xFF22B573)
    }

fun levelsOf(cards: List<Card>): Map<CardLevel, Int> = CardLevel.entries.associateWith { level -> cards.count { StudyRules.cardLevel(it.memory()) == level } }

/** How well the cards are known: a number and a bar in its own color for each level. */
@Composable
fun LevelRows(levels: Map<CardLevel, Int>) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    val total = levels.values.sum().coerceAtLeast(1)
    val ink = MaterialTheme.colorScheme.onSurface
    levels.forEach { (level, n) ->
        val part by grow(n.toFloat() / total)
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "${level.label}: ${count(n, "card")}" },
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Text("$n", Modifier.width(30.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier.widthIn(min = 92.dp).fillMaxWidth(0.34f + 0.66f * part).background(level.bright.copy(alpha = 0.2f), RoundedCornerShape(9.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) { Text(level.label, style = MaterialTheme.typography.labelLarge, color = lerp(level.bright, ink, 0.45f), maxLines = 1) }
            }
        }
    }
}

/** The same in one bar. */
@Composable
fun LevelBar(levels: Map<CardLevel, Int>, modifier: Modifier = Modifier) {
    val total = levels.values.sum()
    if (total == 0) return
    val words = "Your cards: " + levels.entries.joinToString { "${it.value} ${it.key.label.lowercase()}" }
    Row(modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(9.dp)).clearAndSetSemantics { contentDescription = words }) {
        // The best level comes first, so the bar turns green from the left.
        levels.entries.reversed().forEach { (level, n) ->
            val part by grow(n.toFloat() / total)
            if (part > 0.001f) {
                Box(Modifier.weight(part).fillMaxHeight().background(level.bright), Alignment.Center) {
                    val percent = (n * 100f / total).roundToInt()
                    if (percent >= 14) Text("$percent%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (level == CardLevel.LEARNING) Ink else Color.White, maxLines = 1)
                }
            }
        }
    }
}

/** Levels as small labels, for the top of a session. */
@Composable
fun LevelChips(levels: Map<CardLevel, Int>, now: CardLevel?) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    val ink = MaterialTheme.colorScheme.onSurface
    levels.forEach { (level, n) ->
        val on = level == now
        Row(
            Modifier.weight(1f).background(level.bright.copy(alpha = if (on) 0.32f else 0.14f), CircleShape).padding(horizontal = 6.dp, vertical = 5.dp)
                .clearAndSetSemantics { contentDescription = "${level.label}: $n" },
            Arrangement.Center, Alignment.CenterVertically,
        ) {
            Text("$n ${level.label}", style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = lerp(level.bright, ink, 0.5f), maxLines = 1)
        }
    }
}

/** Short answers next to each other. They scroll sideways when they do not fit. */
@Composable
fun Chips(labels: List<String>, chosen: Int, art: (Int) -> Int? = { null }, onPick: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp),
) {
    val colors = MaterialTheme.colorScheme
    labels.forEachIndexed { i, label ->
        val on = i == chosen
        Push(
            { onPick(i) }, Modifier.semantics { if (on) selected = true }, if (on) colors.primary.copy(alpha = 0.14f).compositeOver(colors.surfaceContainerLow) else colors.surfaceContainerLow,
            edge = if (on) colors.primary else colors.outlineVariant.darker(0.06f), line = if (on) colors.primary else colors.outlineVariant, radius = 16.dp, lip = 3.dp, sound = Sound.POP,
        ) {
            Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                art(i)?.let { Art(it, 22.dp) }
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** A picture for a subject, by the words in its name. */
@DrawableRes
fun subjectArt(name: String): Int {
    val n = name.lowercase()
    fun has(vararg words: String) = words.any { it in n }
    return when {
        has("bio", "botan", "zoo", "medic", "nurs", "anatom") -> R.drawable.art_leaf
        has("chem", "pharma") -> R.drawable.art_flask
        has("phys", "engineer", "astro") -> R.drawable.art_atom
        has("math", "algebra", "calcul", "statist", "geometr") -> R.drawable.art_maths
        has("histor", "law", "civic", "politic", "religio", "islam", "philos") -> R.drawable.art_history
        has("geogr", "earth", "environ") -> R.drawable.art_globe
        has("comput", "program", "software", "data", " it ") -> R.drawable.art_laptop
        has("english", "urdu", "french", "spanish", "german", "arabic", "language", "liter") -> R.drawable.art_language
        has("econ", "business", "account", "financ", "commerc", "market") -> R.drawable.art_money
        else -> R.drawable.art_lesson
    }
}
