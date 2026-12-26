package dev.kosuke.kitbag.calendar

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.ClassReminder
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.DeadlineKind
import dev.kosuke.kitbag.core.DeadlineReminder
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.NotificationPlanner
import dev.kosuke.kitbag.core.NotificationPreferences
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.core.UuidSerializer
import dev.kosuke.kitbag.support.AppFiles
import dev.kosuke.kitbag.support.inAppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import dev.kosuke.kitbag.support.displayText

/**
 * Interactive notification action supported on fired deadline notifications.
 */
enum class DeadlineAction(val rawValue: String) {
    DONE("done"),
    SNOOZE_10M("snooze10m"),
    SNOOZE_1H("snooze1h"),
    REMIND_TOMORROW("remindTomorrow"),
    ;

    companion object {
        fun fromRawValue(rawValue: String?): DeadlineAction? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

/**
 * Persisted and inspectable reminder scheduled on the local device.
 */
@Serializable
data class PendingReminder(
    val id: String,
    val kind: Kind,
    val title: String,
    val subtitle: String = "",
    val body: String = "",
    val fireEpochMillis: Long,
    @Serializable(with = UuidSerializer::class)
    val deadlineId: UUID? = null,
    @Serializable(with = UuidSerializer::class)
    val courseId: UUID? = null,
) {
    @Serializable
    enum class Kind {
        DEADLINE,
        CLASS_START,
    }
}

/**
 * Platform backend scheduling and cancelling local alarm notifications.
 */
interface ReminderAlarmBackend {
    fun canPostNotifications(): Boolean
    fun schedule(reminder: PendingReminder)
    fun cancel(reminderId: String)
}

/**
 * Localized label provider for reminder notifications, defaulting to English strings in JVM tests.
 */
interface ReminderStringProvider {
    fun dateText(date: LocalDate): String = date.text
    fun deadlineKindLabel(kind: DeadlineKind): String
    fun dueBody(dateText: String, timeText: String?): String
    fun followUpTitle(title: String): String
    fun followUpBody(dueText: String): String
    fun classTitle(courseLabel: String, leadMinutes: Int): String
}

object DefaultReminderStringProvider : ReminderStringProvider {
    override fun deadlineKindLabel(kind: DeadlineKind): String = when (kind) {
        DeadlineKind.ASSIGNMENT -> "Assignment"
        DeadlineKind.EXAM -> "Exam"
        DeadlineKind.QUIZ -> "Quiz"
        DeadlineKind.PROJECT -> "Project"
        DeadlineKind.OTHER -> "Other"
    }

    override fun dueBody(dateText: String, timeText: String?): String =
        if (timeText != null) "Due $dateText · $timeText" else "Due $dateText"

    override fun followUpTitle(title: String): String = "Not done yet: $title"

    override fun followUpBody(dueText: String): String = "It was due $dueText"

    override fun classTitle(courseLabel: String, leadMinutes: Int): String =
        "$courseLabel starts in $leadMinutes min"
}

class ContextReminderStringProvider(
    context: Context,
) : ReminderStringProvider {
    private val appContext = context.applicationContext

    override fun dateText(date: LocalDate): String =
        date.displayText(appContext.inAppLanguage().resources.configuration.locales[0])

    override fun deadlineKindLabel(kind: DeadlineKind): String {
        val ctx = appContext.inAppLanguage()
        return when (kind) {
            DeadlineKind.ASSIGNMENT -> ctx.getString(R.string.deadline_kind_assignment)
            DeadlineKind.EXAM -> ctx.getString(R.string.deadline_kind_exam)
            DeadlineKind.QUIZ -> ctx.getString(R.string.deadline_kind_quiz)
            DeadlineKind.PROJECT -> ctx.getString(R.string.deadline_kind_project)
            DeadlineKind.OTHER -> ctx.getString(R.string.deadline_kind_other)
        }
    }

    override fun dueBody(dateText: String, timeText: String?): String {
        val whenText = if (timeText != null) "$dateText · $timeText" else dateText
        return appContext.inAppLanguage().getString(R.string.notification_due_fmt, whenText)
    }

    override fun followUpTitle(title: String): String =
        appContext.inAppLanguage().getString(R.string.notification_followup_title_fmt, title)

    override fun followUpBody(dueText: String): String =
        appContext.inAppLanguage().getString(R.string.notification_followup_body_fmt, dueText)

    override fun classTitle(courseLabel: String, leadMinutes: Int): String =
        appContext.inAppLanguage().getString(R.string.notification_class_title_fmt, courseLabel, leadMinutes)
}

/**
 * Android [AlarmManager] + [NotificationChannel] implementation of [ReminderAlarmBackend].
 */
class AndroidReminderAlarmBackend(
    context: Context,
) : ReminderAlarmBackend {
    private val appContext: Context = context.applicationContext

    override fun canPostNotifications(): Boolean = Companion.canPostNotifications(appContext)

    override fun schedule(reminder: PendingReminder) {
        ensureChannel(appContext)
        val alarmManager = try {
            appContext.getSystemService(AlarmManager::class.java)
        } catch (_: RuntimeException) {
            null
        } ?: return

        val intent = buildFireIntent(appContext, reminder)
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCodeFor(reminder.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // An inexact alarm may arrive up to an hour late, which is useless for "class starts in 10 minutes".
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (exactAllowed) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminder.fireEpochMillis,
                    pendingIntent,
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminder.fireEpochMillis,
                    pendingIntent,
                )
            }
        } catch (_: SecurityException) {
            // Do not crash if the system restricts background alarms unexpectedly.
        }
    }

