package dev.kosuke.kitbag.timetable

import android.content.Context
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.GPAMode
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.support.AppFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistence store for [TimetableLibrary] supporting atomic writes, legacy single-term migration,
 * unreadable file quarantine, and JSON import/export.
 */
class TimetableStore(
    private val file: File,
    private val legacyFile: File? = null,
) {
    private val ioLock: Any
        get() = lockForFile(file)

    private val _library = MutableStateFlow(TimetableLibrary())
    val library: StateFlow<TimetableLibrary> = _library.asStateFlow()

    private val _setAsideUnreadableFile = MutableStateFlow(false)
    val setAsideUnreadableFile: StateFlow<Boolean> = _setAsideUnreadableFile.asStateFlow()

    private val _lastSaveFailed = MutableStateFlow(false)
    val lastSaveFailed: StateFlow<Boolean> = _lastSaveFailed.asStateFlow()

    init {
        synchronized(ioLock) {
            loadInitial()
            showPendingNotice()
        }
    }

    private fun showPendingNotice() {
        val damaged = listOfNotNull(file, legacyFile).any(AppFiles::hasUnreadableNotice)
        if (damaged) _setAsideUnreadableFile.value = true
    }

    private fun loadInitial() {
        if (file.exists()) {
            val loaded = decodeLibraryFile(file)
            if (loaded != null) {
                _library.value = loaded
                return
            }
            AppFiles.setAsideUnreadable(file)
            _setAsideUnreadableFile.value = true
            _library.value = TimetableLibrary()
            return
        }

        if (legacyFile != null && legacyFile.exists()) {
            val legacy = decodeSingleTimetableFile(legacyFile)
            if (legacy != null) {
                val migrated = TimetableLibrary(
                    timetables = listOf(legacy),
                    preferredID = legacy.id,
                )
                persist(migrated)
                return
            }
            AppFiles.setAsideUnreadable(legacyFile)
            _setAsideUnreadableFile.value = true
        }
        _library.value = TimetableLibrary()
    }

    fun dismissUnreadableNotice() {
        listOfNotNull(file, legacyFile).forEach(AppFiles::clearUnreadableNotice)
        _setAsideUnreadableFile.value = false
    }

    fun dismissSaveFailedNotice() {
        _lastSaveFailed.value = false
    }

    fun reload() = synchronized(ioLock) {
        loadInitial()
        showPendingNotice()
    }

    fun orderedTerms(): List<Timetable> = _library.value.ordered

    fun activeTerm(at: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Timetable? =
        _library.value.active(at, zone)

    fun term(id: UUID): Timetable? = _library.value.timetable(id)

    fun course(id: UUID): Course? =
        _library.value.timetables.firstNotNullOfOrNull { it.course(id) }

    fun termForCourse(courseId: UUID): Timetable? =
        _library.value.timetables.firstOrNull { it.course(courseId) != null }

    fun setPreferredTerm(id: UUID?) = updateLibrary { it.copy(preferredID = id) }

    fun upsertTerm(term: Timetable) = updateLibrary { it.upserted(term) }

    fun deleteTerm(termId: UUID) = updateLibrary { it.removed(termId) }

    fun upsertCourse(course: Course, termId: UUID) = synchronized(ioLock) {
        val existingTerm = term(termId) ?: return@synchronized
        val existingIdx = existingTerm.courses.indexOfFirst { it.id == course.id }
        val nextCourses = if (existingIdx >= 0) {
            existingTerm.courses.toMutableList().apply { set(existingIdx, course) }
        } else {
            existingTerm.courses + course
        }
        upsertTerm(existingTerm.copy(courses = nextCourses))
    }

    fun deleteCourse(courseId: UUID, termId: UUID) = synchronized(ioLock) {
        val existingTerm = term(termId) ?: return@synchronized
        val nextCourses = existingTerm.courses.filterNot { it.id == courseId }
        upsertTerm(existingTerm.copy(courses = nextCourses))
    }

    fun moveCourse(course: Course, fromTermId: UUID, toTermId: UUID) {
        if (fromTermId == toTermId) {
            upsertCourse(course, toTermId)
            return
        }
        updateLibrary { current ->
            val source = current.timetable(fromTermId)
            val destination = current.timetable(toTermId) ?: return@updateLibrary current
            var next = current
            if (source != null) {
                next = next.upserted(source.copy(courses = source.courses.filterNot { it.id == course.id }))
            }
            val existingIdx = destination.courses.indexOfFirst { it.id == course.id }
            val destCourses = if (existingIdx >= 0) {
                destination.courses.toMutableList().apply { set(existingIdx, course) }
            } else {
                destination.courses + course
            }
            next.upserted(destination.copy(courses = destCourses))
        }
    }

    fun setGrade(grade: String?, courseId: UUID, termId: UUID) = synchronized(ioLock) {
        val existingTerm = term(termId) ?: return@synchronized
        val target = existingTerm.course(courseId) ?: return@synchronized
        val normalized = grade?.trim()?.takeIf { it.isNotEmpty() }
        upsertCourse(target.copy(grade = normalized), termId)
    }

    fun setCourseGpaMode(mode: GPAMode, courseId: UUID, termId: UUID) = synchronized(ioLock) {
        val existingTerm = term(termId) ?: return@synchronized
        val target = existingTerm.course(courseId) ?: return@synchronized
        upsertCourse(target.copy(gpaMode = mode), termId)
    }

    fun setTermGradeScale(scaleId: String?, termId: UUID) = synchronized(ioLock) {
        val existingTerm = term(termId) ?: return@synchronized
        val canonical = scaleId?.let(GradeScale::canonicalID)
        upsertTerm(existingTerm.copy(gradeScaleID = canonical))
    }

    fun setTermCountsInCumulativeGpa(counts: Boolean, termId: UUID) = synchronized(ioLock) {
        val existingTerm = term(termId) ?: return@synchronized
        upsertTerm(existingTerm.copy(countsInCumulativeGPA = counts))
    }

    fun updateLibrary(transform: (TimetableLibrary) -> TimetableLibrary) = synchronized(ioLock) {
        persist(transform(_library.value))
    }

    /**
     * Imports a single [Timetable] or [TimetableLibrary] JSON payload and returns the primary imported term ID.
     */
    fun importJsonBytes(bytes: ByteArray): UUID {
        val text = bytes.toString(Charsets.UTF_8)
        val element = CoreJson.json.parseToJsonElement(text)
        val obj = element as? JsonObject
            ?: throw SerializationException("Expected JSON object in timetable import")

        if (obj.containsKey("timetables")) {
            if (obj["timetables"] !is JsonArray) {
                throw SerializationException("Expected 'timetables' array in timetable library")
            }
            val importedLibrary = CoreJson.json.decodeFromJsonElement(TimetableLibrary.serializer(), obj)
            if (importedLibrary.timetables.isEmpty()) {
                throw SerializationException("Imported timetable library contains no terms")
            }
            val resolvedPreferredId = importedLibrary.preferredID
                ?.takeIf { pref -> importedLibrary.timetables.any { it.id == pref } }
                ?: importedLibrary.timetables.first().id
            updateLibrary { current ->
                var next = current
                for (item in importedLibrary.timetables) {
                    next = next.upserted(item)
                }
                next.copy(preferredID = resolvedPreferredId)
            }
            return resolvedPreferredId
        }

        if (!obj.containsKey("courses") && !obj.containsKey("title") && !obj.containsKey("id")) {
            throw SerializationException("JSON object is not a valid Timetable")
        }
        val imported = CoreJson.json.decodeFromJsonElement(Timetable.serializer(), obj)
        updateLibrary { current ->
            current.upserted(imported).copy(preferredID = imported.id)
        }
        return imported.id
    }

    fun exportTermJsonBytes(termId: UUID): ByteArray? =
        term(termId)?.fileData()

    private fun persist(next: TimetableLibrary) {
        try {
            AppFiles.writeAtomically(file, next.fileData())
            _lastSaveFailed.value = false
        } catch (_: IOException) {
            _lastSaveFailed.value = true
        }
        _library.value = next
    }

    private fun decodeLibraryFile(source: File): TimetableLibrary? = try {
        val bytes = source.readBytes()
        val obj = CoreJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
            ?: return null
        if (obj["timetables"] !is JsonArray) return null
        CoreJson.json.decodeFromJsonElement(TimetableLibrary.serializer(), obj)
    } catch (_: Exception) {
        null
    }

    private fun decodeSingleTimetableFile(source: File): Timetable? = try {
        val bytes = source.readBytes()
        val obj = CoreJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
            ?: return null
        if (!obj.containsKey("courses") && !obj.containsKey("title") && !obj.containsKey("id")) {
            return null
        }
        CoreJson.json.decodeFromJsonElement(Timetable.serializer(), obj)
    } catch (_: Exception) {
        null
    }

    companion object {
        private val fileLocks = ConcurrentHashMap<String, Any>()

        private fun lockForFile(file: File): Any {
            val key = try {
                file.canonicalPath
            } catch (_: IOException) {
                file.absolutePath
            }
            return fileLocks.computeIfAbsent(key) { Any() }
        }

        fun forContext(context: Context): TimetableStore = TimetableStore(
            file = AppFiles.timetablesFile(context),
            legacyFile = AppFiles.legacyTimetableFile(context),
        )
    }
}
