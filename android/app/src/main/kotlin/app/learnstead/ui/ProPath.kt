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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.Use
import app.learnstead.data.Message

/** What the quiz needs to explain a wrong answer. */
class Explainer(
    val state: Why,
    val left: Int,
    val pro: Boolean,
    val explain: () -> Unit,
    val report: () -> Unit,
    /** Opens the chat, which holds the explanation. It does not ask anything new. */
    val chat: () -> Unit,
    val upgrade: () -> Unit,
)

/** The button that asks for the reason, below a wrong answer. */
@Composable
fun WhyButton(why: Explainer, waiting: Boolean, error: String?) {
    error?.let { ErrorText(it) }
    when {
        waiting -> SecondButton("Pace is thinking", enabled = false, icon = R.drawable.ic_spark) {}
        why.left > 0 -> SecondButton(if (error == null) "Explain why" else "Try again", icon = R.drawable.ic_spark, onClick = why.explain)
        !why.pro -> SecondButton("Explain why with Pro", icon = R.drawable.ic_crown, onClick = why.upgrade)
    }
    if (!why.pro && why.left > 0) Small("${count(why.left, "free explanation")} left this month")
}

/** The reason in Pace's words. */
@Composable
fun WhyAnswer(why: Explainer, reply: Message) {
    if (reply.safety) {
        Text(SAFETY_TEXT, Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium)
        return
    }
    if (reply.reported) {
        Text("You reported this answer. Thank you, we will check it.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    Say(reply.text, Modifier.heightIn(max = 250.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
        Text("By AI, it can be wrong", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SmallLink("Report", why.report)
        SmallLink("Answer Pace", why.chat)
    }
}

@Composable
private fun Small(text: String) = Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

/** Two ways to learn a page, side by side, with what each one does. */
@Composable
fun TwoWays(lessonsLeft: Int, pro: Boolean, first: Boolean, onLesson: () -> Unit, onQuick: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelTitle("How do you want to learn it?")
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
        WayCard(
            R.drawable.art_lesson, Kind.EXAM, "AI lesson", "Understand it", if (first && lessonsLeft > 0) "Best for a new page" else null,
            listOf("Explains it step by step", "Draws it on the board", "A reason for every answer"),
            if (lessonsLeft > 0) "$lessonsLeft left this month" else if (pro) "New ones on the 1st" else "${Use.SETS.pro} a month with Pro", Modifier.weight(1f),
        ) {
            if (lessonsLeft > 0) MainButton("Explain it", shine = true, icon = R.drawable.ic_spark, onClick = onLesson)
            else if (!pro) SecondButton("See Pro", icon = R.drawable.ic_crown, onClick = onLesson)
        }
        WayCard(
            R.drawable.art_quiz, Kind.QUIZ, "Quick practice", "Remember it", null,
            listOf("Cards and a quiz", "Sentences from your page", "Works offline, no AI"),
            "No limit, always free", Modifier.weight(1f),
        ) {
            if (lessonsLeft > 0) SecondButton("Practise", icon = R.drawable.ic_quiz, onClick = onQuick)
            else MainButton("Practise", shine = true, icon = R.drawable.ic_quiz, onClick = onQuick)
        }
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
fun LessonOffer(missed: Int, left: Int, pro: Boolean, onLesson: () -> Unit, onLater: () -> Unit) = Panel {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        ArtTile(R.drawable.art_lesson, Kind.EXAM, size = 54.dp)
        Column(Modifier.weight(1f)) {
            Text(if (missed == 1) "1 answer was wrong" else "$missed answers were wrong", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("An AI lesson explains this page to you, step by step.", style = MaterialTheme.typography.bodyMedium)
        }
    }
    SecondButton(if (left > 0) "Make it an AI lesson" else "See Pro", icon = if (left > 0) R.drawable.ic_spark else R.drawable.ic_crown, onClick = onLesson)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(if (left > 0) "$left ${if (pro) "left" else "free"} this month" else "Free lessons are used up", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