    override fun cancel(reminderId: String) {
        val alarmManager = try {
            appContext.getSystemService(AlarmManager::class.java)
        } catch (_: RuntimeException) {
            null
        }
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_FIRE
            data = Uri.fromParts(REMINDER_URI_SCHEME, reminderId, null)
        }
        val existing = PendingIntent.getBroadcast(
            appContext,
            requestCodeFor(reminderId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existing != null) {
            alarmManager?.cancel(existing)
            existing.cancel()
        }
        try {
            NotificationManagerCompat.from(appContext).cancel(notificationIdFor(reminderId))
        } catch (_: SecurityException) {
            // Ignore when notification access is unavailable.
        }
    }

    companion object {
        const val CHANNEL_ID = "kitbag_reminders"
        private const val REMINDER_URI_SCHEME = "kitbag-reminder"
        private const val TEST_DELAY_MILLIS = 5_000L

        fun canPostNotifications(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }
            return try {
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            } catch (_: SecurityException) {
                false
            } catch (_: RuntimeException) {
                false
            }
        }

        /** A notification in a few seconds, through the same kind of alarm as the reminders. */
        fun scheduleTest(context: Context) {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(context, ReminderReceiver::class.java).apply { action = ReminderReceiver.ACTION_TEST }
            val pending = PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val at = System.currentTimeMillis() + TEST_DELAY_MILLIS
            val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            try {
                if (exactAllowed) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                }
            } catch (_: SecurityException) {
                // The system refused the alarm; nothing to show.
            }
        }

        fun ensureChannel(context: Context) {
            val nm = try {
                context.getSystemService(NotificationManager::class.java)
            } catch (_: RuntimeException) {
                null
            } ?: return
            // Creating an existing channel again only updates its name and description, so this keeps both in the
            // app's current language.
            val localized = context.inAppLanguage()
            val channel = NotificationChannel(
                CHANNEL_ID,
                localized.getString(R.string.reminders_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = localized.getString(R.string.reminders_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }

        fun requestCodeFor(reminderId: String): Int {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(reminderId.toByteArray(Charsets.UTF_8))
            return ByteBuffer.wrap(digest).int and 0x7FFFFFFF
        }

        fun notificationIdFor(reminderId: String): Int = requestCodeFor(reminderId)

        fun buildFireIntent(context: Context, reminder: PendingReminder): Intent =
            Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderReceiver.ACTION_FIRE
                data = Uri.fromParts(REMINDER_URI_SCHEME, reminder.id, null)
                putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminder.id)
                putExtra(ReminderReceiver.EXTRA_REMINDER_KIND, reminder.kind.name)
                putExtra(ReminderReceiver.EXTRA_TITLE, reminder.title)
                putExtra(ReminderReceiver.EXTRA_SUBTITLE, reminder.subtitle)
                putExtra(ReminderReceiver.EXTRA_BODY, reminder.body)
                putExtra(ReminderReceiver.EXTRA_FIRE_MILLIS, reminder.fireEpochMillis)
                reminder.deadlineId?.let { putExtra(ReminderReceiver.EXTRA_DEADLINE_ID, it.toString()) }
                reminder.courseId?.let { putExtra(ReminderReceiver.EXTRA_COURSE_ID, it.toString()) }
            }
    }
}

