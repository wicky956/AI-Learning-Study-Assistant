package app.learnstead.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.SubjectRating
import app.learnstead.core.Tier
import app.learnstead.data.Outcome
import app.learnstead.data.QuizResultRow
import app.learnstead.data.SubjectRecord
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

val Tier.label
    get() = when (this) {
        Tier.BRONZE -> "Bronze"
        Tier.SILVER -> "Silver"
        Tier.GOLD -> "Gold"
        Tier.PLATINUM -> "Platinum"
        Tier.DIAMOND -> "Diamond"
    }

val Tier.color
    get() = when (this) {
        Tier.BRONZE -> Color(0xFFE09A5F)
        Tier.SILVER -> Color(0xFFC3CEDD)
        Tier.GOLD -> Color(0xFFFFC53D)
        Tier.PLATINUM -> Color(0xFF5EEAD4)
        Tier.DIAMOND -> Color(0xFF93C5FD)
    }

private val Tier.how get() = "Answer $questions different questions with a rating of ${SubjectRating(percent).label}."

val SubjectRating.label get() = String.format(Locale.US, "%.1f of 5", stars)

/** The rating as five stars, filled up to the exact value. The number is always next to it in words. */
@Composable
fun Stars(rating: SubjectRating?, size: Dp) {
    val star = painterResource(R.drawable.ic_star)
    val rest = MaterialTheme.colorScheme.outlineVariant
    val shown by grow((rating?.stars ?: 0.0).toFloat())
    Canvas(Modifier.size(size * 5, size)) { drawStars(star, shown, Gold, rest) }
}

/** A short look at one subject that opens the whole record. */
@Composable
fun RecordPanel(record: SubjectRecord, onOpen: () -> Unit) = Panel {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Medal(record.tier, 44.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            PanelTitle("Your rating in ${record.subject.name}")
            Stars(record.rating, 22.dp)
            Hint(summary(record))
        }
    }
    TextButton(onOpen) { Text(if (record.rating == null) "See how it works" else "See your record and share it") }
}

private fun summary(record: SubjectRecord) =
    record.rating?.let { it.label + (record.tier?.let { tier -> ", ${tier.label} badge" } ?: ", no badge yet") }
        ?: "Your first quiz from your own material gives you a rating."

@Composable
private fun Medal(tier: Tier?, size: Dp, modifier: Modifier = Modifier) = IconTile(
    if (tier == null) R.drawable.ic_lock else R.drawable.ic_trophy,
    tier?.color ?: MaterialTheme.colorScheme.surfaceVariant,
    modifier,
    size,
    tint = if (tier == null) MaterialTheme.colorScheme.outline else Ink,
)

/** What the last quiz or practice exam changed. Shows nothing when it changed nothing. */
@Composable
fun OutcomeNews(outcome: Outcome, onRecord: () -> Unit) {
    outcome.newBadge?.let { tier ->
        Panel {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Medal(tier, 64.dp, Modifier.pop(500).clip(RoundedCornerShape(20.dp)).shine(true))
                Column(Modifier.weight(1f)) {
                    PanelTitle("New badge: ${tier.label}")
                    Hint("You earned it with your answers in this subject.")
                }
            }
            SecondButton("See and share", onClick = onRecord, icon = R.drawable.ic_share)
        }
    }
    outcome.newSkill?.let {
        PaceSays("Your answers show the skill \"${it.label}\". New sets and exams will fit that. You can change it in the settings.", Mood.CHEER)
    }
}

