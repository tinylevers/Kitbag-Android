package dev.kosuke.kitbag

import dev.kosuke.kitbag.backup.BackupManager
import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.calendar.NotificationPreferencesStore
import dev.kosuke.kitbag.core.BackupArchive
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.DataUseSettings
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.DeadlineKind
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.NoteBook
import dev.kosuke.kitbag.core.NotificationPreferences
import dev.kosuke.kitbag.core.Place
import dev.kosuke.kitbag.core.RefreshChoice
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.home.LayoutStore
import dev.kosuke.kitbag.home.ModuleId
import dev.kosuke.kitbag.home.TodaySection
import dev.kosuke.kitbag.notes.NoteStore
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import dev.kosuke.kitbag.theme.ThemeStore
import dev.kosuke.kitbag.timetable.TimetableStore
import dev.kosuke.kitbag.weather.WeatherStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Data moving between this app and the iOS app. `ios/backup.kitbag` was written by the iOS app's own code from invented
 * data (`tools/ios-interop/run.sh`), which also reads back what the tests below write.
 */
class IosBackupTests {

    @TempDir
    lateinit var tempDir: Path

    private val interopOut: File? = System.getenv("KITBAG_INTEROP_OUT")?.let(::File)

    private class Phone(root: Path) {
        val dir: File = root.resolve("kitbag").toFile().apply { mkdirs() }
        val storage = InMemoryKeyValueStore()
        val manager = BackupManager(kitbagDir = dir, storage = storage, safetySnapshotsDir = root.resolve("safety").toFile())

        fun library(): TimetableLibrary =
            CoreJson.json.decodeFromString(TimetableLibrary.serializer(), File(dir, "timetables.json").readText())

        fun deadlines(): DeadlineBook =
            CoreJson.json.decodeFromString(DeadlineBook.serializer(), File(dir, "deadlines.json").readText())

        fun notes(): NoteBook = NoteBook.fromFileData(File(dir, "notes.json").readBytes())

        fun scales(): List<GradeScale> = GradeScaleStore(storage, File(dir, "grade-scales.json")).scales.value
    }

    private fun iosBackup(): Path {
        val target = tempDir.resolve("ios.kitbag")
        javaClass.getResourceAsStream("/ios/backup.kitbag")!!.use {
            Files.copy(it, target, StandardCopyOption.REPLACE_EXISTING)
        }
        return target
    }

    @Test
    fun restoresEverythingTheIosAppWrote() {
        val phone = Phone(tempDir.resolve("phone"))
        phone.manager.restore(iosBackup())

        assertEquals(listOf(2, 2), phone.library().timetables.map { it.courses.size })
        assertEquals(4, phone.deadlines().deadlines.size)
        val notes = phone.notes().notes
        assertEquals(2, notes.size)
        val attachments = notes.flatMap { note -> note.attachments.map { note to it } }
        assertEquals(2, attachments.size)
        for ((note, attachment) in attachments) {
            val file = NoteStore(phone.dir).attachmentFile(note.id, attachment)
            assertEquals(attachment.byteCount, file.length(), attachment.name)
        }
        assertEquals(listOf("custom-1"), phone.scales().map { it.id })

        val storage = phone.storage
        assertEquals("slate", ThemeStore(storage).themeId.value.rawValue)
        assertEquals("custom-1", storage.getString(GradeScaleStore.KEY_CHOSEN))
        assertEquals("ja", storage.getString("kitbag.language"))
        assertEquals("metric", storage.getString(WeatherStore.UNITS_KEY))
        val place = CoreJson.json.decodeFromString(Place.serializer(), storage.getString(WeatherStore.PLACE_KEY)!!)
        assertEquals("Sendai", place.name)

        val layout = LayoutStore(storage)
        assertEquals(listOf(ModuleId.NOTES, ModuleId.CALENDAR), layout.orderedTools.value.take(2))
        assertTrue(layout.isToolHidden(ModuleId.GPA))
        assertTrue(layout.isSectionHidden(TodaySection.WEATHER))

        val preferences = NotificationPreferencesStore(storage).preferences.value
        assertEquals(2, preferences.followUpDays)
        assertEquals(TimeOfDay.of(8, 30), preferences.allDayTime)
        assertFalse(preferences.signatureEnabled)
        assertTrue(preferences.quietHoursEnabled)

        val dataUse = CoreJson.json.decodeFromString(
            DataUseSettings.serializer(),
            storage.getString(DataUseStore.KEY_SETTINGS)!!,
        )
        assertEquals(RefreshChoice.EVERY_15_MINUTES, dataUse.weatherOnWiFi)
        assertEquals(25_000_000L, dataUse.monthlyMobileLimit)
    }

