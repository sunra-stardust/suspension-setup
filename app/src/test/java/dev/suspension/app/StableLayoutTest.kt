package dev.suspension.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import dev.suspension.app.data.Edit
import dev.suspension.app.data.GarageRepository
import dev.suspension.app.data.PresetDefaults
import dev.suspension.app.update.UpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The rider flips between Vorlagen to compare values: every row, button and card stays where it is, however
 * long the texts are in one of them. Native graphics, because only then text is measured and wraps for real.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-w400dp-h860dp-xhdpi")
class StableLayoutTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val repo get() = GarageRepository.get(compose.activity)
    private fun str(id: Int) = compose.activity.getString(id)
    private val verticalList = hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    @Before
    fun `five different profiles and an own one`() {
        val bikeId = repo.state.value.selectedBike.id
        repo.update { PresetDefaults.reset(it, bikeId) }
        repo.addVorlage("Nasse Wurzeln im Herbst mit viel Laub", copyFromId = "basis")
        // Ends of the range, other spring, other pressure: every kind of text that comes and goes.
        val own = repo.state.value.vorlagen.last().id
        mapOf("f_lsc" to -40.0, "s_lsc" to -40.0, "s_rate" to 100.0, "f_psi" to -12.0, "t_f" to 0.35).forEach { (row, delta) -> repo.setEdit(bikeId, own, row, Edit.Delta(delta)) }
        compose.waitForIdle()
    }

    /** Everything that can be tapped or is a fixed label, with its position. */
    private fun positions(): Map<String, List<Offset>> {
        val labels = listOf(R.string.label_lsc, R.string.label_hsc, R.string.label_sag, R.string.label_f_psi, R.string.label_t_f, R.string.label_chip, R.string.label_s_cs).map(::str).toSet()
        val symptoms = R.string::class.java.fields.filter { it.name.startsWith("diag_symptom_") }.map { str(it.getInt(null)) }.toSet()
        return compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty()
            val action = node.config.getOrNull(SemanticsActions.OnClick)?.label.orEmpty()
            listOf(text.takeIf { it in labels || it in symptoms }, action.takeIf { it.isNotEmpty() }?.let { "tap $it" })
                .filterNotNull().map { it to node.positionInRoot }
        }.groupBy({ it.first }, { it.second })
    }

    private fun assertNothingMoves(where: String) {
        var first: Map<String, List<Offset>>? = null
        for (vorlage in repo.state.value.vorlagen) {
            repo.selectVorlage(vorlage.id)
            compose.waitForIdle()
            // The own Vorlage's rename/delete line is the one thing only it has.
            val now = positions().filterKeys { it != "tap " + str(R.string.action_rename) && it != "tap " + str(R.string.action_delete) }
            assertTrue("$where: too little on screen", now.size > 5)
            if (first == null) first = now else assertEquals("$where, ${vorlage.id}", first, now)
        }
    }

    @Test
    fun `switching the Vorlage moves nothing in Setup`() {
        for (index in 0..4) {
            compose.onNode(verticalList).performScrollToIndex(index)
            assertNothingMoves("item $index")
        }
    }

    @Test
    fun `switching the Vorlage moves nothing in Diagnose, open or closed`() {
        compose.onNodeWithText(str(R.string.diagnose_open)).performClick()
        assertNothingMoves("closed")
        compose.onAllNodes(hasContentDescription(str(R.string.scenario_downhill))).onLast().performClick()
        compose.waitForIdle()
        assertEquals("downhill", repo.state.value.selectedVorlage.id)

        for (symptom in listOf(R.string.diag_symptom_18, R.string.diag_symptom_11, R.string.diag_symptom_2, R.string.diag_symptom_1)) {
            compose.onNodeWithText(str(symptom)).performScrollTo().performClick()
            assertNothingMoves("open ${str(symptom)}")
        }
        compose.onAllNodes(verticalList).onLast().performTouchInput { swipeUp() }
        assertNothingMoves("scrolled")
    }

    companion object {
        /** Before the activity starts: an update banner popping up mid-test would move everything. */
        @JvmStatic
        @BeforeClass
        fun noNetwork() {
            UpdatePolicy.autoCheckEnabled = false
        }
    }
}
