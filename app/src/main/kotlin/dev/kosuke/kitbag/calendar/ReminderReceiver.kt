package dev.kosuke.kitbag.calendar

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.kosuke.kitbag.MainActivity
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.support.SharedPreferencesKeyValueStore
import dev.kosuke.kitbag.support.inAppLanguage
import dev.kosuke.kitbag.timetable.TimetableStore
import dev.kosuke.kitbag.widgets.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Receives alarm fires, notification action button clicks (Done / Snooze 1h / Tomorrow),
 * and device boot / clock / timezone / language / update broadcasts to keep local reminders synchronized.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext
        when (action) {
            ACTION_FIRE -> handleAlarmFired(appContext, intent)
            ACTION_TEST -> showTestNotification(appContext)
            ACTION_DEADLINE_ACTION -> handleDeadlineAction(appContext, intent)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> resyncAll(appContext)
        }
    }

    /** What "Send a test notification" asked for, shown so that the person sees that reminders arrive. */
    private fun showTestNotification(context: Context) {
        if (!AndroidReminderAlarmBackend.canPostNotifications(context)) return
        AndroidReminderAlarmBackend.ensureChannel(context)
        val localized = context.inAppLanguage()
        val open = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, AndroidReminderAlarmBackend.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(localized.getString(R.string.notification_test_title))
            .setContentText(localized.getString(R.string.notification_test_body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission was revoked after the button was tapped.
        }
    }

    private fun handleAlarmFired(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val kindName = intent.getStringExtra(EXTRA_REMINDER_KIND)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val deadlineIdRaw = intent.getStringExtra(EXTRA_DEADLINE_ID)
        val deadlineId = deadlineIdRaw?.let { runCatching { UUID.fromString(it) }.getOrNull() }

        val notificationId = AndroidReminderAlarmBackend.notificationIdFor(reminderId)
        if (AndroidReminderAlarmBackend.canPostNotifications(context)) {
            AndroidReminderAlarmBackend.ensureChannel(context)
            val contentText = listOfNotNull(
                subtitle.takeIf { it.isNotBlank() },
                body.takeIf { it.isNotBlank() },
            ).joinToString(" · ")

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_CALENDAR, kindName == PendingReminder.Kind.DEADLINE.name)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val builder = NotificationCompat.Builder(context, AndroidReminderAlarmBackend.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title.ifBlank { context.inAppLanguage().getString(R.string.reminders_title) })
                .setContentText(contentText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)

            if (kindName == PendingReminder.Kind.DEADLINE.name && deadlineId != null) {
                // Android shows at most three actions on a notification.
                val actions = listOf(
                    DeadlineAction.DONE to R.string.notification_action_done,
                    DeadlineAction.SNOOZE_1H to R.string.notification_action_snooze_60,
                    DeadlineAction.REMIND_TOMORROW to R.string.notification_action_tomorrow,
                )
                for ((deadlineAction, labelRes) in actions) {
                    val actionIntent = Intent(context, ReminderReceiver::class.java).apply {
                        this.action = ACTION_DEADLINE_ACTION
                        data = Uri.fromParts(
                            "kitbag-action",
                            "$deadlineId:${deadlineAction.rawValue}",
                            null,
                        )
                        putExtra(EXTRA_DEADLINE_ACTION, deadlineAction.rawValue)
                        putExtra(EXTRA_DEADLINE_ID, deadlineId.toString())
                        putExtra(EXTRA_TITLE, title)
                        putExtra(EXTRA_SUBTITLE, subtitle)
                        putExtra(EXTRA_BODY, body)
                        putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                    }
                    val reqCode = AndroidReminderAlarmBackend.requestCodeFor(
                        "action:${reminderId}:${deadlineAction.rawValue}",
                    )
                    val actionPendingIntent = PendingIntent.getBroadcast(
                        context,
                        reqCode,
                        actionIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    builder.addAction(
                        0,
                        context.inAppLanguage().getString(labelRes),
                        actionPendingIntent,
                    )
                }
            }

            try {
                NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            } catch (_: SecurityException) {
                // Permission may have been revoked between scheduling and fire time.
            }
        }

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                receiverMutex.withLock {
                    ReminderScheduler.forContext(context).removeFired(reminderId)
                }
                ReminderRefresh.fromDisk(context)
            } catch (_: Exception) {
                // Prevent background receiver exceptions from crashing the app process.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleDeadlineAction(context: Context, intent: Intent) {
        val deadlineAction = DeadlineAction.fromRawValue(intent.getStringExtra(EXTRA_DEADLINE_ACTION))
            ?: return
        val deadlineId = intent.getStringExtra(EXTRA_DEADLINE_ID)
            ?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: return
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        if (notificationId != -1) {
            try {
                NotificationManagerCompat.from(context).cancel(notificationId)
            } catch (_: SecurityException) {
                // Ignore if notification access was revoked.
            }
        }

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                receiverMutex.withLock {
                    val kv = SharedPreferencesKeyValueStore(
                        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                    )
                    val prefsStore = NotificationPreferencesStore(kv)
                    val deadlineStore = DeadlineStore.forContext(context)
                    val timetableStore = TimetableStore.forContext(context)
                    val scheduler = ReminderScheduler.forContext(context)
                    scheduler.handleAction(
                        action = deadlineAction,
                        deadlineId = deadlineId,
                        title = title,
                        subtitle = subtitle,
                        body = body,
                        morning = prefsStore.preferences.value.allDayTime,
                        deadlineStore = deadlineStore,
                        library = timetableStore.library.value,
                        preferences = prefsStore.preferences.value,
                        courseCode = { id -> id?.let { timetableStore.course(it)?.code } },
                    )
                    if (deadlineAction == DeadlineAction.DONE) {
                        WidgetUpdater.refreshDeadlines(context)
                    }
                }
            } catch (_: Exception) {
                // Prevent background receiver exceptions from crashing the app process.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun resyncAll(context: Context) {
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                ReminderRefresh.fromDisk(context)
                WidgetUpdater.refreshAll(context)
            } catch (_: Exception) {
                // Prevent background receiver exceptions from crashing the app process.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TEST = "dev.kosuke.kitbag.action.TEST_REMINDER"
        private const val TEST_NOTIFICATION_ID = 1
        const val ACTION_FIRE = "dev.kosuke.kitbag.action.REMINDER_FIRE"
        const val ACTION_DEADLINE_ACTION = "dev.kosuke.kitbag.action.DEADLINE_ACTION"

        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_REMINDER_KIND = "extra_reminder_kind"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_FIRE_MILLIS = "extra_fire_millis"
        const val EXTRA_DEADLINE_ID = "extra_deadline_id"
        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_DEADLINE_ACTION = "extra_deadline_action"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_OPEN_CALENDAR = "extra_open_calendar"

        private const val PREFS_NAME = "kitbag_preferences"
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        internal val receiverMutex = Mutex()
    }
}
