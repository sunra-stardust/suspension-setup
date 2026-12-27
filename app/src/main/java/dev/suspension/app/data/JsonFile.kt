package dev.suspension.app.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong

/** Something the rider must know about their stored data. */
enum class StorageProblem {
    /** The last change is not on disk; it is gone when the app closes. */
    SAVE_FAILED,

    /** The file was damaged; the state of the last app start was loaded instead. */
    RESTORED_LAST_START,

    /** The file was damaged and nothing usable was left; the app started over. */
    STARTED_OVER,
}

/**
 * One JSON document on disk. Writes are atomic and flushed to storage (temp file, fsync, rename), so
 * a power loss leaves either the old or the new version. Every successful load keeps a copy
 * (`<name>.last-start`) to fall back to should the file ever be damaged anyway; the damaged one is
 * kept as `<name>.broken-<time>` for inspection.
 */
class JsonFile(private val dir: File, private val name: String, private val validate: (JSONObject) -> Unit) {
    private val file = File(dir, name)
    private val lastStart = File(dir, "$name.last-start")

    /** [doc] is null when there is no usable data; [problem] says why, null = there never was a file. */
    data class Loaded(val doc: JSONObject?, val problem: StorageProblem? = null)

    fun load(): Loaded {
        if (!file.exists()) return Loaded(null)
        parse(file)?.let { doc ->
            runCatching { file.copyTo(lastStart, overwrite = true) }
            return Loaded(doc)
        }
        // Never lock the rider out over a damaged file, and never throw it away silently.
        runCatching { file.copyTo(File(dir, "$name.broken-${System.currentTimeMillis()}"), overwrite = true) }
        val previous = lastStart.takeIf { it.exists() }?.let(::parse)
        return Loaded(previous, if (previous != null) StorageProblem.RESTORED_LAST_START else StorageProblem.STARTED_OVER)
    }

    private fun parse(source: File): JSONObject? = try {
        JSONObject(source.readText()).also(validate)
    } catch (e: Exception) {
        Log.e("JsonFile", "${source.name} unreadable", e)
        null
    }

    /** Throws when the content did not reach the disk; the previous version is untouched then. */
    fun write(content: String) {
        val tmp = File(dir, "$name.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(content.toByteArray())
            out.fd.sync()
        }
        check(tmp.renameTo(file)) { "Could not replace $file" }
    }
}

/**
 * Saves a repository's document in the background, one write at a time. Changes that arrive while a
 * write runs are covered by the next one, so holding down a button doesn't queue up dozens of writes.
 */
class JsonSaver(private val file: JsonFile, loadProblem: StorageProblem?, private val snapshot: () -> String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val pending = mutableListOf<Job>()
    private val changed = AtomicLong()
    private var saved = 0L

    private val _problem = MutableStateFlow(loadProblem)
    val problem: StateFlow<StorageProblem?> = _problem.asStateFlow()

    /** Call after every change to the document. */
    fun changed() {
        changed.incrementAndGet()
        launchSave()
    }

    /** Tries again after [StorageProblem.SAVE_FAILED]; without unsaved changes it does nothing. */
    fun retry() = launchSave()

    /** The rider has read the notice about a damaged file. A failed save stays visible until it works. */
    fun dismissProblem() = _problem.update { if (it == StorageProblem.SAVE_FAILED) it else null }

    /** Suspends until every change made so far is on disk (or reported as not saved). */
    suspend fun awaitSaved() = synchronized(pending) { pending.toList() }.joinAll()

    private fun launchSave() {
        val job = scope.launch { writeLock.withLock { save() } }
        synchronized(pending) {
            pending.removeAll { it.isCompleted }
            pending += job
        }
    }

    private fun save() {
        val revision = changed.get()
        if (saved == revision) return
        try {
            file.write(snapshot())
            saved = revision
            _problem.update { if (it == StorageProblem.SAVE_FAILED) null else it }
        } catch (e: Exception) {
            Log.e("JsonSaver", "Saving failed", e)
            _problem.value = StorageProblem.SAVE_FAILED
        }
    }
}
