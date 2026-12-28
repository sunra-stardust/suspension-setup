package dev.suspension.app

import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasAnyDescendant
import org.junit.Assert.assertTrue
import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.suspension.app.data.AppLanguage
import dev.suspension.app.data.GarageRepository
import dev.suspension.app.data.LanguageStore
import dev.suspension.app.safety.CrashGuard
import dev.suspension.app.update.UpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * Starts the real app (JVM, Robolectric) and walks every screen. Runs on every push, so a
 * release that can't start or render a tab never ships.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun str(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    /** The Setup list (the Vorlage tabs scroll horizontally). */
    private val verticalList = hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    @Test
    fun `starts on the setup screen with the shock group`() {
        compose.onNodeWithText(str(R.string.app_header_title, str(R.string.bike_level_rr_name)), substring = true).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.scenario_downhill)).assertIsDisplayed()
    }

    @Test
    fun `closing a damping circuit shows the deviation from Fox`() {
        val forkLsc = "${str(R.string.prefix_gabel)} ${str(R.string.label_lsc)}"
        val closeLabel = str(R.string.rotation_cw_description, forkLsc, str(R.string.rotation_caption_firmer))
        compose.onNode(verticalList).performScrollToNode(hasContentDescription(closeLabel))
        compose.onNodeWithContentDescription(closeLabel).performClick()

        val reference = str(R.string.reference_maker, "Fox")
        val expected = compose.activity.resources.getQuantityString(R.plurals.deviation_clicks_closer, 1, 1, reference)
        compose.onNode(verticalList).performScrollToNode(hasText(expected, substring = true))
        compose.onNodeWithText(expected, substring = true).assertIsDisplayed()
    }

    @Test
    fun `a stiffer spring moves the shock damping to Fox's row for it`() {
        val stiffer = str(R.string.stepper_increase, str(R.string.label_s_rate))
        compose.onNode(verticalList).performScrollToNode(hasContentDescription(stiffer))
        repeat(2) { compose.onNodeWithContentDescription(stiffer).performClick() }

        val expected = str(R.string.hint_s_reb_single_chart, "Fox", 550, 6)
        compose.onNode(verticalList).performScrollToNode(hasText(expected, substring = true))
        compose.onNodeWithText(expected, substring = true).assertIsDisplayed()
    }

    @Test
    fun `reset puts the riding profiles back into the presets`() {
        compose.onNodeWithText(str(R.string.tab_basics)).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(str(R.string.reset_button)))
        compose.onNodeWithText(str(R.string.reset_button)).performClick()
        // Nothing happens before the rider confirms.
        compose.onNodeWithText(str(R.string.reset_confirm)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.reset_confirm_action)).performClick()

        compose.onNodeWithText(str(R.string.scenario_downhill)).performClick()
        val expected = str(R.string.deviation_amount, "+4", str(R.string.unit_psi), str(R.string.reference_maker, "Fox"))
        compose.onNode(verticalList).performScrollToNode(hasText(expected, substring = true))
        compose.onNodeWithText(expected, substring = true).assertIsDisplayed()
    }

    @Test
    fun `a new preset appears as a tab and can be deleted again`() {
        compose.onNodeWithContentDescription(str(R.string.vorlage_new)).performClick()
        compose.onNodeWithContentDescription(str(R.string.name_label)).performTextInput("Nasse Wurzeln")
        compose.onNodeWithText(str(R.string.action_save)).performClick()
        compose.onNodeWithText("Nasse Wurzeln").assertIsDisplayed()

        compose.onNodeWithText(str(R.string.action_delete)).performClick()
        compose.onAllNodesWithText(str(R.string.action_delete)).onLast().performClick()
        compose.onAllNodesWithText("Nasse Wurzeln").assertCountEquals(0)
    }

    @Test
    fun `a copied bike can be switched to`() {
        val original = str(R.string.bike_level_rr_name)
        compose.onNodeWithText(str(R.string.app_header_title, original), substring = true).performClick()
        compose.onNodeWithText(str(R.string.action_copy)).performClick()
        compose.onNodeWithText(str(R.string.action_save)).performClick()
        compose.onNodeWithText(str(R.string.picker_close)).performClick()

        val copyName = str(R.string.bike_copy_name, original)
        compose.onNodeWithText(str(R.string.app_header_title, copyName), substring = true).assertIsDisplayed()

        compose.onNodeWithText(str(R.string.app_header_title, copyName), substring = true).performClick()
        compose.onNodeWithText(original).performClick()
        compose.onNodeWithText(str(R.string.app_header_title, original), substring = true).assertIsDisplayed()
    }

    @Test
    fun `a new bike is picked from the catalog on its stock parts`() {
        compose.onNodeWithText(str(R.string.app_header_title, str(R.string.bike_level_rr_name)), substring = true).performClick()
        compose.onNodeWithText(str(R.string.bike_new)).performClick()
        compose.onNodeWithText(str(R.string.bike_catalog_title)).assertIsDisplayed()
        // The search narrows the list (more makers than fit on the small test screen).
        compose.onNodeWithContentDescription(str(R.string.bike_catalog_search_label)).performTextInput("Mondraker Level")
        compose.onNodeWithText("Mondraker Level RR 2026").performClick()
        compose.onNodeWithText("L").performClick()

        compose.onNodeWithText(str(R.string.app_header_title, "Mondraker Level RR 2026"), substring = true).assertIsDisplayed()
    }

    @Test
    fun `a bike that isn't listed can still be added by name`() {
        compose.onNodeWithText(str(R.string.app_header_title, str(R.string.bike_level_rr_name)), substring = true).performClick()
        compose.onNodeWithText(str(R.string.bike_new)).performClick()
        compose.onNodeWithContentDescription(str(R.string.bike_catalog_search_label)).performTextInput("Canyon Strive")
        compose.onNodeWithText(str(R.string.bike_catalog_no_match)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.bike_catalog_not_found)).performClick()
        compose.onNodeWithContentDescription(str(R.string.name_label)).performTextInput("Strive")
        compose.onNodeWithText(str(R.string.action_save)).performClick()
        compose.onNodeWithText(str(R.string.picker_close)).performClick()

        compose.onNodeWithText(str(R.string.app_header_title, "Strive"), substring = true).assertIsDisplayed()
    }

    @Test
    fun `Back leaves the pickers one step at a time instead of closing the app`() {
        fun back() {
            compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
        val title = str(R.string.app_header_title, str(R.string.bike_level_rr_name))
        compose.onNodeWithText(title, substring = true).performClick()
        compose.onNodeWithText(str(R.string.bike_new)).performClick()
        compose.onNodeWithText("Canyon").performClick()

        back()
        compose.onNodeWithText("Mondraker").assertExists() // the list of makers again
        back()
        compose.onNodeWithText(str(R.string.bikes_title)).assertIsDisplayed()
        back()
        compose.onNodeWithText(title, substring = true).assertIsDisplayed()
        assertEquals(false, compose.activity.isFinishing)
    }

    @Test
    fun `a fork without published click totals can be picked and says so`() {
        val heading = str(R.string.change_component_hint)
        compose.onNode(verticalList).performScrollToNode(hasText(heading, substring = true))
        compose.onAllNodesWithText(heading, substring = true).onFirst().performClick()
        compose.onNodeWithContentDescription(str(R.string.picker_search_label)).performTextReplacement("38 Factory")
        compose.onNodeWithText(str(R.string.picker_unpublished_note)).assertExists()
        compose.onNodeWithText("Fox 38 Factory GRIP X2 — ${str(R.string.picker_travel, 150)}", substring = true).performScrollTo().performClick()
        compose.waitForIdle()

        // The adjuster has no known upper end, so opening it further must stay possible.
        val hsc = "${str(R.string.prefix_gabel)} ${str(R.string.label_hsc)}"
        val open = str(R.string.rotation_ccw_description, hsc, str(R.string.rotation_caption_softer))
        compose.onNode(verticalList).performScrollToNode(hasContentDescription(open))
        repeat(2) { compose.onNodeWithContentDescription(open).performClick() }
        val expected = compose.activity.resources.getQuantityString(R.plurals.deviation_clicks_opener, 2, 2, str(R.string.reference_maker, "Fox"))
        compose.onNode(verticalList).performScrollToNode(hasText(expected, substring = true))
    }

    @Test
    fun `an air shock can be picked and shows pressure instead of a spring rate`() {
        val repo = GarageRepository.get(compose.activity)
        val bike = repo.state.value.selectedBike.id
        val heading = str(R.string.change_component_hint)
        compose.onNode(verticalList).performScrollToNode(hasText("DHX2", substring = true) and hasText(heading, substring = true))
        compose.onNode(hasText("DHX2", substring = true) and hasText(heading, substring = true)).performClick()
        compose.onNodeWithContentDescription(str(R.string.picker_search_label)).performTextReplacement("x2 factory")
        compose.onNodeWithText("Fox Float X2 Factory — ${str(R.string.picker_stroke, 210, "52.5")}", substring = true).performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("fox_floatx2_210x525_2026", repo.state.value.bikes.first { it.id == bike }.shockId)
        val hint = str(R.string.hint_s_psi_maker, "Fox", 215, 350).substringBefore("(")
        compose.onNode(verticalList).performScrollToNode(hasText(hint, substring = true))
        compose.onAllNodesWithText(str(R.string.label_s_rate)).assertCountEquals(0)
    }

    @Test
    fun `rotating the phone keeps the open form and what was typed`() {
        val heading = str(R.string.change_component_hint)
        compose.onNode(verticalList).performScrollToNode(hasText(heading, substring = true))
        compose.onAllNodesWithText(heading, substring = true).onFirst().performClick()
        val name = str(R.string.picker_custom_name_label)
        compose.onNodeWithContentDescription(name).performScrollTo().performTextReplacement("Lyrik 2025")

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithText(str(R.string.picker_title_fork)).assertExists()
        compose.onNodeWithContentDescription(name).performScrollTo()
        compose.onNodeWithText("Lyrik 2025").assertExists()
    }

    @Test
    fun `a failed save is shown until it works`() {
        val blocker = java.io.File(compose.activity.filesDir, "${GarageRepository.FILE_NAME}.tmp")
        val repo = GarageRepository.get(compose.activity)
        // The very first start still writes the garage; its temporary file would be in the blocker's place.
        kotlinx.coroutines.runBlocking { repo.awaitSaved() }
        assertTrue(blocker.mkdirs())
        repo.setWeight(80.0)
        kotlinx.coroutines.runBlocking { repo.awaitSaved() }
        compose.waitForIdle()
        compose.onNodeWithText(str(R.string.storage_save_failed)).assertIsDisplayed()

        blocker.delete()
        compose.onNodeWithText(str(R.string.storage_retry)).performClick()
        kotlinx.coroutines.runBlocking { repo.awaitSaved() }
        compose.waitForIdle()
        compose.onAllNodesWithText(str(R.string.storage_save_failed)).assertCountEquals(0)
    }

    @Test
    fun `a value can be typed after tapping the number`() {
        val label = str(R.string.value_enter, str(R.string.label_rider_weight))
        compose.onNode(hasClickLabel(label)).performClick()
        compose.onNodeWithContentDescription(str(R.string.unit_kg)).performTextReplacement("900")
        compose.onNodeWithText(str(R.string.action_save)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(str(R.string.unit_kg)).performTextReplacement("72")
        compose.onNodeWithText(str(R.string.action_save)).performClick()
        compose.waitForIdle()
        assertEquals(72.0, GarageRepository.get(compose.activity).state.value.weightKg, 0.0)
    }

    @Test
    fun `holding a button repeats, a tap is one step`() {
        val repo = GarageRepository.get(compose.activity)
        val plus = compose.onNodeWithContentDescription(str(R.string.stepper_increase, str(R.string.label_rider_weight)))
        val start = repo.state.value.weightKg
        plus.performClick()
        assertEquals(start + 1, repo.state.value.weightKg, 0.0)
        plus.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1500)
        plus.performTouchInput { up() }
        compose.waitForIdle()
        val held = repo.state.value.weightKg
        assertTrue("held: $held", held >= start + 8)
        plus.performClick()
        assertEquals("letting go added nothing, the next tap counts again", held + 1, repo.state.value.weightKg, 0.0)
    }

    @Test
    fun `a fork without a chart asks for the pressure on its sticker`() {
        val repo = GarageRepository.get(compose.activity)
        repo.selectFork(repo.state.value.selectedBike.id, "ohlins_rxf38_m3_170")
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction() and hasAnyDescendant(hasText(str(R.string.group_conditions)))).performScrollToNode(hasText(str(R.string.psi_enter)))
        compose.onNodeWithText(str(R.string.psi_enter)).performClick()
        compose.onNodeWithContentDescription(str(R.string.unit_psi)).performTextReplacement("85")
        compose.onNodeWithText(str(R.string.action_save)).performClick()
        compose.waitForIdle()
        assertEquals(85.0, repo.state.value.selectedBike.forkPsi!!, 0.0)
        compose.onAllNodesWithText(str(R.string.psi_enter)).assertCountEquals(0)
    }

    @Test
    fun `Diagnose opens from the selected preset and sets the suggested value in it`() {
        val repo = GarageRepository.get(compose.activity)
        compose.onNodeWithText(str(R.string.scenario_downhill)).performClick()
        compose.onNodeWithText(str(R.string.diagnose_open)).performScrollTo().performClick()
        compose.onNodeWithText(str(R.string.diagnose_title)).assertIsDisplayed()
        compose.onAllNodes(hasContentDescription(str(R.string.scenario_downhill))).onLast().assertIsSelected()
        // The value and the next one to try stand on the closed card.
        val forkLsc = str(R.string.prefix_gabel) + " " + str(R.string.label_lsc)
        compose.onAllNodesWithText(str(R.string.diag_summary, forkLsc, "10", "9")).onFirst().assertExists()
        compose.onNodeWithText(str(R.string.diag_symptom_1)).performScrollTo().performClick()
        compose.waitForIdle()
        val fork = str(R.string.prefix_gabel) + " " + str(R.string.label_lsc)
        compose.onNodeWithText(str(R.string.diag_apply, "$fork 9")).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(dev.suspension.app.data.Edit.Delta(-1.0), repo.state.value.selectedBike.editsFor("downhill")["f_lsc"])
    }

    @Test
    fun `the ride log starts with the preset it was opened from`() {
        val rides = dev.suspension.app.data.RideLogRepository.get(compose.activity)
        compose.onNodeWithText(str(R.string.scenario_downhill)).performClick()
        compose.onNodeWithText(str(R.string.log_open)).performScrollTo().performClick()
        compose.onNodeWithText(str(R.string.title_with_vorlage, str(R.string.log_title), str(R.string.scenario_downhill))).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.log_add)).performClick()
        // The Setup tabs stay composed below the form; the form's own chips come last.
        compose.onAllNodes(hasContentDescription(str(R.string.scenario_downhill))).onLast().assertIsSelected()
        compose.onNodeWithText(str(R.string.action_save)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("downhill", rides.state.value.single().vorlageId)

        // Another one can be chosen without leaving the log.
        compose.onNodeWithText(str(R.string.log_add)).performClick()
        compose.onAllNodes(hasContentDescription(str(R.string.scenario_bikepark))).onLast().performClick()
        compose.onNodeWithText(str(R.string.action_save)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(setOf("downhill", "bikepark"), rides.state.value.map { it.vorlageId }.toSet())
    }

    @Test
    fun `a ride is logged with its setup and brought back later`() {
        val repo = GarageRepository.get(compose.activity)
        val bikeId = repo.state.value.selectedBike.id
        repo.setEdit(bikeId, "basis", "f_lsc", dev.suspension.app.data.Edit.Delta(-2.0))
        compose.waitForIdle()
        compose.onNodeWithText(str(R.string.log_open)).performClick()
        compose.onNodeWithText(str(R.string.log_add)).performClick()
        compose.onNodeWithContentDescription(str(R.string.log_track)).performTextInput("Hausrunde")
        compose.onNodeWithContentDescription(str(R.string.log_rating_value, 4)).performClick()
        compose.onNodeWithText(str(R.string.action_save)).performScrollTo().performClick()
        compose.waitForIdle()

        repo.setEdit(bikeId, "basis", "f_lsc", null)
        compose.waitForIdle()
        compose.onNodeWithText("Hausrunde", substring = true).performClick()
        compose.onNodeWithText(str(R.string.log_restore)).performScrollTo().performClick()
        compose.onNodeWithText(str(R.string.log_restore_action)).performClick()
        compose.waitForIdle()
        assertEquals(dev.suspension.app.data.Edit.Delta(-2.0), repo.state.value.selectedBike.editsFor("basis")["f_lsc"])
        compose.onNodeWithText(str(R.string.action_undo)).performClick()
        compose.waitForIdle()
        assertTrue(repo.state.value.selectedBike.editsFor("basis").isEmpty())
    }

    @Test
    fun `another fork can be undone with its values`() {
        val repo = GarageRepository.get(compose.activity)
        val bike = repo.state.value.selectedBike
        repo.setEdit(bike.id, "basis", "f_lsc", dev.suspension.app.data.Edit.Delta(-2.0))
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction() and hasAnyDescendant(hasText(str(R.string.group_conditions)))).performScrollToNode(hasText("Fox 38", substring = true))
        compose.onNodeWithText("Fox 38", substring = true).performClick()
        compose.onNodeWithText("Fox 36 Factory GRIP X2 — ${str(R.string.picker_travel, 130)}", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("fox36_gripx2_130_2025", repo.state.value.selectedBike.forkId)
        compose.onNodeWithText(str(R.string.action_undo)).performClick()
        compose.waitForIdle()
        assertEquals(bike.forkId, repo.state.value.selectedBike.forkId)
        assertEquals(dev.suspension.app.data.Edit.Delta(-2.0), repo.state.value.selectedBike.editsFor("basis")["f_lsc"])
    }

    private fun hasClickLabel(label: String) = androidx.compose.ui.test.SemanticsMatcher("click label '$label'") {
        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == label
    }

    @Test
    fun `every tab renders`() {
        compose.onNodeWithText(str(R.string.diagnose_open)).performScrollTo().performClick()
        compose.onNodeWithText(str(R.string.diag_symptom_1)).assertIsDisplayed()
        // A tab leaves Diagnose instead of opening behind it.

        compose.onNodeWithText(str(R.string.tab_basics)).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(str(R.string.app_version, BuildConfig.VERSION_NAME)))
        compose.onNodeWithText(str(R.string.app_version, BuildConfig.VERSION_NAME)).assertIsDisplayed()

        compose.onNodeWithText(str(R.string.tab_setup)).performClick()
        compose.onNodeWithText(str(R.string.scenario_basis)).assertIsDisplayed()
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun noNetwork() {
            UpdatePolicy.autoCheckEnabled = false
        }
    }
}

