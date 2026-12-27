package dev.suspension.app.ui

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dev.suspension.app.R
import dev.suspension.app.care.CareContent
import dev.suspension.app.care.CareData
import dev.suspension.app.care.CareFormat
import dev.suspension.app.care.CareReminders
import dev.suspension.app.care.CareRepository
import dev.suspension.app.care.CareStore
import dev.suspension.app.care.LogEntry
import dev.suspension.app.data.Bike
import dev.suspension.app.data.BikeModel
import dev.suspension.app.data.BikeParts
import dev.suspension.app.data.CUSTOM_ID
import dev.suspension.app.data.Edit
import dev.suspension.app.data.ForkModel
import dev.suspension.app.data.Garage
import dev.suspension.app.data.GarageRepository
import dev.suspension.app.data.PresetDefaults
import dev.suspension.app.data.ShockModel
import dev.suspension.app.data.Vorlage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** A short notice at the bottom of the screen. [args] fill the text's placeholders. */
class AppMessage(val textResId: Int, val args: List<Any> = emptyList(), val undo: (() -> Unit)? = null)

/** The one message line all tabs share. */
class MessagesViewModel : ViewModel() {
    private val _message = MutableStateFlow<AppMessage?>(null)
    val message: StateFlow<AppMessage?> = _message.asStateFlow()

    fun show(message: AppMessage) { _message.value = message }
    fun dismiss() { _message.value = null }
}

/** Setup tab plus its overlays (fork, shock, bikes): everything that changes the garage. */
class SetupViewModel(private val garage: GarageRepository) : ViewModel() {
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

    fun selectFork(fork: ForkModel) = garage.selectFork(bikeId, fork.id)
    fun saveOwnFork(fork: ForkModel) = garage.selectFork(bikeId, CUSTOM_ID, fork)
    fun selectShock(shock: ShockModel) = garage.selectShock(bikeId, shock.id)
    fun saveOwnShock(shock: ShockModel) = garage.selectShock(bikeId, CUSTOM_ID, shock)

    fun selectBike(bike: Bike) = garage.selectBike(bike.id)
    fun addCatalogBike(model: BikeModel, size: String?) = garage.addCatalogBike(model, size)
    fun addBike(name: String) = current.selectedBike.let { garage.addBike(name, it, BikeParts.installedSpringLbs(it, current.weightKg, current.tempC)) }
    fun copyBike(source: Bike, name: String) = garage.copyBike(source.id, name)
    fun renameBike(bike: Bike, name: String) = garage.renameBike(bike.id, name)
    fun deleteBike(bike: Bike) = garage.deleteBike(bike.id)
}

/** Diagnose tab: reads the same garage and can set a suggested value in the selected Vorlage. */
class DiagnoseViewModel(private val garage: GarageRepository) : ViewModel() {
    val state: StateFlow<Garage> get() = garage.state
    fun apply(rowId: String, edit: Edit?) = garage.state.value.let { garage.setEdit(it.selectedBike.id, it.selectedVorlage.id, rowId, edit) }
}

/** Basics tab: the actions at its end. */
class BasicsViewModel(private val garage: GarageRepository) : ViewModel() {
    val state: StateFlow<Garage> get() = garage.state
    fun reset() = garage.state.value.selectedBike.id.let { id -> garage.update { PresetDefaults.reset(it, id) } }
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