@Composable
fun RecordScreen(record: SubjectRecord, onBack: () -> Unit) = SubPage(record.subject.name, onBack) {
    Hero {
        Row(verticalAlignment = Alignment.Bottom) {
            Medal(record.tier, 92.dp, if (record.tier == null) Modifier else Modifier.pop(150))
            Pace(if (record.tier != null) Mood.PROUD else if (record.rating == null) Mood.CALM else Mood.HAPPY, 100.dp)
        }
        Text(record.rating?.label ?: "No rating yet", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Stars(record.rating, 34.dp)
        Text(
            if (record.rating == null) {
                "Finish a quiz from your own material. The sample chapter does not count."
            } else {
                "This is your share of right answers in your last " + (if (record.results.size == 1) "result." else "${minOf(record.results.size, SubjectRating.RECENT)} results.")
            },
            textAlign = TextAlign.Center,
        )
    }
    if (record.results.isNotEmpty()) Results(record)
    Badges(record)
    if (record.rating != null) Share(record, record.rating)
}

@Composable
private fun Results(record: SubjectRecord) = Panel {
    PanelTitle("Your record")
    val recent = record.results.takeLast(SubjectRating.RECENT)
    if (recent.size > 1) {
        ResultBars(recent)
        Hint("Your last ${recent.size} results, newest on the right.")
    }
    Fact("Quizzes finished", "${record.results.size - record.practiceExams.size}")
    Fact("Different questions answered", "${record.subject.questionsAnswered}")
    Fact("Practice exams finished", "${record.practiceExams.size}")
    record.practiceExams.maxOfOrNull { it.percent }?.let { Fact("Best practice exam", "$it%") }
}

private val QuizResultRow.percent get() = if (total == 0) 0 else (correct * 100.0 / total).roundToInt()

@Composable
private fun ResultBars(results: List<QuizResultRow>) {
    val shown by grow(1f)
    val rest = MaterialTheme.colorScheme.surfaceVariant
    val words = "Results from oldest to newest: " + results.joinToString { (if (it.setId.isEmpty()) "exam " else "quiz ") + "${it.percent}%" }
    Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = words }) {
        val gap = 8.dp.toPx()
        val width = ((size.width + gap) / SubjectRating.RECENT) - gap
        val round = CornerRadius(minOf(width / 3, 8.dp.toPx()))
        results.forEachIndexed { i, result ->
            val x = i * (width + gap)
            val height = maxOf(size.height * result.percent / 100f * shown, round.y * 2)
            drawRoundRect(rest, Offset(x, 0f), Size(width, size.height), round)
            drawRoundRect((if (result.setId.isEmpty()) Kind.EXAM else Kind.QUIZ).bright, Offset(x, size.height - height), Size(width, height), round)
        }
    }
}

@Composable
private fun Fact(label: String, value: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    Text(label, Modifier.weight(1f))
    Text(value, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Badges(record: SubjectRecord) = Panel {
    PanelTitle("Badges in ${record.subject.name}")
    Tier.entries.forEachIndexed { i, tier ->
        val badge = record.badges.firstOrNull { it.tier == tier }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Medal(tier.takeIf { badge != null }, 52.dp, if (badge == null) Modifier else Modifier.pop(300 + i * 120))
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(tier.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Hint(badge?.let { "Earned on ${it.earnedOn.pretty()}" } ?: tier.how)
                if (tier == record.nextTier) {
                    val done = minOf(record.subject.questionsAnswered, tier.questions)
                    Bar(done.toFloat() / tier.questions, tier.color)
                    Hint("$done of ${tier.questions} questions")
                }
            }
        }
    }
    Hint("A badge stays yours, even when your rating goes down.")
}

@Composable
private fun Share(record: SubjectRecord, rating: SubjectRating) = Panel {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf<Problem?>(null) }
    val picture = rememberShareCard(record.subject.name, record.tier, rating, record.subject.questionsAnswered)
    PanelTitle("Share your result")
    Hint("This picture is all that others see. It has no name and no other data of yours.")
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Image(
            picture,
            "Card with your rating ${rating.label} in ${record.subject.name}",
            Modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(picture.width.toFloat() / picture.height).clip(RoundedCornerShape(18.dp)),
        )
    }
    MainButton("Share", icon = R.drawable.ic_share) {
        scope.launch { failed = null; if (!sharePicture(context, picture.asAndroidBitmap(), "My rating in ${record.subject.name} on Learnstead: ${rating.label}")) failed = Problem("The picture could not be shared. Try again.") }
    }
    failed?.let { ErrorText(it) }
}
