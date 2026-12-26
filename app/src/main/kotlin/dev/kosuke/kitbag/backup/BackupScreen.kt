package dev.kosuke.kitbag.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.BackupNaming
import dev.kosuke.kitbag.support.ShareHelper
import dev.kosuke.kitbag.support.findActivity
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Staged `.kitbag` archive waiting for user confirmation before restoring.
 */
data class PendingRestoreArchive(
    val file: File,
    val summary: BackupSummary,
)

/**
 * Result of opening an external `.kitbag` file via `ACTION_VIEW`.
 */
sealed interface IncomingBackupIntentState {
    data class Ready(val pending: PendingRestoreArchive) : IncomingBackupIntentState
    data class Failed(val failure: BackupFailure) : IncomingBackupIntentState
}

private sealed interface BackupStatusBanner {
    val isError: Boolean

    data object ExportSuccess : BackupStatusBanner {
        override val isError: Boolean = false
    }

    data object ExportFailed : BackupStatusBanner {
        override val isError: Boolean = true
    }

    data class AutoSuccess(val fileName: String) : BackupStatusBanner {
        override val isError: Boolean = false
    }

    data object AutoFailed : BackupStatusBanner {
        override val isError: Boolean = true
    }

    data object RestoreSuccess : BackupStatusBanner {
        override val isError: Boolean = false
    }

    data object RestoreFailed : BackupStatusBanner {
        override val isError: Boolean = true
    }

    data object InvalidArchive : BackupStatusBanner {
        override val isError: Boolean = true
    }

    data class NewerVersion(val version: Int) : BackupStatusBanner {
        override val isError: Boolean = true
    }
}

/** How [BackupManager] starts the file name of the copy it saves before a restore. */
private const val SAFETY_COPY_PREFIX = "Before restore "

private fun bannerForFailure(failure: BackupFailure): BackupStatusBanner = when (failure) {
    is BackupFailure.NotABackup -> BackupStatusBanner.InvalidArchive
    is BackupFailure.NewerVersion -> BackupStatusBanner.NewerVersion(failure.version)
    is BackupFailure.UnexpectedContent,
    is BackupFailure.CorruptData,
    is BackupFailure.IoError,
    -> BackupStatusBanner.RestoreFailed
}

private sealed interface FolderSelectionOutcome {
    data class Ready(val uriString: String, val displayName: String) : FolderSelectionOutcome
    data object DeniedOrUnwritable : FolderSelectionOutcome
}

/**
 * Backup & restore screen for manual `.kitbag` export/restore, automatic daily SAF backups,
 * and sharing pre-restore safety snapshots.
 */
