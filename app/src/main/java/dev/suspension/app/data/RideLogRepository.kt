package dev.suspension.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/**
 * The ride log in `files/history.json`, apart from `garage.json` so that older releases never touch
 * it and the garage stays small. Same storage rules as the garage ([JsonFile], [JsonSaver]).
 */
class RideLogRepository private constructor(context: Context, private val garage: GarageRepository) {
    private val file = JsonFile(context.filesDir, FILE_NAME) { RideLogJson.parse(it) }
    private val loaded = file.load()
    private val doc: JSONObject = loaded.doc ?: RideLogJson.newDocument()
    private val saver = JsonSaver(file, loaded.problem) { synchronized(this) { doc.toString(2) } }
    private val _state = MutableStateFlow(RideLogJson.parse(doc))
    val state: StateFlow<List<RideEntry>> = _state.asStateFlow()
    val problem: StateFlow<StorageProblem?> get() = saver.problem

    init {
        if (loaded.problem != null) saver.changed()
    }

    private fun update(change: (JSONObject) -> Unit) {
        synchronized(this) {
            change(doc)
            _state.value = RideLogJson.parse(doc)
        }
        saver.changed()
    }

    /** Logs a ride with the selected bike's current setup, ridden in [vorlageId] (default: the selected Vorlage). */
    fun addRide(date: LocalDate, track: String, rating: Int?, note: String, vorlageId: String? = null) {
        val entry = current(date, null, vorlageId).copy(track = track.trim(), rating = rating, note = note.trim())
        update { RideLogJson.add(it, entry) }
    }

    /** Remembers the selected bike's setup before a change that throws values away. */
    fun remember(reason: AutoReason): RideEntry = current(LocalDate.now(), reason).also { entry -> update { RideLogJson.add(it, entry) } }

    private fun current(date: LocalDate, reason: AutoReason?, vorlageId: String? = null): RideEntry {
        val document = garage.copyOfDocument()
        val now = GarageJson.parse(document)
        val vorlage = now.vorlagen.firstOrNull { it.id == vorlageId } ?: now.selectedVorlage
        return RideEntry(
            id = UUID.randomUUID().toString(), bikeId = now.selectedBike.id, createdAt = System.currentTimeMillis(), date = date,
            vorlageId = vorlage.id, vorlageName = vorlage.name, weightKg = now.weightKg, tempC = now.tempC,
            setup = BikeSnapshot.take(document, now.selectedBike.id), autoReason = reason,
        )
    }

    fun edit(entry: RideEntry) = update { RideLogJson.edit(it, entry) }
    fun delete(id: String) = update { RideLogJson.delete(it, id) }
    fun deleteBike(bikeId: String) = update { RideLogJson.deleteBike(it, bikeId) }

    fun copyOfDocument(): JSONObject = synchronized(this) { JSONObject(doc.toString()) }
    fun replaceWith(imported: JSONObject) = update { target -> target.replaceContentWith(imported) }

    suspend fun awaitSaved() = saver.awaitSaved()
    fun retrySave() = saver.retry()
    fun dismissProblem() = saver.dismissProblem()

    companion object {
        const val FILE_NAME = "history.json"

        @Volatile private var instance: RideLogRepository? = null
        @Volatile private var owner: Context? = null

        /** One instance per application (tests start a fresh application per test). */
        fun get(context: Context): RideLogRepository {
            val app = context.applicationContext
            synchronized(this) {
                if (instance == null || owner !== app) {
                    instance = RideLogRepository(app, GarageRepository.get(app))
                    owner = app
                }
                return instance!!
            }
        }

        /** Tests only: the next [get] reads the file again, like a fresh process start. */
        internal fun forgetInstance() {
            synchronized(this) { instance = null }
        }
    }
}
