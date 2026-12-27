package dev.suspension.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.util.UUID

/** Rider weight including riding gear — Fox's charts assume "fully kitted" weight. */
const val DEFAULT_WEIGHT_KG = 98.0
const val MIN_WEIGHT_KG = 30.0
const val MAX_WEIGHT_KG = 180.0

/**
 * All of the rider's data in one JSON file (`files/garage.json`, backup-ready): rider
 * conditions, Vorlagen, bikes with their parts and relative edits.
 *
 * - **Load** is synchronous (a few KB) so the first frame already shows the rider's values.
 * - **Very first start:** the pre-phase-3 DataStores are imported once ([LegacyStorage.import]) and
 *   never touched again (owner decision 2026-12-27; until then the first bike was mirrored into them,
 *   and a kill between the two writes could overwrite good values on the next start).
 * - **Every change** updates [state] at once; the file is written atomically in the background
 *   ([JsonSaver]). Trouble with the file is reported through [problem].
 */
class GarageRepository private constructor(context: Context) {
    private val file = JsonFile(context.filesDir, FILE_NAME) { GarageJson.parse(it) }

    /** Source of truth: kept as JSON so fields a newer release wrote survive our saves. */
    private val doc: JSONObject
    private val saver: JsonSaver
    private val _state: MutableStateFlow<Garage>
    val state: StateFlow<Garage> get() = _state.asStateFlow()
    val problem: StateFlow<StorageProblem?> get() = saver.problem

    init {
        val loaded = file.load()
        val old = runBlocking { LegacyStores(context).read() }
        doc = loaded.doc ?: GarageJson.newDocument(newId("b"), BikeProfiles.current).also { if (!old.isEmpty) importLegacy(it, old) }
        saver = JsonSaver(file, loaded.problem) { synchronized(this) { doc.toString(2) } }
        val recorded = recordLegacyFingerprint(old)
        if (loaded.doc == null || loaded.problem != null || recorded) saver.changed()
        _state = MutableStateFlow(GarageJson.parse(doc))
    }

    /**
     * Releases 0.6.x up to the end of the mirror import the old storage again when its fingerprint
     * differs from the recorded one. Recording it keeps the garage safe if the app is rolled back
     * to one of them. Returns whether the document changed.
     */
    private fun recordLegacyFingerprint(old: LegacyStores.Snapshot): Boolean {
        if (old.isEmpty) return false
        val legacyJson = doc.optJSONObject("legacy") ?: JSONObject().also { doc.put("legacy", it) }
        if (legacyJson.optString("fingerprint") == old.fingerprint) return false
        legacyJson.put("fingerprint", old.fingerprint)
        return true
    }

    /** Fills the only bike of the new document [target] with what the old storage holds. */
    private fun importLegacy(target: JSONObject, old: LegacyStores.Snapshot) {
        val bikeId = GarageJson.parse(target).bikes.first().id
        val profile = BikeParts.profile(GarageJson.parse(target).bikes.first { it.id == bikeId })
        val imported = LegacyStorage.import(old.settings, old.values, profile, bikeId)
        GarageDoc.setWeight(target, imported.weightKg)
        GarageDoc.setTemp(target, imported.tempC)
        val bikeJson = GarageDoc.bikeJson(target, bikeId)
        bikeJson.put("forkId", imported.bike.forkId).put("shockId", imported.bike.shockId)
        imported.bike.customFork?.let { bikeJson.put("customFork", GarageJson.customForkJson(it)) }
        imported.bike.customShock?.let { bikeJson.put("customShock", GarageJson.customShockJson(it)) }
        for (scenario in Scenario.ordered) {
            bikeJson.optJSONObject("values")?.remove(scenario.tag)
            imported.bike.editsFor(scenario.tag).forEach { (rowId, edit) ->
                GarageDoc.setEdit(target, bikeId, scenario.tag, rowId, edit)
            }
        }
    }

    /** Applies [change] to the document, publishes the new state and saves in the background. */
    fun update(change: (JSONObject) -> Unit) {
        synchronized(this) {
            change(doc)
            _state.value = GarageJson.parse(doc)
        }
        saver.changed()
    }

