package dev.suspension.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.suspension.app.care.CareRepository
import dev.suspension.app.data.AutoReason
import dev.suspension.app.data.Backup
import dev.suspension.app.data.BackupException
import dev.suspension.app.data.BackupStore
import dev.suspension.app.data.Edit
import dev.suspension.app.data.GarageRepository
import dev.suspension.app.data.RideLogRepository
import dev.suspension.app.ui.readAtMost
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val garage get() = GarageRepository.get(context)
    private val care get() = CareRepository.get(context)
    private val rides get() = RideLogRepository.get(context)

    @Before
    fun fresh() {
        GarageRepository.forgetInstance()
        CareRepository.forgetInstance()
        RideLogRepository.forgetInstance()
    }

    private fun fill() {
        val id = garage.state.value.selectedBike.id
        garage.setWeight(77.0)
        garage.setEdit(id, "basis", "f_lsc", Edit.Delta(-2.0))
        care.setOdometer(id, 1234, LocalDate.of(2026, 12, 1))
        rides.addRide(LocalDate.of(2026, 12, 2), "Hausrunde", 5, "")
    }

    @Test
    fun `a backup brings everything back, and the import can be undone`() {
        fill()
        val store = BackupStore(context)
        val text = store.create().toJson()
        val id = garage.state.value.selectedBike.id

        garage.setWeight(90.0)
        garage.setEdit(id, "basis", "f_lsc", null)
        care.setOdometer(id, 5, LocalDate.of(2026, 12, 3))
        rides.remember(AutoReason.RESET)

        store.import(Backup.parse(text))
        assertEquals(77.0, garage.state.value.weightKg, 0.0)
        assertEquals(Edit.Delta(-2.0), garage.state.value.selectedBike.editsFor("basis")["f_lsc"])
        assertEquals(1234, care.state.value.forBike(id).odometerKm)
        assertEquals(listOf("Hausrunde"), rides.state.value.map { it.track })

        store.undoImport()
        assertEquals(90.0, garage.state.value.weightKg, 0.0)
        assertEquals(5, care.state.value.forBike(id).odometerKm)
        assertEquals(2, rides.state.value.size)
    }

    @Test
    fun `reminders and the old storage's fingerprint stay this device's own`() {
        care.setReminders(true)
        val backup = JSONObject(BackupStore(context).create().toJson())
        backup.getJSONObject("garage").put("legacy", JSONObject().put("fingerprint", "other-phone"))
        care.setReminders(false)
        BackupStore(context).import(Backup.parse(backup.toString()))
        assertEquals(false, care.state.value.remindersEnabled)
        assertEquals(null, garage.copyOfDocument().opt("legacy"))
    }

    @Test
    fun `a huge file is refused instead of filling the memory`() {
        assertEquals(5, ByteArray(5).inputStream().readAtMost(5).size)
        assertThrows(BackupException::class.java) { ByteArray(6).inputStream().readAtMost(5) }
    }

    @Test
    fun `other files, damaged and newer backups are refused before anything changes`() {
        fill()
        val good = BackupStore(context).create().toJson()
        fun reason(text: String) = assertThrows(BackupException::class.java) { Backup.parse(text) }.reason
        assertEquals(BackupException.Reason.NOT_A_BACKUP, reason("holiday.jpg"))
        assertEquals(BackupException.Reason.NOT_A_BACKUP, reason("{}"))
        assertEquals(BackupException.Reason.NOT_A_BACKUP, reason(good.dropLast(20)))
        assertEquals(BackupException.Reason.NOT_A_BACKUP, reason(JSONObject(good).apply { getJSONObject("garage").remove("bikes") }.toString()))
        assertEquals(BackupException.Reason.FROM_NEWER_APP, reason(JSONObject(good).put("version", 2).toString()))
        assertEquals(77.0, garage.state.value.weightKg, 0.0)
    }
}
