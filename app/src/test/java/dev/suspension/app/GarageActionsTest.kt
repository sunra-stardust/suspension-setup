package dev.suspension.app

import dev.suspension.app.data.BikeModel
import dev.suspension.app.data.BikeParts
import dev.suspension.app.data.BikeProfiles
import dev.suspension.app.data.CUSTOM_ID
import dev.suspension.app.data.ComponentCatalog
import dev.suspension.app.data.Edit
import dev.suspension.app.data.GarageDoc
import dev.suspension.app.data.GarageJson
import dev.suspension.app.data.RowSpec
import dev.suspension.app.data.ScenarioData
import dev.suspension.app.data.StockPart
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** Phase 3.3: creating, copying, renaming and deleting bikes and Vorlagen. */
class GarageActionsTest {

    private fun doc() = GarageJson.newDocument("b-1", BikeProfiles.levelRr).also {
        GarageDoc.setEdit(it, "b-1", "bikepark", "f_psi", Edit.Delta(12.0))
        GarageDoc.setEdit(it, "b-1", "basis", "s_rate", Edit.Delta(50.0))
    }

    @Test
    fun `copying a bike copies parts and every Vorlage value and selects the copy`() {
        val d = doc()
        GarageDoc.copyBike(d, "b-1", "b-2", "Level RR (Kopie)")
        val garage = GarageJson.parse(d)
        assertEquals("b-2", garage.selectedBike.id)
        assertEquals("Level RR (Kopie)", garage.selectedBike.name)
        assertEquals(BikeProfiles.levelRr.id, garage.selectedBike.profileId)
        assertEquals(Edit.Delta(12.0), garage.selectedBike.editsFor("bikepark")["f_psi"])

        GarageDoc.setEdit(d, "b-2", "bikepark", "f_psi", Edit.Delta(2.0))
        assertEquals(Edit.Delta(12.0), GarageJson.parse(d).bikes.first { it.id == "b-1" }.editsFor("bikepark")["f_psi"], "copies are independent")
    }

    @Test
    fun `a new bike gets the generic frame, the template's parts and installed spring, no edits`() {
        val d = doc()
        val template = GarageJson.parse(d).selectedBike
        val spring = BikeParts.installedSpringLbs(template, 98.0, 20)
        assertEquals(550.0, spring, "stock 500 lbs + the rider's +50 in Basis")

        GarageDoc.addBike(d, "b-2", "Enduro", template, spring)
        val bike = GarageJson.parse(d).selectedBike
        assertEquals("Enduro", bike.name)
        assertEquals(BikeProfiles.GENERIC_ID, bike.profileId)
        assertEquals(template.forkId, bike.forkId)
        assertTrue(bike.edits.isEmpty())

        val profile = BikeParts.profile(bike)
        assertNull(profile.flipChip, "no frame options we couldn't verify")
        assertNull(profile.dropper)
        assertNull(profile.springRule)
        val rate = ScenarioData.buildShockGroup(BikeParts.shock(bike, profile), 98.0, 20, profile).rows
            .filterIsInstance<RowSpec.Stepper>().first { it.id == "s_rate" }
        assertEquals(550.0, rate.start, "starts on the template's spring")
        assertNull(ScenarioData.buildFrameGroup(profile), "no frame group")
    }

    @Test
    fun `bikes can be renamed and deleted, but not the last one`() {
        val d = doc()
        GarageDoc.copyBike(d, "b-1", "b-2", "Zweitrad")
        GarageDoc.renameBike(d, "b-1", "Mondraker")
        assertEquals("Mondraker", GarageJson.parse(d).bikes.first { it.id == "b-1" }.name)

        GarageDoc.deleteBike(d, "b-2")
        val garage = GarageJson.parse(d)
        assertEquals(listOf("b-1"), garage.bikes.map { it.id })
        assertEquals("b-1", garage.selectedBike.id, "selection moves off the deleted bike")
        assertThrows<IllegalArgumentException> { GarageDoc.deleteBike(d, "b-1") }
    }

