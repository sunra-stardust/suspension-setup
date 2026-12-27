package dev.suspension.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Why the app itself remembered a setup. */
enum class AutoReason { RESET, PART_CHANGED, RESTORED }

/**
 * One remembered setup of a bike: a ride the rider logged, or a copy the app took before a change
 * that would have thrown values away ([autoReason] set).
 */
data class RideEntry(
    val id: String,
    val bikeId: String,
    val createdAt: Long,
    val date: LocalDate,
    val track: String = "",
    /** 1–5; null = not rated. */
    val rating: Int? = null,
    val note: String = "",
    val vorlageId: String,
    /** Name of an own Vorlage, so the entry stays readable after it is deleted. */
    val vorlageName: String? = null,
    val weightKg: Double,
    val tempC: Int,
    /** Parts and values of the bike at that time ([BikeSnapshot]). */
    val setup: JSONObject,
    val autoReason: AutoReason? = null,
) {
    /** The rows as they stood then, for the Vorlage that was ridden. */
    fun state(garage: Garage, forkName: String, shockName: String): BikeState {
        val bike = garage.bikes.first { it.id == bikeId }
        val then = GarageJson.parseBike(JSONObject(setup.toString()).put("id", bike.id).put("profile", bike.profileId))
            .copy(name = bike.name, catalogBikeId = bike.catalogBikeId, size = bike.size)
        val vorlagen = if (garage.vorlagen.any { it.id == vorlageId }) garage.vorlagen else garage.vorlagen + Vorlage(vorlageId, null, vorlageName.orEmpty())
        val asRidden = garage.copy(weightKg = weightKg, tempC = tempC, vorlagen = vorlagen, bikes = listOf(then), selectedBikeId = then.id)
        return BikeState.of(asRidden, forkName, shockName, vorlageId)
    }
}

/** Takes and puts back everything that makes up a bike's setup — not its name, frame or the conditions. */
object BikeSnapshot {
    private val KEYS = listOf("forkId", "shockId", "customFork", "customShock", "springLbs", "forkPsi", "values")

    fun take(doc: JSONObject, bikeId: String): JSONObject {
        val bike = GarageDoc.bikeJson(doc, bikeId)
        val copy = JSONObject()
        KEYS.filter(bike::has).forEach { copy.put(it, bike.get(it)) }
        copy.put("vorlagen", JSONArray(GarageJson.parse(doc).vorlagen.map { it.id }))
        return JSONObject(copy.toString()) // independent of the live document
    }

    /**
     * Goes back to [entry]. An own Vorlage it was ridden with comes back if it was deleted since —
     * otherwise the values the rider asked for would be lost with it — and is selected.
     */
    fun restore(doc: JSONObject, entry: RideEntry) {
        val exists = GarageJson.parse(doc).vorlagen.any { it.id == entry.vorlageId }
        if (!exists) GarageDoc.addVorlage(doc, entry.vorlageId, entry.vorlageName.orEmpty(), Scenario.BASIS.tag)
        restore(doc, entry.bikeId, entry.setup)
        GarageDoc.selectVorlage(doc, entry.vorlageId)
    }

    /** Vorlagen created since keep their values; values of Vorlagen deleted since don't come back. */
    fun restore(doc: JSONObject, bikeId: String, snapshot: JSONObject) {
        val bike = GarageDoc.bikeJson(doc, bikeId)
        val source = JSONObject(snapshot.toString())
        val known = source.optJSONArray("vorlagen")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty().toSet()
        val current = GarageJson.parse(doc).vorlagen.map { it.id }.toSet()
        val values = source.optJSONObject("values") ?: JSONObject()
        values.keys().asSequence().toList().filter { it !in current }.forEach(values::remove)
        bike.optJSONObject("values")?.let { now -> now.keys().forEach { if (it !in known) values.put(it, now.get(it)) } }
        source.put("values", values)
        for (key in KEYS) if (source.has(key)) bike.put(key, source.get(key)) else bike.remove(key)
    }
}

/** `history.json` ↔ entries. Unknown fields and entries this release can't read survive a save. */
object RideLogJson {
    private const val VERSION = 1

    /** Copies the app takes by itself, per bike; the rider's own rides are never dropped. */
    const val MAX_AUTO = 20

    fun newDocument(): JSONObject = JSONObject().put("version", VERSION).put("entries", JSONArray())

    /** Newest first. */
    fun parse(doc: JSONObject): List<RideEntry> =
        objects(doc).mapNotNull { runCatching { entry(it) }.getOrNull() }.sortedWith(compareByDescending<RideEntry> { it.date }.thenByDescending { it.createdAt })

    fun add(doc: JSONObject, e: RideEntry) {
        entries(doc).put(json(JSONObject(), e))
        if (e.autoReason == null) return
        val outdated = parse(doc).filter { it.bikeId == e.bikeId && it.autoReason != null }.sortedByDescending { it.createdAt }.drop(MAX_AUTO)
        outdated.forEach { delete(doc, it.id) }
    }

    /** Changes what the rider wrote; the remembered setup stays as it was. */
    fun edit(doc: JSONObject, e: RideEntry) {
        objects(doc).firstOrNull { it.optString("id") == e.id }?.let { json(it, e) }
    }

    fun delete(doc: JSONObject, id: String) = keep(doc) { it.optString("id") != id }
    fun deleteBike(doc: JSONObject, bikeId: String) = keep(doc) { it.optString("bikeId") != bikeId }

    private fun keep(doc: JSONObject, predicate: (JSONObject) -> Boolean) {
        doc.put("entries", JSONArray(objects(doc).filter(predicate)))
    }

    private fun entries(doc: JSONObject): JSONArray = doc.optJSONArray("entries") ?: JSONArray().also { doc.put("entries", it) }
    private fun objects(doc: JSONObject): List<JSONObject> = entries(doc).let { a -> (0 until a.length()).mapNotNull(a::optJSONObject) }

    private fun json(into: JSONObject, e: RideEntry): JSONObject = into
        .put("id", e.id).put("bikeId", e.bikeId).put("createdAt", e.createdAt).put("date", e.date.toString())
        .put("track", e.track).put("note", e.note).put("rating", e.rating ?: JSONObject.NULL)
        .put("vorlageId", e.vorlageId).put("vorlageName", e.vorlageName ?: JSONObject.NULL)
        .put("weightKg", e.weightKg).put("tempC", e.tempC).put("setup", e.setup)
        .put("auto", e.autoReason?.name ?: JSONObject.NULL)

    private fun entry(o: JSONObject): RideEntry {
        val setup = o.getJSONObject("setup")
        GarageJson.parseBike(JSONObject(setup.toString()).put("id", "x").put("profile", "x")) // unreadable setups are left out, not a crash later
        return RideEntry(
            id = o.getString("id"),
            bikeId = o.getString("bikeId"),
            createdAt = o.getLong("createdAt"),
            date = LocalDate.parse(o.getString("date")),
            track = o.optString("track"),
            rating = if (o.isNull("rating")) null else o.getInt("rating").coerceIn(1, 5),
            note = o.optString("note"),
            vorlageId = o.getString("vorlageId"),
            vorlageName = if (o.isNull("vorlageName")) null else o.getString("vorlageName"),
            weightKg = o.getDouble("weightKg"),
            tempC = o.getInt("tempC"),
            setup = setup,
            // A reason a newer release added still is an automatic copy.
            autoReason = if (o.isNull("auto")) null else AutoReason.entries.firstOrNull { it.name == o.getString("auto") } ?: AutoReason.RESTORED,
        )
    }
}
