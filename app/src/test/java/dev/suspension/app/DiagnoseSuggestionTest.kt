package dev.suspension.app

import dev.suspension.app.data.BikeProfiles
import dev.suspension.app.data.BikeState
import dev.suspension.app.data.CUSTOM_ID
import dev.suspension.app.data.ComponentCatalog
import dev.suspension.app.data.DiagnoseData
import dev.suspension.app.data.Edit
import dev.suspension.app.data.GarageDoc
import dev.suspension.app.data.GarageJson
import dev.suspension.app.data.PresetDefaults
import dev.suspension.app.data.ReboundMode
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Diagnose only advises what this bike can do, and names the value the rider is at. */
class DiagnoseSuggestionTest {
    private fun state(change: (JSONObject) -> Unit = {}) =
        BikeState.of(GarageJson.parse(GarageJson.newDocument("b-1", BikeProfiles.levelRr).also(change)))

    private fun entry(state: BikeState, symptom: Int) = DiagnoseData.forBike(state.traits, state.rows).firstOrNull { it.symptomResId == symptom }
    private fun suggestions(state: BikeState, symptom: Int) = DiagnoseData.suggestions(entry(state, symptom)!!, state.groups, state.edits)

    /** Fork and shock with one rebound dial and no high-speed compression. */
    private fun simple() = state { doc ->
        val fork = ComponentCatalog.forks.first()
        GarageDoc.selectFork(doc, "b-1", CUSTOM_ID, fork.copy(id = CUSTOM_ID, displayName = "Fork", pressureChart = null, hscMax = null, reboundMode = ReboundMode.SINGLE, hsrMax = null))
        val shock = ComponentCatalog.shocks.first()
        GarageDoc.selectShock(doc, "b-1", CUSTOM_ID, shock.copy(id = CUSTOM_ID, displayName = "Shock", hscMax = null, reboundMode = ReboundMode.SINGLE, hsrMax = null))
    }

    @Test
    fun `the suggestion starts from the rider's own value in the selected Vorlage`() {
        val s = state { GarageDoc.setEdit(it, "b-1", "basis", "f_lsc", Edit.Delta(-3.0)) }
        val lsc = suggestions(s, R.string.diag_symptom_1).single()
        assertEquals("f_lsc", lsc.row.id)
        assertEquals(lsc.row.start - 3, lsc.current)
        assertEquals(lsc.current - 1, lsc.proposed, "clockwise: number goes down")
    }

    @Test
    fun `values and advice follow the selected riding profile`() {
        val s = state {
            PresetDefaults.reset(it, "b-1")
            GarageDoc.selectVorlage(it, "downhill")
        }
        val downhill = DiagnoseData.suggestions(entry(s, R.string.diag_symptom_1)!!, s.groups, s.edits, s.profileEdits).single()
        val basis = suggestions(state(), R.string.diag_symptom_1).single()
        assertNotEquals(basis.current, downhill.current)
        assertEquals(downhill.current - 1, downhill.proposed)
        assertEquals(downhill.current, downhill.profileValue)

        // Untouched Vorlage: it still stands on the plain start, the profile's value is named next to it.
        val untouched = state { GarageDoc.selectVorlage(it, "downhill") }
        val lsc = DiagnoseData.suggestions(entry(untouched, R.string.diag_symptom_1)!!, untouched.groups, untouched.edits, untouched.profileEdits).single()
        assertEquals(basis.current, lsc.current)
        assertEquals(downhill.current, lsc.profileValue)
    }

    @Test
    fun `own Vorlagen have no riding profile to compare with`() {
        val s = state {
            GarageDoc.addVorlage(it, "v-1", "Nasse Wurzeln", "basis")
            GarageDoc.selectVorlage(it, "v-1")
        }
        assertNull(s.profileEdits)
        assertNull(DiagnoseData.suggestions(entry(s, R.string.diag_symptom_1)!!, s.groups, s.edits, s.profileEdits).single().profileValue)
    }

    @Test
    fun `advice without a dial shows the values to check`() {
        val s = state()
        fun shown(symptom: Int) = DiagnoseData.readings(entry(s, symptom)!!, s.groups).map { it.row.id }
        assertEquals(listOf("f_sag", "f_psi"), shown(R.string.diag_symptom_11))
        assertEquals(1.0, suggestions(s, R.string.diag_symptom_11).single().let { it.proposed!! - it.current })
        assertEquals(listOf("s_rate", "s_pre", "s_sag"), shown(R.string.diag_symptom_12))
        assertEquals(listOf("chip"), shown(R.string.diag_symptom_14))
        assertTrue("f_lsc" in shown(R.string.diag_symptom_18))
    }

