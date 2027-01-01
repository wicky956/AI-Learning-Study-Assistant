package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.CardLevel
import app.learnstead.sound.Sound

// What stays around the main pages: the four tabs, and the parts that several pages share.

/** The ways to bring in own material. */
enum class AddWay(val title: String, val short: String, val hint: String, @param:DrawableRes val art: Int, val kind: Kind) {
    CAMERA("Take photos", "Photos", "Several pages, one after the other", R.drawable.art_camera, Kind.TUTOR),
    PHOTOS("Choose photos", "Photos I have", "Pages you photographed before", R.drawable.art_photo, Kind.EXAM),
    FILE("Choose a file", "A file", "PDF, Word or PowerPoint", R.drawable.art_pdf, Kind.QUIZ),
    LECTURE("Record a lecture", "A lecture", "Or choose a recording you have", R.drawable.art_lecture, Kind.QUIZ),
    NOTES("Type or paste notes", "Type it", "Any text you have", R.drawable.art_text, Kind.CARDS),
}

/** A main page: what it is about at the top, and the content below. */
@Composable
fun TabPage(title: String, hint: String?, onTitle: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = PageEntrance {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Lines stay readable on a tablet.
        Column(Modifier.widthIn(max = 560.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                val colors = MaterialTheme.colorScheme
                Column(
                    Modifier.weight(1f).then(
                        if (onTitle == null) Modifier else Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = "Change or add a subject", onClick = onTitle),
                    ),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // A long subject name gets smaller before it is cut off.
                        val style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                        BasicText(title, Modifier.weight(1f, fill = false).semantics { heading() }, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(style.fontSize * 0.65f, style.fontSize, 0.5.sp))
                        if (onTitle != null) Canvas(Modifier.size(12.dp, 7.dp)) {
                            val thick = 2.dp.toPx()
                            drawLine(colors.onSurfaceVariant, Offset(thick / 2, thick / 2), Offset(center.x, size.height - thick / 2), thick, StrokeCap.Round)
                            drawLine(colors.onSurfaceVariant, Offset(size.width - thick / 2, thick / 2), Offset(center.x, size.height - thick / 2), thick, StrokeCap.Round)
                        }
                    }
                    if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                trailing()
                LightButton()
            }
            content()
        }
    }
}

/** A small round label at the top of a page, such as the level. */
@Composable
fun TopPill(text: String, label: String, onClick: () -> Unit, @DrawableRes art: Int? = null) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.clip(CircleShape).background(colors.primaryContainer).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        if (art != null) Art(art, 20.dp)
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.primary)
    }
}

/** A title over a group, with a few words on the right. */
@Composable
fun GroupHead(title: String, hint: String?, onHint: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    if (hint != null) {
        val colors = MaterialTheme.colorScheme
        Text(
            hint, if (onHint == null) Modifier else Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onHint).padding(horizontal = 6.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = if (onHint == null) colors.onSurfaceVariant else colors.primary, fontWeight = if (onHint == null) null else FontWeight.SemiBold,
        )
    }
}

/** One way to go in a [WayList]. */
class Way(@param:DrawableRes val art: Int, val title: String, val hint: String?, val enabled: Boolean = true, /** How well its cards are known. */ val levels: Map<CardLevel, Int>? = null, val onClick: () -> Unit)

/** Ways to go in one card, each with its picture. */
@Composable
fun WayList(ways: List<Way>, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().rise().card(18.dp).clip(RoundedCornerShape(18.dp))) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    ways.forEachIndexed { i, way ->
        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(colors.outlineVariant))
        Row(
            Modifier.fillMaxWidth().clickable(way.enabled, role = Role.Button) { sounds.play(Sound.TAP, 0); way.onClick() }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 9.dp)
                .graphicsLayer { alpha = if (way.enabled) 1f else 0.5f },
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Art(way.art, 28.dp)
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    Text(way.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    way.levels?.let { KnownPercent(it) }
                }
                way.levels?.let { ThinLevelBar(it, Modifier.padding(top = 7.dp, bottom = 5.dp)) }
                if (way.hint != null) Text(way.hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                way.levels?.let { LevelCounts(it, Modifier.padding(top = 4.dp)) }
            }
            Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
    }
}

enum class MainTab(val label: String, @param:DrawableRes val icon: Int) {
    CLASS("Class", R.drawable.ic_book),
    ASK("Ask", R.drawable.ic_chat),
    NOTES("My notes", R.drawable.ic_pen),
    ME("Me", R.drawable.ic_me),
}

@Composable
fun BottomRow(route: String?, onOpen: (MainTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    Column(Modifier.fillMaxWidth().background(colors.surfaceContainerLow).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outlineVariant))
        Row(Modifier.widthIn(max = 560.dp).padding(horizontal = 8.dp)) {
            MainTab.entries.forEach { tab ->
                val selected = (route ?: MainTab.CLASS.name) == tab.name
                val on by animateFloatAsState(if (selected) 1f else 0f, spring(0.55f, 300f), label = "tab")
                val ink = if (selected) colors.primary else colors.onSurfaceVariant
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).selectable(selected, role = Role.Tab) { sounds.play(Sound.TAP, 0); onOpen(tab) }.heightIn(min = 58.dp).padding(vertical = 7.dp),
                    Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(52.dp, 28.dp).drawBehind {
                            // The mark opens from the middle.
                            val wide = size.width * (0.5f + 0.5f * on)
                            if (on > 0.01f) drawRoundRect(colors.primaryContainer, Offset((size.width - wide) / 2, 0f), Size(wide, size.height), CornerRadius(size.height / 2), alpha = on.coerceIn(0f, 1f))
                        },
                        Alignment.Center,
                    ) { Icon(painterResource(tab.icon), null, Modifier.size(21.dp).graphicsLayer { translationY = -on * 1.5.dp.toPx(); val s = 1 + 0.12f * on; scaleX = s; scaleY = s }, tint = ink) }
                    Text(tab.label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = ink, maxLines = 1)
                }
            }
        }
    }
}

/** The line at the end of a page where the student asks about what is on it. */
@Composable
fun AskField(text: String, hint: String, enabled: Boolean, onText: (String) -> Unit, onSend: () -> Unit, modifier: Modifier = Modifier, lines: Int = 1) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    val send = { if (text.isNotBlank() && enabled) { sounds.play(Sound.SWIPE, 0); onSend() } }
    Row(
        modifier.fillMaxWidth().heightIn(min = 50.dp).background(colors.surfaceContainerLow, RoundedCornerShape(25.dp)).border(1.5.dp, colors.outlineVariant, RoundedCornerShape(25.dp)).padding(start = 18.dp, end = 6.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        BasicTextField(
            text, onText, Modifier.weight(1f).padding(vertical = 12.dp).semantics { contentDescription = hint },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary), maxLines = lines, singleLine = lines == 1,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (lines == 1) ImeAction.Send else ImeAction.Default), keyboardActions = KeyboardActions(onSend = { send() }),
        ) { field ->
            Box {
                if (text.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
                field()
            }
        }
        val ready = text.isNotBlank() && enabled
        val back by animateColorAsState(if (ready) LocalLook.current.board else LocalLook.current.board.copy(alpha = 0.55f), label = "send")
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(back).clickable(ready, role = Role.Button, onClickLabel = "Send", onClick = send).semantics { contentDescription = "Send" },
            Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_send), null, Modifier.size(19.dp), tint = Color.White) }
    }
}