    /** An independent copy of the whole document, unknown fields included (backup, ride log). */
    fun copyOfDocument(): JSONObject = synchronized(this) { JSONObject(doc.toString()) }

    /**
     * Replaces the garage with [imported] (from a backup). What this device knows about its own old
     * storage stays: it describes the device, not the garage.
     */
    fun replaceWith(imported: JSONObject) {
        GarageJson.parse(imported) // must be readable before anything is touched
        val copy = JSONObject(imported.toString())
        update { target ->
            val legacy = target.opt("legacy")
            target.keys().asSequence().toList().forEach(target::remove)
            copy.keys().forEach { target.put(it, copy.get(it)) }
            target.remove("legacy")
            legacy?.let { target.put("legacy", it) }
        }
    }

    /** Suspends until every change made so far is on disk (or reported as not saved). */
    suspend fun awaitSaved() = saver.awaitSaved()
    fun retrySave() = saver.retry()
    fun dismissProblem() = saver.dismissProblem()

    // --- Rider actions -------------------------------------------------------------------------

    fun setWeight(kg: Double) = update { GarageDoc.setWeight(it, kotlin.math.round(kg).coerceIn(MIN_WEIGHT_KG, MAX_WEIGHT_KG)) }
    fun setTemp(tempC: Int) = update { GarageDoc.setTemp(it, tempC.coerceIn(MIN_TEMP_C, MAX_TEMP_C)) }
    fun selectVorlage(vorlageId: String) = update { GarageDoc.selectVorlage(it, vorlageId) }

    fun setEdit(bikeId: String, vorlageId: String, rowId: String, edit: Edit?) =
        update { GarageDoc.setEdit(it, bikeId, vorlageId, rowId, edit) }

    fun setForkPsi(bikeId: String, psi: Double) = update { GarageDoc.setForkPsi(it, bikeId, psi) }
    fun selectFork(bikeId: String, forkId: String, custom: ForkModel? = null) = update { GarageDoc.selectFork(it, bikeId, forkId, custom) }
    fun selectShock(bikeId: String, shockId: String, custom: ShockModel? = null) = update { GarageDoc.selectShock(it, bikeId, shockId, custom) }

    fun selectBike(bikeId: String) = update { GarageDoc.selectBike(it, bikeId) }
    fun renameBike(bikeId: String, name: String) = update { GarageDoc.renameBike(it, bikeId, name.trim()) }
    fun copyBike(bikeId: String, name: String) = update { GarageDoc.copyBike(it, bikeId, newId("b"), name.trim()) }
    fun deleteBike(bikeId: String) = update { GarageDoc.deleteBike(it, bikeId) }

    /** New bike on the current bike's parts; its installed spring is what the template shows in Basis. */
    fun addBike(name: String, template: Bike, templateSpringLbs: Double) =
        update { GarageDoc.addBike(it, newId("b"), name.trim(), template, templateSpringLbs) }

    /** New bike from the catalog on its stock parts (see [GarageDoc.addCatalogBike]). */
    fun addCatalogBike(model: BikeModel, size: String?) =
        update { GarageDoc.addCatalogBike(it, newId("b"), model, size) }

    fun addVorlage(name: String, copyFromId: String) = update { GarageDoc.addVorlage(it, newId("v"), name.trim(), copyFromId) }
    fun renameVorlage(vorlageId: String, name: String) = update { GarageDoc.renameVorlage(it, vorlageId, name.trim()) }
    fun deleteVorlage(vorlageId: String) = update { GarageDoc.deleteVorlage(it, vorlageId) }

    companion object {
        const val FILE_NAME = "garage.json"

        @Volatile private var instance: GarageRepository? = null
        @Volatile private var owner: Context? = null

        /** One instance per application (tests start a fresh application per test). */
        fun get(context: Context): GarageRepository {
            val app = context.applicationContext
            synchronized(this) {
                if (instance == null || owner !== app) {
                    instance = GarageRepository(app)
                    owner = app
                }
                return instance!!
            }
        }

        /** Tests only: the next [get] reads the files again, like a fresh process start. */
        internal fun forgetInstance() {
            synchronized(this) { instance = null }
        }

        fun newId(prefix: String): String = "$prefix-${UUID.randomUUID().toString().take(8)}"
    }
}
