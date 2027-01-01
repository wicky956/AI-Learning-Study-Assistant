package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.Use
import app.learnstead.data.Question

/** MOCKUP ONLY: stands in for the AI's explanation and its limit. */
object ProMock {
    var why: (Question) -> String = { it.explanation }
    var replies by mutableStateOf(10)
    var lessons by mutableStateOf(3)
    var openPro: (UpgradeReason) -> Unit = {}
}

/** Two ways to learn a page, side by side, with what each one does. */
@Composable
fun TwoWays(lessonsLeft: Int, pro: Boolean, first: Boolean, onLesson: () -> Unit, onQuick: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelTitle("How do you want to learn it?")
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
        WayCard(
            R.drawable.art_lesson, Kind.EXAM, "AI lesson", "Understand it", if (first) "Best for a new page" else null,
            listOf("Explains it step by step", "Draws it on the board", "A reason for every answer"),
            if (lessonsLeft > 0) "$lessonsLeft left this month" else if (pro) "New ones on the 1st" else "${Use.SETS.pro} a month with Pro", Modifier.weight(1f),
        ) { MainButton(if (lessonsLeft > 0 || pro) "Explain it" else "See Pro", shine = true, enabled = lessonsLeft > 0 || !pro, icon = if (lessonsLeft > 0 || pro) R.drawable.ic_spark else R.drawable.ic_crown, onClick = onLesson) }
        WayCard(
            R.drawable.art_quiz, Kind.QUIZ, "Quick practice", "Remember it", null,
            listOf("Cards and a quiz", "Sentences from your page", "Works offline, no AI"),
            "No limit, always free", Modifier.weight(1f),
        ) { SecondButton("Practise", icon = R.drawable.ic_quiz, onClick = onQuick) }
    }
}

@Composable
private fun WayCard(@DrawableRes art: Int, kind: Kind, name: String, goal: String, tag: String?, points: List<String>, left: String, modifier: Modifier, button: @Composable () -> Unit) =
    Column(modifier.fillMaxHeight().rise().card().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        ArtTile(art, kind, size = 58.dp)
        Column {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(goal, style = MaterialTheme.typography.bodyMedium, color = kind.text, fontWeight = FontWeight.SemiBold)
        }
        points.forEach { Tick(it, kind) }
        Spacer(Modifier.weight(1f))
        if (tag != null) Text(tag, Modifier.background(Gold, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Ink)
        Text(left, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        button()
    }

@Composable
private fun Tick(text: String, kind: Kind) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Icon(painterResource(R.drawable.ic_check), null, Modifier.padding(top = 3.dp).size(14.dp), tint = kind.text)
    Text(text, style = MaterialTheme.typography.bodySmall)
}

/** After a quiz with mistakes: the student's own result, and the lesson that would help. */
@Composable
fun LessonOffer(missed: Int, onLesson: () -> Unit, onLater: () -> Unit) = Panel {
    val left = ProMock.lessons
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        ArtTile(R.drawable.art_lesson, Kind.EXAM, size = 54.dp)
        Column(Modifier.weight(1f)) {
            Text(if (missed == 1) "1 answer was wrong" else "$missed answers were wrong", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("An AI lesson explains this page to you, step by step.", style = MaterialTheme.typography.bodyMedium)
        }
    }
    SecondButton(if (left > 0) "Make it an AI lesson" else "See Pro", icon = if (left > 0) R.drawable.ic_spark else R.drawable.ic_crown, onClick = onLesson)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(if (left > 0) "$left free this month" else "Free lessons are used up", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onLater) { Text("Not now") }
    }
}

/** What Pro changes for exactly the thing that the student wanted. */
@Composable
fun Gain(name: String, free: String, pro: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    GainBox("Free", free, name, false, Modifier.weight(1f))
    GainBox("Pro", pro, name, true, Modifier.weight(1f))
}

@Composable
private fun GainBox(plan: String, amount: String, name: String, lead: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = if (lead) colors.onTertiary else colors.onSurface
    val face = if (lead) modifier.slab(colors.vivid, colors.vivid.darker(0.2f), 20.dp, 3.dp) else modifier.card(20.dp)
    Column(face.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(plan, style = MaterialTheme.typography.titleSmall, color = ink)
        Text(amount, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = ink)
        Text(name, style = MaterialTheme.typography.bodySmall, color = ink, textAlign = TextAlign.Center)
    }
}
