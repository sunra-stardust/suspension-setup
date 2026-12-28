package dev.suspension.app.ui

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.suspension.app.R
import dev.suspension.app.care.CareContent
import dev.suspension.app.care.CareData
import dev.suspension.app.care.CareFormat
import dev.suspension.app.care.CareReminders
import dev.suspension.app.care.CareRepository
import dev.suspension.app.care.CareStore
import dev.suspension.app.care.LogEntry
import dev.suspension.app.data.AutoReason
import dev.suspension.app.data.Backup
import dev.suspension.app.data.BackupException
import dev.suspension.app.data.BackupStore
import dev.suspension.app.data.Bike
import dev.suspension.app.data.BikeModel
import dev.suspension.app.data.BikeParts
import dev.suspension.app.data.BikeSnapshot
import dev.suspension.app.data.CUSTOM_ID
import dev.suspension.app.data.Edit
import dev.suspension.app.data.ForkModel
import dev.suspension.app.data.Garage
import dev.suspension.app.data.GarageDoc
import dev.suspension.app.data.GarageRepository
import dev.suspension.app.data.PresetDefaults
import dev.suspension.app.data.RideEntry
import dev.suspension.app.data.RideLogRepository
import dev.suspension.app.data.ShockModel
import dev.suspension.app.data.Vorlage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate

/** A short notice at the bottom of the screen. [args] fill the text's placeholders. */
class AppMessage(val textResId: Int, val args: List<Any> = emptyList(), val undo: (() -> Unit)? = null)

/** Puts a remembered setup back on its bike; weight and temperature stay as they are now. */
private fun GarageRepository.restore(entry: RideEntry) = update { BikeSnapshot.restore(it, entry.bikeId, entry.setup) }

/** The one message line all tabs share. */
class MessagesViewModel : ViewModel() {
    private val _message = MutableStateFlow<AppMessage?>(null)
    val message: StateFlow<AppMessage?> = _message.asStateFlow()

    fun show(message: AppMessage) { _message.value = message }
    fun dismiss() { _message.value = null }
}

/** Setup tab plus its overlays (fork, shock, bikes): everything that changes the garage. */
class SetupViewModel(
    private val garage: GarageRepository,
    private val rides: RideLogRepository,
    private val messages: MessagesViewModel,
) : ViewModel() {
    val state: StateFlow<Garage> get() = garage.state
    private val current: Garage get() = garage.state.value
    private val bikeId: String get() = current.selectedBike.id
    private val vorlageId: String get() = current.selectedVorlage.id

    fun setEdit(rowId: String, edit: Edit?) = garage.setEdit(bikeId, vorlageId, rowId, edit)
    fun setForkPsi(psi: Double) = garage.setForkPsi(bikeId, psi)
    fun setWeight(kg: Double) = garage.setWeight(kg)
    fun setTemp(tempC: Int) = garage.setTemp(tempC)

    fun selectVorlage(vorlage: Vorlage) = garage.selectVorlage(vorlage.id)
    fun addVorlage(name: String) = garage.addVorlage(name, copyFromId = vorlageId)
    fun renameVorlage(vorlage: Vorlage, name: String) = garage.renameVorlage(vorlage.id, name)
    fun deleteVorlage(vorlage: Vorlage) = garage.deleteVorlage(vorlage.id)

    fun selectFork(fork: ForkModel) = fitFork(fork.id, null)
    fun saveOwnFork(fork: ForkModel) = fitFork(CUSTOM_ID, fork)
    fun selectShock(shock: ShockModel) = fitShock(shock.id, null)
    fun saveOwnShock(shock: ShockModel) = fitShock(CUSTOM_ID, shock)

    private fun fitFork(id: String, custom: ForkModel?) {
        val other = GarageDoc.changesFork(garage.copyOfDocument(), bikeId, id, custom)
        withUndo(other) { garage.selectFork(bikeId, id, custom) }
    }

    private fun fitShock(id: String, custom: ShockModel?) {
        val other = GarageDoc.changesShock(garage.copyOfDocument(), bikeId, id, custom)
        withUndo(other) { garage.selectShock(bikeId, id, custom) }
    }

    /** Another part starts on its own values; the old ones are remembered and one tap away. */
    private fun withUndo(otherPart: Boolean, change: () -> Unit) {
        if (!otherPart) return change()
        val before = rides.remember(AutoReason.PART_CHANGED)
        change()
        messages.show(AppMessage(R.string.part_changed_message) { garage.restore(before) })
    }

    fun selectBike(bike: Bike) = garage.selectBike(bike.id)
    fun addCatalogBike(model: BikeModel, size: String?) = garage.addCatalogBike(model, size)
    fun addBike(name: String) = current.selectedBike.let { garage.addBike(name, it, BikeParts.installedSpringLbs(it, current.weightKg, current.tempC)) }
    fun copyBike(source: Bike, name: String) = garage.copyBike(source.id, name)
    fun renameBike(bike: Bike, name: String) = garage.renameBike(bike.id, name)
    fun deleteBike(bike: Bike) {
        garage.deleteBike(bike.id)
        rides.deleteBike(bike.id)
    }
}

/** Diagnose, opened from Setup: reads the same garage and can set a suggested value in the selected Vorlage. */
class DiagnoseViewModel(private val garage: GarageRepository) : ViewModel() {
    val state: StateFlow<Garage> get() = garage.state
    fun apply(rowId: String, edit: Edit?) = garage.state.value.let { garage.setEdit(it.selectedBike.id, it.selectedVorlage.id, rowId, edit) }
}

