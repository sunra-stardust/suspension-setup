package dev.suspension.app.care

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import dev.suspension.app.data.GarageRepository
import dev.suspension.app.data.JsonFile
import dev.suspension.app.data.JsonSaver
import dev.suspension.app.data.StorageProblem
import dev.suspension.app.data.replaceContentWith
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/**
 * The maintenance calendar's data in `files/care.json` (backup-ready, next to `garage.json`), per
 * bike ([CareJson] explains the layout).
 * Same approach as the garage: loaded synchronously, every change updates [state] at once and is
 * written atomically in the background ([JsonSaver]); the JSON document is the source of truth so unknown
 * fields survive.
 */
class CareRepository private constructor(context: Context, legacyBikeId: () -> String?) {
    private val file = JsonFile(context.filesDir, FILE_NAME) { CareJson.parse(it) }
    private val loaded = file.load()
    private val doc: JSONObject = loaded.doc ?: CareJson.newDocument()
    private val saver = JsonSaver(file, loaded.problem) { synchronized(this) { doc.toString(2) } }
    val problem: StateFlow<StorageProblem?> get() = saver.problem

    private val _state: MutableStateFlow<CareStore>
    val state: StateFlow<CareStore> get() = _state.asStateFlow()

    init {
        // The data that existed before the calendar was per bike belongs to the garage's first bike.
        val claim = if (CareJson.legacyBikeId(doc) == null) legacyBikeId() else null
        _state = MutableStateFlow(CareJson.parseStore(doc))
        if (loaded.problem != null) saver.changed()
        if (claim != null) update { CareJson.claimLegacyBike(it, claim) }
    }

    private fun <T> update(change: (JSONObject) -> T): T {
        val result = synchronized(this) {
            val r = change(doc)
            _state.value = CareJson.parseStore(doc)
            r
        }
        saver.changed()
        return result
    }

    /** An independent copy of the whole document (backup). */
    fun copyOfDocument(): JSONObject = synchronized(this) { JSONObject(doc.toString()) }

    /** Replaces the calendar (from a backup). Whether reminders are on stays this device's choice: it needs the permission here. */
    fun replaceWith(imported: JSONObject) = update { target ->
        val reminders = CareJson.parseStore(target).remindersEnabled
        target.replaceContentWith(imported)
        CareJson.setReminders(target, reminders)
    }

    /** Suspends until every change made so far is on disk (or reported as not saved). */
    suspend fun awaitSaved() = saver.awaitSaved()
    fun retrySave() = saver.retry()
    fun dismissProblem() = saver.dismissProblem()

    // --- Rider actions -------------------------------------------------------------------------

    fun setPurchaseDate(bikeId: String, date: LocalDate?) = update { CareJson.setPurchaseDate(it, date, bikeId) }
    fun setOdometer(bikeId: String, km: Int, today: LocalDate) = update { CareJson.setOdometer(it, km, today, bikeId) }
    fun setReminders(enabled: Boolean) = update { CareJson.setReminders(it, enabled) }
    fun setKmPerHour(bikeId: String, value: Int) = update { CareJson.setKmPerHour(it, value, bikeId) }
    fun setTaskReminder(bikeId: String, taskId: String, enabled: Boolean) = update { CareJson.setTaskReminder(it, taskId, enabled, bikeId) }
    fun setNotified(bikeId: String, notified: Map<String, Notified>) = update { CareJson.setNotified(it, notified, bikeId) }

    /** Returns true if the entry raised the bike's odometer. */
    fun saveEntry(bikeId: String, entry: LogEntry, today: LocalDate): Boolean = update { CareJson.saveEntry(it, entry, today, bikeId) }
    fun deleteEntry(bikeId: String, id: String) = update { CareJson.deleteEntry(it, id, bikeId) }

    companion object {
        const val FILE_NAME = "care.json"

        @Volatile private var instance: CareRepository? = null
        @Volatile private var owner: Context? = null

        /** One instance per application (tests start a fresh application per test). */
        fun get(context: Context): CareRepository {
            val app = context.applicationContext
            synchronized(this) {
                if (instance == null || owner !== app) {
                    instance = CareRepository(app) {
                        runCatching { GarageRepository.get(app).state.value.bikes.first().id }.getOrNull()
                    }
                    owner = app
                }
                return instance!!
            }
        }

        /** Tests only: the next [get] reads the file again, like a fresh process start. */
        internal fun forgetInstance() {
            synchronized(this) { instance = null }
        }

        fun newEntryId(): String = UUID.randomUUID().toString()
    }
}