/**
 * Coordinates planning, alarm scheduling, persistence (`pending-reminders.json`),
 * and interactive snooze/done notification actions within [OWN_LIMIT] and [CLASS_LIMIT].
 */
class ReminderScheduler(
    dataDir: File,
    private val backend: ReminderAlarmBackend,
    private val nowProvider: () -> Instant = { Instant.now() },
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val strings: ReminderStringProvider = DefaultReminderStringProvider,
) {
    private val file = File(dataDir, FILE_NAME)
    private var lastPersistedBytes: ByteArray? = null

    private val _pending = MutableStateFlow(loadPending())
    val pending: StateFlow<List<PendingReminder>> = _pending.asStateFlow()

    @Synchronized
    fun pendingSummary(): List<PendingReminder> = _pending.value

    @Synchronized
    fun reload() {
        _pending.value = loadPending()
    }

    @Synchronized
    fun removeFired(reminderId: String) {
        reloadIfDiskChanged()
        val current = _pending.value
        val next = current.filterNot { it.id == reminderId }
        if (next.size != current.size) {
            persist(next)
        }
    }

    @Synchronized
    fun sync(
        deadlines: DeadlineBook,
        library: TimetableLibrary,
        preferences: NotificationPreferences,
        courseCode: (UUID?) -> String?,
    ) {
        reloadIfDiskChanged()
        val previous = _pending.value
        if (!backend.canPostNotifications()) {
            for (item in previous) {
                backend.cancel(item.id)
            }
            persist(emptyList())
            return
        }

        val now = nowProvider()
        val zone = zoneProvider()
        val nowMillis = now.toEpochMilli()
        val deadlinesById = deadlines.deadlines.associateBy { it.id }

        val activeSnoozes = previous
            .filter { item ->
                if (!item.id.startsWith(SNOOZE_PREFIX) || item.fireEpochMillis <= nowMillis) {
                    return@filter false
                }
                if (!preferences.deadlinesEnabled) return@filter false
                val dId = item.deadlineId ?: return@filter false
                val deadline = deadlinesById[dId] ?: return@filter false
                !deadline.isDone && deadline.kind in preferences.deadlineKinds
            }
            .sortedWith(compareBy<PendingReminder>({ it.fireEpochMillis }, { it.id }))
            .take(OWN_LIMIT)

        val remainingCapacity = (OWN_LIMIT - activeSnoozes.size).coerceAtLeast(0)
        val deadlinePlans = NotificationPlanner.deadlineReminders(
            book = deadlines,
            preferences = preferences,
            now = now,
            zone = zone,
            limit = remainingCapacity,
        ).map { toPendingReminder(it, courseCode) }

        val classPlans = NotificationPlanner.classReminders(
            library = library,
            preferences = preferences,
            now = now,
            zone = zone,
            horizonDays = 7,
            limit = minOf(CLASS_LIMIT, remainingCapacity),
        ).map { toPendingReminder(it, preferences.classLeadMinutes) }

        val chosenPlanned = (deadlinePlans + classPlans)
            .sortedWith(compareBy<PendingReminder>({ it.fireEpochMillis }, { it.id }))
            .take(remainingCapacity)

        val target = (activeSnoozes + chosenPlanned)
            .sortedWith(compareBy<PendingReminder>({ it.fireEpochMillis }, { it.id }))
            .take(OWN_LIMIT)

        val targetIds = target.mapTo(HashSet()) { it.id }
        for (old in previous) {
            if (old.id !in targetIds) {
                backend.cancel(old.id)
            }
        }
        for (reminder in target) {
            backend.schedule(reminder)
        }
        persist(target)
    }

    @Synchronized
    fun handleAction(
        action: DeadlineAction,
        deadlineId: UUID,
        title: String,
        subtitle: String,
        body: String,
        morning: TimeOfDay,
        deadlineStore: DeadlineStore,
        library: TimetableLibrary,
        preferences: NotificationPreferences,
        courseCode: (UUID?) -> String?,
    ) {
        val snoozeReminderId = snoozeId(deadlineId)
        when (action) {
            DeadlineAction.DONE -> {
                backend.cancel(snoozeReminderId)
                val withoutSnooze = _pending.value.filterNot { it.id == snoozeReminderId }
                if (withoutSnooze.size != _pending.value.size) {
                    persist(withoutSnooze)
                }
                deadlineStore.setDone(deadlineId, true)
                sync(
                    deadlines = deadlineStore.book.value,
                    library = library,
                    preferences = preferences,
                    courseCode = courseCode,
                )
            }

            DeadlineAction.SNOOZE_10M -> {
                scheduleSnooze(
                    snoozeReminderId = snoozeReminderId,
                    deadlineId = deadlineId,
                    title = title,
                    subtitle = subtitle,
                    body = body,
                    fireAt = nowProvider().plusSeconds(600L),
                )
            }

            DeadlineAction.SNOOZE_1H -> {
                scheduleSnooze(
                    snoozeReminderId = snoozeReminderId,
                    deadlineId = deadlineId,
                    title = title,
                    subtitle = subtitle,
                    body = body,
                    fireAt = nowProvider().plusSeconds(3_600L),
                )
            }

            DeadlineAction.REMIND_TOMORROW -> {
                val zone = zoneProvider()
                val tomorrow = LocalDate.from(nowProvider(), zone).addingDays(1)
                val fireAt = ZonedDateTime.of(
                    tomorrow.toJavaLocalDate(),
                    LocalTime.of(minOf(morning.hour, 23), morning.minute),
                    zone,
                ).toInstant()
                scheduleSnooze(
                    snoozeReminderId = snoozeReminderId,
                    deadlineId = deadlineId,
                    title = title,
                    subtitle = subtitle,
                    body = body,
                    fireAt = fireAt,
                )
            }
        }
    }

    private fun scheduleSnooze(
        snoozeReminderId: String,
        deadlineId: UUID,
        title: String,
        subtitle: String,
        body: String,
        fireAt: Instant,
    ) {
        if (!backend.canPostNotifications()) return
        reloadIfDiskChanged()
        val reminder = PendingReminder(
            id = snoozeReminderId,
            kind = PendingReminder.Kind.DEADLINE,
            title = title,
            subtitle = subtitle,
            body = body,
            fireEpochMillis = fireAt.toEpochMilli(),
            deadlineId = deadlineId,
        )
        val withoutExisting = _pending.value.filterNot { it.id == snoozeReminderId }
        val maxWithoutNew = (OWN_LIMIT - 1).coerceAtLeast(0)
        val kept = if (withoutExisting.size > maxWithoutNew) {
            for (dropped in withoutExisting.drop(maxWithoutNew)) {
                backend.cancel(dropped.id)
            }
            withoutExisting.take(maxWithoutNew)
        } else {
            withoutExisting
        }
        val next = (kept + reminder)
            .sortedWith(compareBy<PendingReminder>({ it.fireEpochMillis }, { it.id }))
        backend.schedule(reminder)
        persist(next)
    }

    private fun toPendingReminder(
        item: DeadlineReminder,
        courseCode: (UUID?) -> String?,
    ): PendingReminder {
        val kindLabel = strings.deadlineKindLabel(item.deadline.kind)
        val code = courseCode(item.deadline.courseID)?.takeIf { it.isNotBlank() }
        val subtitle = listOfNotNull(code, kindLabel).joinToString(" · ")
        val dueText = strings.dueBody(strings.dateText(item.deadline.date), item.deadline.time?.text)
        return when (item.kind) {
            is DeadlineReminder.Kind.Alert -> PendingReminder(
                id = item.id,
                kind = PendingReminder.Kind.DEADLINE,
                title = item.deadline.title,
                subtitle = subtitle,
                body = dueText,
                fireEpochMillis = item.fireDate.toEpochMilli(),
                deadlineId = item.deadline.id,
                courseId = item.deadline.courseID,
            )

            is DeadlineReminder.Kind.FollowUp -> PendingReminder(
                id = item.id,
                kind = PendingReminder.Kind.DEADLINE,
                title = strings.followUpTitle(item.deadline.title),
                subtitle = subtitle,
                body = strings.followUpBody(
                    listOfNotNull(strings.dateText(item.deadline.date), item.deadline.time?.text).joinToString(" · "),
                ),
                fireEpochMillis = item.fireDate.toEpochMilli(),
                deadlineId = item.deadline.id,
                courseId = item.deadline.courseID,
            )
        }
    }

    private fun toPendingReminder(
        item: ClassReminder,
        leadMinutes: Int,
    ): PendingReminder {
        val courseLabel = item.code.ifBlank { item.title }
        val subtitle = listOfNotNull(
            item.kind.takeIf { it.isNotBlank() },
            item.section.takeIf { it.isNotBlank() },
        ).joinToString(" ")
        return PendingReminder(
            id = item.id,
            kind = PendingReminder.Kind.CLASS_START,
            title = strings.classTitle(courseLabel, leadMinutes),
            subtitle = subtitle,
            body = item.location,
            fireEpochMillis = item.fireDate.toEpochMilli(),
            courseId = item.courseID,
        )
    }

    private fun reloadIfDiskChanged() {
        if (!file.exists()) {
            if (lastPersistedBytes != null) {
                lastPersistedBytes = null
                _pending.value = emptyList()
            }
            return
        }
        val diskBytes = try {
            file.readBytes()
        } catch (_: IOException) {
            return
        }
        val previousBytes = lastPersistedBytes
        if (previousBytes == null || !diskBytes.contentEquals(previousBytes)) {
            lastPersistedBytes = diskBytes
            _pending.value = decodePending(diskBytes)
        }
    }

    private fun loadPending(): List<PendingReminder> {
        if (!file.exists()) {
            lastPersistedBytes = null
            return emptyList()
        }
        return try {
            val bytes = file.readBytes()
            lastPersistedBytes = bytes
            decodePending(bytes)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun decodePending(bytes: ByteArray): List<PendingReminder> = try {
        val text = bytes.toString(Charsets.UTF_8)
        CoreJson.json.decodeFromString(ListSerializer(PendingReminder.serializer()), text)
            .sortedWith(compareBy<PendingReminder>({ it.fireEpochMillis }, { it.id }))
    } catch (_: Exception) {
        emptyList()
    }

    private fun persist(list: List<PendingReminder>) {
        _pending.value = list
        try {
            val element = CoreJson.json.encodeToJsonElement(
                ListSerializer(PendingReminder.serializer()),
                list,
            )
            val bytes = CoreJson.encodeDeterministicPrettyBytes(element)
            AppFiles.writeAtomically(file, bytes)
            lastPersistedBytes = bytes
        } catch (_: IOException) {
            // Keep in-memory state if disk write fails.
        }
    }

    companion object {
        const val OWN_LIMIT = 64
        const val CLASS_LIMIT = 28
        const val FILE_NAME = "pending-reminders.json"
        private const val SNOOZE_PREFIX = "kitbag.snooze."

        fun snoozeId(deadlineId: UUID): String = "$SNOOZE_PREFIX$deadlineId"

        fun forContext(context: Context): ReminderScheduler = ReminderScheduler(
            dataDir = AppFiles.kitbagDir(context),
            backend = AndroidReminderAlarmBackend(context),
            strings = ContextReminderStringProvider(context),
        )
    }
}