    @Test
    fun writesBackTheSameEntriesAndSettingsAsTheIosApp() {
        val ios = iosBackup()
        val phone = Phone(tempDir.resolve("phone"))
        phone.manager.restore(ios)

        val out = interopOut?.toPath()?.resolve("round-trip.kitbag") ?: tempDir.resolve("round-trip.kitbag")
        phone.manager.export(out)

        assertEquals(paths(ios), paths(out))
        assertEquals(plistKeys(ios), plistKeys(out))

        // A second restore of what was written gives the same data. (The JSON of a setting may be ordered differently,
        // so the settings are compared as JSON.)
        val other = Phone(tempDir.resolve("other"))
        other.manager.restore(out)
        assertEquals(phone.library(), other.library())
        assertEquals(phone.deadlines(), other.deadlines())
        assertEquals(phone.notes(), other.notes())
        assertEquals(phone.scales(), other.scales())
        assertEquals(asJson(phone.storage.allEntries()), asJson(other.storage.allEntries()))
    }

    @Test
    fun whatIsMadeOnAndroidHasNoFractionsOfASecondAndNoFilesTheIosAppRefuses() {
        val phone = Phone(tempDir.resolve("phone"))
        val timetables = TimetableStore(File(phone.dir, "timetables.json"))
        val term = Timetable(title = "2027 Spring")
        timetables.upsertTerm(term)

        // As written by version 0.1.8, with fractions of a second.
        val noteId = UUID.randomUUID().toString().uppercase()
        File(phone.dir, "notes.json").writeText(
            """{"version":1,"notes":[{"id":"$noteId","body":"Old note","isPinned":false,""" +
                """"createdAt":"2026-12-01T10:00:00.123456Z","modifiedAt":"2026-12-01T10:00:00.5Z","attachments":[]}]}""",
        )
        val deadlines = DeadlineStore(phone.dir)
        deadlines.add(Deadline(title = "Essay", kind = DeadlineKind.ASSIGNMENT, date = LocalDate(2027, 3, 1)))

        val layout = LayoutStore(phone.storage)
        layout.setSectionHidden(TodaySection.PINNED_NOTES, true)
        layout.setSectionHidden(TodaySection.PINNED_NOTES, false)
        NotificationPreferencesStore(phone.storage).update { it.copy(classesEnabled = true) }
        GradeScaleStore(phone.storage, File(phone.dir, "grade-scales.json")).upsert(
            GradeScale(id = "mine", grades = listOf(GradeScale.Grade("P", null, earnsCredit = true))),
        )
        ThemeStore(phone.storage)
        phone.storage.putString(
            WeatherStore.PLACE_KEY,
            CoreJson.json.encodeToString(Place.serializer(), Place(name = "Sendai", latitude = 38.27, longitude = 140.87)),
        )
        // Device-only state stays out.
        phone.storage.putString("kitbag.route", "notes")

        val out = interopOut?.toPath()?.resolve("made-on-android.kitbag") ?: tempDir.resolve("android.kitbag")
        phone.manager.export(out)

        assertEquals(
            setOf("data/timetables.json", "data/deadlines.json", "data/notes.json", "settings.plist"),
            paths(out),
        )
        assertEquals(0, BackupArchive.manifest(out).createdAt.nano)
        assertFalse(Regex("\"createdAt\":\"[^\"]*\\.").containsMatchIn(header(out)))
        val unpacked = tempDir.resolve("unpacked")
        BackupArchive.unpack(out, unpacked)
        assertFalse(Regex("At\"\\s*:\\s*\"[^\"]*\\.").containsMatchIn(unpacked.resolve("data/notes.json").toFile().readText()))
        assertFalse("kitbag.route" in plistKeys(out))
        assertTrue("kitbag.customGradeScales" in plistKeys(out))
    }

    private fun asJson(entries: Map<String, Any>): Map<String, Any> = entries.mapValues { (_, value) ->
        val text = value as? String
        if (text != null && text.startsWith("{")) CoreJson.json.parseToJsonElement(text) else value
    }

    private fun paths(backup: Path): Set<String> = BackupArchive.manifest(backup).entries.map { it.path }.toSet()

    private fun header(backup: Path): String = backup.toFile().readBytes().toString(Charsets.UTF_8)

    private fun plistKeys(backup: Path): Set<String> {
        val folder = Files.createTempDirectory(tempDir, "plist")
        BackupArchive.unpack(backup, folder)
        val text = folder.resolve("settings.plist").toFile().readText()
        return Regex("<key>([^<]+)</key>").findAll(text).map { it.groupValues[1] }.toSet()
    }
}
