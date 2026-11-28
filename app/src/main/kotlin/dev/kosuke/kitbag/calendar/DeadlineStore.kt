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

/**
 * Atomic JSON store for [DeadlineBook] with non-overwriting quarantine via
 * [AppFiles.setAsideUnreadable] when an existing file cannot be parsed.
 */
class DeadlineStore(
    private val dataDir: File,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    var onChanged: (() -> Unit)? = null,
) {
    private val file = File(dataDir, FILE_NAME)

    private val _book = MutableStateFlow(DeadlineBook())
    val book: StateFlow<DeadlineBook> = _book.asStateFlow()

    private val _setAsideUnreadableFile = MutableStateFlow(false)
    val setAsideUnreadableFile: StateFlow<Boolean> = _setAsideUnreadableFile.asStateFlow()

    private val _lastSaveFailed = MutableStateFlow(false)
    val lastSaveFailed: StateFlow<Boolean> = _lastSaveFailed.asStateFlow()

    init {
        loadFromDisk()
    }

    @Synchronized
    fun upsert(deadline: Deadline) {
        persist(_book.value.upserted(deadline))
    }

    @Synchronized
    fun importDeadlines(deadlines: List<Deadline>) {
        if (deadlines.isEmpty()) return
        var next = _book.value
        for (deadline in deadlines) {
            next = next.upserted(deadline)
        }
        persist(next)
    }

    @Synchronized
    fun setDone(id: UUID, done: Boolean) {
        val current = _book.value.deadlines.firstOrNull { it.id == id } ?: return
        if (current.isDone == done) return
        persist(_book.value.upserted(current.copy(isDone = done)))
    }

    @Synchronized
    fun remove(id: UUID) {
        val next = _book.value.removed(id)
        if (next == _book.value) return
        persist(next)
    }

    @Synchronized
    fun reload() {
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
        _book.value = next
        try {
            AppFiles.writeAtomically(file, next.fileData())
            _lastSaveFailed.value = false
        } catch (_: IOException) {
            _lastSaveFailed.value = true
        }
        onChanged?.invoke()
    }

    companion object {
        const val FILE_NAME = "deadlines.json"

        fun forContext(
            context: Context,
            onChanged: (() -> Unit)? = null,
        ): DeadlineStore = DeadlineStore(
            dataDir = AppFiles.kitbagDir(context),
            onChanged = onChanged,
        )
    }
}
