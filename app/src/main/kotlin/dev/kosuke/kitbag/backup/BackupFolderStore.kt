package dev.kosuke.kitbag.backup

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import dev.kosuke.kitbag.core.BackupNaming
import dev.kosuke.kitbag.support.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/** Why the last automatic backup failed; the screen words it in the app's language. */
enum class BackupFolderError {
    FOLDER_UNAVAILABLE,
    WRITE_FAILED,
    EXPORT_FAILED,
}

/**
 * Snapshot of the user-selected SAF backup folder and last daily backup run status.
 */
data class BackupFolderState(
    val folderUri: String? = null,
    val folderName: String? = null,
    val lastBackup: Instant? = null,
    val lastError: BackupFolderError? = null,
    val isRunning: Boolean = false,
)

/**
 * File operations gateway for an external backup folder (SAF DocumentFile tree on Android,
 * plain directory in JVM unit tests).
 */
interface BackupFolderGateway {
    fun listFileNames(): List<String>
    fun writeFile(name: String, source: File): Boolean
    fun deleteFile(name: String): Boolean
}

/**
 * Outcome returned by [DailyBackupRunner.runIfDue].
 */
sealed interface RunOutcome {
    data object NotConfigured : RunOutcome
    data object NotDue : RunOutcome
    data class Written(val fileName: String, val prunedNames: List<String>) : RunOutcome
    data class Failed(val error: BackupFolderError) : RunOutcome
}

/**
 * Persists SAF backup folder selection and last automatic backup timestamp in [KeyValueStore].
 */
class BackupFolderStore(
    private val storage: KeyValueStore,
    private val nowProvider: () -> Instant = { Instant.now() },
) {
    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<BackupFolderState> = _state.asStateFlow()

    @Synchronized
    fun setFolder(uri: String, displayName: String) {
        val uriChanged = _state.value.folderUri != uri
        storage.putString(KEY_FOLDER_URI, uri)
        storage.putString(KEY_FOLDER_NAME, displayName)
        if (uriChanged) {
            storage.remove(KEY_LAST_BACKUP)
        }
        _state.value = _state.value.copy(
            folderUri = uri,
            folderName = displayName,
            lastBackup = if (uriChanged) null else _state.value.lastBackup,
            lastError = null,
        )
    }

    @Synchronized
    fun clearFolder() {
        storage.remove(KEY_FOLDER_URI)
        storage.remove(KEY_FOLDER_NAME)
        storage.remove(KEY_LAST_BACKUP)
        _state.value = BackupFolderState()
    }

    @Synchronized
    fun recordSuccess(at: Instant) {
        storage.putString(KEY_LAST_BACKUP, at.toString())
        _state.value = _state.value.copy(
            lastBackup = at,
            lastError = null,
        )
    }

    @Synchronized
    fun recordError(error: BackupFolderError?) {
        _state.value = _state.value.copy(
            lastError = error,
        )
    }

    @Synchronized
    fun setRunning(running: Boolean) {
        _state.value = _state.value.copy(
            isRunning = running,
        )
    }

    @Synchronized
    fun reload() {
        val disk = loadState()
        _state.value = _state.value.copy(
            folderUri = disk.folderUri,
            folderName = disk.folderName,
            lastBackup = disk.lastBackup,
            lastError = if (disk.folderUri == null || disk.lastBackup != _state.value.lastBackup) null else _state.value.lastError,
        )
    }

    fun isDue(now: Instant = nowProvider()): Boolean =
        BackupNaming.isDue(lastBackup = _state.value.lastBackup, now = now)

    private fun loadState(): BackupFolderState {
        val uri = storage.getString(KEY_FOLDER_URI)?.takeIf { it.isNotBlank() }
        val name = storage.getString(KEY_FOLDER_NAME)?.takeIf { it.isNotBlank() }
        val last = storage.getString(KEY_LAST_BACKUP)?.let { raw ->
            runCatching { Instant.parse(raw) }.getOrNull()
        }
        return BackupFolderState(
            folderUri = uri,
            folderName = name,
            lastBackup = last,
        )
    }

    companion object {
        const val KEY_FOLDER_URI = "kitbag.backupFolderUri"
        const val KEY_FOLDER_NAME = "kitbag.backupFolderName"
        const val KEY_LAST_BACKUP = "kitbag.backupFolderLast"
    }
}

/**
 * Coordinates automatic daily `.kitbag` export, SAF folder writing, and pruning to the latest 10
 * daily backups without touching unrelated files or safety snapshots.
 */
