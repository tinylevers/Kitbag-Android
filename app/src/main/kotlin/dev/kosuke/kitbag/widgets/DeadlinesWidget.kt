package dev.kosuke.kitbag.widgets

import dev.kosuke.kitbag.support.format
import dev.kosuke.kitbag.support.displayText
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dev.kosuke.kitbag.support.inAppLanguage
import dev.kosuke.kitbag.MainActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.calendar.NotificationPreferencesStore
import dev.kosuke.kitbag.calendar.ReminderReceiver
import dev.kosuke.kitbag.calendar.ReminderScheduler
import dev.kosuke.kitbag.support.SharedPreferencesKeyValueStore
import dev.kosuke.kitbag.timetable.TimetableStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

val DEADLINE_ID_KEY: ActionParameters.Key<String> = ActionParameters.Key("deadline_id")

/**
 * Jetpack Glance home-screen widget showing upcoming deadlines with one-tap completion.
 */
class DeadlinesWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = withContext(Dispatchers.IO) { load(context) }
        val openCalendarIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CALENDAR
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ReminderReceiver.EXTRA_OPEN_CALENDAR, true)
        }

        provideContent {
            val revision by WidgetUpdater.revision.collectAsState()
            val content by produceState(initial, revision) { value = withContext(Dispatchers.IO) { load(context) } }
            GlanceTheme {
                DeadlinesWidgetContent(
                    snapshot = content.first,
                    localizedContext = content.second,
                    openCalendarIntent = openCalendarIntent,
                )
            }
        }
    }

    private fun load(context: Context): Pair<DeadlinesWidgetSnapshot, Context> {
        val store = DeadlineStore.forContext(context)
        val localized = context.inAppLanguage()
        val timetables = TimetableStore.forContext(context)
        val snapshot = WidgetSnapshotBuilder.buildDeadlines(
            book = store.book.value,
            now = Instant.now(),
            zone = ZoneId.systemDefault(),
            maxItems = 6,
            locale = localized.resources.configuration.locales[0],
            courseCode = { timetables.course(it)?.code },
            dateText = { it.format("MMMEd", localized.resources.configuration.locales[0]) },
            timeText = { it.displayText(localized) },
        )
        return snapshot to localized
    }

    companion object {
        private const val ACTION_OPEN_CALENDAR = "dev.kosuke.kitbag.action.OPEN_CALENDAR"

        val SMALL = DpSize(180.dp, 110.dp)
        val MEDIUM = DpSize(240.dp, 160.dp)
        val LARGE = DpSize(240.dp, 240.dp)
    }
}

/**
 * Glance [ActionCallback] marking a single deadline done on [Dispatchers.IO], resyncing
 * reminders, and updating all [DeadlinesWidget] instances.
 */
class MarkDeadlineDoneAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val rawId = parameters[DEADLINE_ID_KEY] ?: return
        val id = runCatching { UUID.fromString(rawId) }.getOrNull() ?: return
        val appContext = context.applicationContext

        withContext(Dispatchers.IO) {
            ReminderReceiver.receiverMutex.withLock {
                val deadlineStore = DeadlineStore.forContext(appContext)
                val changed = WidgetDeadlineActions.markDeadlineDone(id, deadlineStore)
                if (changed) {
                    val timetableStore = TimetableStore.forContext(appContext)
                    val kv = SharedPreferencesKeyValueStore(
                        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                    )
                    val prefsStore = NotificationPreferencesStore(kv)
                    ReminderScheduler.forContext(appContext).sync(
                        deadlines = deadlineStore.book.value,
                        library = timetableStore.library.value,
                        preferences = prefsStore.preferences.value,
                        courseCode = { courseId -> courseId?.let { timetableStore.course(it)?.code } },
                    )
                }
                WidgetUpdater.refreshDeadlines(appContext)
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "kitbag_preferences"
    }
}

/**
 * AppWidget receiver registering [DeadlinesWidget] with the Android launcher.
 */
class DeadlinesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DeadlinesWidget()
}

@Composable
private fun DeadlinesWidgetContent(
    snapshot: DeadlinesWidgetSnapshot,
    localizedContext: Context,
    openCalendarIntent: Intent,
) {
    val size = LocalSize.current
    val maxVisible = when {
        size.height >= DeadlinesWidget.LARGE.height -> 6
        size.height >= DeadlinesWidget.MEDIUM.height -> 4
        else -> 2
    }
    val visibleItems = snapshot.items.take(maxVisible)
    val markDoneLabel = localizedContext.getString(R.string.widget_deadlines_mark_done)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp),
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openCalendarIntent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = localizedContext.getString(R.string.widget_deadlines_heading),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            if (snapshot.overdueCount > 0) {
                Spacer(modifier = GlanceModifier.width(6.dp))
                Box(
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.errorContainer)
                        .cornerRadius(8.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = localizedContext.getString(
                            R.string.widget_deadlines_overdue_fmt,
                            snapshot.overdueCount,
                        ),
                        style = TextStyle(
                            color = GlanceTheme.colors.onErrorContainer,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        if (visibleItems.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .clickable(actionStartActivity(openCalendarIntent)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = localizedContext.getString(R.string.widget_deadlines_empty),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    ),
                    maxLines = 2,
                )
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(
                    items = visibleItems,
                    itemId = { (it.id.mostSignificantBits xor it.id.leastSignificantBits) and Long.MAX_VALUE },
                ) { item ->
                    DeadlineWidgetRow(
                        item = item,
                        markDoneLabel = markDoneLabel,
                        openCalendarIntent = openCalendarIntent,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeadlineWidgetRow(
    item: DeadlineWidgetItem,
    markDoneLabel: String,
    openCalendarIntent: Intent,
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity(openCalendarIntent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(8.dp)
                    .cornerRadius(4.dp)
                    .background(
                        when {
                            item.isOverdue -> GlanceTheme.colors.error
                            item.isExam -> GlanceTheme.colors.primary
                            else -> GlanceTheme.colors.secondary
                        },
                    ),
            ) {}
            Spacer(modifier = GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = item.title,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = listOfNotNull(item.courseCode, item.dueText).joinToString(" · "),
                    style = TextStyle(
                        color = if (item.isOverdue) {
                            GlanceTheme.colors.error
                        } else {
                            GlanceTheme.colors.onSurfaceVariant
                        },
                        fontSize = 10.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = GlanceModifier.width(4.dp))
        Box(
            modifier = GlanceModifier
                .size(36.dp)
                .cornerRadius(18.dp)
                .semantics { contentDescription = markDoneLabel }
                .clickable(
                    actionRunCallback<MarkDeadlineDoneAction>(
                        actionParametersOf(DEADLINE_ID_KEY to item.id.toString()),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_check_circle),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(20.dp),
            )
        }
    }
}
