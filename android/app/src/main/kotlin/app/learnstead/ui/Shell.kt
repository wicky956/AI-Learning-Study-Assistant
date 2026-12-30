package app.learnstead.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.sound.Sound

// What stays around the main pages: the row at the top, the tabs with the add button, and the add menu.

/** The ways to bring in own material. */
enum class AddWay(val title: String, val hint: String, @param:DrawableRes val art: Int, val kind: Kind) {
    CAMERA("Take photos", "Several pages, one after the other", R.drawable.art_camera, Kind.TUTOR),
    PHOTOS("Choose photos", "Pages you photographed before", R.drawable.art_photo, Kind.EXAM),
    FILE("Choose a file", "PDF, Word or PowerPoint", R.drawable.art_pdf, Kind.QUIZ),
    LECTURE("Record a lecture", "Or choose a recording you have", R.drawable.art_lecture, Kind.QUIZ),
    NOTES("Type or paste notes", "Any text you have", R.drawable.art_text, Kind.CARDS),
}

/** Where the row at the top of a main page leads. */
class TopLinks(val onProfile: () -> Unit, val onSubjects: () -> Unit, val onRewards: () -> Unit)

/** A main page: the profile, the open subject and the streak at the top, and the content below. */
@Composable
fun TabPage(state: StudyState, top: TopLinks, content: @Composable ColumnScope.() -> Unit) = PageEntrance {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
    ) {
        TopRow(state, top)
        // Lines stay readable on a tablet.
        Column(Modifier.widthIn(max = 560.dp), Arrangement.spacedBy(16.dp), content = content)
    }
}

@Composable
fun TopRow(state: StudyState, top: TopLinks) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    val colors = MaterialTheme.colorScheme
    Push(
        top.onProfile, Modifier.size(48.dp, 51.dp).semantics { contentDescription = "Profile and settings" }, color = Color(0xFFFFE9DC),
        edge = colors.outlineVariant.darker(0.06f), radius = 24.dp, lip = 3.dp, line = colors.outlineVariant,
    ) { PaceFace(48.dp) }
    Box(Modifier.weight(1f)) {
        Pill(top.onSubjects, Modifier.semantics { contentDescription = "Subject: ${state.subject.name}. Change or add a subject" }) {
            Art(subjectArt(state.subject.name), 24.dp)
            Text(state.subject.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            androidx.compose.foundation.Canvas(Modifier.size(12.dp, 7.dp)) {
                val thick = 2.5.dp.toPx()
                drawLine(colors.outline, Offset(thick / 2, thick / 2), Offset(center.x, size.height - thick / 2), thick, StrokeCap.Round)
                drawLine(colors.outline, Offset(size.width - thick / 2, thick / 2), Offset(center.x, size.height - thick / 2), thick, StrokeCap.Round)
            }
        }
    }
    Pill(top.onRewards, Modifier.semantics { contentDescription = "Streak: ${count(state.streak, "day")}. See your rewards" }) {
        Art(R.drawable.art_flame, 24.dp, Modifier.graphicsLayer { alpha = if (state.streak > 0) 1f else 0.45f })
        Text("${state.streak}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** This half clear color on top of a full one. */
fun Color.over(below: Color) = androidx.compose.ui.graphics.lerp(below, copy(alpha = 1f), alpha)

enum class MainTab(val label: String, @param:DrawableRes val icon: Int) {
    STUDY("Study", R.drawable.ic_today),
    LIBRARY("Library", R.drawable.ic_library),
    TUTOR("Tutor", R.drawable.ic_tutor),
}

/** Three tabs and the button that adds material. */
@Composable
fun BottomRow(route: String?, menu: Boolean, onOpen: (MainTab) -> Unit, onMenu: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 10.dp),
    Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    Row(Modifier.weight(1f, fill = false).widthIn(max = 440.dp).card(34.dp).padding(5.dp)) {
        MainTab.entries.forEach { tab ->
            val selected = (route ?: MainTab.STUDY.name) == tab.name
            val scale by animateFloatAsState(if (selected) 1.12f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tab")
            val back by animateColorAsState(if (selected) colors.vivid.copy(alpha = 0.16f) else Color.Transparent, label = "tab color")
            val ink = if (selected) colors.primary else colors.onSurfaceVariant
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).background(back).selectable(selected, role = Role.Tab) { sounds.play(Sound.TAP, 0); onOpen(tab) }.heightIn(min = 54.dp).padding(vertical = 6.dp),
                Arrangement.Center, Alignment.CenterHorizontally,
            ) {
                Icon(painterResource(tab.icon), null, Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale }, tint = ink)
                Text(tab.label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = ink, maxLines = 1)
            }
        }
    }
    AddButton(menu, onMenu)
}

@Composable
private fun AddButton(open: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val turn by animateFloatAsState(if (open) 45f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "add")
    Push(
        onClick, Modifier.size(62.dp, 67.dp).semantics { contentDescription = if (open) "Close the menu" else "Add material" },
        color = colors.vivid, radius = 31.dp, lip = 5.dp, sound = Sound.POP,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(26.dp).graphicsLayer { rotationZ = turn }) {
            val thick = 4.dp.toPx()
            drawLine(Color.White, Offset(center.x, thick), Offset(center.x, size.height - thick), thick, StrokeCap.Round)
            drawLine(Color.White, Offset(thick, center.y), Offset(size.width - thick, center.y), thick, StrokeCap.Round)
        }
    }
}

/** Opens over the page from the add button. The rows come up one after the other. */
@Composable
fun AddMenu(open: Boolean, onClose: () -> Unit, onAdd: (AddWay) -> Unit, onPath: () -> Unit, onSolve: () -> Unit) {
    BackHandler(open, onClose)
    AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
        val colors = MaterialTheme.colorScheme
        Box(
            Modifier.fillMaxSize().background(colors.background.copy(alpha = 0.97f))
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close the menu", onClick = onClose).statusBarsPadding().navigationBarsPadding(),
            Alignment.BottomEnd,
        ) {
            Column(
                Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 16.dp),
                Arrangement.spacedBy(10.dp), Alignment.End,
            ) {
                val rows = AddWay.entries.size + 2
                Text(
                    "What do you have?", Modifier.fillMaxWidth().arrive(rows * 35).padding(bottom = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                )
                AddWay.entries.forEachIndexed { i, way -> PickRow(way.art, way.title, Modifier.arrive((rows - i) * 35), way.hint) { onAdd(way) } }
                PickRow(R.drawable.art_solve, "Solve a question", Modifier.arrive(35), "A photo of your homework, step by step", onClick = onSolve)
                PickRow(R.drawable.art_spark, "Let the AI write it", Modifier.arrive(0), "No material? The AI plans your course", onClick = onPath)
                Box(Modifier.padding(top = 6.dp, bottom = 10.dp)) { AddButton(true, onClose) }
            }
        }
    }
}