class DailyBackupRunner(
    private val backupManager: BackupManager,
    private val folderStore: BackupFolderStore,
    private val gatewayProvider: (String) -> BackupFolderGateway?,
    private val nowProvider: () -> Instant = { Instant.now() },
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
) {
    fun runIfDue(force: Boolean = false): RunOutcome = synchronized(processRunLock) {
        folderStore.reload()
        val currentState = folderStore.state.value
        val uri = currentState.folderUri?.takeIf { it.isNotBlank() }
            ?: return RunOutcome.NotConfigured
        val now = nowProvider()
        if (!force && !folderStore.isDue(now)) {
            return RunOutcome.NotDue
        }
        val gateway = gatewayProvider(uri)
        if (gateway == null) {
            folderStore.recordError(BackupFolderError.FOLDER_UNAVAILABLE)
            return RunOutcome.Failed(BackupFolderError.FOLDER_UNAVAILABLE)
        }

        folderStore.setRunning(true)
        val tempArchive = Files.createTempFile("kitbag-daily-", ".${BackupManager.FILE_EXTENSION}")
        try {
            backupManager.export(tempArchive)
            val fileName = BackupNaming.fileName(now, zoneProvider())
            val written = gateway.writeFile(fileName, tempArchive.toFile())
            if (!written) {
                folderStore.recordError(BackupFolderError.WRITE_FAILED)
                return RunOutcome.Failed(BackupFolderError.WRITE_FAILED)
            }

            val allNames = (gateway.listFileNames() + fileName).distinct()
            val toPrune = BackupNaming.namesToPrune(allNames, keep = MAX_DAILY_BACKUPS)
            val pruned = ArrayList<String>()
            for (oldName in toPrune) {
                if (oldName != fileName && gateway.deleteFile(oldName)) {
                    pruned.add(oldName)
                }
            }
            folderStore.recordSuccess(now)
            return RunOutcome.Written(fileName = fileName, prunedNames = pruned)
        } catch (_: Exception) {
            folderStore.recordError(BackupFolderError.EXPORT_FAILED)
            return RunOutcome.Failed(BackupFolderError.EXPORT_FAILED)
        } finally {
            runCatching { Files.deleteIfExists(tempArchive) }
            folderStore.setRunning(false)
        }
    }

    companion object {
        const val MAX_DAILY_BACKUPS = 10
        private val processRunLock = Any()
    }
}

/**
 * [BackupFolderGateway] backed by Android Storage Access Framework [DocumentFile] tree URIs.
 */
class SafBackupFolderGateway(
    private val context: Context,
    private val treeUri: Uri,
) : BackupFolderGateway {
    private val appContext = context.applicationContext

    override fun listFileNames(): List<String> {
        val tree = DocumentFile.fromTreeUri(appContext, treeUri) ?: return emptyList()
        return tree.listFiles()
            .filter { it.isFile }
            .mapNotNull { it.name }
    }

    override fun writeFile(name: String, source: File): Boolean {
        val tree = DocumentFile.fromTreeUri(appContext, treeUri) ?: return false
        if (!tree.canWrite()) return false

        val existing = tree.findFile(name)
        val tempName = ".tmp-${UUID.randomUUID()}-$name"
        val tempDoc = tree.createFile("application/octet-stream", tempName)
            ?: return false

        if (!copyFileToDocument(source, tempDoc)) {
            runCatching { tempDoc.delete() }
            return false
        }

        existing?.delete()
        if (tempDoc.renameTo(name)) {
            return true
        }

        // Some SAF providers do not support renameTo; fall back after deleting staged temp file.
        runCatching { tempDoc.delete() }
        val targetDoc = tree.createFile("application/octet-stream", name)
            ?: return false
        if (!copyFileToDocument(source, targetDoc)) {
            runCatching { targetDoc.delete() }
            return false
        }
        return true
    }

    private fun copyFileToDocument(source: File, destination: DocumentFile): Boolean = try {
        val stream = appContext.contentResolver.openOutputStream(destination.uri)
            ?: return false
        stream.use { out ->
            source.inputStream().use { input ->
                input.copyTo(out)
            }
            out.flush()
        }
        true
    } catch (_: Exception) {
        false
    }

    override fun deleteFile(name: String): Boolean {
        val tree = DocumentFile.fromTreeUri(appContext, treeUri) ?: return false
        val target = tree.findFile(name) ?: return false
        return target.delete()
    }

    companion object {
        fun fromUriString(context: Context, uriString: String): SafBackupFolderGateway? {
            val uri = runCatching { uriString.toUri() }.getOrNull() ?: return null
            val tree = DocumentFile.fromTreeUri(context.applicationContext, uri) ?: return null
            if (!tree.exists() || !tree.isDirectory || !tree.canWrite()) return null
            return SafBackupFolderGateway(context, uri)
        }
    }
}
