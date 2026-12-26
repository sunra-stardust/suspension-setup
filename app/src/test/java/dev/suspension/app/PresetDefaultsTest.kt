package dev.suspension.app

import dev.suspension.app.data.BikeParts
import dev.suspension.app.data.BikeProfiles
import dev.suspension.app.data.Edit
import dev.suspension.app.data.GarageDoc
import dev.suspension.app.data.GarageJson
import dev.suspension.app.data.PresetDefaults
import dev.suspension.app.data.RowSpec
import dev.suspension.app.data.RowValues
import dev.suspension.app.data.ScenarioData
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Reset: Basis = manufacturer values, the other built-in Vorlagen = their riding profile around them. */
class PresetDefaultsTest {

    private fun freshDoc(): JSONObject = GarageJson.newDocument("b-1", BikeProfiles.levelRr)

    /** What the Setup screen shows, built with the Vorlage's edits like the screen does. */
    private fun shown(doc: JSONObject, vorlageId: String): Map<String, Any> {
        val garage = GarageJson.parse(doc)
        val bike = garage.selectedBike
        val profile = BikeParts.profile(bike)
        val edits = bike.editsFor(vorlageId)
        return listOfNotNull(
            ScenarioData.buildForkGroup(BikeParts.fork(bike, profile), garage.weightKg, garage.tempC, edits),
            ScenarioData.buildShockGroup(BikeParts.shock(bike, profile), garage.weightKg, garage.tempC, profile, edits = edits),
            ScenarioData.buildTiresGroup(profile, garage.tempC),
            ScenarioData.buildFrameGroup(profile),
        ).flatMap { it.rows }.associate { row ->
            row.id to when (row) {
                is RowSpec.Stepper -> RowValues.stepper(row, edits[row.id])
                is RowSpec.Toggle -> RowValues.toggle(row, edits[row.id])
            }
        }
    }

    private fun assertShown(doc: JSONObject, vorlageId: String, vararg expected: Pair<String, Any>) {
        val actual = shown(doc, vorlageId)
        assertEquals(expected.toMap(), actual.filterKeys { it in expected.toMap() }, vorlageId)
    }

    @Test
    fun `reset gives Basis the starting values and every other Vorlage its profile`() {
        val doc = freshDoc()
        GarageDoc.setEdit(doc, "b-1", "basis", "f_psi", Edit.Delta(20.0))
        GarageDoc.setEdit(doc, "b-1", "downhill", "s_pre", Edit.Delta(-5.0))
        PresetDefaults.reset(doc, "b-1")

        assertTrue(GarageJson.parse(doc).selectedBike.editsFor("basis").isEmpty(), "Basis = manufacturer values")
        assertShown(doc, "basis", "f_psi" to 110.0, "f_sag" to 32.0, "f_lsc" to 10.0, "f_hsc" to 5.0, "f_lsr" to 3.0, "f_hsr" to 2.0,
            "s_rate" to 500.0, "s_pre" to 8.0, "s_sag" to 19.5, "s_lsc" to 10.0, "s_hsc" to 5.0, "s_lsr" to 7.0, "s_cs" to "Offen",
            "t_f" to 1.6, "t_r" to 1.8, "chip" to "High")
        assertShown(doc, "downhill", "f_psi" to 114.0, "f_sag" to 30.0, "f_lsc" to 8.0, "f_hsc" to 6.0, "f_lsr" to 3.0, "f_hsr" to 1.0,
            "s_rate" to 500.0, "s_pre" to 10.0, "s_sag" to 18.0, "s_lsc" to 8.0, "s_hsc" to 5.0, "s_lsr" to 7.0, "s_cs" to "Offen",
            "t_f" to 1.6, "t_r" to 1.85, "chip" to "Low")
        // Rebound comes from Fox's row for 122 psi, without a second offset on top (would end fully closed).
        assertShown(doc, "bikepark", "f_psi" to 122.0, "f_sag" to 27.0, "f_lsc" to 8.0, "f_hsc" to 4.0, "f_lsr" to 1.0, "f_hsr" to 0.0,
            "s_rate" to 500.0, "s_pre" to 10.0, "s_sag" to 17.0, "s_lsc" to 8.0, "s_hsc" to 4.0, "s_lsr" to 6.0, "s_cs" to "Offen",
            "t_f" to 1.75, "t_r" to 2.0, "chip" to "Low")
        assertShown(doc, "tour", "f_psi" to 105.0, "f_sag" to 34.0, "f_lsc" to 12.0, "f_hsc" to 6.0, "f_lsr" to 4.0, "f_hsr" to 3.0,
            "s_rate" to 500.0, "s_pre" to 6.0, "s_sag" to 21.0, "s_lsc" to 12.0, "s_hsc" to 6.0, "s_lsr" to 8.0, "s_cs" to "Offen",
            "t_f" to 1.5, "t_r" to 1.7, "chip" to "High")
        assertShown(doc, "uphill", "f_psi" to 110.0, "f_lsr" to 3.0, "f_hsr" to 2.0, "s_pre" to 8.0, "s_sag" to 18.0, "s_lsc" to 6.0,
            "s_hsc" to 5.0, "s_lsr" to 7.0, "s_cs" to "Firm", "chip" to "High")
    }

    @Test
    fun `the profile offsets do not depend on the riding temperature`() {
        val warm = freshDoc().also { PresetDefaults.reset(it, "b-1") }
        val cold = freshDoc().also { GarageDoc.setTemp(it, -10); PresetDefaults.reset(it, "b-1") }
        assertEquals(GarageJson.parse(warm).selectedBike.edits, GarageJson.parse(cold).selectedBike.edits)
    }

    @Test
    fun `the rider's own Vorlagen stay but lose their edits, other bikes are untouched`() {
        val doc = freshDoc()
        GarageDoc.copyBike(doc, "b-1", "b-2", "Zweitrad")
        GarageDoc.addVorlage(doc, "v-1", "Nasse Wurzeln", "basis")
        GarageDoc.setEdit(doc, "b-1", "v-1", "t_f", Edit.Delta(-0.1))
        GarageDoc.setEdit(doc, "b-2", "tour", "t_f", Edit.Delta(0.3))
        PresetDefaults.reset(doc, "b-1")

        val garage = GarageJson.parse(doc)
        assertTrue(garage.vorlagen.any { it.id == "v-1" })
        assertTrue(garage.bikes.first { it.id == "b-1" }.editsFor("v-1").isEmpty())
        assertEquals(mapOf("tour" to mapOf("t_f" to Edit.Delta(0.3))), garage.bikes.first { it.id == "b-2" }.edits)
    }
}
