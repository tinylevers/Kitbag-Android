package dev.kosuke.kitbag.notes

import android.content.Context
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.Note
import dev.kosuke.kitbag.core.NoteAttachment
import dev.kosuke.kitbag.core.NoteBook
import dev.kosuke.kitbag.support.AppFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.util.Locale
import java.util.UUID

/**
 * Persistent store for [NoteBook] with debounced body saves, empty-note pruning,
 * canonical-path-guarded file attachments under `Attachments/<noteId>/`, and
 * non-overwriting quarantine via [AppFiles.setAsideUnreadable].
 */
class NoteStore(
    private val dataDir: File,
    private val debounceMillis: Long = DEBOUNCE_MILLIS,
    private val nowProvider: () -> Instant = { Instant.now() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val stateLock = Any()
    private val file = File(dataDir, FILE_NAME)
    private var debounceJob: Job? = null

    private val _book = MutableStateFlow(NoteBook())
    val book: StateFlow<NoteBook> = _book.asStateFlow()

    private val _setAsideUnreadableFile = MutableStateFlow(false)
    val setAsideUnreadableFile: StateFlow<Boolean> = _setAsideUnreadableFile.asStateFlow()

    private val _lastSaveFailed = MutableStateFlow(false)
    val lastSaveFailed: StateFlow<Boolean> = _lastSaveFailed.asStateFlow()

    init {
        loadFromDisk()
        if (AppFiles.hasUnreadableNotice(file)) _setAsideUnreadableFile.value = true
    }

    /**
     * Creates a new note in memory only; empty notes are never written to `notes.json`.
     */
    fun create(courseId: UUID? = null): Note = synchronized(stateLock) {
        val now = nowProvider()
        val note = Note(
            courseID = courseId,
            createdAt = now,
            modifiedAt = now,
        )
        _book.value = _book.value.upserted(note)
        note
    }

    fun updateBody(id: UUID, body: String) {
        synchronized(stateLock) {
            val current = _book.value.note(id) ?: return
            if (current.body == body) return
            val updated = current.copy(
                body = body,
                modifiedAt = nowProvider(),
            )
            _book.value = _book.value.upserted(updated)
            scheduleDebouncedSaveLocked()
        }
    }

    fun setPinned(id: UUID, pinned: Boolean) {
        synchronized(stateLock) {
            val current = _book.value.note(id) ?: return
            if (current.isPinned == pinned) return
            _book.value = _book.value.upserted(current.copy(isPinned = pinned))
            cancelDebounceLocked()
            writeCurrentBookLocked()
        }
    }

    fun setCourse(id: UUID, courseId: UUID?) {
        synchronized(stateLock) {
            val current = _book.value.note(id) ?: return
            if (current.courseID == courseId) return
            _book.value = _book.value.upserted(current.copy(courseID = courseId))
            cancelDebounceLocked()
            writeCurrentBookLocked()
        }
    }

    fun remove(id: UUID) {
        synchronized(stateLock) {
            cancelDebounceLocked()
            _book.value = _book.value.removed(id)
            deleteRecursively(attachmentsFolder(id))
            writeCurrentBookLocked()
        }
    }

    fun finish(id: UUID) {
        synchronized(stateLock) {
            cancelDebounceLocked()
            val current = _book.value.note(id)
            if (current != null && current.isEmpty) {
                _book.value = _book.value.removed(id)
                deleteRecursively(attachmentsFolder(id))
            }
            writeCurrentBookLocked()
        }
    }

    fun saveNow() {
        synchronized(stateLock) {
            cancelDebounceLocked()
            writeCurrentBookLocked()
        }
    }

    fun reload() {
        synchronized(stateLock) {
            cancelDebounceLocked()
            loadFromDisk()
        }
    }

    fun dismissNotices() {
        AppFiles.clearUnreadableNotice(file)
        _setAsideUnreadableFile.value = false
        _lastSaveFailed.value = false
    }

    fun attachmentsFolder(noteId: UUID): File {
        val root = File(dataDir, ATTACHMENTS_DIR_NAME)
        return File(root, noteId.toString().uppercase(Locale.ROOT))
    }

    fun attachmentFile(noteId: UUID, attachment: NoteAttachment): File {
        val folder = attachmentsFolder(noteId)
        val rawStored = attachment.storedName
        validateRelativeAttachmentPath(rawStored)
        val candidate = File(folder, rawStored)
        val canonicalFolder = folder.canonicalFile
        val canonicalCandidate = candidate.canonicalFile
        val folderPrefix = canonicalFolder.path.let {
            if (it.endsWith(File.separator)) it else it + File.separator
        }
        require(canonicalCandidate.path.startsWith(folderPrefix)) {
            "Unsafe attachment path: $rawStored"
        }
        return canonicalCandidate
    }

    fun attachBytes(data: ByteArray, name: String, noteId: UUID): NoteAttachment? =
        attachStream(data.inputStream(), name, noteId)

    fun attachStream(inputStream: InputStream, name: String, noteId: UUID): NoteAttachment? {
        synchronized(stateLock) {
            _book.value.note(noteId) ?: return null
        }
        val displayName = sanitizeDisplayName(name)
        val attachmentId = UUID.randomUUID()
        val storedName = NoteAttachment.storedName(attachmentId, displayName)
        val provisional = NoteAttachment(
            id = attachmentId,
            name = displayName,
            storedName = storedName,
            byteCount = 0L,
            addedAt = nowProvider(),
        )
        val targetFile = try {
            attachmentFile(noteId, provisional)
        } catch (_: IllegalArgumentException) {
            return null
        }

        val parentDir = targetFile.parentFile ?: return null
        if (!parentDir.exists() && !parentDir.mkdirs()) {
            return null
        }
        val tempFile = File(parentDir, ".tmp-${UUID.randomUUID()}")
        val byteCount = try {
            var copied = 0L
            FileOutputStream(tempFile).use { out ->
                val buffer = ByteArray(STREAM_BUFFER_SIZE)
                while (true) {
                    val read = inputStream.read(buffer)
                    if (read < 0) break
                    if (read > 0) {
                        out.write(buffer, 0, read)
                        copied += read
                    }
                }
                out.flush()
                try {
                    out.fd.sync()
                } catch (_: IOException) {
                    // Filesystem may not support fsync.
                }
            }
            moveReplacing(tempFile, targetFile)
            copied
        } catch (_: IOException) {
            tempFile.delete()
            targetFile.delete()
            return null
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }

        val finalAttachment = provisional.copy(byteCount = byteCount)
        synchronized(stateLock) {
            val latest = _book.value.note(noteId)
            if (latest == null) {
                targetFile.delete()
                deleteRecursively(attachmentsFolder(noteId))
                return null
            }
            val updated = latest.copy(
                attachments = latest.attachments + finalAttachment,
                modifiedAt = nowProvider(),
            )
            _book.value = _book.value.upserted(updated)
            cancelDebounceLocked()
            writeCurrentBookLocked()
        }
        return finalAttachment
    }

    fun removeAttachment(attachmentId: UUID, noteId: UUID) {
        val removedAttachment: NoteAttachment? = synchronized(stateLock) {
            val current = _book.value.note(noteId) ?: return@synchronized null
            val target = current.attachments.firstOrNull { it.id == attachmentId } ?: return@synchronized null
            val remaining = current.attachments.filterNot { it.id == attachmentId }
            val updated = current.copy(
                attachments = remaining,
                modifiedAt = nowProvider(),
            )
            _book.value = _book.value.upserted(updated)
            cancelDebounceLocked()
            writeCurrentBookLocked()
            target
        }

        if (removedAttachment != null) {
            try {
                val fileToDelete = attachmentFile(noteId, removedAttachment)
                val noteFolder = attachmentsFolder(noteId).canonicalFile
                val parent = fileToDelete.parentFile?.canonicalFile
                fileToDelete.delete()
                if (parent != null && parent != noteFolder && parent.listFiles().isNullOrEmpty()) {
                    parent.delete()
                }
            } catch (_: IllegalArgumentException) {
                // Ignore unsafe path entries while removing metadata.
            }
        }
    }

    fun close() {
        saveNow()
        scope.cancel()
    }

    private fun scheduleDebouncedSaveLocked() {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(debounceMillis)
            synchronized(stateLock) {
                writeCurrentBookLocked()
            }
        }
    }

    private fun cancelDebounceLocked() {
        debounceJob?.cancel()
        debounceJob = null
    }

    private fun loadFromDisk() {
        if (!file.exists()) {
            _book.value = NoteBook()
            return
        }
        try {
            val bytes = file.readBytes()
            val obj = CoreJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
                ?: throw SerializationException("Expected JSON object in notes file")
            if (obj["notes"] !is JsonArray) {
                throw SerializationException("Expected 'notes' array in notes file")
            }
            _book.value = CoreJson.json.decodeFromJsonElement(NoteBook.serializer(), obj)
        } catch (_: Exception) {
            AppFiles.setAsideUnreadable(file)
            _setAsideUnreadableFile.value = true
            _book.value = NoteBook()
        }
    }

    private fun writeCurrentBookLocked() {
        val nonEmptyNotes = _book.value.notes.filterNot { it.isEmpty }
        if (!file.exists() && nonEmptyNotes.isEmpty()) {
            _lastSaveFailed.value = false
            return
        }
        val toPersist = NoteBook(notes = nonEmptyNotes)
        try {
            AppFiles.writeAtomically(file, toPersist.fileData())
            _lastSaveFailed.value = false
        } catch (_: IOException) {
            _lastSaveFailed.value = true
        }
    }

    private fun sanitizeDisplayName(rawName: String): String {
        val tail = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(CONTROL_CHARS_REGEX, "")
            .trim()
        if (tail.isEmpty() || tail == "." || tail == "..") return "file"
        val dotIndex = tail.lastIndexOf('.')
        val bounded = if (dotIndex > 0 && dotIndex < tail.length - 1) {
            val stem = tail.substring(0, dotIndex)
            val extWithDot = tail.substring(dotIndex)
            val extBytes = extWithDot.toByteArray(Charsets.UTF_8).size
            if (extBytes <= MAX_EXTENSION_BYTES) {
                val maxStemBytes = (MAX_FILENAME_BYTES - extBytes).coerceAtLeast(1)
                val truncatedStem = truncateUtf8ToMaxBytes(stem, maxStemBytes)
                if (truncatedStem.isEmpty()) "file" else truncatedStem + extWithDot
            } else {
                truncateUtf8ToMaxBytes(tail, MAX_FILENAME_BYTES)
            }
        } else {
            truncateUtf8ToMaxBytes(tail, MAX_FILENAME_BYTES)
        }
        return if (bounded.isEmpty() || bounded == "." || bounded == "..") "file" else bounded
    }

    private fun truncateUtf8ToMaxBytes(text: String, maxBytes: Int): String {
        if (text.toByteArray(Charsets.UTF_8).size <= maxBytes) return text
        val builder = StringBuilder(text.length)
        var usedBytes = 0
        var i = 0
        while (i < text.length) {
            val codePoint = Character.codePointAt(text, i)
            val charCount = Character.charCount(codePoint)
            val piece = text.substring(i, i + charCount)
            val pieceBytes = piece.toByteArray(Charsets.UTF_8).size
            if (usedBytes + pieceBytes > maxBytes) break
            builder.append(piece)
            usedBytes += pieceBytes
            i += charCount
        }
        return builder.toString()
    }

    private fun validateRelativeAttachmentPath(storedName: String) {
        require(storedName.isNotBlank()) { "Attachment path is empty" }
        require(!storedName.startsWith("/") && !storedName.contains('\\') && !storedName.contains('\u0000')) {
            "Unsafe attachment path: $storedName"
        }
        val segments = storedName.split('/')
        require(segments.none { it.isEmpty() || it == "." || it == ".." }) {
            "Unsafe attachment path segment: $storedName"
        }
    }

    private fun deleteRecursively(target: File) {
        if (!target.exists()) return
        if (target.isDirectory) {
            target.listFiles()?.forEach { child ->
                deleteRecursively(child)
            }
        }
        target.delete()
    }

    private fun moveReplacing(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: IOException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    companion object {
        const val FILE_NAME = "notes.json"
        const val ATTACHMENTS_DIR_NAME = "Attachments"
        const val DEBOUNCE_MILLIS = 600L
        private const val STREAM_BUFFER_SIZE = 16 * 1024
        private const val MAX_FILENAME_BYTES = 180
        private const val MAX_EXTENSION_BYTES = 32
        private val CONTROL_CHARS_REGEX = Regex("[\\u0000-\\u001F\\u007F]")

        fun forContext(context: Context): NoteStore = NoteStore(
            dataDir = AppFiles.kitbagDir(context),
        )
    }
}
