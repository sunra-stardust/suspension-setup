package dev.suspension.app

import dev.suspension.app.data.AutoReason
import dev.suspension.app.data.BikeProfiles
import dev.suspension.app.data.BikeSnapshot
import dev.suspension.app.data.Edit
import dev.suspension.app.data.GarageDoc
import dev.suspension.app.data.GarageJson
import dev.suspension.app.data.RideEntry
import dev.suspension.app.data.RideLogJson
import dev.suspension.app.data.RowSpec
import dev.suspension.app.data.RowValues
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class RideLogTest {
    private fun garageDoc() = GarageJson.newDocument("b-1", BikeProfiles.levelRr).also {
        GarageDoc.setEdit(it, "b-1", "basis", "f_lsc", Edit.Delta(-2.0))
    }

    private fun entry(doc: JSONObject, id: String = "e-1", day: Int = 1, reason: AutoReason? = null, at: Long = day.toLong()) = RideEntry(
        id = id, bikeId = "b-1", createdAt = at, date = LocalDate.of(2026, 12, day), track = "Hausrunde", rating = 4, note = "gut",
        vorlageId = "basis", weightKg = 98.0, tempC = 20, setup = BikeSnapshot.take(doc, "b-1"), autoReason = reason,
    )

    @Test
    fun `restoring brings back parts and values but not weight, name or temperature`() {
        val doc = garageDoc()
        val before = BikeSnapshot.take(doc, "b-1")
        GarageDoc.selectFork(doc, "b-1", "ohlins_rxf38_m3_170")
        GarageDoc.setForkPsi(doc, "b-1", 85.0)
        GarageDoc.renameBike(doc, "b-1", "Neu")
        GarageDoc.setWeight(doc, 80.0)

        BikeSnapshot.restore(doc, "b-1", before)
        val garage = GarageJson.parse(doc)
        assertEquals(BikeProfiles.levelRr.stockForkId, garage.selectedBike.forkId)
        assertEquals(Edit.Delta(-2.0), garage.selectedBike.editsFor("basis")["f_lsc"])
        assertNull(garage.selectedBike.forkPsi)
        assertEquals("Neu", garage.selectedBike.name)
        assertEquals(80.0, garage.weightKg)
    }

    @Test
    fun `Vorlagen created since keep their values, deleted ones don't come back`() {
        val doc = garageDoc()
        GarageDoc.addVorlage(doc, "v-old", "Alt", "basis")
        val before = BikeSnapshot.take(doc, "b-1")
        GarageDoc.deleteVorlage(doc, "v-old")
        GarageDoc.addVorlage(doc, "v-new", "Neu", "basis")
        GarageDoc.setEdit(doc, "b-1", "v-new", "f_hsc", Edit.Delta(1.0))
        BikeSnapshot.restore(doc, "b-1", before)
        val bike = GarageJson.parse(doc).selectedBike
        assertEquals(Edit.Delta(1.0), bike.editsFor("v-new")["f_hsc"])
        assertTrue("v-old" !in bike.edits)
    }

    @Test
    fun `going back to a ride brings its deleted Vorlage back`() {
        val doc = garageDoc()
        GarageDoc.addVorlage(doc, "v-old", "Nasse Wurzeln", "basis")
        GarageDoc.setEdit(doc, "b-1", "v-old", "f_lsc", Edit.Delta(-4.0))
        val ridden = entry(doc).copy(vorlageId = "v-old", vorlageName = "Nasse Wurzeln")
        GarageDoc.deleteVorlage(doc, "v-old")
        BikeSnapshot.restore(doc, ridden)
        val garage = GarageJson.parse(doc)
        assertEquals("Nasse Wurzeln", garage.selectedVorlage.name)
        assertEquals(Edit.Delta(-4.0), garage.selectedBike.editsFor("v-old")["f_lsc"])
    }

    @Test
    fun `a snapshot doesn't change with the garage`() {
        val doc = garageDoc()
        val before = BikeSnapshot.take(doc, "b-1")
        val text = before.toString()
        GarageDoc.setEdit(doc, "b-1", "basis", "f_lsc", Edit.Delta(5.0))
        assertEquals(text, before.toString())
    }

    @Test
    fun `entries survive the file, newest first, unknown fields and unreadable entries included`() {
        val log = RideLogJson.newDocument()
        RideLogJson.add(log, entry(garageDoc(), "e-1", day = 1))
        RideLogJson.add(log, entry(garageDoc(), "e-2", day = 2))
        log.getJSONArray("entries").put(JSONObject().put("id", "future"))
        log.getJSONArray("entries").getJSONObject(0).put("fromTheFuture", 1)

        val read = JSONObject(log.toString())
        val entries = RideLogJson.parse(read)
        assertEquals(listOf("e-2", "e-1"), entries.map { it.id })
        assertEquals("Hausrunde", entries[1].track)
        RideLogJson.edit(read, entries[1].copy(track = "Bikepark", rating = null))
        val edited = RideLogJson.parse(read)[1]
        assertEquals("Bikepark", edited.track)
        assertNull(edited.rating)
        assertEquals(3, read.getJSONArray("entries").length())
        assertEquals(1, read.getJSONArray("entries").getJSONObject(0).getInt("fromTheFuture"))
    }

    @Test
    fun `only the app's own copies are limited`() {
        val log = RideLogJson.newDocument()
        repeat(30) { RideLogJson.add(log, entry(garageDoc(), "r-$it", at = it.toLong())) }
        repeat(30) { RideLogJson.add(log, entry(garageDoc(), "a-$it", reason = AutoReason.RESET, at = it.toLong())) }
        val (auto, rides) = RideLogJson.parse(log).partition { it.autoReason != null }
        assertEquals(30, rides.size)
        assertEquals(RideLogJson.MAX_AUTO, auto.size)
        assertTrue(auto.any { it.id == "a-29" } && auto.none { it.id == "a-0" }, "the newest stay")
    }

    @Test
    fun `an entry shows the values as ridden, at the weight of that day`() {
        val doc = garageDoc()
        val ridden = entry(doc)
        GarageDoc.setWeight(doc, 70.0)
        GarageDoc.setEdit(doc, "b-1", "basis", "f_lsc", null)
        val then = ridden.state(GarageJson.parse(doc), "", "")
        val lsc = then.rows.first { it.id == "f_lsc" } as RowSpec.Stepper
        assertEquals(lsc.start - 2, RowValues.stepper(lsc, then.edits["f_lsc"]))
        assertEquals(98.0, then.garage.weightKg)
    }
}
