package app.learnstead.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.R
import app.learnstead.core.FREE_LECTURE_MINUTES
import app.learnstead.core.FREE_SUBJECTS
import app.learnstead.core.PRO_LECTURE_MINUTES
import app.learnstead.core.Use
import app.learnstead.store.Offers
import app.learnstead.store.PlayStore
import app.learnstead.store.Store

@Composable
fun UpgradeScreen(reason: UpgradeReason, weak: List<String>, store: Store, testReset: @Composable () -> Unit, onBack: () -> Unit) = SubPage("Learnstead Pro", onBack) {
    val pro by store.pro.collectAsStateWithLifecycle()
    val offers by store.offers.collectAsStateWithLifecycle()
    val message by store.message.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { store.refresh() }

    if (pro != null) {
        Celebration(confetti = true) {
            Row(verticalAlignment = Alignment.Bottom) { Art(R.drawable.art_crown, 92.dp, Modifier.pop(150)); Pace(Mood.PROUD, 100.dp) }
            Text("You have Pro", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Thank you. Everything below is open.")
        }
    } else {
        Hero {
            Row(verticalAlignment = Alignment.Bottom) { Art(R.drawable.art_crown, 92.dp, Modifier.pop(150)); Pace(Mood.PROUD, 100.dp) }
            Text(reason.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
    if (pro == null) testReset()
    if (pro == null) when (reason) {
        UpgradeReason.WHY, UpgradeReason.REPLIES -> Gain("answers from Pace a month", "${Use.REPLIES.free}", "${Use.REPLIES.pro}")
        UpgradeReason.SETS, UpgradeReason.FIRST_QUIZ -> Gain("AI lessons a month", "${Use.SETS.free}", "${Use.SETS.pro}")
        UpgradeReason.EXAM -> Gain("practice exams", "1 in all", "${Use.EXAMS.pro} a month")
        UpgradeReason.SOLVE -> Gain("solved questions a month", "${Use.SOLVES.free}", "${Use.SOLVES.pro}")
        UpgradeReason.PAPER -> Gain("graded tests a month", "${Use.PAPERS.free}", "${Use.PAPERS.pro}")
        UpgradeReason.PODCAST -> Gain("podcasts", "1 in all", "${Use.PODCASTS.pro} a month")
        UpgradeReason.LECTURE -> Gain("lectures", "1 in all", "${Use.LECTURES.pro} a month")
        UpgradeReason.SUBJECT -> Gain("subjects", "$FREE_SUBJECTS", "${SUBJECTS.size}")
        UpgradeReason.PATH -> Gain("AI topics", "${Use.TOPICS.free} in all", "${Use.TOPICS.pro} a month")
        UpgradeReason.MONTH_BEFORE, UpgradeReason.TWO_WEEKS_BEFORE -> if (weak.isNotEmpty()) Panel {
            PanelTitle(if (weak.size == 1) "Your weakest topic now" else "Your weakest topics now")
            weak.forEach { Text("•  $it", style = MaterialTheme.typography.bodyLarge) }
            Hint("Pro puts these first in your plan, and explains what you get wrong.")
        }
        UpgradeReason.MENU -> Unit
    }

    if (pro == null) {
        when (val o = offers) {
            Offers.Loading -> CircularProgressIndicator()
            Offers.Unavailable -> {
                ErrorText("The plans can't be loaded from Google Play right now.", Tone.CAREFUL)
                SecondButton("Try again", icon = R.drawable.ic_again) { store.refresh() }
            }
            is Offers.Ready -> {
                val buy = { offer: app.learnstead.store.Offer -> if (activity != null) store.buy(activity, offer) }
                val lead = o.offers.firstOrNull { it.trialDays != null } ?: o.offers.first()
                Panel {
                    PanelTitle(lead.trialDays?.let { "$it days free" } ?: lead.plan.title)
                    Text(if (lead.trialDays != null) "Today you pay nothing. Then ${lead.price}. ${lead.plan.terms}" else "${lead.price}. ${lead.plan.terms}", style = MaterialTheme.typography.bodyMedium)
                    if (lead.trialDays != null) Hint("Cancel in Google Play during the free days, and it costs nothing.")
                    MainButton(if (lead.trialDays != null) "Start free trial" else "Get ${lead.plan.title.lowercase()}", shine = true, icon = R.drawable.ic_crown) { buy(lead) }
                    TextButton(onBack, Modifier.align(Alignment.CenterHorizontally)) { Text("Not now, stay free") }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                    (o.offers - lead).forEach { offer ->
                        Column(Modifier.weight(1f).card().padding(12.dp), Arrangement.spacedBy(6.dp)) {
                            Text(offer.plan.title, style = MaterialTheme.typography.titleSmall)
                            Text(offer.price, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(offer.plan.terms, Modifier.heightIn(min = 52.dp), style = MaterialTheme.typography.bodySmall)
                            SecondButton("Choose") { buy(offer) }
                        }
                    }
                }
            }
        }
        Compared()
        TextButton({ store.restore() }) { Text("Restore my plan") }
    }
    if (pro != null) Compared()
    message?.let { Hint(it) }
    TextButton({
        val address = "https://play.google.com/store/account/subscriptions?sku=${PlayStore.PRODUCT}&package=${context.packageName}"
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, address.toUri())) }
    }) { Text("Manage or cancel in Google Play") }
}

/** What the student gets, side by side. */
@Composable
private fun Compared() = Column(Modifier.fillMaxWidth().rise().card(24.dp).padding(vertical = 12.dp)) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
        Text("What you get", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Free", Modifier.width(62.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
        Text("Pro", Modifier.width(62.dp).background(colors.vivid, CircleShape).padding(vertical = 4.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onTertiary)
    }
    listOf(
        Offered(R.drawable.art_quiz, "Quick practice from your own pages", "No limit", "No limit"),
        Offered(R.drawable.art_cards, "AI study sets a month", "${Use.SETS.free}", "${Use.SETS.pro}"),
        Offered(R.drawable.art_tutor, "Tutor replies a month", "${Use.REPLIES.free}", "${Use.REPLIES.pro}"),
        Offered(R.drawable.art_exam, "Practice exams a month", "1 in all", "${Use.EXAMS.pro}"),
        Offered(R.drawable.art_solve, "Homework questions solved a month", "${Use.SOLVES.free}", "${Use.SOLVES.pro}"),
        Offered(R.drawable.art_written, "Written tests and graded papers a month", "${Use.PAPERS.free}", "${Use.PAPERS.pro}"),
        Offered(R.drawable.art_podcast, "Podcasts a month", "1 in all", "${Use.PODCASTS.pro}"),
        Offered(R.drawable.art_lecture, "Lectures into study sets", "One, $FREE_LECTURE_MINUTES min", "$PRO_LECTURE_MINUTES min each"),
        Offered(R.drawable.art_spark, "AI topics a month", "${Use.TOPICS.free} in all", "${Use.TOPICS.pro}"),
        Offered(R.drawable.art_lesson, "Start test and extra lessons on your mistakes", null, "✓"),
        Offered(R.drawable.art_library, "Subjects", "$FREE_SUBJECTS", "All ${SUBJECTS.size}"),
        Offered(R.drawable.art_target, "Personal plan: weakest topics first", null, "✓"),
        Offered(R.drawable.art_bars, "Expected readiness on exam day", null, "✓"),
        Offered(R.drawable.art_medal, "Deeper tutor answers", null, "✓"),
    ).forEachIndexed { i, row ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp).background(if (i % 2 == 0) colors.background else colors.surfaceContainerLow).padding(horizontal = 14.dp, vertical = 9.dp)
                .clearAndSetSemantics { contentDescription = "${row.name}. Free: ${row.free ?: "no"}. Pro: ${if (row.pro == "✓") "yes" else row.pro}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Art(row.art, 28.dp)
            Text(row.name, Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyMedium)
            Text(row.free ?: "–", Modifier.width(62.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Text(row.pro, Modifier.width(62.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.primary)
        }
    }
}

private class Offered(@param:DrawableRes val art: Int, val name: String, val free: String?, val pro: String)