    @Test
    fun `at the end of the dial nothing is proposed`() {
        val s = state { GarageDoc.setEdit(it, "b-1", "basis", "f_lsc", Edit.Delta(-40.0)) }
        assertNull(suggestions(s, R.string.diag_symptom_1).single().proposed)
    }

    @Test
    fun `tyre advice moves both tyres by 0,1 bar`() {
        val tires = suggestions(state(), R.string.diag_symptom_16)
        assertEquals(listOf("t_f", "t_r"), tires.map { it.row.id })
        tires.forEach { assertEquals(it.current - 0.1, it.proposed!!, 1e-9) }
    }

    @Test
    fun `advice about dials the bike lacks is left out or reworded`() {
        val s = simple()
        for (hsc in listOf(R.string.diag_symptom_4, R.string.diag_symptom_5, R.string.diag_symptom_6)) assertNull(entry(s, hsc))
        assertEquals(R.string.diag_action_8_single, entry(s, R.string.diag_symptom_8)!!.actionResId)
        assertEquals(listOf("s_reb"), suggestions(s, R.string.diag_symptom_8).map { it.row.id })
        assertEquals(listOf("f_reb", "s_reb"), suggestions(s, R.string.diag_symptom_10).map { it.row.id })
        assertEquals(R.string.diag_action_18_lsc, entry(s, R.string.diag_symptom_18)!!.actionResId)
    }

    /** The owner's DHX2: one rebound knob next to a fork with LSR and HSR. */
    @Test
    fun `a shock with one rebound dial is never told about LSR or HSR`() {
        val s = state()
        val rebound = s.rows.first { it.id == "s_lsr" }
        assertEquals(R.string.label_rebound, rebound.labelResId)
        assertEquals(R.string.diag_action_8_single, entry(s, R.string.diag_symptom_8)!!.actionResId)
        assertEquals(R.string.diag_action_9_shock_single, entry(s, R.string.diag_symptom_9)!!.actionResId)
        assertEquals(R.string.diag_action_10_shock_single, entry(s, R.string.diag_symptom_10)!!.actionResId)
        assertEquals(listOf("f_hsr", "s_lsr"), suggestions(s, R.string.diag_symptom_9).map { it.row.id }, "its only dial covers landings too")
        assertEquals(listOf("f_lsr", "f_hsr", "s_lsr"), suggestions(s, R.string.diag_symptom_10).map { it.row.id })
    }

    @Test
    fun `LSR and HSR are named only where both exist`() {
        val factory = state { GarageDoc.selectShock(it, "b-1", "fox_dhx2_coil") }
        assertEquals(R.string.label_lsr, factory.rows.first { it.id == "s_lsr" }.labelResId)
        assertEquals(R.string.diag_action_8, entry(factory, R.string.diag_symptom_8)!!.actionResId)
        assertEquals(R.string.diag_action_9, entry(factory, R.string.diag_symptom_9)!!.actionResId)
        val singleFork = state { doc ->
            GarageDoc.selectShock(doc, "b-1", "fox_dhx2_coil")
            GarageDoc.selectFork(doc, "b-1", CUSTOM_ID, ComponentCatalog.forks.first().copy(id = CUSTOM_ID, displayName = "Fork", pressureChart = null, reboundMode = ReboundMode.SINGLE, hsrMax = null))
        }
        assertEquals(R.string.diag_action_9_fork_single, entry(singleFork, R.string.diag_symptom_9)!!.actionResId)
        assertEquals(R.string.diag_action_10_fork_single, entry(singleFork, R.string.diag_symptom_10)!!.actionResId)
    }

    @Test
    fun `every target is a row that exists on some bike`() {
        val catalog = ComponentCatalog.shocks.flatMap { shock -> state { GarageDoc.selectShock(it, "b-1", shock.id) }.rows }
        val known = (catalog + simple().rows).map { it.id }.toSet() + "s_psi"
        for (entry in DiagnoseData.entries) assertTrue(known.containsAll(entry.targets + entry.shows), "${entry.targets + entry.shows}")
        assertFalse(DiagnoseData.entries.all { it.targets.isEmpty() })
    }
}
