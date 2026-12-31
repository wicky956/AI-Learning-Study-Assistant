package app.learnstead.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.StudyRules
import app.learnstead.data.BadgeKind
import java.time.format.TextStyle as DayStyle

val BadgeKind.title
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
fun RewardsScreen(state: StudyState, onColor: (AppColor?) -> Unit, onRecord: (String) -> Unit, onBack: () -> Unit) = SubPage("Badges", onBack) {
    val points = state.profile.points
    val level = StudyRules.level(points)
    val inLevel = points % StudyRules.POINTS_PER_LEVEL
    Hero {
        Row(verticalAlignment = Alignment.Bottom) {
            Art(R.drawable.art_exam, 96.dp, Modifier.pop(150))
            Pace(Mood.PROUD, 100.dp)
        }
        Text("$level ${if (level == 1) "star" else "stars"}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Bar(inLevel.toFloat() / StudyRules.POINTS_PER_LEVEL, Gold)
        Text("${count(StudyRules.POINTS_PER_LEVEL - inLevel, "point")} to your next star. You earn points by studying.", textAlign = TextAlign.Center)
    }
    Panel {
        PanelHead("Streak: ${count(state.streak, "day")}", "Finish your plan every day. One rest day a week is fine.", Kind.STREAK)
        Week(state)
    }
    state.data.subjects.forEach { subject -> RecordPanel(state.data.recordOf(subject)) { onRecord(subject.id) } }
    Panel {
        PanelTitle("The color of your board")
        val current = AppColor.of(state.profile.color)
        // The first one follows the way Pace teaches.
        (listOf(null) + AppColor.entries.filter { it != AppColor.GREEN }).forEach { color ->
            val open = color == null || level >= color.level
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(color == current, enabled = open, role = Role.RadioButton) { onColor(color) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(color == current, onClick = null, enabled = open)
                Box(Modifier.size(20.dp).background(Color(color?.board ?: lookOf(state.profile.teachStyle, null).board.value.toLong()), CircleShape))
                Text(color?.title ?: "Standard board", Modifier.weight(1f))
                if (!open) Hint("${color.level} stars")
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
                    tint = if (badge == null) MaterialTheme.colorScheme.outline else Color.White,
                )
                Column {
                    Text(kind.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Hint(badge?.let { "Earned on ${it.earnedOn.pretty()}" } ?: kind.how)
                }
            }
        }
    }
}

/** The last seven days, with a flame for each finished plan. */
@Composable
private fun Week(state: StudyState) {
    val finished = state.data.streakDays
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        (6L downTo 0L).map { state.today.minusDays(it) }.forEachIndexed { i, date ->
            val done = date in finished
            val name = date.dayOfWeek.getDisplayName(DayStyle.SHORT, locale)
            Column(
                Modifier.clearAndSetSemantics { contentDescription = "$name: ${if (done) "plan finished" else "not finished"}" },
                Arrangement.spacedBy(4.dp),
                Alignment.CenterHorizontally,
            ) {
                IconTile(
                    R.drawable.ic_streak,
                    if (done) Kind.STREAK.bright else MaterialTheme.colorScheme.surfaceVariant,
                    if (done) Modifier.pop(250 + i * 90) else Modifier,
                    size = 34.dp,
                    tint = if (done) Color.White else MaterialTheme.colorScheme.outline,
                )
                Text(
                    name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (date == state.today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (date == state.today) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}
