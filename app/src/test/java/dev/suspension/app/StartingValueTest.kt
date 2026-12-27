package dev.suspension.app

import dev.suspension.app.data.BikeParts
import dev.suspension.app.data.BikeProfiles
import dev.suspension.app.data.CUSTOM_ID
import dev.suspension.app.data.ComponentCatalog
import dev.suspension.app.data.Deviation
import dev.suspension.app.data.Edit
import dev.suspension.app.data.GarageDoc
import dev.suspension.app.data.GarageJson
import dev.suspension.app.data.PresetDefaults
import dev.suspension.app.data.RowSpec
import dev.suspension.app.data.RowValues
import dev.suspension.app.data.ScenarioData
import dev.suspension.app.data.TextSpec
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** A maker's name stands only on the maker's own figure; a pressure nobody knows is not invented. */
class StartingValueTest {
    private val fox38 = ComponentCatalog.forkById("fox38_gripx2")!!
    private val ohlins = "ohlins_rxf38_m3_170"
    private val profile = BikeProfiles.levelRr

    private fun forkRow(id: String, kg: Double = 98.0, temp: Int = 20, edits: Map<String, Edit> = emptyMap()) =
        ScenarioData.buildForkGroup(fox38, kg, temp, edits).rows.first { it.id == id } as RowSpec.Stepper

    @Test
    fun `weights outside the printed table carry no maker's name`() {
        for (kg in listOf(53.0, 114.0, 150.0)) {
            assertNull(forkRow("f_psi", kg).referenceMaker, "$kg kg")
            assertNull(forkRow("f_lsr", kg).referenceMaker, "$kg kg")
        }
        for (kg in listOf(54.0, 113.0)) assertEquals("Fox", forkRow("f_psi", kg).referenceMaker, "$kg kg is printed")
    }

    @Test
    fun `an own pressure outside the table takes the maker's name off the rebound`() {
        assertEquals("Fox", forkRow("f_lsr", edits = mapOf("f_psi" to Edit.Delta(5.0))).referenceMaker)
        assertNull(forkRow("f_lsr", edits = mapOf("f_psi" to Edit.Delta(-70.0))).referenceMaker)
    }

    @Test
    fun `a spring outside the table takes the maker's name off the shock damping`() {
        fun row(edit: Edit?) = ScenarioData.buildShockGroup(
            ComponentCatalog.shockById(profile.stockShockId)!!, 98.0, 20, profile, edits = listOfNotNull(edit?.let { "s_rate" to it }).toMap(),
        ).rows.first { it.id == "s_lsc" } as RowSpec.Stepper
        assertEquals("Fox", row(null).referenceMaker)
        assertNull(row(Edit.Delta(400.0)).referenceMaker)
    }

    @Test
    fun `a start moved by the temperature is no longer called the maker's recommendation`() {
        val cold = forkRow("f_lsc", temp = 5)
        val warm = forkRow("f_lsc")
        assertEquals(5, cold.adjustedForC)
        assertEquals(warm.start, cold.baseValue)
        val deviation = Deviation.of(cold, cold.start - 1) as Deviation.Clicks
        assertNull(deviation.referenceMaker)
        assertEquals(5, deviation.adjustedForC)
        assertNull(warm.adjustedForC)
        assertEquals("Fox", (Deviation.of(warm, warm.start - 1) as Deviation.Clicks).referenceMaker)
    }

    // --- Pressure from the sticker -------------------------------------------------------------

    private fun ohlinsDoc() = GarageJson.newDocument("b-1", profile).also { GarageDoc.selectFork(it, "b-1", ohlins) }

    private fun psi(doc: JSONObject, vorlage: String = "basis"): Double? {
        val bike = GarageJson.parse(doc).bikes.first()
        val row = ScenarioData.buildForkGroup(BikeParts.fork(bike, profile), 98.0, 20).rows.first { it.id == "f_psi" } as RowSpec.Stepper
        return if (row.startKnown) RowValues.stepper(row, bike.editsFor(vorlage)["f_psi"]) else null
    }

    @Test
    fun `without a chart the pressure is unknown until the rider enters it, then it starts every Vorlage`() {
        val doc = ohlinsDoc()
        assertNull(psi(doc))
        PresetDefaults.reset(doc, "b-1")
        assertNull(psi(doc, "bikepark"), "reset invents nothing either")

        GarageDoc.setForkPsi(doc, "b-1", 85.0)
        assertEquals(85.0, psi(doc))
        assertEquals(85.0, psi(doc, "bikepark"))
        PresetDefaults.reset(doc, "b-1")
        assertTrue(psi(doc, "bikepark")!! > 85.0, "now the riding profile applies around it")
    }

    @Test
    fun `pressures set against the former 100 psi keep their numbers`() {
        val doc = ohlinsDoc()
        GarageDoc.setEdit(doc, "b-1", "basis", "f_psi", Edit.Delta(-18.0))
        assertEquals(82.0, psi(doc))
        assertEquals(100.0, psi(doc, "bikepark"))

        GarageDoc.setForkPsi(doc, "b-1", 85.0)
        assertEquals(82.0, psi(doc), "the rider's number stays")
        assertEquals(85.0, psi(doc, "bikepark"), "untouched Vorlagen start on the sticker's figure")

        GarageDoc.setForkPsi(doc, "b-1", 90.0)
        assertEquals(87.0, psi(doc), "from now on edits follow the starting value")
    }

