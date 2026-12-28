package dev.kosuke.kitbag.backup

import android.content.Context
import dev.kosuke.kitbag.calendar.NotificationPreferencesStore
import dev.kosuke.kitbag.core.BackupArchive
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.DataUseSettings
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.HomeLayout
import dev.kosuke.kitbag.core.NoteBook
import dev.kosuke.kitbag.core.NotificationPreferences
import dev.kosuke.kitbag.core.Place
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.home.LayoutStore
import dev.kosuke.kitbag.settings.LanguageStore
import dev.kosuke.kitbag.support.AppFiles
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.KeyValueStore
import dev.kosuke.kitbag.theme.ThemeStore
import dev.kosuke.kitbag.weather.WeatherStore
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.EntityResolver
import org.xml.sax.InputSource
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Typed failure hierarchy for `.kitbag` archive inspection, export, and restore operations.
 */
sealed class BackupFailure(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class NotABackup : BackupFailure("Not a valid Kitbag backup archive")
    data class NewerVersion(val version: Int) : BackupFailure("Backup version $version is newer than supported")
    data class UnexpectedContent(val detail: String) : BackupFailure("Unexpected backup content: $detail")
    data class CorruptData(val detail: String) : BackupFailure("Corrupt backup data: $detail")
    data class IoError(val detail: String, override val cause: Throwable? = null) : BackupFailure(detail, cause)
}

/**
 * Summary returned after writing a `.kitbag` backup archive.
 */
data class ExportResult(
    val fileCount: Int,
    val byteCount: Long,
    val createdAt: Instant,
)

/**
 * Summary returned after inspecting a `.kitbag` archive header without unpacking it.
 */
data class BackupSummary(
    val createdAt: Instant,
    val entryCount: Int,
    val totalBytes: Long,
    val attachmentCount: Int,
)

/**
 * Summary returned after restoring a `.kitbag` archive and creating a pre-restore safety snapshot.
 */
data class RestoreResult(
    val safetySnapshot: File,
    val restoredAt: Instant,
    val restoredFiles: Int,
)

/**
 * Writes and restores `.kitbag` backups. A backup holds exactly what the iOS app writes, so that either app restores the
 * other's: `data/{timetables,deadlines,notes}.json`, `attachments/` and `settings.plist` with the iOS setting keys.
 * Backups made by versions up to 0.1.8 (`settings.json`, `data/grade-scales.json`) are still restored.
 */