/** Ride log of the selected bike: rides, automatic copies, going back to one of them. */
class RideLogViewModel(
    private val garage: GarageRepository,
    private val rides: RideLogRepository,
    private val messages: MessagesViewModel,
) : ViewModel() {
    val entries: StateFlow<List<RideEntry>> get() = rides.state

    fun add(date: LocalDate, track: String, rating: Int?, note: String, vorlageId: String) = rides.addRide(date, track, rating, note, vorlageId)
    fun edit(entry: RideEntry) = rides.edit(entry)
    fun delete(entry: RideEntry) = rides.delete(entry.id)

    fun restore(entry: RideEntry) {
        val before = rides.remember(AutoReason.RESTORED)
        garage.update { BikeSnapshot.restore(it, entry) }
        messages.show(AppMessage(R.string.log_restored_message) { garage.restore(before) })
    }
}

/** Far above any real backup; keeps a video picked by mistake from filling the memory. */
private const val MAX_BACKUP_BYTES = 20 * 1024 * 1024

internal fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return out.toByteArray()
        if (out.size() + count > limit) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
        out.write(buffer, 0, count)
    }
}

/** Basics tab: reset and backup. */
class BasicsViewModel(
    private val garage: GarageRepository,
    private val rides: RideLogRepository,
    private val backups: BackupStore,
    private val messages: MessagesViewModel,
) : ViewModel() {
    /** A backup that was read and waits for the rider's yes. */
    private val _pendingImport = MutableStateFlow<Backup?>(null)
    val pendingImport: StateFlow<Backup?> = _pendingImport.asStateFlow()

    fun reset() {
        val before = rides.remember(AutoReason.RESET)
        garage.update { PresetDefaults.reset(it, before.bikeId) }
        messages.show(AppMessage(R.string.reset_message) { garage.restore(before) })
    }

    fun export(resolver: ContentResolver, target: Uri) = viewModelScope.launch {
        val written = runCatching {
            val text = backups.create().toJson()
            withContext(Dispatchers.IO) {
                // "wt": an older, longer backup in the same file must not shine through at the end.
                checkNotNull(resolver.openOutputStream(target, "wt")).use { it.write(text.toByteArray()) }
            }
        }
        messages.show(AppMessage(if (written.isSuccess) R.string.backup_exported else R.string.backup_export_failed))
    }

    fun read(resolver: ContentResolver, source: Uri) = viewModelScope.launch {
        try {
            _pendingImport.value = withContext(Dispatchers.IO) {
                val content = checkNotNull(resolver.openInputStream(source)).use { it.readAtMost(MAX_BACKUP_BYTES) }
                Backup.parse(content.decodeToString())
            }
        } catch (e: BackupException) {
            messages.show(AppMessage(if (e.reason == BackupException.Reason.FROM_NEWER_APP) R.string.backup_too_new else R.string.backup_unreadable))
        } catch (e: Exception) {
            messages.show(AppMessage(R.string.backup_unreadable))
        }
    }

    fun cancelImport() { _pendingImport.value = null }

    fun confirmImport() {
        val backup = _pendingImport.value ?: return
        _pendingImport.value = null
        messages.show(
            if (runCatching { backups.import(backup) }.isSuccess) AppMessage(R.string.backup_imported) { backups.undoImport() }
            else AppMessage(R.string.backup_import_failed),
        )
    }
}

/** Pflege tab: calendar of the selected bike, the open section and the entry screen. */
class CareViewModel(
    private val care: CareRepository,
    private val garage: GarageRepository,
    private val messages: MessagesViewModel,
    private val saved: SavedStateHandle,
    private val appContext: Context,
) : ViewModel() {
    val state: StateFlow<CareStore> get() = care.state
    val section: StateFlow<String> = saved.getStateFlow(SECTION, CareContent.CALENDAR_ID)

    /** The entry screen: "new", "new:<task ids>" or "edit:<id>"; null = closed. */
    val entry: StateFlow<String?> = saved.getStateFlow(ENTRY, null)
    private val bikeId: String get() = garage.state.value.selectedBike.id

    fun data(store: CareStore): CareData = store.forBike(bikeId)

    fun openSection(id: String) { saved[SECTION] = id }
    fun openCalendar() { saved[SECTION] = CareContent.CALENDAR_ID; saved[ENTRY] = null }
    fun logService(taskIds: List<String>) { saved[ENTRY] = if (taskIds.isEmpty()) "new" else "new:" + taskIds.joinToString(",") }
    fun editEntry(id: String) { saved[ENTRY] = "edit:$id" }
    fun closeEntry() { saved[ENTRY] = null }

    fun setPurchaseDate(date: LocalDate?) = care.setPurchaseDate(bikeId, date)
    fun setOdometer(km: Int, today: LocalDate) = care.setOdometer(bikeId, km, today)
    fun setKmPerHour(value: Int) = care.setKmPerHour(bikeId, value)
    fun setTaskReminder(taskId: String, on: Boolean) = care.setTaskReminder(bikeId, taskId, on)
    fun setReminders(on: Boolean) {
        care.setReminders(on)
        if (on) CareReminders.schedule(appContext) else CareReminders.cancel(appContext)
    }

    fun saveEntry(entry: LogEntry, today: LocalDate) {
        if (care.saveEntry(bikeId, entry, today)) messages.show(AppMessage(R.string.care_snack_odometer, listOf(CareFormat.km(entry.km))))
        closeEntry()
    }

    fun deleteEntry(id: String) {
        care.deleteEntry(bikeId, id)
        closeEntry()
    }

    private companion object {
        const val SECTION = "careSection"
        const val ENTRY = "careEntry"
    }
}
