package dev.kosuke.kitbag

import dev.kosuke.kitbag.backup.BackupFailure
import dev.kosuke.kitbag.backup.BackupManager
import dev.kosuke.kitbag.core.BackupArchive
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.home.LayoutStore
import dev.kosuke.kitbag.home.TodaySection
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException

class BackupManagerTests {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun exportAndRestoreRoundTripPreservesDataAndExcludesSecretsAndCache() {
        val kitbagDir = tempDir.resolve("kitbag").toFile().apply { mkdirs() }
        val backupsDir = tempDir.resolve("safety").toFile()
        val storage = InMemoryKeyValueStore()
        var currentNow = Instant.parse("2026-11-28T10:15:30Z")

        val manager = BackupManager(
            kitbagDir = kitbagDir,
            storage = storage,
            safetySnapshotsDir = backupsDir,
            nowProvider = { currentNow },
            zoneProvider = { ZoneOffset.UTC },
        )

        val timetablesJson = """{"timetables":[{"id":"${UUID.randomUUID()}","title":"2026 Spring","courses":[]}]}"""
        val deadlinesJson = """{"deadlines":[]}"""
        val notesJson = """{"notes":[]}"""
        val gradeScalesJson = """{"scales":[]}"""
        File(kitbagDir, "timetables.json").writeText(timetablesJson)
        File(kitbagDir, "deadlines.json").writeText(deadlinesJson)
        File(kitbagDir, "notes.json").writeText(notesJson)
        File(kitbagDir, "grade-scales.json").writeText(gradeScalesJson)

        // Excluded cache and subscription files
        File(kitbagDir, "weather-v3.json").writeText("""{"cached":true}""")
        File(kitbagDir, "subscriptions.json").writeText("""[{"id":"sub-1"}]""")
        File(kitbagDir, "subscription-events.json").writeText("""[]""")

        // Attachment under Attachments/<noteId>/<attachmentId>/<fileName>
        val noteId = UUID.randomUUID().toString()
        val attId = UUID.randomUUID().toString()
        val attBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val attFile = File(kitbagDir, "Attachments/$noteId/$attId/diagram.png").apply {
            parentFile?.mkdirs()
            writeBytes(attBytes)
        }

        // Included settings
        storage.putString("kitbag.theme", "slate")
        storage.putString("kitbag.language", "ja")
        storage.putString("weather.units", "metric")
        storage.putString("kitbag.style", "bento")
        // Excluded settings
        storage.putString(DataUseStore.KEY_USAGE, """{"months":{}}""")
        storage.putString("kitbag.backupFolderUri", "content://tree/primary%3ABackups")
        storage.putString("kitbag.backupFolderName", "Backups")
        storage.putString("kitbag.backupFolderLast", "2026-11-27T00:00:00Z")
        storage.putString("kitbag.snooze.abc", "2026-11-28T11:00:00Z")
        storage.putString("kitbag.secret.token", "must-not-export")

        val exportPath = tempDir.resolve("export.kitbag")
        val exportResult = manager.export(exportPath)
        assertTrue(exportPath.toFile().exists())
        assertEquals(5, exportResult.fileCount)

        val manifest = BackupArchive.manifest(exportPath)
        val entryPaths = manifest.entries.map { it.path }.toSet()
        assertTrue("data/timetables.json" in entryPaths)
        assertTrue("data/deadlines.json" in entryPaths)
        assertTrue("data/notes.json" in entryPaths)
        // Grading systems and settings travel as the iOS app keeps them.
        assertFalse("data/grade-scales.json" in entryPaths)
        assertTrue("attachments/$noteId/$attId/diagram.png" in entryPaths)
        assertTrue("settings.plist" in entryPaths)
        assertFalse("settings.json" in entryPaths)
        assertFalse(entryPaths.any { it.contains("weather-v3") })
        assertFalse(entryPaths.any { it.contains("subscriptions") })

