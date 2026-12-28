package app.exampace.ui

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.exampace.core.StudyRules
import app.exampace.data.BadgeKind

private val BadgeKind.title
    get() = when (this) {
        BadgeKind.FIRST_SET -> "First set"
        BadgeKind.WEEK_STREAK -> "7-day streak"
        BadgeKind.TOPIC_MASTERED -> "Topic mastered"
        BadgeKind.EXAM_FINISHED -> "Exam finished"
    }

private val BadgeKind.how
    get() = when (this) {
        BadgeKind.FIRST_SET -> "Make a set from your own material."
        BadgeKind.WEEK_STREAK -> "Finish your plan 7 days in a row."
        BadgeKind.TOPIC_MASTERED -> "Know at least 85% of one topic."
        BadgeKind.EXAM_FINISHED -> "Record the result of your exam."
    }

@Composable
fun RewardsScreen(state: StudyState, onColor: (AppColor) -> Unit, onBack: () -> Unit) = SubPage("Rewards", onBack) {
    val points = state.profile.points
    val level = StudyRules.level(points)
    val inLevel = points % StudyRules.POINTS_PER_LEVEL
    Panel {
        PanelTitle("Level $level")
        LinearProgressIndicator({ inLevel.toFloat() / StudyRules.POINTS_PER_LEVEL }, Modifier.fillMaxWidth())
        Hint("${count(StudyRules.POINTS_PER_LEVEL - inLevel, "point")} to level ${level + 1}. You earn points by studying.")
    }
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
        BadgeKind.entries.forEach { kind ->
            val badge = state.data.badges.firstOrNull { it.kind == kind }
            Column {
                Text(kind.title, fontWeight = FontWeight.SemiBold)
                Hint(badge?.let { "Earned on ${it.earnedOn.pretty()}" } ?: kind.how)
            }
        }
    }
}