class BackupManager(
    private val kitbagDir: File,
    private val storage: KeyValueStore,
    private val safetySnapshotsDir: File = File(kitbagDir, BACKUPS_DIR_NAME),
    private val nowProvider: () -> Instant = { Instant.now() },
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val ioLock: Any
        get() = lockForDir(kitbagDir)

    fun export(destination: Path): ExportResult = synchronized(ioLock) {
        exportLocked(destination)
    }

    private fun exportLocked(destination: Path): ExportResult {
        val createdAt = nowProvider()
        val staging = Files.createTempDirectory("kitbag-export-staging-")
        val parentDir = destination.toAbsolutePath().parent
        val tempArchive = if (parentDir != null) {
            Files.createDirectories(parentDir)
            parentDir.resolve(".${destination.fileName}.${UUID.randomUUID()}.tmp")
        } else {
            Files.createTempFile("kitbag-export-", ".tmp")
        }

        try {
            val files = ArrayList<Pair<String, Path>>()

            for (name in ARCHIVE_DATA_FILES) {
                val path = File(kitbagDir, name).toPath()
                if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    // Written again from what was read, so that a file from an earlier version has today's form.
                    val staged = staging.resolve(name)
                    Files.write(staged, canonicalData(name, Files.readAllBytes(path)))
                    files.add("data/$name" to staged)
                }
            }

            val attachmentsDir = File(kitbagDir, ATTACHMENTS_DIR_NAME)
            val attachmentsRoot = attachmentsDir.toPath()
            if (Files.exists(attachmentsRoot, LinkOption.NOFOLLOW_LINKS) &&
                Files.isDirectory(attachmentsRoot, LinkOption.NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(attachmentsRoot)
            ) {
                val attachmentEntries = ArrayList<Pair<String, Path>>()
                collectAttachments(attachmentsRoot, attachmentsRoot, attachmentEntries)
                attachmentEntries.sortBy { it.first }
                files.addAll(attachmentEntries)
            }

            val settings = staging.resolve(SETTINGS_PLIST_PATH)
            Files.write(settings, encodeSettingsPlistBytes())
            files.add(SETTINGS_PLIST_PATH to settings)

            BackupArchive.write(
                files = files,
                createdAt = createdAt,
                to = tempArchive,
            )

            moveReplacing(tempArchive, destination)
            val finalSize = Files.size(destination)
            return ExportResult(
                fileCount = files.size,
                byteCount = finalSize,
                createdAt = createdAt,
            )
        } catch (e: BackupFailure) {
            throw e
        } catch (e: BackupArchive.Failure) {
            throw mapArchiveFailure(e)
        } catch (e: IOException) {
            throw BackupFailure.IoError("Failed to export backup", e)
        } finally {
            deleteRecursively(staging.toFile())
            runCatching { Files.deleteIfExists(tempArchive) }
        }
    }

    fun inspect(backup: Path): BackupSummary {
        val manifest = try {
            BackupArchive.manifest(backup)
        } catch (e: BackupArchive.Failure) {
            throw mapArchiveFailure(e)
        } catch (e: IOException) {
            throw BackupFailure.IoError("Failed to inspect backup", e)
        }

        val seen = HashSet<String>(manifest.entries.size)
        var totalBytes = 0L
        var attachmentCount = 0
        for (entry in manifest.entries) {
            if (!isExpected(entry.path)) {
                throw BackupFailure.UnexpectedContent(entry.path)
            }
            if (!seen.add(entry.path)) {
                throw BackupFailure.UnexpectedContent("Duplicate entry: ${entry.path}")
            }
            totalBytes += entry.size
            if (entry.path.startsWith(ATTACHMENTS_ARCHIVE_PREFIX)) {
                attachmentCount++
            }
        }

        return BackupSummary(
            createdAt = manifest.createdAt,
            entryCount = manifest.entries.size,
            totalBytes = totalBytes,
            attachmentCount = attachmentCount,
        )
    }

    fun restore(backup: Path): RestoreResult = synchronized(ioLock) {
        val manifest = try {
            BackupArchive.manifest(backup)
        } catch (e: BackupArchive.Failure) {
            throw mapArchiveFailure(e)
        } catch (e: IOException) {
            throw BackupFailure.IoError("Failed to read backup", e)
        }

        val seen = HashSet<String>(manifest.entries.size)
        for (entry in manifest.entries) {
            if (!isExpected(entry.path)) {
                throw BackupFailure.UnexpectedContent(entry.path)
            }
            if (!seen.add(entry.path)) {
                throw BackupFailure.UnexpectedContent("Duplicate entry: ${entry.path}")
            }
        }

        val stagingDir = Files.createTempDirectory("kitbag-restore-")
        var stagedAttachmentsInKitbag: File? = null
        var oldAttachmentsBackup: File? = null
        var previousDataFiles: Map<String, ByteArray?>? = null
        try {
            try {
                BackupArchive.unpack(backup, stagingDir)
            } catch (e: BackupArchive.Failure) {
                throw mapArchiveFailure(e)
            } catch (e: IOException) {
                throw BackupFailure.IoError("Failed to unpack backup", e)
            }

            // Validate every unpacked data JSON against its domain store schema and settings BEFORE snapshot/live mutation.
            val stagedDataBytes = LinkedHashMap<String, ByteArray>()
            for (name in DATA_FILES) {
                val stagedFile = stagingDir.resolve("data/$name")
                if (Files.exists(stagedFile, LinkOption.NOFOLLOW_LINKS)) {
                    if (!Files.isRegularFile(stagedFile, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(stagedFile)) {
                        throw BackupFailure.UnexpectedContent("data/$name")
                    }
                    val bytes = try {
                        Files.readAllBytes(stagedFile)
                    } catch (e: IOException) {
                        throw BackupFailure.IoError("Failed to read staged data/$name", e)
                    }
                    validateDataFileSchema(name, bytes)
                    stagedDataBytes[name] = bytes
                }
            }

            val parsedSettings = LinkedHashMap<String, Any>()
            val stagedPlist = stagingDir.resolve(SETTINGS_PLIST_PATH)
            if (Files.exists(stagedPlist, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isRegularFile(stagedPlist, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(stagedPlist)) {
                    throw BackupFailure.UnexpectedContent(SETTINGS_PLIST_PATH)
                }
                val bytes = try {
                    Files.readAllBytes(stagedPlist)
                } catch (e: IOException) {
                    throw BackupFailure.IoError("Failed to read $SETTINGS_PLIST_PATH", e)
                }
                parsedSettings.putAll(parseSettingsPlist(bytes))
            }

            val stagedSettingsJson = stagingDir.resolve(SETTINGS_JSON_PATH)
            if (Files.exists(stagedSettingsJson, LinkOption.NOFOLLOW_LINKS)) {
                if (!Files.isRegularFile(stagedSettingsJson, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(stagedSettingsJson)) {
                    throw BackupFailure.UnexpectedContent(SETTINGS_JSON_PATH)
                }
                val bytes = try {
                    Files.readAllBytes(stagedSettingsJson)
                } catch (e: IOException) {
                    throw BackupFailure.IoError("Failed to read $SETTINGS_JSON_PATH", e)
                }
                parsedSettings.putAll(parseSettingsJson(bytes))
            }

            // The iOS app keeps the Today order and custom grading systems under settings keys of its own.
            parsedSettings.remove(IOS_KEY_TODAY_SECTIONS)?.let { parsedSettings[LayoutStore.KEY_SECTIONS] = it }
            val iosScales = parsedSettings.remove(IOS_KEY_GRADE_SCALES) as? String
            if (iosScales != null && GRADE_SCALES_FILE !in stagedDataBytes) {
                val bytes = iosScales.toByteArray(Charsets.UTF_8)
                validateDataFileSchema(GRADE_SCALES_FILE, bytes)
                stagedDataBytes[GRADE_SCALES_FILE] = bytes
            }

            // Create permanent pre-restore safety snapshot before modifying any live files or settings.
            val safetySnapshot = createSafetySnapshot()

            // Stage-copy attachments inside kitbagDir BEFORE mutating live DATA_FILES so any I/O failure aborts cleanly.
            kitbagDir.mkdirs()
            val stagedAttachments = stagingDir.resolve("attachments").toFile()
            if (stagedAttachments.exists() && stagedAttachments.isDirectory) {
                val target = File(kitbagDir, ".Attachments.new-${UUID.randomUUID()}")
                stagedAttachmentsInKitbag = target
                copyDirectoryContents(stagedAttachments, target)
            }

            // Capture previous live DATA_FILES bytes for atomic rollback if replacement or attachment swap fails.
            val capturedPrev = LinkedHashMap<String, ByteArray?>(DATA_FILES.size)
            for (name in DATA_FILES) {
                val liveFile = File(kitbagDir, name)
                capturedPrev[name] = if (liveFile.exists() && liveFile.isFile) liveFile.readBytes() else null
            }
            previousDataFiles = capturedPrev

            val liveAttachments = File(kitbagDir, ATTACHMENTS_DIR_NAME)
            try {
                for (name in DATA_FILES) {
                    val liveFile = File(kitbagDir, name)
                    val bytes = stagedDataBytes[name]
                    if (bytes != null) {
                        AppFiles.writeAtomically(liveFile, bytes)
                    } else if (liveFile.exists()) {
                        liveFile.delete()
                    }
                }

                if (liveAttachments.exists()) {
                    val backupDir = File(kitbagDir, ".Attachments.old-${UUID.randomUUID()}")
                    moveReplacing(liveAttachments.toPath(), backupDir.toPath())
                    oldAttachmentsBackup = backupDir
                }
                val stagedNew = stagedAttachmentsInKitbag
                if (stagedNew != null) {
                    moveReplacing(stagedNew.toPath(), liveAttachments.toPath())
                    stagedAttachmentsInKitbag = null
                }
            } catch (e: Exception) {
                // Roll back live DATA_FILES and Attachments/ before propagating.
                if (oldAttachmentsBackup != null && oldAttachmentsBackup.exists() && !liveAttachments.exists()) {
                    runCatching { moveReplacing(oldAttachmentsBackup.toPath(), liveAttachments.toPath()) }
                }
                for ((name, oldBytes) in capturedPrev) {
                    val liveFile = File(kitbagDir, name)
                    runCatching {
                        if (oldBytes != null) {
                            AppFiles.writeAtomically(liveFile, oldBytes)
                        } else if (liveFile.exists()) {
                            liveFile.delete()
                        }
                    }
                }
                throw if (e is BackupFailure) e else BackupFailure.IoError("Failed to replace live backup files", e)
            }

            // Replace included non-excluded settings keys only after all file swaps succeeded.
            for (existingKey in storage.allEntries().keys) {
                if (isIncludedSettingKey(existingKey)) {
                    storage.remove(existingKey)
                }
            }
            for ((key, value) in parsedSettings) {
                if (!isIncludedSettingKey(key)) continue
                when (value) {
                    is Boolean -> storage.putBoolean(key, value)
                    is String -> storage.putString(key, value)
                    is Set<*> -> {
                        val stringSet = value.filterIsInstance<String>().toSet()
                        storage.putStringSet(key, stringSet)
                    }
                    is Number -> storage.putString(key, value.toString())
                }
            }

            RestoreResult(
                safetySnapshot = safetySnapshot,
                restoredAt = nowProvider(),
                restoredFiles = manifest.entries.size,
            )
        } catch (e: BackupFailure) {
            throw e
        } catch (e: IOException) {
            throw BackupFailure.IoError("Failed to restore backup", e)
        } finally {
            stagedAttachmentsInKitbag?.let { deleteRecursively(it) }
            oldAttachmentsBackup?.let { deleteRecursively(it) }
            deleteRecursively(stagingDir.toFile())
        }
    }

    fun listSafetySnapshots(): List<File> {
        if (!safetySnapshotsDir.exists() || !safetySnapshotsDir.isDirectory) {
            return emptyList()
        }
        return safetySnapshotsDir
            .listFiles()
            ?.filter { it.isFile && it.name.endsWith(".$FILE_EXTENSION") }
            ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            .orEmpty()
    }

    private fun createSafetySnapshot(): File {
        if (!safetySnapshotsDir.exists() && !safetySnapshotsDir.mkdirs()) {
            throw BackupFailure.IoError("Could not create safety snapshot directory")
        }
        val stamp = SAFETY_FORMATTER.withZone(zoneProvider()).format(nowProvider())
        var attempt = 1
        while (true) {
            val fileName = if (attempt == 1) {
                "Before restore $stamp.$FILE_EXTENSION"
            } else {
                "Before restore $stamp ($attempt).$FILE_EXTENSION"
            }
            val candidate = File(safetySnapshotsDir, fileName)
            if (!candidate.exists()) {
                exportLocked(candidate.toPath())
                return candidate
            }
            attempt++
        }
    }

    private fun collectAttachments(
        root: Path,
        currentDir: Path,
        out: MutableList<Pair<String, Path>>,
    ) {
        val stream = try {
            Files.newDirectoryStream(currentDir)
        } catch (e: IOException) {
            throw BackupFailure.IoError("Failed to read attachments directory", e)
        }
        stream.use { dirStream ->
            for (child in dirStream) {
                if (Files.isSymbolicLink(child)) continue
                if (Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) {
                    collectAttachments(root, child, out)
                } else if (Files.isRegularFile(child, LinkOption.NOFOLLOW_LINKS)) {
                    val rel = root.relativize(child)
                    val segments = (0 until rel.nameCount).map { rel.getName(it).toString() }
                    if (segments.size >= 3 && segments.none { it.isEmpty() || it == "." || it == ".." }) {
                        val archivePath = ATTACHMENTS_ARCHIVE_PREFIX + segments.joinToString("/")
                        out.add(archivePath to child)
                    }
                }
            }
        }
    }

    /** The data file as this version writes it; a file that cannot be read is kept byte for byte. */
    private fun canonicalData(name: String, bytes: ByteArray): ByteArray = try {
        val text = bytes.toString(Charsets.UTF_8)
        when (name) {
            "timetables.json" -> CoreJson.json.decodeFromString(TimetableLibrary.serializer(), text).fileData()
            "deadlines.json" -> CoreJson.json.decodeFromString(DeadlineBook.serializer(), text).fileData()
            "notes.json" -> NoteBook.fromFileData(bytes).fileData()
            else -> bytes
        }
    } catch (_: Exception) {
        bytes
    }

    /** `settings.plist` with the keys and value types the iOS app uses. A choice never made is left out. */
    private fun encodeSettingsPlistBytes(): ByteArray {
        val values = sortedMapOf<String, String>()
        for (setting in SETTINGS) {
            val stored = storage.getString(setting.key) ?: continue
            val canonical = setting.canonical
            if (canonical == null) {
                values[setting.iosKey] = "<string>${escapeXml(stored)}</string>"
            } else {
                val json = runCatching { canonical(stored) }.getOrNull() ?: continue
                values[setting.iosKey] = dataElement(json)
            }
        }
        customScalesJson()?.let { values[IOS_KEY_GRADE_SCALES] = dataElement(it) }

        return buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" ")
            append("\"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n")
            append("<plist version=\"1.0\">\n<dict>\n")
            for ((key, element) in values) {
                append("\t<key>").append(escapeXml(key)).append("</key>\n\t").append(element).append('\n')
            }
            append("</dict>\n</plist>\n")
        }.toByteArray(Charsets.UTF_8)
    }

    private fun customScalesJson(): String? {
        val file = File(kitbagDir, GRADE_SCALES_FILE)
        if (!file.isFile) return null
        return runCatching {
            val element = CoreJson.json.parseToJsonElement(file.readText())
            val scales = (element as? JsonObject)?.get("scales") ?: element
            val list = CoreJson.json.decodeFromJsonElement(ListSerializer(GradeScale.serializer()), scales)
            CoreJson.json.encodeToString(ListSerializer(GradeScale.serializer()), list)
        }.getOrNull()
    }

    private fun dataElement(json: String): String =
        "<data>${Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))}</data>"

    private fun escapeXml(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun validateDataFileSchema(fileName: String, bytes: ByteArray) {
        val element = try {
            CoreJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw BackupFailure.CorruptData("Invalid JSON in data/$fileName: ${e.message}")
        }

        try {
            when (fileName) {
                "timetables.json" -> {
                    val obj = element as? JsonObject
                        ?: throw BackupFailure.CorruptData("Expected JSON object in data/timetables.json")
                    if (obj["timetables"] !is JsonArray) {
                        throw BackupFailure.CorruptData("Expected 'timetables' array in data/timetables.json")
                    }
                    CoreJson.json.decodeFromJsonElement(TimetableLibrary.serializer(), obj)
                }

                "deadlines.json" -> {
                    val obj = element as? JsonObject
                        ?: throw BackupFailure.CorruptData("Expected JSON object in data/deadlines.json")
                    if (obj["deadlines"] !is JsonArray) {
                        throw BackupFailure.CorruptData("Expected 'deadlines' array in data/deadlines.json")
                    }
                    CoreJson.json.decodeFromJsonElement(DeadlineBook.serializer(), obj)
                }

                "notes.json" -> {
                    val obj = element as? JsonObject
                        ?: throw BackupFailure.CorruptData("Expected JSON object in data/notes.json")
                    if (obj["notes"] !is JsonArray) {
                        throw BackupFailure.CorruptData("Expected 'notes' array in data/notes.json")
                    }
                    CoreJson.json.decodeFromJsonElement(NoteBook.serializer(), obj)
                }

                "grade-scales.json" -> {
                    when (element) {
                        is JsonArray -> {
                            CoreJson.json.decodeFromJsonElement(ListSerializer(GradeScale.serializer()), element)
                        }
                        is JsonObject -> {
                            val scales = element["scales"] as? JsonArray
                                ?: throw BackupFailure.CorruptData("Expected 'scales' array in data/grade-scales.json")
                            val versionElem = element["version"]
                            if (versionElem != null && versionElem !is JsonNull) {
                                val versionPrim = versionElem as? JsonPrimitive
                                if (versionPrim == null || versionPrim.isString || versionPrim.intOrNull == null) {
                                    throw BackupFailure.CorruptData("Invalid 'version' in data/grade-scales.json")
                                }
                            }
                            CoreJson.json.decodeFromJsonElement(ListSerializer(GradeScale.serializer()), scales)
                        }
                        else -> throw BackupFailure.CorruptData("Expected JSON object or array in data/grade-scales.json")
                    }
                }
            }
        } catch (e: BackupFailure) {
            throw e
        } catch (e: Exception) {
            throw BackupFailure.CorruptData("Invalid schema in data/$fileName: ${e.message}")
        }
    }

    private fun parseSettingsJson(bytes: ByteArray): Map<String, Any> {
        val root = try {
            CoreJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw BackupFailure.CorruptData("Invalid settings.json: ${e.message}")
        }
        val obj = root as? JsonObject
            ?: throw BackupFailure.CorruptData("Expected JSON object in settings.json")

        val result = LinkedHashMap<String, Any>()
        for ((key, value) in obj) {
            when (value) {
                is JsonNull -> Unit
                is JsonPrimitive -> {
                    val decoded: Any? = when {
                        value.isString -> value.content
                        value.booleanOrNull != null -> value.booleanOrNull
                        value.longOrNull != null -> value.longOrNull.toString()
                        value.doubleOrNull != null -> value.doubleOrNull.toString()
                        else -> throw BackupFailure.CorruptData("Invalid primitive setting for $key")
                    }
                    if (decoded != null && isReadableSettingKey(key)) {
                        result[key] = decoded
                    }
                }
                is JsonArray -> {
                    val strings = LinkedHashSet<String>()
                    for (item in value) {
                        val prim = item as? JsonPrimitive
                        if (prim == null || !prim.isString) {
                            throw BackupFailure.CorruptData("Expected string array in settings.json for $key")
                        }
                        strings.add(prim.content)
                    }
                    if (isReadableSettingKey(key)) {
                        result[key] = strings
                    }
                }
                else -> throw BackupFailure.CorruptData("Unsupported value type in settings.json for $key")
            }
        }
        return result
    }

    private fun parseSettingsPlist(bytes: ByteArray): Map<String, Any> {
        val sanitizedXml = sanitizePlistXml(bytes.toString(Charsets.UTF_8))
        val doc = try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
                // Android's parser cannot be told anything about XInclude, not even to leave it off: it throws.
                runCatching { isXIncludeAware = false }
                isExpandEntityReferences = false
            }
            val builder = factory.newDocumentBuilder().apply {
                setEntityResolver(EntityResolver { _, _ -> InputSource(StringReader("")) })
            }
            builder.parse(InputSource(StringReader(sanitizedXml)))
        } catch (e: BackupFailure) {
            throw e
        } catch (e: Exception) {
            throw BackupFailure.CorruptData("Invalid settings.plist XML: ${e.message}")
        }

        val root = doc.documentElement
            ?: throw BackupFailure.CorruptData("Missing root element in settings.plist")
        if (root.tagName != "plist") {
            throw BackupFailure.CorruptData("Expected <plist> root in settings.plist")
        }
        val dictElement = firstChildElement(root)
            ?: return emptyMap()
        if (dictElement.tagName != "dict") {
            throw BackupFailure.CorruptData("Expected <dict> inside <plist>")
        }

        val result = LinkedHashMap<String, Any>()
        val children = childElements(dictElement)
        var index = 0
        while (index < children.size) {
            val keyNode = children[index]
            if (keyNode.tagName != "key") {
                throw BackupFailure.CorruptData("Expected <key> in plist <dict>, found <${keyNode.tagName}>")
            }
            if (index + 1 >= children.size) {
                throw BackupFailure.CorruptData("Missing value for plist key ${keyNode.textContent}")
            }
            val key = keyNode.textContent
            val valueNode = children[index + 1]
            val parsedValue = parsePlistValue(key, valueNode)
            if (parsedValue != null && isReadableSettingKey(key)) {
                result[key] = parsedValue
            }
            index += 2
        }
        return result
    }

    /**
     * Rejects inline DTD subsets / entity declarations across all XML parsers (including Android Expat)
     * while stripping only the standard external Apple plist `<!DOCTYPE plist ...>` header.
     */
    private fun sanitizePlistXml(rawXml: String): String {
        val plistStart = rawXml.indexOf("<plist")
        if (plistStart < 0) {
            throw BackupFailure.CorruptData("Expected <plist> root in settings.plist")
        }
        val prolog = rawXml.substring(0, plistStart)
        if (FORBIDDEN_DTD_TOKEN_REGEX.containsMatchIn(prolog)) {
            throw BackupFailure.CorruptData("DTD entity/schema declarations are not allowed in settings.plist")
        }
        val strippedProlog = prolog.replace(APPLE_PLIST_DOCTYPE_REGEX, "")
        if (DOCTYPE_START_REGEX.containsMatchIn(strippedProlog)) {
            throw BackupFailure.CorruptData("Unsupported DOCTYPE declaration in settings.plist")
        }
        val body = rawXml.substring(plistStart)
        if (FORBIDDEN_DTD_TOKEN_REGEX.containsMatchIn(body) || DOCTYPE_START_REGEX.containsMatchIn(body)) {
            throw BackupFailure.CorruptData("Unexpected DOCTYPE/DTD declaration in settings.plist")
        }
        return strippedProlog + body
    }

    private fun parsePlistValue(key: String, node: Element): Any? = when (node.tagName) {
        "string" -> node.textContent
        "true" -> true
        "false" -> false
        "integer" -> {
            val text = node.textContent.trim()
            text.toLongOrNull()?.toString()
                ?: throw BackupFailure.CorruptData("Invalid <integer> for $key: $text")
        }
        "real" -> {
            val text = node.textContent.trim()
            val num = text.toDoubleOrNull()
            if (num == null || !num.isFinite()) {
                throw BackupFailure.CorruptData("Invalid <real> for $key: $text")
            }
            text
        }
        "data" -> {
            val compact = node.textContent.filterNot { it.isWhitespace() }
            try {
                String(Base64.getDecoder().decode(compact), Charsets.UTF_8)
            } catch (_: IllegalArgumentException) {
                throw BackupFailure.CorruptData("Invalid Base64 <data> for $key")
            }
        }
        "array" -> {
            val items = LinkedHashSet<String>()
            for (child in childElements(node)) {
                if (child.tagName == "string") {
                    items.add(child.textContent)
                }
            }
            items
        }
        else -> null
    }

    private fun firstChildElement(parent: Element): Element? {
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val item = nodes.item(i)
            if (item.nodeType == Node.ELEMENT_NODE) {
                return item as Element
            }
        }
        return null
    }

    private fun childElements(parent: Element): List<Element> {
        val nodes = parent.childNodes
        val list = ArrayList<Element>()
        for (i in 0 until nodes.length) {
            val item = nodes.item(i)
            if (item.nodeType == Node.ELEMENT_NODE) {
                list.add(item as Element)
            }
        }
        return list
    }

    private fun copyDirectoryContents(source: File, target: File) {
        if (!target.exists() && !target.mkdirs()) {
            throw IOException("Could not create directory ${target.path}")
        }
        val children = source.listFiles() ?: return
        for (child in children) {
            if (Files.isSymbolicLink(child.toPath())) continue
            val destChild = File(target, child.name)
            if (child.isDirectory) {
                copyDirectoryContents(child, destChild)
            } else if (child.isFile) {
                Files.copy(child.toPath(), destChild.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    private fun deleteRecursively(target: File) {
        if (!target.exists()) return
        if (target.isDirectory && !Files.isSymbolicLink(target.toPath())) {
            target.listFiles()?.forEach { child ->
                deleteRecursively(child)
            }
        }
        target.delete()
    }

    private fun moveReplacing(source: Path, target: Path) {
        try {
            Files.move(
                source,
                target,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun mapArchiveFailure(failure: BackupArchive.Failure): BackupFailure = when (failure) {
        is BackupArchive.Failure.NotABackup,
        is BackupArchive.Failure.Truncated,
        -> BackupFailure.NotABackup()
        is BackupArchive.Failure.NewerVersion -> BackupFailure.NewerVersion(failure.version)
        is BackupArchive.Failure.UnsafePath -> BackupFailure.UnexpectedContent(failure.path)
        is BackupArchive.Failure.ChangedWhileReading -> BackupFailure.IoError(failure.message ?: "Changed while reading")
    }

    /**
     * A setting a backup carries: the key in this app, the key on iOS, and for a value iOS keeps as JSON data how to
     * write it in full (iOS needs the empty lists of a layout, for instance).
     */
    private class Setting(
        val key: String,
        val iosKey: String = key,
        val canonical: ((String) -> String)? = null,
    )

    companion object {
        const val FILE_EXTENSION = "kitbag"
        private const val BACKUPS_DIR_NAME = "Backups"
        private const val ATTACHMENTS_DIR_NAME = "Attachments"
        private const val ATTACHMENTS_ARCHIVE_PREFIX = "attachments/"
        private const val SETTINGS_JSON_PATH = "settings.json"
        private const val SETTINGS_PLIST_PATH = "settings.plist"
        private const val IOS_KEY_TODAY_SECTIONS = "kitbag.layout.sections"
        private const val IOS_KEY_GRADE_SCALES = "kitbag.customGradeScales"
        private const val GRADE_SCALES_FILE = "grade-scales.json"

        private val dirLocks = ConcurrentHashMap<String, Any>()

        private fun lockForDir(dir: File): Any {
            val key = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            return dirLocks.computeIfAbsent(key) { Any() }
        }

        /** The data files a backup holds, as on iOS. */
        private val ARCHIVE_DATA_FILES = listOf("timetables.json", "deadlines.json", "notes.json")

        /** The files a restore replaces: those, and the grading systems, which arrive among the settings. */
        private val DATA_FILES = ARCHIVE_DATA_FILES + GRADE_SCALES_FILE

        private val layoutJson = Json { encodeDefaults = true }

        private fun <T> rewritten(serializer: KSerializer<T>, json: Json = CoreJson.json): (String) -> String =
            { json.encodeToString(serializer, CoreJson.json.decodeFromString(serializer, it)) }

        private val SETTINGS: List<Setting> by lazy {
            listOf(
                Setting(ThemeStore.KEY_THEME),
                Setting(ThemeStore.KEY_APPEARANCE),
                Setting(ThemeStore.KEY_STYLE),
                Setting(LayoutStore.KEY_TOOLS, canonical = rewritten(HomeLayout.serializer(), layoutJson)),
                Setting(
                    LayoutStore.KEY_SECTIONS,
                    iosKey = IOS_KEY_TODAY_SECTIONS,
                    canonical = rewritten(HomeLayout.serializer(), layoutJson),
                ),
                Setting(
                    NotificationPreferencesStore.KEY_PREFERENCES,
                    canonical = rewritten(NotificationPreferences.serializer()),
                ),
                Setting(GradeScaleStore.KEY_CHOSEN),
                Setting(DataUseStore.KEY_SETTINGS, canonical = rewritten(DataUseSettings.serializer())),
                Setting(WeatherStore.PLACE_KEY, canonical = rewritten(Place.serializer())),
                Setting(WeatherStore.UNITS_KEY),
                Setting(LanguageStore.KEY_LANGUAGE),
            )
        }

        private val EXPECTED_EXACT_PATHS = setOf(
            "data/timetables.json",
            "data/deadlines.json",
            "data/notes.json",
            "data/grade-scales.json",
            SETTINGS_JSON_PATH,
            SETTINGS_PLIST_PATH,
        )

        private val FORBIDDEN_DTD_TOKEN_REGEX =
            Regex("<!(?:ENTITY|ELEMENT|ATTLIST|NOTATION)\\b", RegexOption.IGNORE_CASE)
        private val DOCTYPE_START_REGEX =
            Regex("<!DOCTYPE\\b", RegexOption.IGNORE_CASE)
        private val APPLE_PLIST_DOCTYPE_REGEX = Regex(
            """<!DOCTYPE\s+plist\s+PUBLIC\s+["']-//Apple//DTD PLIST 1\.0//EN["']\s+["']https?://www\.apple\.com/DTDs/PropertyList-1\.0\.dtd["']\s*>""",
            RegexOption.IGNORE_CASE,
        )

        private val SAFETY_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss", Locale.ROOT)

        /** Whether a backup carries this setting. What belongs to this device only (folders, counters) does not. */
        fun isIncludedSettingKey(key: String): Boolean = SETTINGS.any { it.key == key }

        /** A key read from a backup: one of this app's, or one iOS names differently. */
        private fun isReadableSettingKey(key: String): Boolean =
            isIncludedSettingKey(key) || key == IOS_KEY_TODAY_SECTIONS || key == IOS_KEY_GRADE_SCALES

        fun isExpected(path: String): Boolean {
            if (path in EXPECTED_EXACT_PATHS) return true
            if (!path.startsWith(ATTACHMENTS_ARCHIVE_PREFIX)) return false
            if (path.contains('\\') || path.contains('\u0000')) return false
            val segments = path.split('/')
            return segments.size >= 4 && segments.none { it.isEmpty() || it == "." || it == ".." }
        }

        fun forContext(context: Context, storage: KeyValueStore): BackupManager =
            BackupManager(
                kitbagDir = AppFiles.kitbagDir(context),
                storage = storage,
            )
    }
}