        val summary = manager.inspect(exportPath)
        assertEquals(1, summary.attachmentCount)
        assertEquals(manifest.entries.size, summary.entryCount)

        // Mutate live state before restore
        File(kitbagDir, "timetables.json").writeText("""{"timetables":[{"id":"${UUID.randomUUID()}","title":"Live Changed","courses":[]}]}""")
        attFile.delete()
        storage.putString("kitbag.theme", "paper")
        storage.putString("kitbag.language", "en")
        storage.putString(DataUseStore.KEY_USAGE, """{"months":{"2026-11":{"weather":999}}}""")
        storage.putString("kitbag.backupFolderUri", "content://tree/current-device")

        currentNow = Instant.parse("2026-11-28T12:34:56Z")
        val restoreResult = manager.restore(exportPath)

        // Safety snapshot exists and contains the mutated pre-restore state
        assertTrue(restoreResult.safetySnapshot.exists())
        assertEquals("Before restore 2026-11-28 12.34.56.kitbag", restoreResult.safetySnapshot.name)
        val safetyUnpack = tempDir.resolve("safety-check")
        BackupArchive.unpack(restoreResult.safetySnapshot.toPath(), safetyUnpack)
        assertTrue(safetyUnpack.resolve("data/timetables.json").toFile().readText().contains("Live Changed"))

        // Live data and attachment restored
        // Written in today's form, so the text differs while the terms are the same.
        fun library(json: String) = CoreJson.json.decodeFromString(TimetableLibrary.serializer(), json)
        assertEquals(library(timetablesJson), library(File(kitbagDir, "timetables.json").readText()))
        assertArrayEquals(attBytes, File(kitbagDir, "Attachments/$noteId/$attId/diagram.png").readBytes())

        // Included settings restored
        assertEquals("slate", storage.getString("kitbag.theme"))
        assertEquals("ja", storage.getString("kitbag.language"))
        assertEquals("metric", storage.getString("weather.units"))
        assertEquals("bento", storage.getString("kitbag.style"))

        // Excluded device-specific settings preserved untouched
        assertEquals("""{"months":{"2026-11":{"weather":999}}}""", storage.getString(DataUseStore.KEY_USAGE))
        assertEquals("content://tree/current-device", storage.getString("kitbag.backupFolderUri"))
        assertNull(
            safetyUnpack.resolve("settings.plist").toFile().readText().takeIf { it.contains("must-not-export") },
        )
    }

