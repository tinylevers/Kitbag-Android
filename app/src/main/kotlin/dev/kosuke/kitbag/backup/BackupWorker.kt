package dev.kosuke.kitbag.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.kosuke.kitbag.support.SharedPreferencesKeyValueStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker running daily automatic `.kitbag` backups into the user-selected SAF folder.
 */
class BackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storage = SharedPreferencesKeyValueStore(prefs)
        val folderStore = BackupFolderStore(storage)
        val backupManager = BackupManager.forContext(applicationContext, storage)
        val runner = DailyBackupRunner(
            backupManager = backupManager,
            folderStore = folderStore,
            gatewayProvider = { uri -> SafBackupFolderGateway.fromUriString(applicationContext, uri) },
        )
        when (runner.runIfDue(force = false)) {
            RunOutcome.NotConfigured,
            RunOutcome.NotDue,
            is RunOutcome.Written,
            -> Result.success()
            is RunOutcome.Failed -> if (runAttemptCount >= MAX_RETRIES) Result.failure() else Result.retry()
        }
    }

    companion object {
        private const val PREFS_NAME = "kitbag_preferences"
        private const val MAX_RETRIES = 3
    }
}

/**
 * Schedules and cancels the unique daily WorkManager job for automatic `.kitbag` backups.
 */
object BackupWorkScheduler {
    const val WORK_NAME = "kitbag_daily_backup"

    fun scheduleDaily(context: Context) {
        val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    }
}
