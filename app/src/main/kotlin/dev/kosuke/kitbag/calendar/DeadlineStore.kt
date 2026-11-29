package dev.kosuke.kitbag.calendar

import android.content.Context
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.support.AppFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Atomic JSON store for [DeadlineBook] with non-overwriting quarantine via
 * [AppFiles.setAsideUnreadable] when an existing file cannot be parsed.
 */
class DeadlineStore(
    dataDir: File,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    var onChanged: (() -> Unit)? = null,
) {
    private val file: File = if (!dataDir.isDirectory && dataDir.name.endsWith(".json", ignoreCase = true)) {
        dataDir
    } else {
        File(dataDir, FILE_NAME)
    }
    private val ioLock: Any
        get() = lockForFile(file)

    private val _book = MutableStateFlow(DeadlineBook())
    val book: StateFlow<DeadlineBook> = _book.asStateFlow()

    private val _setAsideUnreadableFile = MutableStateFlow(false)
    val setAsideUnreadableFile: StateFlow<Boolean> = _setAsideUnreadableFile.asStateFlow()

    private val _lastSaveFailed = MutableStateFlow(false)
    val lastSaveFailed: StateFlow<Boolean> = _lastSaveFailed.asStateFlow()

    init {
        synchronized(ioLock) {
            loadFromDisk()
        }
    }

    internal fun <T> withFileLock(block: () -> T): T = synchronized(ioLock) { block() }

    fun upsert(deadline: Deadline) = synchronized(ioLock) {
        persist(_book.value.upserted(deadline))
    }

    fun add(deadline: Deadline) = synchronized(ioLock) {
        upsert(deadline)
    }

    fun importDeadlines(deadlines: List<Deadline>) = synchronized(ioLock) {
        if (deadlines.isEmpty()) return@synchronized
        var next = _book.value
        for (deadline in deadlines) {
            next = next.upserted(deadline)
        }
        persist(next)
    }

    fun setDone(id: UUID, done: Boolean) = synchronized(ioLock) {
        val current = _book.value.deadlines.firstOrNull { it.id == id } ?: return@synchronized
        if (current.isDone == done) return@synchronized
        persist(_book.value.upserted(current.copy(isDone = done)))
    }

    fun toggleDone(id: UUID) = synchronized(ioLock) {
        val current = _book.value.deadlines.firstOrNull { it.id == id } ?: return@synchronized
        persist(_book.value.upserted(current.copy(isDone = !current.isDone)))
    }

    fun remove(id: UUID) = synchronized(ioLock) {
        val next = _book.value.removed(id)
        if (next == _book.value) return@synchronized
        persist(next)
    }

    fun reload() = synchronized(ioLock) {
        loadFromDisk()
    }

    fun dismissNotices() {
        _setAsideUnreadableFile.value = false
        _lastSaveFailed.value = false
    }

    private fun loadFromDisk() {
        if (!file.exists()) {
            _book.value = DeadlineBook()
            return
        }
        try {
            val bytes = file.readBytes()
            val obj = CoreJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
                ?: throw SerializationException("Expected JSON object in deadlines file")
            if (obj["deadlines"] !is JsonArray) {
                throw SerializationException("Expected 'deadlines' array in deadlines file")
            }
            _book.value = CoreJson.json.decodeFromJsonElement(DeadlineBook.serializer(), obj)
        } catch (_: Exception) {
            // Preserve the timestamp clock hook for deterministic tests while delegating to AppFiles.
            nowMillis()
            AppFiles.setAsideUnreadable(file)
            _setAsideUnreadableFile.value = true
            _book.value = DeadlineBook()
        }
    }

    private fun persist(next: DeadlineBook) {
        try {
            AppFiles.writeAtomically(file, next.fileData())
            _lastSaveFailed.value = false
        } catch (_: IOException) {
            _lastSaveFailed.value = true
        }
        _book.value = next
        onChanged?.invoke()
    }

    companion object {
        const val FILE_NAME = "deadlines.json"
        private val fileLocks = ConcurrentHashMap<String, Any>()

        private fun lockForFile(file: File): Any {
            val key = try {
                file.canonicalPath
            } catch (_: IOException) {
                file.absolutePath
            }
            return fileLocks.computeIfAbsent(key) { Any() }
        }

        fun forContext(
            context: Context,
            onChanged: (() -> Unit)? = null,
        ): DeadlineStore = DeadlineStore(
            dataDir = AppFiles.kitbagDir(context),
            onChanged = onChanged,
        )
    }
}