    @Test
    fun restoreParsesIosSettingsPlistSafely() {
        val kitbagDir = tempDir.resolve("kitbag-ios").toFile().apply { mkdirs() }
        val storage = InMemoryKeyValueStore()
        val manager = BackupManager(
            kitbagDir = kitbagDir,
            storage = storage,
            safetySnapshotsDir = tempDir.resolve("safety-ios").toFile(),
            nowProvider = { Instant.parse("2026-11-28T14:00:00Z") },
            zoneProvider = { ZoneOffset.UTC },
        )

        val placeJson = """{"name":"Sendai","latitude":38.2682,"longitude":140.8694}"""
        val placeBase64 = Base64.getEncoder().encodeToString(placeJson.toByteArray(Charsets.UTF_8))
        val plistXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            <plist version="1.0">
            <dict>
                <key>kitbag.theme</key>
                <string>chalk</string>
                <key>kitbag.language</key>
                <string>ja</string>
                <key>weather.place</key>
                <data>$placeBase64</data>
                <key>kitbag.dataUse.usage</key>
                <string>should-be-ignored</string>
            </dict>
            </plist>
        """.trimIndent()

        val srcDir = tempDir.resolve("ios-src").toFile().apply { mkdirs() }
        val ttFile = File(srcDir, "timetables.json").apply { writeText("""{"timetables":[]}""") }
        val plistFile = File(srcDir, "settings.plist").apply { writeText(plistXml) }

        val archivePath = tempDir.resolve("ios-v085.kitbag")
        BackupArchive.write(
            files = listOf(
                "data/timetables.json" to ttFile.toPath(),
                "settings.plist" to plistFile.toPath(),
            ),
            createdAt = Instant.parse("2026-11-22T09:00:00Z"),
            to = archivePath,
        )

        storage.putString(DataUseStore.KEY_USAGE, """{"months":{"2026-11":{"weather":42}}}""")
        manager.restore(archivePath)

        assertEquals("chalk", storage.getString("kitbag.theme"))
        assertEquals("ja", storage.getString("kitbag.language"))
        assertEquals(placeJson, storage.getString("weather.place"))
        assertEquals("""{"months":{"2026-11":{"weather":42}}}""", storage.getString(DataUseStore.KEY_USAGE))
    }

    @Test
    fun restoreReadsTodayLayoutAndGradingSystemsFromAnIosBackup() {
        val kitbagDir = tempDir.resolve("kitbag-from-ios").toFile().apply { mkdirs() }
        val storage = InMemoryKeyValueStore()
        val manager = BackupManager(
            kitbagDir = kitbagDir,
            storage = storage,
            safetySnapshotsDir = tempDir.resolve("safety-from-ios").toFile(),
        )
        val section = TodaySection.entries.first()
        fun data(json: String) = Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
        val layout = data("""{"order":[],"hidden":["${section.rawValue}"]}""")
        val scales = data("""[{"id":"my-scale","name":"Mine","grades":[{"label":"A","points":4,"earnsCredit":true}]}]""")
        val plistFile = tempDir.resolve("settings.plist").toFile().apply {
            writeText(
                """<?xml version="1.0" encoding="UTF-8"?><plist version="1.0"><dict>""" +
                    "<key>kitbag.layout.sections</key><data>$layout</data>" +
                    "<key>kitbag.customGradeScales</key><data>$scales</data>" +
                    "</dict></plist>",
            )
        }
        val archive = tempDir.resolve("from-ios.kitbag")
        BackupArchive.write(files = listOf("settings.plist" to plistFile.toPath()), to = archive)

        manager.restore(archive)

        assertTrue(LayoutStore(storage).isSectionHidden(section))
        val gradeScales = GradeScaleStore(
            storage = storage,
            file = File(kitbagDir, "grade-scales.json"),
            termsProvider = { emptyList() },
        )
        assertTrue(gradeScales.allSelectableScales().any { it.id == "my-scale" })
        assertNull(storage.getString("kitbag.layout.sections"))
        assertNull(storage.getString("kitbag.customGradeScales"))
    }

    @Test
    fun restoreReadsSettingsWithAParserThatRefusesXIncludeAsAndroidsDoes() {
        val kitbagDir = tempDir.resolve("kitbag").toFile().apply { mkdirs() }
        val storage = InMemoryKeyValueStore()
        val manager = BackupManager(
            kitbagDir = kitbagDir,
            storage = storage,
            safetySnapshotsDir = tempDir.resolve("safety").toFile(),
            nowProvider = { Instant.parse("2026-11-28T10:15:30Z") },
            zoneProvider = { ZoneOffset.UTC },
        )
        File(kitbagDir, "notes.json").writeText("""{"notes":[]}""")
        storage.putString("kitbag.theme", "slate")
        val backup = tempDir.resolve("full.kitbag")
        manager.export(backup)
        storage.putString("kitbag.theme", "ivory")

        val property = "javax.xml.parsers.DocumentBuilderFactory"
        AndroidLikeDocumentBuilderFactory.delegate = DocumentBuilderFactory.newInstance()
        val before = System.setProperty(property, AndroidLikeDocumentBuilderFactory::class.java.name)
        try {
            manager.restore(backup)
        } finally {
            if (before == null) System.clearProperty(property) else System.setProperty(property, before)
        }

        assertEquals("slate", storage.getString("kitbag.theme"))
    }

    @Test
    fun restoreRejectsUnexpectedOrCorruptArchivesWithoutTouchingLiveData() {
        val kitbagDir = tempDir.resolve("kitbag-safe").toFile().apply { mkdirs() }
        val safetyDir = tempDir.resolve("safety-none").toFile()
        val storage = InMemoryKeyValueStore().apply {
            putString("kitbag.theme", "paper")
        }
        val originalTimetable = """{"timetables":[{"id":"${UUID.randomUUID()}","title":"Keep","courses":[]}]}"""
        File(kitbagDir, "timetables.json").writeText(originalTimetable)

        val manager = BackupManager(
            kitbagDir = kitbagDir,
            storage = storage,
            safetySnapshotsDir = safetyDir,
        )

        // 1. Unexpected archive path
        val badSrc = File(tempDir.toFile(), "unexpected.txt").apply { writeText("nope") }
        val unexpectedArchive = tempDir.resolve("unexpected.kitbag")
        BackupArchive.write(
            files = listOf("evil/unexpected.txt" to badSrc.toPath()),
            to = unexpectedArchive,
        )
        assertThrows(BackupFailure::class.java) {
            manager.restore(unexpectedArchive)
        }

        // 2. Corrupt JSON inside data/notes.json
        val corruptNotes = File(tempDir.toFile(), "corrupt-notes.json").apply { writeText("{not-json") }
        val corruptArchive = tempDir.resolve("corrupt.kitbag")
        BackupArchive.write(
            files = listOf("data/notes.json" to corruptNotes.toPath()),
            to = corruptArchive,
        )
        assertThrows(BackupFailure::class.java) {
            manager.restore(corruptArchive)
        }

        // 3. Random non-backup file
        val randomFile = tempDir.resolve("random.bin").toFile().apply { writeText("hello world") }
        assertThrows(BackupFailure::class.java) {
            manager.restore(randomFile.toPath())
        }

        // Live data & settings must remain completely untouched
        assertEquals(originalTimetable, File(kitbagDir, "timetables.json").readText())
        assertEquals("paper", storage.getString("kitbag.theme"))
        assertTrue(manager.listSafetySnapshots().isEmpty())
    }

    @Test
    fun safetySnapshotsNeverOverwriteWhenRestoringTwiceInSameSecond() {
        val kitbagDir = tempDir.resolve("kitbag-dup").toFile().apply { mkdirs() }
        val safetyDir = tempDir.resolve("safety-dup").toFile()
        val storage = InMemoryKeyValueStore()
        val fixedNow = Instant.parse("2026-11-28T16:00:00Z")

        val manager = BackupManager(
            kitbagDir = kitbagDir,
            storage = storage,
            safetySnapshotsDir = safetyDir,
            nowProvider = { fixedNow },
            zoneProvider = { ZoneOffset.UTC },
        )

        File(kitbagDir, "timetables.json").writeText("""{"timetables":[]}""")
        val archive = tempDir.resolve("snap.kitbag")
        manager.export(archive)

        val first = manager.restore(archive)
        val second = manager.restore(archive)

        assertNotEquals(first.safetySnapshot.name, second.safetySnapshot.name)
        assertTrue(first.safetySnapshot.exists())
        assertTrue(second.safetySnapshot.exists())
        assertEquals(2, manager.listSafetySnapshots().size)
    }
}

/** The parts of Android's XML parser factory that differ from the JDK's: it throws where the JDK quietly agrees. */
class AndroidLikeDocumentBuilderFactory : DocumentBuilderFactory() {
    override fun newDocumentBuilder(): DocumentBuilder = delegate.newDocumentBuilder()

    override fun setAttribute(name: String, value: Any) = delegate.setAttribute(name, value)

    override fun getAttribute(name: String): Any = delegate.getAttribute(name)

    override fun setFeature(name: String, value: Boolean) = throw ParserConfigurationException(name)

    override fun getFeature(name: String): Boolean = false

    override fun setXIncludeAware(state: Boolean) = throw UnsupportedOperationException("XInclude")

    companion object {
        lateinit var delegate: DocumentBuilderFactory
    }
}
