package dev.suspension.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.suspension.app.data.Edit
import dev.suspension.app.data.GarageRepository
import dev.suspension.app.data.LegacyStorage
import dev.suspension.app.data.LegacyStores
import dev.suspension.app.data.Scenario
import dev.suspension.app.data.StorageProblem
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Phase 3.2 on a (Robolectric) device: first start imports the old DataStores once; from then on
 * garage.json is the only storage, and trouble with it is reported.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GarageRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val legacy = LegacyStores(context)
    private val garageFile get() = File(context.filesDir, GarageRepository.FILE_NAME)

    @Before
    fun clearOldStorage() = runBlocking { legacy.clearForTest() }

    @After
    fun tearDown() = GarageRepository.forgetInstance()

    private fun restart(): GarageRepository {
        GarageRepository.forgetInstance()
        return GarageRepository.get(context).also { runBlocking { it.awaitSaved() } }
    }

    @Test
    fun `first start migrates the old storage`() = runBlocking {
        legacy.writeForTest(
            mapOf(LegacyStorage.WEIGHT to 91.0, LegacyStorage.TEMP to 10),
            mapOf("f_lsc:${Scenario.BASIS.index}" to 7.0),
        )
        val repo = restart()
        val garage = repo.state.value
        assertEquals(91.0, garage.weightKg, 0.0)
        assertEquals(10, garage.tempC)
        assertTrue("migrated edit present", garage.selectedBike.editsFor("basis")["f_lsc"] is Edit.Delta)
        assertTrue("Bikepark offset migrated", garage.selectedBike.editsFor("bikepark")["f_psi"] is Edit.Delta)
        assertTrue(garageFile.exists())
    }

    @Test
    fun `a fresh install starts with the stock bike and no edits`() = runBlocking {
        val repo = restart()
        assertTrue(repo.state.value.selectedBike.edits.isEmpty())
        assertTrue(garageFile.exists())
    }

    @Test
    fun `changes are saved to garage json and the old storage stays as it was`() = runBlocking {
        legacy.writeForTest(mapOf(LegacyStorage.WEIGHT to 91.0), emptyMap())
        val before = legacy.read()
        val repo = restart()
        val bikeId = repo.state.value.selectedBike.id
        repo.setEdit(bikeId, "bikepark", "f_psi", Edit.Delta(20.0))
        repo.setWeight(84.0)
        repo.awaitSaved()

        assertEquals(84.0, JSONObject(garageFile.readText()).getJSONObject("rider").getDouble("weightKg"), 0.0)
        assertEquals("only ever read", before, legacy.read())

        val again = restart().state.value
        assertEquals(Edit.Delta(20.0), again.selectedBike.editsFor("bikepark")["f_psi"])
        assertEquals(84.0, again.weightKg, 0.0)
    }

    @Test
    fun `an old storage in any other state never overwrites the garage`() = runBlocking {
        val repo = restart()
        val bikeId = repo.state.value.selectedBike.id
        repo.setEdit(bikeId, "basis", "f_lsc", Edit.Delta(-2.0))
        repo.awaitSaved()

        // What a release that was killed between its two writes left behind.
        legacy.writeForTest(mapOf(LegacyStorage.WEIGHT to 80.0, LegacyStorage.FORK_ID to "fox36_gripx2"), mapOf("f_lsc:0" to 18.0))
        val garage = restart().state.value
        assertEquals(98.0, garage.weightKg, 0.0)
        assertEquals(Edit.Delta(-2.0), garage.selectedBike.editsFor("basis")["f_lsc"])
    }

    @Test
    fun `the old storage's fingerprint is recorded so a rolled-back release doesn't import it again`() = runBlocking {
        legacy.writeForTest(mapOf(LegacyStorage.WEIGHT to 91.0), emptyMap())
        restart()
        fun recorded() = JSONObject(garageFile.readText()).getJSONObject("legacy").getString("fingerprint")
        assertEquals(legacy.read().fingerprint, recorded())
    }

    @Test
    fun `starting without changes leaves the file alone`() = runBlocking {
        val repo = restart()
        repo.setEdit(repo.state.value.selectedBike.id, "basis", "s_lsc", Edit.Delta(2.0))
        repo.awaitSaved()
        val before = garageFile.readText()
        restart()
        assertEquals(before, garageFile.readText())
    }

    @Test
    fun `a damaged garage file falls back to the last start, says so and is kept for inspection`() = runBlocking {
        val repo = restart()
        repo.setEdit(repo.state.value.selectedBike.id, "bikepark", "f_psi", Edit.Delta(5.0))
        repo.awaitSaved()
        assertNull(restart().problem.value)
        garageFile.writeText("""{ "schemaVersion": 1, "bikes": [] }""")

        val recovered = restart()
        assertEquals(Edit.Delta(5.0), recovered.state.value.selectedBike.editsFor("bikepark")["f_psi"])
        assertEquals(StorageProblem.RESTORED_LAST_START, recovered.problem.value)
        assertTrue(context.filesDir.listFiles()!!.any { it.name.startsWith("${GarageRepository.FILE_NAME}.broken-") })
        assertNull("the recovered state is on disk again", restart().problem.value)
    }

    @Test
    fun `a damaged file without an earlier copy starts over and says so`() = runBlocking {
        garageFile.writeText("not json")
        val repo = restart()
        assertEquals(StorageProblem.STARTED_OVER, repo.problem.value)
        assertEquals(1, repo.state.value.bikes.size)
    }

    @Test
    fun `a failed save is reported and clears once saving works again`() = runBlocking {
        val repo = restart()
        val blocker = File(context.filesDir, "${GarageRepository.FILE_NAME}.tmp")
        blocker.mkdirs()
        repo.setWeight(80.0)
        repo.awaitSaved()
        assertEquals(StorageProblem.SAVE_FAILED, repo.problem.value)
        assertEquals("the change still applies in the app", 80.0, repo.state.value.weightKg, 0.0)

        blocker.delete()
        repo.retrySave()
        repo.awaitSaved()
        assertNull(repo.problem.value)
        assertEquals(80.0, restart().state.value.weightKg, 0.0)
    }
}
