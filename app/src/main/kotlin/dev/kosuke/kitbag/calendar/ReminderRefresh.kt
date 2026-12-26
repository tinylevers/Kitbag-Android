package dev.kosuke.kitbag.calendar

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.kosuke.kitbag.support.SharedPreferencesKeyValueStore
import dev.kosuke.kitbag.timetable.TimetableStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Re-plans reminders from the stored data while no screen is open.
 *
 * Class reminders are only planned a week ahead, so this runs after each reminder fires and once a day; otherwise they
 * would stop for anyone who does not open the app for a week.
 */
object ReminderRefresh {
    private const val PREFS_NAME = "kitbag_preferences"
    private const val WORK_NAME = "kitbag_reminder_refresh"

    suspend fun fromDisk(context: Context) {
        ReminderReceiver.receiverMutex.withLock {
            val prefsStore = NotificationPreferencesStore(
                SharedPreferencesKeyValueStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)),
            )
            val deadlineStore = DeadlineStore.forContext(context)
            val timetableStore = TimetableStore.forContext(context)
            ReminderScheduler.forContext(context).sync(
                deadlines = deadlineStore.book.value,
                library = timetableStore.library.value,
                preferences = prefsStore.preferences.value,
                courseCode = { id -> id?.let { timetableStore.course(it)?.code } },
            )
        }
    }

    fun scheduleDaily(context: Context) {
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderRefreshWorker>(1, TimeUnit.DAYS).build(),
        )
    }
}

class ReminderRefreshWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        ReminderRefresh.fromDisk(applicationContext)
        Result.success()
    }
}