@Composable
fun BackupScreen(
    backupManager: BackupManager,
    folderStore: BackupFolderStore,
    onRestored: suspend () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    incomingBackup: IncomingBackupIntentState? = null,
    onConsumeIncomingBackup: (deleteFile: Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    val scope = rememberCoroutineScope()

    val folderState by folderStore.state.collectAsState()
    var safetySnapshots by remember { mutableStateOf<List<File>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<BackupStatusBanner?>(null) }

    // Saveable pending-restore state survives configuration changes/rotation without deleting staged file.
    var localPendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var localPendingCreatedAtMillis by rememberSaveable { mutableLongStateOf(0L) }
    var localPendingEntryCount by rememberSaveable { mutableIntStateOf(0) }
    var localPendingTotalBytes by rememberSaveable { mutableLongStateOf(0L) }
    var localPendingAttachmentCount by rememberSaveable { mutableIntStateOf(0) }

    val localPendingRestore: PendingRestoreArchive? = remember(
        localPendingPath,
        localPendingCreatedAtMillis,
        localPendingEntryCount,
        localPendingTotalBytes,
        localPendingAttachmentCount,
    ) {
        val path = localPendingPath ?: return@remember null
        val file = File(path)
        if (!file.exists()) return@remember null
        PendingRestoreArchive(
            file = file,
            summary = BackupSummary(
                createdAt = Instant.ofEpochMilli(localPendingCreatedAtMillis),
                entryCount = localPendingEntryCount,
                totalBytes = localPendingTotalBytes,
                attachmentCount = localPendingAttachmentCount,
            ),
        )
    }

    fun clearLocalPending(deleteFile: Boolean) {
        val path = localPendingPath
        localPendingPath = null
        if (deleteFile && path != null) {
            runCatching { File(path).delete() }
        }
    }

    val zone = remember { ZoneId.systemDefault() }

    LaunchedEffect(Unit) {
        safetySnapshots = withContext(Dispatchers.IO) {
            backupManager.listSafetySnapshots()
        }
    }

    val activity = remember(context) { context.findActivity() }
    DisposableEffect(Unit) {
        onDispose {
            if (activity?.isChangingConfigurations != true && !isBusy) {
                localPendingPath?.let { path ->
                    runCatching { File(path).delete() }
                }
            }
        }
    }

    val activePendingRestore: PendingRestoreArchive? = when {
        localPendingRestore != null -> localPendingRestore
        incomingBackup is IncomingBackupIntentState.Ready -> incomingBackup.pending
        else -> null
    }

    LaunchedEffect(incomingBackup) {
        if (incomingBackup is IncomingBackupIntentState.Failed) {
            statusBanner = bannerForFailure(incomingBackup.failure)
            onConsumeIncomingBackup(true)
        }
    }

    // Stays enabled while busy, so that Back cannot leave the screen in the middle of an export or restore.
    BackHandler {
        if (!isBusy) onBack()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            val ok = withContext(Dispatchers.IO) {
                val tempFile = Files.createTempFile("kitbag-manual-export-", ".${BackupManager.FILE_EXTENSION}").toFile()
                try {
                    backupManager.export(tempFile.toPath())
                    ShareHelper.writeUriStream(context, uri) { out ->
                        tempFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                    }
                } catch (_: Exception) {
                    false
                } finally {
                    runCatching { tempFile.delete() }
                }
            }
            isBusy = false
            statusBanner = if (ok) {
                BackupStatusBanner.ExportSuccess
            } else {
                BackupStatusBanner.ExportFailed
            }
        }
    }

    val restorePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            val result = withContext(Dispatchers.IO) {
                inspectUriToTempFile(context, backupManager, uri)
            }
            isBusy = false
            when (result) {
                is InspectOutcome.Success -> {
                    clearLocalPending(deleteFile = true)
                    localPendingPath = result.pending.file.absolutePath
                    localPendingCreatedAtMillis = result.pending.summary.createdAt.toEpochMilli()
                    localPendingEntryCount = result.pending.summary.entryCount
                    localPendingTotalBytes = result.pending.summary.totalBytes
                    localPendingAttachmentCount = result.pending.summary.attachmentCount
                }
                is InspectOutcome.Error -> {
                    statusBanner = bannerForFailure(result.failure)
                }
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val previousUri = folderState.folderUri
        scope.launch {
            isBusy = true
            val outcome = withContext(Dispatchers.IO) {
                acquireBackupTreeFolder(context, uri, previousUri)
            }
            isBusy = false
            when (outcome) {
                is FolderSelectionOutcome.Ready -> {
                    folderStore.setFolder(outcome.uriString, outcome.displayName)
                    BackupWorkScheduler.scheduleDaily(context)
                }
                FolderSelectionOutcome.DeniedOrUnwritable -> {
                    statusBanner = BackupStatusBanner.AutoFailed
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 68.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { if (!isBusy) onBack() },
                enabled = !isBusy,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = colors.ink,
                )
            }
            Text(
                text = stringResource(R.string.backup_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = titleFont),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                statusBanner?.let { banner ->
                    val message = when (banner) {
                        BackupStatusBanner.ExportSuccess -> stringResource(R.string.backup_export_success)
                        BackupStatusBanner.ExportFailed -> stringResource(R.string.backup_export_failed)
                        is BackupStatusBanner.AutoSuccess -> stringResource(
                            R.string.backup_auto_success_fmt,
                            banner.fileName,
                        )
                        BackupStatusBanner.AutoFailed -> stringResource(R.string.backup_auto_failed)
                        BackupStatusBanner.RestoreSuccess -> stringResource(R.string.backup_restore_success)
                        BackupStatusBanner.RestoreFailed -> stringResource(R.string.backup_restore_failed)
                        BackupStatusBanner.InvalidArchive -> stringResource(R.string.backup_invalid_archive)
                        is BackupStatusBanner.NewerVersion -> stringResource(
                            R.string.backup_newer_version_fmt,
                            banner.version,
                        )
                    }
                    ThemedCard(
                        containerColor = if (banner.isError) colors.danger.copy(alpha = 0.12f) else colors.accentSoft,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (banner.isError) colors.danger else colors.ink,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { statusBanner = null }) {
                                Text(stringResource(R.string.action_dismiss))
                            }
                        }
                    }
                }

                // Manual backup & restore
                SectionHeading(title = stringResource(R.string.backup_manual_section))
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val suggested = BackupNaming.fileName(Instant.now(), zone)
                                exportLauncher.launch(suggested)
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.backup_export_button))
                        }

                        OutlinedButton(
                            onClick = { restorePickerLauncher.launch(arrayOf("*/*")) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.backup_restore_button))
                        }

                        if (isBusy) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        Text(
                            text = stringResource(R.string.backup_manual_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                }

                // Automatic daily backup
                SectionHeading(title = stringResource(R.string.backup_auto_section))
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val configuredUri = folderState.folderUri
                        if (configuredUri != null) {
                            Text(
                                text = stringResource(
                                    R.string.backup_auto_folder_fmt,
                                    folderState.folderName ?: configuredUri,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.ink,
                            )
                            val lastBackup = folderState.lastBackup
                            Text(
                                text = if (lastBackup != null) {
                                    stringResource(
                                        R.string.backup_auto_last_fmt,
                                        formatInstant(lastBackup, zone),
                                    )
                                } else {
                                    stringResource(R.string.backup_auto_never)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                            )
                            folderState.lastError?.let { err ->
                                Text(
                                    text = stringResource(
                                        when (err) {
                                            BackupFolderError.FOLDER_UNAVAILABLE -> R.string.backup_error_folder
                                            BackupFolderError.WRITE_FAILED -> R.string.backup_error_write
                                            BackupFolderError.EXPORT_FAILED -> R.string.backup_error_export
                                        },
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.danger,
                                )
                            }

                            Button(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        val outcome = withContext(Dispatchers.IO) {
                                            val runner = DailyBackupRunner(
                                                backupManager = backupManager,
                                                folderStore = folderStore,
                                                gatewayProvider = { uriStr ->
                                                    SafBackupFolderGateway.fromUriString(context, uriStr)
                                                },
                                            )
                                            runner.runIfDue(force = true)
                                        }
                                        isBusy = false
                                        statusBanner = when (outcome) {
                                            is RunOutcome.Written -> BackupStatusBanner.AutoSuccess(outcome.fileName)
                                            is RunOutcome.Failed -> BackupStatusBanner.AutoFailed
                                            RunOutcome.NotConfigured,
                                            RunOutcome.NotDue,
                                            -> null
                                        }
                                    }
                                },
                                enabled = !isBusy && !folderState.isRunning,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.backup_auto_run_now))
                            }

                            OutlinedButton(
                                onClick = { folderPickerLauncher.launch(null) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.backup_auto_change_folder))
                            }

                            TextButton(
                                onClick = {
                                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                    runCatching {
                                        context.contentResolver.releasePersistableUriPermission(
                                            configuredUri.toUri(),
                                            flags,
                                        )
                                    }
                                    folderStore.clearFolder()
                                    BackupWorkScheduler.cancel(context)
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.backup_auto_stop),
                                    color = colors.danger,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.backup_auto_not_configured),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary,
                            )
                            Button(
                                onClick = { folderPickerLauncher.launch(null) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.backup_auto_pick_folder))
                            }
                        }

                        Text(
                            text = stringResource(R.string.backup_auto_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                }

                // Pre-restore safety snapshots
                SectionHeading(title = stringResource(R.string.backup_safety_section))
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (safetySnapshots.isEmpty()) {
                            Text(
                                text = stringResource(R.string.backup_safety_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary,
                            )
                        } else {
                            safetySnapshots.forEachIndexed { index, snapshot ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (snapshot.name.startsWith(SAFETY_COPY_PREFIX)) {
                                                stringResource(
                                                    R.string.backup_safety_item_fmt,
                                                    snapshot.name.removePrefix(SAFETY_COPY_PREFIX)
                                                        .removeSuffix(".${BackupManager.FILE_EXTENSION}"),
                                                )
                                            } else {
                                                snapshot.name
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = Formatter.formatShortFileSize(context, snapshot.length()),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkMuted,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                shareSafetySnapshot(context, snapshot)
                                            }
                                        },
                                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = stringResource(R.string.backup_safety_share),
                                            tint = colors.accent,
                                        )
                                    }
                                }
                                if (index < safetySnapshots.lastIndex) {
                                    HorizontalDivider(thickness = 1.dp, color = colors.rule)
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.backup_safety_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (!isBusy) {
        activePendingRestore?.let { pending ->
            val isFromIncoming = localPendingRestore == null
            AlertDialog(
                onDismissRequest = {
                    if (isFromIncoming) {
                        onConsumeIncomingBackup(true)
                    } else {
                        clearLocalPending(deleteFile = true)
                    }
                },
                title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.backup_restore_confirm_body_fmt,
                            formatInstant(pending.summary.createdAt, zone),
                            pending.summary.entryCount,
                            pending.summary.attachmentCount,
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (isBusy) return@TextButton
                            val stagedFile = pending.file
                            // Immediately close/lock dialog without deleting stagedFile before restore runs.
                            if (isFromIncoming) {
                                onConsumeIncomingBackup(false)
                            } else {
                                clearLocalPending(deleteFile = false)
                            }
                            isBusy = true
                            // The whole sequence has to finish even if this screen is closed or recreated:
                            // without the reload, stale data in memory would overwrite the restored files.
                            scope.launch {
                                withContext(NonCancellable) {
                                    val restoreOutcome = withContext(NonCancellable + Dispatchers.IO) {
                                        try {
                                            runCatching { backupManager.restore(stagedFile.toPath()) }
                                        } finally {
                                            runCatching { stagedFile.delete() }
                                        }
                                    }

                                    if (restoreOutcome.isSuccess) {
                                        onRestored()
                                        safetySnapshots = withContext(Dispatchers.IO) {
                                            backupManager.listSafetySnapshots()
                                        }
                                        statusBanner = BackupStatusBanner.RestoreSuccess
                                    } else {
                                        val err = restoreOutcome.exceptionOrNull()
                                        statusBanner = if (err is BackupFailure) {
                                            bannerForFailure(err)
                                        } else {
                                            BackupStatusBanner.RestoreFailed
                                        }
                                    }
                                    isBusy = false
                                }
                            }
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.backup_restore_confirm_action),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            if (isFromIncoming) {
                                onConsumeIncomingBackup(true)
                            } else {
                                clearLocalPending(deleteFile = true)
                            }
                        },
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }
    }
}

