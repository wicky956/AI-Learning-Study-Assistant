package app.learnstead

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.work.testing.WorkManagerTestInitHelper
import app.learnstead.core.SourcePage
import app.learnstead.data.ReportKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Starts the real app with the parts of the test build. */
@RunWith(RobolectricTestRunner::class)
class TestBuildTest {
    /** Before the activity starts. On a phone, WorkManager's own provider does this. */
    @get:Rule(order = 0)
    val background = object : ExternalResource() {
        override fun before() = WorkManagerTestInitHelper.initializeTestWorkManager(RuntimeEnvironment.getApplication())
    }

    @get:Rule(order = 1)
    val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun appStartsAndTheTestToolsWork() {
        ui.waitUntil(10_000) { ui.onAllNodesWithText("Your pages become your lessons").fetchSemanticsNodes().isNotEmpty() }
        val app = ui.activity.application as LearnsteadApp
        val today = app.repository.today()
        var changes = 0
        ui.runOnUiThread { ui.activity.setPanel(app) { changes++ } }
        ui.onNodeWithText("Turn Pro on").performClick()
        ui.onNodeWithText("Go to the next day").performClick()
        ui.onNodeWithText("The app is 1 day ahead.").assertExists()
        assertNotNull(app.store.pro.value)
        assertEquals(today.plusDays(1), app.repository.today())
        assertEquals(1, changes)
    }

    @Test
    fun standInForTheAiFollowsTheRulesOfTheRealOne() = runBlocking {
        val ai = PretendAi(delayMillis = 0)
        val pages = listOf(
            SourcePage(3, "Mitochondria release energy from glucose molecules. Enzymes lower the activation energy of reactions."),
            SourcePage(4, "Ribosomes build proteins from amino acids. The nucleus protects genetic information inside eukaryotic cells."),
        )
        val set = ai.makeSet("Cells", pages, subject().learner)
        assertTrue(set.cards.isNotEmpty())
        assertTrue(set.questions.all { app.learnstead.core.Material.isUsable(it, pages) })
        assertTrue(set.questions.all { q -> pages.first { it.pageNumber == q.sourcePage }.text.contains(q.choices[q.correctIndex]) })
        ai.report(ReportKind.TUTOR, "text", null)
    }

    private fun MainActivity.setPanel(app: LearnsteadApp, onTimeChanged: () -> Unit) =
        setContentView(androidx.compose.ui.platform.ComposeView(this).apply { setContent { app.parts(onTimeChanged).testPanel() } })
}