    @Test
    fun `a new Vorlage copies the source values on every bike and is selected`() {
        val d = doc()
        GarageDoc.copyBike(d, "b-1", "b-2", "Zweitrad")
        GarageDoc.setEdit(d, "b-2", "bikepark", "f_psi", Edit.Delta(8.0))
        GarageDoc.addVorlage(d, "v-1", "Nasse Wurzeln", copyFromId = "bikepark")

        val garage = GarageJson.parse(d)
        assertEquals("v-1", garage.selectedVorlage.id)
        assertEquals("Nasse Wurzeln", garage.selectedVorlage.name)
        assertNull(garage.selectedVorlage.builtIn)
        assertEquals(Edit.Delta(12.0), garage.bikes.first { it.id == "b-1" }.editsFor("v-1")["f_psi"])
        assertEquals(Edit.Delta(8.0), garage.bikes.first { it.id == "b-2" }.editsFor("v-1")["f_psi"])
    }

    @Test
    fun `own Vorlagen can be renamed and deleted, built-ins not`() {
        val d = doc()
        GarageDoc.addVorlage(d, "v-1", "Nasse Wurzeln", copyFromId = "bikepark")
        GarageDoc.renameVorlage(d, "v-1", "Nass")
        assertEquals("Nass", GarageJson.parse(d).vorlagen.first { it.id == "v-1" }.name)

        GarageDoc.deleteVorlage(d, "v-1")
        val garage = GarageJson.parse(d)
        assertFalse(garage.vorlagen.any { it.id == "v-1" })
        assertTrue(garage.selectedBike.editsFor("v-1").isEmpty(), "values removed on every bike")
        assertEquals("basis", garage.selectedVorlage.id)

        assertThrows<IllegalArgumentException> { GarageDoc.renameVorlage(d, "bikepark", "x") }
        assertThrows<IllegalArgumentException> { GarageDoc.deleteVorlage(d, "basis") }
    }

    // --- Phase 5.1: bikes from the catalog -----------------------------------------------------

    @Test
    fun `a catalog bike starts on its stock parts and the maker's spring for the size`() {
        val d = doc()
        val model = ComponentCatalog.bikeById("mondraker_level_rr_2026")!!
        GarageDoc.addCatalogBike(d, "b-2", model, "L")
        val bike = GarageJson.parse(d).selectedBike
        assertEquals("b-2", bike.id)
        assertEquals("Mondraker Level RR 2026", bike.name)
        assertEquals(model.id, bike.catalogBikeId)
        assertEquals("L", bike.size)
        assertEquals(BikeProfiles.levelRr.id, bike.profileId)
        assertEquals("fox38_gripx2", bike.forkId)
        assertEquals("fox_dhx2_hsc_lsr", bike.shockId)
        assertEquals(500.0, bike.springLbs)
        assertNull(bike.customFork)
        assertTrue(bike.edits.isEmpty())
    }

    @Test
    fun `without a published rate for the size the profile's stock spring applies`() {
        val d = doc()
        GarageDoc.addCatalogBike(d, "b-2", ComponentCatalog.bikeById("mondraker_level_rr_2026")!!, "S")
        val bike = GarageJson.parse(d).selectedBike
        assertEquals("S", bike.size)
        assertNull(bike.springLbs)
        assertEquals(BikeProfiles.levelRr.stockSpringLbs, BikeParts.profile(bike).stockSpringLbs)
    }

