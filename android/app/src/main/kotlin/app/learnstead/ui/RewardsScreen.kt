package app.learnstead.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.StudyRules
import app.learnstead.data.BadgeKind

private val BadgeKind.title
    get() = when (this) {
        BadgeKind.FIRST_SET -> "First set"
        BadgeKind.WEEK_STREAK -> "7-day streak"
        BadgeKind.TOPIC_MASTERED -> "Topic mastered"
        BadgeKind.EXAM_FINISHED -> "Exam finished"
    }

private val BadgeKind.icon
    get() = when (this) {
        BadgeKind.FIRST_SET -> R.drawable.ic_cards
        BadgeKind.WEEK_STREAK -> R.drawable.ic_streak
        BadgeKind.TOPIC_MASTERED -> R.drawable.ic_star
        BadgeKind.EXAM_FINISHED -> R.drawable.ic_trophy
    }

private val BadgeKind.color
    get() = when (this) {
        BadgeKind.FIRST_SET -> Kind.CARDS
        BadgeKind.WEEK_STREAK -> Kind.STREAK
        BadgeKind.TOPIC_MASTERED -> Kind.TUTOR
        BadgeKind.EXAM_FINISHED -> Kind.EXAM
    }

private val BadgeKind.how
    get() = when (this) {
        BadgeKind.FIRST_SET -> "Make a set from your own material."
        BadgeKind.WEEK_STREAK -> "Finish your plan 7 days in a row."
        BadgeKind.TOPIC_MASTERED -> "Know at least 85% of one topic."
        BadgeKind.EXAM_FINISHED -> "Record the result of your exam."
    }

@Composable
fun RewardsScreen(state: StudyState, onColor: (AppColor) -> Unit, onRecord: (String) -> Unit, onBack: () -> Unit) = SubPage("Rewards", onBack) {
    val points = state.profile.points
    val level = StudyRules.level(points)
    val inLevel = points % StudyRules.POINTS_PER_LEVEL
    Hero {
        Row(verticalAlignment = Alignment.Bottom) {
            IconTile(R.drawable.ic_trophy, Kind.CARDS.bright, Modifier.pop(150), size = 92.dp)
            Pace(Mood.CHEER, 92.dp)
        }
        Text("Level $level", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Bar(inLevel.toFloat() / StudyRules.POINTS_PER_LEVEL, Kind.CARDS.bright)
        Text("${count(StudyRules.POINTS_PER_LEVEL - inLevel, "point")} to level ${level + 1}. You earn points by studying.", textAlign = TextAlign.Center)
    }
    state.data.subjects.forEach { subject -> RecordPanel(state.data.recordOf(subject)) { onRecord(subject.id) } }
    Panel {
        PanelTitle("App color")
        val dark = isSystemInDarkTheme()
        val current = AppColor.of(state.profile.color)
        AppColor.entries.forEach { color ->
            val open = level >= color.level
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(color == current, enabled = open, role = Role.RadioButton) { onColor(color) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(color == current, onClick = null, enabled = open)
                Box(Modifier.size(20.dp).background(color.scheme(dark).primary, CircleShape))
                Text(color.title, Modifier.weight(1f))
                if (!open) Hint("Level ${color.level}")
            }
        }
    }
    Panel {
        PanelTitle("Badges")
        BadgeKind.entries.forEachIndexed { i, kind ->
            val badge = state.data.badges.firstOrNull { it.kind == kind }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                IconTile(
                    if (badge == null) R.drawable.ic_lock else kind.icon,
                    if (badge == null) MaterialTheme.colorScheme.surfaceVariant else kind.color.bright,
                    if (badge == null) Modifier else Modifier.pop(400 + i * 140).clip(RoundedCornerShape(16.dp)).shine(true),
                    size = 52.dp,
                    tint = if (badge == null) MaterialTheme.colorScheme.outline else Color(0xFF14213D),
                )
                Column {
                    Text(kind.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Hint(badge?.let { "Earned on ${it.earnedOn.pretty()}" } ?: kind.how)
                }
            }
        }
    }
}