/** English by default; the language choice on Basics switches the whole UI and is remembered. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LanguageTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun german(id: Int): String {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.GERMAN) }
        return context.createConfigurationContext(config).getString(id)
    }

    private fun english(id: Int): String {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        return context.createConfigurationContext(config).getString(id)
    }

    @Test
    fun `stored German choice starts in German`() {
        UpdatePolicy.autoCheckEnabled = false
        LanguageStore.set(context, AppLanguage.GERMAN)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText(german(R.string.group_conditions)).assertIsDisplayed()
        }
    }

    @Test
    fun `choosing Deutsch on Basics switches the UI to German`() {
        UpdatePolicy.autoCheckEnabled = false
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText(english(R.string.group_conditions)).assertIsDisplayed()

            compose.onNodeWithText(english(R.string.tab_basics)).performClick()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(english(R.string.language_german)))
            compose.onNodeWithText(english(R.string.language_german)).performClick()
            compose.waitForIdle()

            assertEquals(AppLanguage.GERMAN, LanguageStore.get(context))
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(german(R.string.basics_language_title)))
            compose.onNodeWithText(german(R.string.basics_language_title)).assertIsDisplayed()
        }
    }
}

/** After repeated crashes the app opens in safe mode, and "start anyway" returns to the normal UI. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SafeModeTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun `crash loop opens safe mode, start anyway recovers`() {
        UpdatePolicy.autoCheckEnabled = false
        val context = ApplicationProvider.getApplicationContext<Context>()
        CrashGuard.from(context).apply {
            recordCrash()
            recordCrash()
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText(context.getString(R.string.safe_mode_title)).assertIsDisplayed()
            compose.onNodeWithText(context.getString(R.string.safe_mode_continue)).performClick()
            compose.onNodeWithText(context.getString(R.string.tab_basics)).assertIsDisplayed()
        }
    }
}