    @Test
    fun `stepping back to the former default doesn't make the number vanish`() {
        val doc = ohlinsDoc()
        GarageDoc.setEdit(doc, "b-1", "basis", "f_psi", Edit.Delta(1.0))
        GarageDoc.setEdit(doc, "b-1", "basis", "f_psi", null)
        assertEquals(100.0, psi(doc))
    }

    @Test
    fun `another fork forgets the sticker pressure`() {
        val doc = ohlinsDoc()
        GarageDoc.setForkPsi(doc, "b-1", 85.0)
        GarageDoc.selectFork(doc, "b-1", "ohlins_rxf38_m2_170")
        assertNull(psi(doc))
    }

    @Test
    fun `an own fork keeps its entered pressure, a prefilled one has none`() {
        val doc = ohlinsDoc()
        val own = ComponentCatalog.forkById(ohlins)!!.copy(id = CUSTOM_ID, displayName = "Lyrik", baselinePsi = 72.0)
        GarageDoc.selectFork(doc, "b-1", CUSTOM_ID, own)
        assertEquals(72.0, psi(doc))
        GarageDoc.selectFork(doc, "b-1", CUSTOM_ID, own.copy(baselinePsi = 75.0))
        assertEquals(75.0, psi(doc))

        GarageDoc.selectFork(doc, "b-1", ohlins)
        GarageDoc.selectFork(doc, "b-1", CUSTOM_ID, own.copy(baselinePsi = 100.0, needsCheck = true))
        assertNull(psi(doc))
        assertFalse(GarageDoc.bikeJson(doc, "b-1").has("forkPsi"))
    }

    @Test
    fun `a printed pressure range is only a hint, never a value`() {
        val fork = ComponentCatalog.forkById(ohlins)!!
        fun row(kg: Double) = ScenarioData.buildForkGroup(fork, kg, 20).rows.first { it.id == "f_psi" } as RowSpec.Stepper
        assertFalse(row(98.0).startKnown)
        assertNull(row(98.0).referenceMaker)
        assertEquals(TextSpec.Format(R.string.hint_f_psi_range_unknown, listOf("Öhlins", 90, 100, 110, 120, 200, 210)), row(98.0).hint)
        assertEquals(TextSpec.Res(R.string.hint_f_psi_unknown), row(45.0).hint)
        assertEquals(80..90, fork.pressureRanges!!.rowFor(80.0)!!.kg)
    }

    private fun rowOf(forkId: String, id: String, kg: Double = 80.0, temp: Int = 20) =
        ScenarioData.buildForkGroup(ComponentCatalog.forkById(forkId)!!, kg, temp).rows.first { it.id == id } as RowSpec.Stepper

    @Test
    fun `without a published click total the start is Fox's and only closed is a stop`() {
        val lsc = rowOf("fox38_gripx2_170", "f_lsc")
        assertNull(lsc.max)
        assertEquals(10.0, lsc.start)
        assertEquals("Fox", lsc.referenceMaker)
        val hsc = rowOf("fox38_gripx2_170", "f_hsc")
        assertNull(hsc.max)
        assertEquals(5.0, hsc.start)
        val hsr = rowOf("fox36_grip2_160", "f_hsr", kg = 112.0, temp = 30)
        assertTrue(hsr.defaults.all { it >= 0.0 }, "clicks never go below closed: ${hsr.defaults}")
        assertEquals(16.0, rowOf("fox36_grip2_160", "f_lsc").max)
    }

    @Test
    fun `the 2027 fox 38 starts on its own lower table and names no maximum`() {
        assertEquals(93.0, rowOf("fox38_gripx2_170", "f_psi").start)
        val psi = rowOf("fox38_gripx2_170_2027", "f_psi")
        assertEquals(75.0, psi.start)
        assertNull(psi.max)
        assertEquals(TextSpec.Format(R.string.hint_f_psi_chart_no_max, listOf("Fox", 77, 82, 75)), psi.hint)
    }

    @Test
    fun `the fox 40 shows Fox's range and never a pressure of its own`() {
        val psi = rowOf("fox40_gripx2_203", "f_psi")
        assertFalse(psi.startKnown)
        assertNull(psi.referenceMaker)
        assertEquals(TextSpec.Format(R.string.hint_f_psi_one_range_unknown, listOf("Fox", 68, 82, 64, 76)), psi.hint)
        assertEquals(7.0, rowOf("fox40_gripx2_203", "f_lsr").start)
    }

    @Test
    fun `the 2026 dhx2 factory starts all four clicks on Fox's row for the spring`() {
        val shock = ComponentCatalog.shockById("fox_dhx2_factory_2026")!!
        val rows = ScenarioData.buildShockGroup(shock, 98.0, 20, profile).rows.filterIsInstance<RowSpec.Stepper>().associateBy { it.id }
        assertEquals(listOf(7.0, 3.0, 10.0, 5.0), listOf("s_lsr", "s_hsr", "s_lsc", "s_hsc").map { rows.getValue(it).start })
        assertTrue(listOf("s_lsr", "s_hsr", "s_lsc", "s_hsc").all { rows.getValue(it).referenceMaker == "Fox" && rows.getValue(it).max == null })
    }
}