    @Test
    fun `stock parts we don't have become prefilled own parts marked for checking`() {
        val d = doc()
        val model = BikeModel(
            id = "test_bike", maker = "Test", model = "Enduro", trim = "Pro", modelYears = listOf(2026), profileId = null,
            stockFork = StockPart(catalogId = null, name = "SR Suntour Durolux", travelMm = 170),
            stockShock = StockPart(catalogId = null, name = "SR Suntour TriAir", eyeToEyeMm = 230, strokeMm = 60.0),
            springLbsBySize = emptyMap(),
        )
        GarageDoc.addCatalogBike(d, "b-2", model, null)
        val bike = GarageJson.parse(d).selectedBike
        assertEquals(BikeProfiles.GENERIC_ID, bike.profileId)
        assertEquals(CUSTOM_ID, bike.forkId)
        assertEquals(CUSTOM_ID, bike.shockId)
        val fork = bike.customFork!!
        assertEquals("SR Suntour Durolux", fork.displayName)
        assertEquals(170, fork.travelMm)
        assertTrue(fork.needsCheck)
        val shock = bike.customShock!!
        assertEquals(230, shock.eyeToEyeMm)
        assertEquals(60.0, shock.strokeMm)
        assertTrue(shock.needsCheck)
        assertNull(bike.size)
        assertEquals("Test Enduro Pro 2026", bike.name)
    }

    @Test
    fun `saving the own part in the picker clears the check mark`() {
        val d = doc()
        val model = BikeModel(
            id = "test_bike", maker = "Test", model = "Enduro", trim = "", modelYears = emptyList(), profileId = null,
            stockFork = StockPart(catalogId = null, name = "Unknown fork", travelMm = 160),
            stockShock = StockPart(catalogId = "fox_dhx2_coil", name = "Fox DHX2 Factory"),
            springLbsBySize = emptyMap(),
        )
        GarageDoc.addCatalogBike(d, "b-2", model, null)
        val prefilled = GarageJson.parse(d).selectedBike.customFork!!
        assertTrue(prefilled.needsCheck)
        assertEquals("fox_dhx2_coil", GarageJson.parse(d).selectedBike.shockId)

        GarageDoc.selectFork(d, "b-2", CUSTOM_ID, prefilled.copy(lscMax = 20, needsCheck = false))
        val saved = GarageJson.parse(d).selectedBike.customFork!!
        assertFalse(saved.needsCheck)
        assertEquals(20, saved.lscMax)
    }

    // --- Choosing parts ------------------------------------------------------------------------

    private fun editsAfter(change: (org.json.JSONObject) -> Unit): Map<String, Map<String, Edit>> {
        val d = doc()
        change(d)
        return GarageJson.parse(d).selectedBike.edits
    }

    @Test
    fun `choosing the part that is already fitted keeps every value`() {
        val before = GarageJson.parse(doc()).selectedBike.edits
        assertEquals(before, editsAfter { GarageDoc.selectFork(it, "b-1", BikeProfiles.levelRr.stockForkId) })
        assertEquals(before, editsAfter { GarageDoc.selectShock(it, "b-1", BikeProfiles.levelRr.stockShockId) })
    }

    @Test
    fun `another part drops only that part's values`() {
        val edits = editsAfter { GarageDoc.selectFork(it, "b-1", "fox36_gripx2") }
        assertEquals(mapOf("basis" to mapOf("s_rate" to Edit.Delta(50.0))), edits)
    }

    @Test
    fun `renaming or correcting the own part keeps its values, a different own part drops them`() {
        val d = doc()
        val own = ComponentCatalog.forks.first().copy(id = CUSTOM_ID, displayName = "Meine Gabel", pressureChart = null)
        GarageDoc.selectFork(d, "b-1", CUSTOM_ID, own)
        GarageDoc.setEdit(d, "b-1", "basis", "f_lsc", Edit.Delta(-2.0))

        GarageDoc.selectFork(d, "b-1", CUSTOM_ID, own.copy(displayName = "Lyrik"))
        assertEquals(Edit.Delta(-2.0), GarageJson.parse(d).selectedBike.editsFor("basis")["f_lsc"], "only renamed")
        GarageDoc.selectFork(d, "b-1", CUSTOM_ID, own.copy(displayName = "Lyrik", lscMax = 15))
        assertEquals(Edit.Delta(-2.0), GarageJson.parse(d).selectedBike.editsFor("basis")["f_lsc"], "click range corrected")
        GarageDoc.selectFork(d, "b-1", CUSTOM_ID, own.copy(displayName = "ZEB", lscMax = 12))
        assertNull(GarageJson.parse(d).selectedBike.editsFor("basis")["f_lsc"], "another fork")
    }
}
