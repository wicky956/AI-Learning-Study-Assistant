package app.learnstead.ui

import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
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
import app.learnstead.core.Use
import app.learnstead.store.Offers
import app.learnstead.store.PlanKind
import app.learnstead.store.PlayStore
import app.learnstead.store.Store

@Composable
fun UpgradeScreen(reason: UpgradeReason, store: Store, onBack: () -> Unit) = SubPage("Learnstead Pro", onBack) {
    val pro by store.pro.collectAsStateWithLifecycle()
    val offers by store.offers.collectAsStateWithLifecycle()
    val message by store.message.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { store.refresh() }

    if (pro != null) {
        Celebration(confetti = true) {
            IconTile(R.drawable.ic_premium, Kind.CARDS.bright, size = 76.dp)
            Text("You have Pro", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Thank you. Everything below is open.")
        }
    } else {
        Hero {
            IconTile(R.drawable.ic_premium, Kind.CARDS.bright, size = 76.dp)
            Text(reason.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        }
    }
    Panel {
        Feature(R.drawable.ic_spark, Kind.TUTOR, "AI Study Path: ${Use.TOPICS.pro} topics a month with lessons for your level and aim, a start test, and extra lessons about your mistakes")
        Feature(R.drawable.ic_cards, Kind.CARDS, "${Use.SETS.pro} study sets a month instead of ${Use.SETS.free}")
        Feature(R.drawable.ic_tutor, Kind.TUTOR, "${Use.REPLIES.pro} tutor replies a month instead of ${Use.REPLIES.free}")
        Feature(R.drawable.ic_spark, Kind.STREAK, "Deeper answers from a stronger AI model")
        Feature(R.drawable.ic_timer, Kind.EXAM, "${Use.EXAMS.pro} practice exams a month")
        Feature(R.drawable.ic_library, Kind.CARDS, "As many subjects as you need")
        Feature(R.drawable.ic_target, Kind.QUIZ, "A personal plan that starts with your weakest topics, and your expected readiness on exam day")
        Feature(R.drawable.ic_check, Kind.TUTOR, "No ads")
    }

    if (pro == null) {
        when (val o = offers) {
            Offers.Loading -> CircularProgressIndicator()
            Offers.Unavailable -> {
                Hint("The plans can't be loaded from Google Play right now.")
                SecondButton("Try again") { store.refresh() }
            }
            is Offers.Ready -> o.offers.forEach { offer ->
                Panel {
                    PanelTitle("${offer.plan.title}: ${offer.price}")
                    Hint(listOfNotNull(offer.trialDays?.let { "${count(it, "day")} free first." }, offer.plan.terms).joinToString(" "))
                    val buy = { if (activity != null) store.buy(activity, offer) }
                    val label = if (offer.trialDays != null) "Start free trial" else "Get ${offer.plan.title.lowercase()}"
                    // The exam pass is the lead offer.
                    if (offer.plan == PlanKind.EXAM_PASS) MainButton(label, onClick = buy) else SecondButton(label, onClick = buy)
                }
            }
        }
        TextButton({ store.restore() }) { Text("Restore my plan") }
    }
    message?.let { Hint(it) }
    TextButton({
        val address = "https://play.google.com/store/account/subscriptions?sku=${PlayStore.PRODUCT}&package=${context.packageName}"
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, address.toUri())) }
    }) { Text("Manage or cancel in Google Play") }
}

@Composable
private fun Feature(@DrawableRes icon: Int, kind: Kind, text: String) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        IconTile(icon, kind.bright, size = 34.dp)
        Text(text, Modifier.weight(1f))
    }
