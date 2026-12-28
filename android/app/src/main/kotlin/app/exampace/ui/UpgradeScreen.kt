package app.exampace.ui

import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.exampace.core.Use
import app.exampace.store.Offers
import app.exampace.store.PlanKind
import app.exampace.store.PlayStore
import app.exampace.store.Store

@Composable
fun UpgradeScreen(reason: UpgradeReason, store: Store, onBack: () -> Unit) = SubPage("ExamPace Pro", onBack) {
    val pro by store.pro.collectAsStateWithLifecycle()
    val offers by store.offers.collectAsStateWithLifecycle()
    val message by store.message.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { store.refresh() }

    if (pro != null) {
        Panel {
            PanelTitle("You have Pro")
            Hint("Thank you. Everything below is open.")
        }
    } else {
        Text(reason.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
    Panel {
        Text("•  ${Use.SETS.pro} study sets a month instead of ${Use.SETS.free}")
        Text("•  ${Use.REPLIES.pro} tutor replies a month instead of ${Use.REPLIES.free}")
        Text("•  Deeper answers from a stronger AI model")
        Text("•  ${Use.EXAMS.pro} practice exams a month")
        Text("•  As many subjects as you need")
        Text("•  A personal plan that starts with your weakest topics, and your expected readiness on exam day")
        Text("•  No ads")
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
