package dev.suspension.app.data

import android.content.Context
import dev.suspension.app.BuildConfig
import dev.suspension.app.care.CareJson
import dev.suspension.app.care.CareRepository
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

class BackupException(val reason: Reason) : Exception(reason.name) {
    enum class Reason { NOT_A_BACKUP, FROM_NEWER_APP }
}

/** Makes this object's content a copy of [other]'s. */
internal fun JSONObject.replaceContentWith(other: JSONObject) {
    val copy = JSONObject(other.toString())
    keys().asSequence().toList().forEach(::remove)
    copy.keys().forEach { put(it, copy.get(it)) }
}

/** The three documents of the app in one file. Unknown fields travel along untouched. */
data class Backup(val createdOn: LocalDate, val garage: JSONObject, val care: JSONObject, val rideLog: JSONObject) {
    val bikeCount: Int get() = garage.getJSONArray("bikes").length()

    fun toJson(): String = JSONObject()
        .put("format", FORMAT).put("version", VERSION).put("createdOn", createdOn.toString()).put("appVersion", BuildConfig.VERSION_NAME)
        .put("garage", garage).put("care", care).put("rideLog", rideLog)
        .toString(2)

    companion object {
        private const val FORMAT = "fahrwerk-backup"
        private const val VERSION = 1

        /** Reads and checks a whole backup; nothing is imported unless every part is readable. */
        fun parse(text: String): Backup {
            val o = runCatching { JSONObject(text) }.getOrNull()
            if (o == null || o.optString("format") != FORMAT) throw BackupException(BackupException.Reason.NOT_A_BACKUP)
            val tooNew = o.optInt("version", 1) > VERSION || (o.optJSONObject("garage")?.optInt("schemaVersion", 1) ?: 1) > GarageJson.SCHEMA_VERSION
            if (tooNew) throw BackupException(BackupException.Reason.FROM_NEWER_APP)
            return try {
                Backup(
                    createdOn = LocalDate.parse(o.getString("createdOn")),
                    garage = o.getJSONObject("garage").also { GarageJson.parse(it) },
                    care = o.getJSONObject("care").also { CareJson.parseStore(it) },
                    rideLog = o.getJSONObject("rideLog").also { RideLogJson.parse(it) },
                )
            } catch (e: Exception) {
                throw BackupException(BackupException.Reason.NOT_A_BACKUP)
            }
        }
    }
}

/** Exports and imports all repositories together, and keeps the state from before an import. */
class BackupStore(context: Context) {
    private val garage = GarageRepository.get(context)
    private val care = CareRepository.get(context)
    private val rides = RideLogRepository.get(context)
    private val previous = File(context.filesDir, PREVIOUS_FILE)

    fun create(): Backup = Backup(LocalDate.now(), garage.copyOfDocument(), care.copyOfDocument(), rides.copyOfDocument())

    /** Replaces everything. Fails before the first change if the current state can't be kept. */
    fun import(backup: Backup) {
        previous.writeText(create().toJson())
        apply(backup)
    }

    fun undoImport() = apply(Backup.parse(previous.readText()))

    private fun apply(backup: Backup) {
        garage.replaceWith(backup.garage)
        care.replaceWith(backup.care)
        rides.replaceWith(backup.rideLog)
    }

    private companion object {
        const val PREVIOUS_FILE = "before-import.json"
    }
}
