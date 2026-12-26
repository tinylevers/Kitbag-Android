package dev.kosuke.kitbag.widgets

import dev.kosuke.kitbag.support.displayText
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.kosuke.kitbag.support.inAppLanguage
import dev.kosuke.kitbag.MainActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.timetable.TimetableStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

/**
 * Jetpack Glance home-screen widget displaying the active term's current/next class,
 * today's schedule, and a compact weekly overview strip across responsive sizes.
 */
class TimetableWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = withContext(Dispatchers.IO) { load(context) }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_TIMETABLE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TIMETABLE, true)
        }

        provideContent {
            val revision by WidgetUpdater.revision.collectAsState()
            val content by produceState(initial, revision) { value = withContext(Dispatchers.IO) { load(context) } }
            GlanceTheme {
                TimetableWidgetContent(
                    snapshot = content.first,
                    localizedContext = content.second,
                    openIntent = openIntent,
                )
            }
        }
    }

    /** Reads the timetable from disk and sets the alarm for the next time the picture changes. */
    private fun load(context: Context): Pair<TimetableWidgetSnapshot, Context> {
        val library = TimetableStore.forContext(context).library.value
        val localized = context.inAppLanguage()
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        WidgetBoundaryAlarm.schedule(context, WidgetSnapshotBuilder.nextChange(library, now, zone))
        val snapshot = WidgetSnapshotBuilder.buildTimetable(
            library = library,
            now = now,
            zone = zone,
            locale = localized.resources.configuration.locales[0],
            timeText = { it.displayText(localized) },
        )
        return snapshot to localized
    }

    companion object {
        const val EXTRA_OPEN_TIMETABLE = "dev.kosuke.kitbag.extra.OPEN_TIMETABLE"
        private const val ACTION_OPEN_TIMETABLE = "dev.kosuke.kitbag.action.OPEN_TIMETABLE"

        val SMALL = DpSize(110.dp, 110.dp)
        val MEDIUM = DpSize(240.dp, 110.dp)
        val LARGE = DpSize(240.dp, 220.dp)
    }
}

/**
 * AppWidget receiver registering [TimetableWidget] with the Android launcher.
 */
class TimetableWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimetableWidget()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WidgetBoundaryAlarm.ACTION) {
            super.onReceive(context, intent)
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetUpdater.refreshAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}

@Composable
private fun TimetableWidgetContent(
    snapshot: TimetableWidgetSnapshot,
    localizedContext: Context,
    openIntent: Intent,
) {
    val size = LocalSize.current
    val isLarge = size.height >= TimetableWidget.LARGE.height
    val isMedium = !isLarge && size.width >= TimetableWidget.MEDIUM.width

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp)
            .clickable(actionStartActivity(openIntent)),
    ) {
        when {
            isLarge -> LargeTimetableContent(snapshot, localizedContext)
            isMedium -> MediumTimetableContent(snapshot, localizedContext)
            else -> SmallTimetableContent(snapshot, localizedContext)
        }
    }
}

@Composable
private fun SmallTimetableContent(
    snapshot: TimetableWidgetSnapshot,
    localizedContext: Context,
) {
    val item = snapshot.currentOrNext
    if (item == null) {
        EmptyTimetableBlock(
            message = localizedContext.getString(
                if (snapshot.todaySlots.isNotEmpty()) R.string.widget_timetable_done_today else R.string.widget_timetable_empty,
            ),
            termTitle = snapshot.termTitle,
            modifier = GlanceModifier.fillMaxSize(),
        )
        return
    }

    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.Top,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusBadge(
                label = localizedContext.getString(
                    if (snapshot.isCurrentInProgress) R.string.widget_timetable_now else R.string.widget_timetable_next,
                ),
                emphasized = snapshot.isCurrentInProgress,
            )
            if (!snapshot.termTitle.isNullOrBlank()) {
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = snapshot.termTitle,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = GlanceModifier.height(8.dp))
        Row(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .width(4.dp)
                    .height(44.dp)
                    .cornerRadius(2.dp)
                    .background(ColorProvider(Color(item.colorHex))),
            ) {}
            Spacer(modifier = GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = item.code.ifBlank { item.title },
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                if (item.code.isNotBlank() && item.title.isNotBlank()) {
                    Text(
                        text = item.title,
                        style = TextStyle(
                            color = GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 12.sp,
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = listOfNotNull(
                        listOfNotNull(item.dayLabel, "${item.startText}–${item.endText}").joinToString(" "),
                        item.location.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MediumTimetableContent(
    snapshot: TimetableWidgetSnapshot,
    localizedContext: Context,
) {
    val remaining = snapshot.todaySlots.filter { !it.isOver }
    Row(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .background(GlanceTheme.colors.surfaceVariant)
                .cornerRadius(12.dp)
                .padding(10.dp),
        ) {
            CurrentOrNextHero(
                item = snapshot.currentOrNext,
                isInProgress = snapshot.isCurrentInProgress,
                termTitle = snapshot.termTitle,
                localizedContext = localizedContext,
            )
        }
        Spacer(modifier = GlanceModifier.width(10.dp))
        Column(
            modifier = GlanceModifier.defaultWeight(),
        ) {
            Text(
                text = localizedContext.getString(R.string.widget_timetable_today_heading),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            if (remaining.isEmpty()) {
                Text(
                    text = localizedContext.getString(
                        if (snapshot.todaySlots.isNotEmpty()) R.string.widget_timetable_done_today else R.string.widget_timetable_empty,
                    ),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    ),
                    maxLines = 2,
                )
            } else {
                remaining.take(3).forEachIndexed { index, slot ->
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(bottom = if (index < remaining.take(3).lastIndex) 4.dp else 0.dp),
                    ) {
                        CompactSlotRow(slot = slot)
                    }
                }
            }
        }
    }
}

@Composable
private fun LargeTimetableContent(
    snapshot: TimetableWidgetSnapshot,
    localizedContext: Context,
) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(GlanceTheme.colors.surfaceVariant)
                .cornerRadius(12.dp)
                .padding(10.dp),
        ) {
            CurrentOrNextHero(
                item = snapshot.currentOrNext,
                isInProgress = snapshot.isCurrentInProgress,
                termTitle = snapshot.termTitle,
                localizedContext = localizedContext,
            )
        }
        Spacer(modifier = GlanceModifier.height(8.dp))
        Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            Text(
                text = localizedContext.getString(R.string.widget_timetable_today_heading),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            if (snapshot.todaySlots.isEmpty()) {
                Text(
                    text = localizedContext.getString(R.string.widget_timetable_empty),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    ),
                    maxLines = 1,
                )
            } else {
                val visibleSlots = snapshot.todaySlots.take(4)
                visibleSlots.forEachIndexed { index, slot ->
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(bottom = if (index < visibleSlots.lastIndex) 4.dp else 0.dp),
                    ) {
                        CompactSlotRow(slot = slot)
                    }
                }
            }
        }
        if (snapshot.weekDays.isNotEmpty()) {
            Spacer(modifier = GlanceModifier.height(8.dp))
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                Text(
                    text = localizedContext.getString(R.string.widget_timetable_week_heading),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                WeekOverviewStrip(
                    weekDays = snapshot.weekDays,
                    localizedContext = localizedContext,
                )
            }
        }
    }
}

