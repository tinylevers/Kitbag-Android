package dev.kosuke.kitbag.support

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * Atomic file write and corrupt-file set-aside helpers for Kitbag's private app storage.
 */
object AppFiles {
    private const val STORAGE_DIR_NAME = "kitbag"
    private const val TIMETABLES_FILE_NAME = "timetables.json"
    private const val LEGACY_TIMETABLE_FILE_NAME = "timetable.json"
    private const val GRADE_SCALES_FILE_NAME = "grade-scales.json"

    private val timestampFormatter: DateTimeFormatter = DateTimeFormatter
        .ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)
        .withZone(ZoneId.systemDefault())

    fun kitbagDir(context: Context): File =
        File(context.filesDir, STORAGE_DIR_NAME).apply { mkdirs() }

    fun timetablesFile(context: Context): File =
        File(kitbagDir(context), TIMETABLES_FILE_NAME)

    fun legacyTimetableFile(context: Context): File =
        File(kitbagDir(context), LEGACY_TIMETABLE_FILE_NAME)

    fun gradeScalesFile(context: Context): File =
        File(kitbagDir(context), GRADE_SCALES_FILE_NAME)

    /**
     * Writes [bytes] to a temporary sibling file, flushes/syncs, and atomically replaces [target].
     */
    fun writeAtomically(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: File(".")
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val tempFile = File(parent, ".${target.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(tempFile).use { stream ->
                stream.write(bytes)
                stream.flush()
                try {
                    stream.fd.sync()
                } catch (_: IOException) {
                    // Some filesystems do not support fsync; close still flushes userspace buffers.
                }
            }
            moveReplacing(tempFile, target)
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun unreadableNotice(file: File) = File(file.parentFile, "${file.name}.unreadable-notice")

    /**
     * Whether [file] was set aside and the user has not dismissed the message yet. The note is on disk because a
     * widget, a reminder or a background job may be what finds the damage.
     */
    fun hasUnreadableNotice(file: File): Boolean = unreadableNotice(file).exists()

    fun clearUnreadableNotice(file: File) {
        unreadableNotice(file).delete()
    }

    /**
     * Moves an unreadable [file] to `<stem>.unreadable-<timestamp>.<ext>` in the same directory
     * without overwriting any previously quarantined file.
     */
    fun setAsideUnreadable(file: File): File? {
        if (!file.exists()) return null
        val parent = file.parentFile ?: File(".")
        val name = file.name
        val dotIndex = name.lastIndexOf('.')
        val stem = if (dotIndex > 0) name.substring(0, dotIndex) else name
        val ext = if (dotIndex > 0 && dotIndex < name.length - 1) {
            name.substring(dotIndex + 1)
        } else {
            ""
        }
        val stamp = timestampFormatter.format(Instant.now())
        var attempt = 0
        while (true) {
            val suffix = if (attempt == 0) stamp else "$stamp-$attempt"
            val candidateName = if (ext.isNotEmpty()) {
                "$stem.unreadable-$suffix.$ext"
            } else {
                "$stem.unreadable-$suffix"
            }
            val candidate = File(parent, candidateName)
            if (!candidate.exists()) {
                try {
                    Files.move(file.toPath(), candidate.toPath())
                    runCatching { unreadableNotice(file).createNewFile() }
                    return candidate
                } catch (_: FileAlreadyExistsException) {
                    // Another file was created concurrently; try next unique suffix.
                } catch (_: NoSuchFileException) {
                    return null
                }
            }
            attempt++
        }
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
}