sealed interface InspectOutcome {
    data class Success(val pending: PendingRestoreArchive) : InspectOutcome
    data class Error(val failure: BackupFailure) : InspectOutcome
}

fun inspectUriToTempFile(
    context: Context,
    backupManager: BackupManager,
    uri: Uri,
): InspectOutcome {
    val tempFile = Files.createTempFile("kitbag-inspect-", ".${BackupManager.FILE_EXTENSION}").toFile()
    val copied = ShareHelper.withUriInputStream(context, uri) { input ->
        tempFile.outputStream().use { out ->
            input.copyTo(out)
        }
        true
    } ?: false
    if (!copied) {
        runCatching { tempFile.delete() }
        return InspectOutcome.Error(BackupFailure.IoError("Could not read archive"))
    }
    return try {
        val summary = backupManager.inspect(tempFile.toPath())
        InspectOutcome.Success(PendingRestoreArchive(file = tempFile, summary = summary))
    } catch (e: BackupFailure) {
        runCatching { tempFile.delete() }
        InspectOutcome.Error(e)
    } catch (e: Exception) {
        runCatching { tempFile.delete() }
        InspectOutcome.Error(BackupFailure.IoError("Failed to inspect archive", e))
    }
}

private fun acquireBackupTreeFolder(
    context: Context,
    uri: Uri,
    previousUriString: String?,
): FolderSelectionOutcome {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    val taken = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, flags)
    }.isSuccess
    if (!taken) {
        return FolderSelectionOutcome.DeniedOrUnwritable
    }
    val tree = DocumentFile.fromTreeUri(context, uri)
    if (tree == null || !tree.exists() || !tree.isDirectory || !tree.canWrite()) {
        if (uri.toString() != previousUriString) {
            runCatching { context.contentResolver.releasePersistableUriPermission(uri, flags) }
        }
        return FolderSelectionOutcome.DeniedOrUnwritable
    }
    val displayName = tree.name?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment
        ?: context.getString(R.string.backup_folder_default_name)
    if (!previousUriString.isNullOrBlank() && previousUriString != uri.toString()) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(previousUriString.toUri(), flags)
        }
    }
    return FolderSelectionOutcome.Ready(uriString = uri.toString(), displayName = displayName)
}

private fun formatInstant(instant: Instant, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(Locale.getDefault())
        .format(instant.atZone(zone))

private suspend fun shareSafetySnapshot(context: Context, snapshot: File) {
    val exportFile = try {
        // Verify FileProvider can expose snapshot directly without copying.
        ShareHelper.uriForExport(context, snapshot)
        snapshot
    } catch (_: IllegalArgumentException) {
        withContext(Dispatchers.IO) {
            ShareHelper.writeExportFile(context, snapshot.name, fallbackName = "safety-snapshot.kitbag") { out ->
                snapshot.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
        }
    }
    ShareHelper.shareFile(context, exportFile, "application/octet-stream")
}