@Composable
private fun CurrentOrNextHero(
    item: TimetableWidgetItem?,
    isInProgress: Boolean,
    termTitle: String?,
    localizedContext: Context,
) {
    if (item == null) {
        EmptyTimetableBlock(
            message = localizedContext.getString(R.string.widget_timetable_empty),
            termTitle = termTitle,
        )
        return
    }

    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusBadge(
            label = localizedContext.getString(
                if (isInProgress) R.string.widget_timetable_now else R.string.widget_timetable_next,
            ),
            emphasized = isInProgress,
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        Text(
            text = listOfNotNull(item.dayLabel, "${item.startText}–${item.endText}").joinToString(" "),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
    Spacer(modifier = GlanceModifier.height(6.dp))
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier
                .width(4.dp)
                .height(30.dp)
                .cornerRadius(2.dp)
                .background(ColorProvider(Color(item.colorHex))),
        ) {}
        Spacer(modifier = GlanceModifier.width(8.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = item.code.ifBlank { item.title },
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            val meta = listOfNotNull(
                item.title.takeIf { it.isNotBlank() && item.code.isNotBlank() },
                item.location.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CompactSlotRow(slot: TimetableWidgetItem) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier
                .size(8.dp)
                .cornerRadius(4.dp)
                .background(ColorProvider(Color(slot.colorHex))),
        ) {}
        Spacer(modifier = GlanceModifier.width(6.dp))
        Text(
            text = slot.startText,
            style = TextStyle(
                color = when {
                    slot.isInProgress -> GlanceTheme.colors.primary
                    slot.isOver -> GlanceTheme.colors.onSurfaceVariant
                    else -> GlanceTheme.colors.onSurface
                },
                fontSize = 11.sp,
                fontWeight = if (slot.isInProgress) FontWeight.Bold else FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        Text(
            text = slot.code.ifBlank { slot.title },
            style = TextStyle(
                color = if (slot.isOver) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        if (slot.location.isNotBlank()) {
            Spacer(modifier = GlanceModifier.width(4.dp))
            Text(
                text = slot.location,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WeekOverviewStrip(
    weekDays: List<DayScheduleSummary>,
    localizedContext: Context,
) {
    val locales = localizedContext.resources.configuration.locales
    val locale = if (locales.isEmpty) Locale.getDefault() else locales[0]
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        weekDays.forEachIndexed { index, daySummary ->
            val dayLabel = daySummary.day.toJavaDayOfWeek()
                .getDisplayName(JavaTextStyle.SHORT, locale)
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .padding(end = if (index < weekDays.lastIndex) 4.dp else 0.dp),
            ) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(
                            if (daySummary.isToday) {
                                GlanceTheme.colors.primaryContainer
                            } else {
                                GlanceTheme.colors.surfaceVariant
                            },
                        )
                        .cornerRadius(8.dp)
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = dayLabel,
                        style = TextStyle(
                            color = if (daySummary.isToday) {
                                GlanceTheme.colors.onPrimaryContainer
                            } else {
                                GlanceTheme.colors.onSurfaceVariant
                            },
                            fontSize = 10.sp,
                            fontWeight = if (daySummary.isToday) FontWeight.Bold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = if (daySummary.slotCount > 0) daySummary.slotCount.toString() else "–",
                        style = TextStyle(
                            color = if (daySummary.isToday) {
                                GlanceTheme.colors.onPrimaryContainer
                            } else {
                                GlanceTheme.colors.onSurface
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(
    label: String,
    emphasized: Boolean,
) {
    Box(
        modifier = GlanceModifier
            .background(
                if (emphasized) GlanceTheme.colors.primary else GlanceTheme.colors.primaryContainer,
            )
            .cornerRadius(6.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = if (emphasized) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onPrimaryContainer,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun EmptyTimetableBlock(
    message: String,
    termTitle: String?,
    modifier: GlanceModifier = GlanceModifier,
) {
    Column(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!termTitle.isNullOrBlank()) {
            Text(
                text = termTitle,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
        }
        Text(
            text = message,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 12.sp,
            ),
            maxLines = 2,
        )
    }
}
