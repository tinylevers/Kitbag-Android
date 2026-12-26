package dev.kosuke.kitbag.calendar

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.kosuke.kitbag.support.openNotificationSettings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineAlert
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.DeadlineBucket
import dev.kosuke.kitbag.core.DeadlineImport
import dev.kosuke.kitbag.core.DeadlineKind
import dev.kosuke.kitbag.core.FetchBlock
import dev.kosuke.kitbag.core.ICalendar
import dev.kosuke.kitbag.core.ICSWriter
import dev.kosuke.kitbag.core.InstantInterval
import dev.kosuke.kitbag.core.LayoutWidth
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.MonthGrid
import dev.kosuke.kitbag.core.NotificationPreferences
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.core.USUAL_REMINDER
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.support.ShareHelper
import dev.kosuke.kitbag.timetable.termName
import dev.kosuke.kitbag.theme.KitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.strongColor
import dev.kosuke.kitbag.timetable.TimetableStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.UUID
import dev.kosuke.kitbag.support.displayText
import androidx.compose.ui.res.pluralStringResource

private val LocalDateSaver: Saver<LocalDate, String> = Saver(
    save = { it.text },
    restore = { LocalDate.parse(it) },
)

private enum class CalendarMode {
    MONTH,
    UPCOMING,
}

private sealed interface CalendarStatus {
    data object ImportError : CalendarStatus
    data object ImportNoEvents : CalendarStatus
    data object ImportNoneInWindow : CalendarStatus
    data object ExportFailed : CalendarStatus
    data class ImportedCount(val count: Int) : CalendarStatus
}

/**
 * Full Calendar module with MonthGrid + DayAgenda, Upcoming grouped list + Done section,
 * Deadline editor with multi-alert quiet-hours preview, .ics/.json SAF import/export, and
 * encrypted calendar subscriptions.
 */
@Composable
fun CalendarScreen(
    deadlineStore: DeadlineStore,
    subscriptionStore: SubscriptionStore,
    timetableStore: TimetableStore,
    notificationPreferencesStore: NotificationPreferencesStore,
    now: Instant,
    onOpenReminders: () -> Unit,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val scope = rememberCoroutineScope()

    val book by deadlineStore.book.collectAsState()
    val setAsideNotice by deadlineStore.setAsideUnreadableFile.collectAsState()
    val saveFailedNotice by deadlineStore.lastSaveFailed.collectAsState()
    val subscriptions by subscriptionStore.subscriptions.collectAsState()
    val eventsVersion by subscriptionStore.eventsVersion.collectAsState()
    val isRefreshingSubs by subscriptionStore.isRefreshing.collectAsState()
    val library by timetableStore.library.collectAsState()
    val preferences by notificationPreferencesStore.preferences.collectAsState()

    val today = remember(now, zone) { LocalDate.from(now, zone) }
    val firstWeekday = remember {
        Weekday.from(WeekFields.of(Locale.getDefault()).firstDayOfWeek)
    }

    var mode by rememberSaveable { mutableStateOf(CalendarMode.MONTH) }
    var displayedMonth by rememberSaveable(stateSaver = LocalDateSaver) {
        mutableStateOf(LocalDate(today.year, today.month, 1))
    }
    var selectedDay by rememberSaveable(stateSaver = LocalDateSaver) { mutableStateOf(today) }
    var doneExpanded by rememberSaveable { mutableStateOf(false) }

    var showMenu by remember { mutableStateOf(false) }
    var editingDeadline by remember { mutableStateOf<Pair<Deadline?, LocalDate>?>(null) }
    var showSubscriptionsDialog by remember { mutableStateOf(false) }
    var importPreview by remember { mutableStateOf<List<Deadline>?>(null) }
    var status by remember { mutableStateOf<CalendarStatus?>(null) }

    val activeTerm = remember(library, now, zone) { library.active(now, zone) }
    val allCourses = remember(library) {
        library.ordered.flatMap { it.courses }.distinctBy { it.id }
    }
    val coursesById = remember(allCourses) { allCourses.associateBy { it.id } }

    val grid = remember(displayedMonth, firstWeekday) {
        MonthGrid.containing(displayedMonth, firstWeekday = firstWeekday)
    }
    val monthStartDay = grid.weeks.first().first()
    val monthEndDay = grid.weeks.last().last()
    val subscriptionCounts = remember(subscriptions, eventsVersion, monthStartDay, monthEndDay, zone) {
        subscriptionStore.counts(monthStartDay, monthEndDay, zone)
    }
    val daySubscribedEvents = remember(subscriptions, eventsVersion, selectedDay, zone) {
        subscriptionStore.occurrencesOn(selectedDay, zone)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { ShareHelper.readUriBytes(context, uri) }
            if (bytes == null) {
                status = CalendarStatus.ImportError
                return@launch
            }
            val text = bytes.toString(Charsets.UTF_8)
            val trimmed = text.trimStart()
            if (trimmed.startsWith("{")) {
                val parsedBook = try {
                    val obj = CoreJson.json.parseToJsonElement(text) as? JsonObject
                    if (obj != null && obj["deadlines"] is JsonArray) {
                        CoreJson.json.decodeFromJsonElement(DeadlineBook.serializer(), obj)
                    } else {
                        null
                    }
                } catch (_: Exception) {
                    null
                }
                if (parsedBook == null) {
                    status = CalendarStatus.ImportError
                } else if (parsedBook.deadlines.isEmpty()) {
                    status = CalendarStatus.ImportNoEvents
                } else {
                    deadlineStore.importDeadlines(parsedBook.deadlines)
                    status = CalendarStatus.ImportedCount(parsedBook.deadlines.size)
                }
            } else {
                val events = withContext(Dispatchers.Default) {
                    ICalendar.parse(text, defaultZone = zone)
                }
                if (events.isEmpty()) {
                    status = if (text.contains("BEGIN:VCALENDAR", ignoreCase = true)) {
                        CalendarStatus.ImportNoEvents
                    } else {
                        CalendarStatus.ImportError
                    }
                    return@launch
                }
                // From two months back to a little over a year ahead, as on iOS.
                val importNow = Instant.now()
                val window = InstantInterval(
                    start = importNow.minus(Duration.ofDays(60)),
                    end = importNow.plus(Duration.ofDays(400)),
                )
                val candidates = DeadlineImport.deadlines(
                    events = events,
                    courses = allCourses,
                    existing = book.deadlines,
                    zone = zone,
                    window = window,
                    defaultAlerts = { kind -> preferences.alerts(kind) },
                )
                if (candidates.isEmpty()) {
                    status = CalendarStatus.ImportNoneInWindow
                } else {
                    importPreview = candidates
                }
            }
        }
    }

    val exportDeadlinesIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val deadlinesSnapshot = book.deadlines
        val codesSnapshot = coursesById.mapValues { it.value.code }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val icsText = ICSWriter.deadlines(
                    deadlines = deadlinesSnapshot,
                    courseCode = { id -> id?.let { codesSnapshot[it] } },
                    zone = zone,
                    now = now,
                    allDayTime = preferences.allDayTime,
                )
                ShareHelper.writeUriBytes(context, uri, icsText.toByteArray(Charsets.UTF_8))
            }
            if (!ok) {
                status = CalendarStatus.ExportFailed
            }
        }
    }

    val exportClassesIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar"),
    ) { uri ->
        val term = activeTerm ?: library.ordered.firstOrNull()
        if (uri == null || term == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val icsText = ICSWriter.classes(term = term, zone = zone, now = now)
                ShareHelper.writeUriBytes(context, uri, icsText.toByteArray(Charsets.UTF_8))
            }
            if (!ok) {
                status = CalendarStatus.ExportFailed
            }
        }
    }

    val exportDeadlinesJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bookSnapshot = book
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                ShareHelper.writeUriBytes(context, uri, bookSnapshot.fileData())
            }
            if (!ok) {
                status = CalendarStatus.ExportFailed
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModuleTopBar(
                title = stringResource(R.string.module_calendar),
                actions = {
                    TextButton(
                        onClick = {
                            displayedMonth = LocalDate(today.year, today.month, 1)
                            selectedDay = today
                        },
                    ) {
                        Text(stringResource(R.string.nav_today))
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.calendar_options),
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_import_file)) },
                                onClick = {
                                    showMenu = false
                                    importLauncher.launch(
                                        arrayOf(
                                            "text/calendar",
                                            "application/json",
                                            "text/plain",
                                            "*/*",
                                        ),
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_export_deadlines_ics)) },
                                onClick = {
                                    showMenu = false
                                    exportDeadlinesIcsLauncher.launch("Deadlines.ics")
                                },
                            )
                            val exportTerm = activeTerm ?: library.ordered.firstOrNull()
                            if (exportTerm != null && exportTerm.courses.any { it.meetings.isNotEmpty() }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.calendar_export_classes_ics)) },
                                    onClick = {
                                        showMenu = false
                                        val name = exportTerm?.termName(context).orEmpty()
                                        exportClassesIcsLauncher.launch(
                                            ShareHelper.sanitizeFileName("$name.ics", fallback = "Classes.ics"),
                                        )
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_export_deadlines_json)) },
                                onClick = {
                                    showMenu = false
                                    exportDeadlinesJsonLauncher.launch("Deadlines.json")
                                },
                            )
                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_subscriptions_menu)) },
                                onClick = {
                                    showMenu = false
                                    showSubscriptionsDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.calendar_reminders_menu)) },
                                onClick = {
                                    showMenu = false
                                    onOpenReminders()
                                },
                            )
                        }
                    }
                },
            )

            // Segmented Month / Upcoming toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CalendarModeButton(
                    label = stringResource(R.string.calendar_mode_month),
                    selected = mode == CalendarMode.MONTH,
                    onClick = { mode = CalendarMode.MONTH },
                    modifier = Modifier.weight(1f),
                )
                CalendarModeButton(
                    label = stringResource(R.string.calendar_mode_upcoming),
                    selected = mode == CalendarMode.UPCOMING,
                    onClick = { mode = CalendarMode.UPCOMING },
                    modifier = Modifier.weight(1f),
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val layoutWidth = LayoutWidth.fromWidth(maxWidth.value.toDouble())
                if (layoutWidth.hasTwoPanes && mode == CalendarMode.MONTH) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (setAsideNotice) {
                                NoticeCard(
                                    text = stringResource(R.string.calendar_unreadable_notice),
                                    onDismiss = { deadlineStore.dismissNotices() },
                                )
                            }
                            if (saveFailedNotice) {
                                NoticeCard(
                                    text = stringResource(R.string.calendar_save_failed_notice),
                                    onDismiss = { deadlineStore.dismissNotices() },
                                )
                            }
                            MonthCalendarCard(
                                grid = grid,
                                today = today,
                                selectedDay = selectedDay,
                                firstWeekday = firstWeekday,
                                book = book,
                                subscriptionCounts = subscriptionCounts,
                                zone = zone,
                                onPrevMonth = {
                                    val prev = grid.shifted(-1, firstWeekday)
                                    displayedMonth = prev.month
                                },
                                onNextMonth = {
                                    val next = grid.shifted(1, firstWeekday)
                                    displayedMonth = next.month
                                },
                                onSelectDay = { day ->
                                    selectedDay = day
                                    if (!grid.contains(day)) {
                                        displayedMonth = LocalDate(day.year, day.month, 1)
                                    }
                                },
                            )
                            Spacer(modifier = Modifier.height(76.dp))
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            DayAgendaSection(
                                selectedDay = selectedDay,
                                library = library,
                                activeTerm = activeTerm,
                                book = book,
                                coursesById = coursesById,
                                subscribedEvents = daySubscribedEvents,
                                zone = zone,
                                onToggleDone = { d -> deadlineStore.setDone(d.id, !d.isDone) },
                                onEditDeadline = { d -> editingDeadline = d to d.date },
                            )
                            Spacer(modifier = Modifier.height(76.dp))
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (setAsideNotice) {
                                NoticeCard(
                                    text = stringResource(R.string.calendar_unreadable_notice),
                                    onDismiss = { deadlineStore.dismissNotices() },
                                )
                            }
                            if (saveFailedNotice) {
                                NoticeCard(
                                    text = stringResource(R.string.calendar_save_failed_notice),
                                    onDismiss = { deadlineStore.dismissNotices() },
                                )
                            }

                            when (mode) {
                                CalendarMode.MONTH -> {
                                    MonthCalendarCard(
                                        grid = grid,
                                        today = today,
                                        selectedDay = selectedDay,
                                        firstWeekday = firstWeekday,
                                        book = book,
                                        subscriptionCounts = subscriptionCounts,
                                        zone = zone,
                                        onPrevMonth = {
                                            val prev = grid.shifted(-1, firstWeekday)
                                            displayedMonth = prev.month
                                        },
                                        onNextMonth = {
                                            val next = grid.shifted(1, firstWeekday)
                                            displayedMonth = next.month
                                        },
                                        onSelectDay = { day ->
                                            selectedDay = day
                                            if (!grid.contains(day)) {
                                                displayedMonth = LocalDate(day.year, day.month, 1)
                                            }
                                        },
                                    )

                                    DayAgendaSection(
                                        selectedDay = selectedDay,
                                        library = library,
                                        activeTerm = activeTerm,
                                        book = book,
                                        coursesById = coursesById,
                                        subscribedEvents = daySubscribedEvents,
                                        zone = zone,
                                        onToggleDone = { d -> deadlineStore.setDone(d.id, !d.isDone) },
                                        onEditDeadline = { d -> editingDeadline = d to d.date },
                                    )
                                }

                                CalendarMode.UPCOMING -> {
                                    UpcomingDeadlinesSection(
                                        book = book,
                                        coursesById = coursesById,
                                        now = now,
                                        zone = zone,
                                        doneExpanded = doneExpanded,
                                        onToggleDoneSection = { doneExpanded = !doneExpanded },
                                        onToggleDone = { d -> deadlineStore.setDone(d.id, !d.isDone) },
                                        onEditDeadline = { d -> editingDeadline = d to d.date },
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(76.dp))
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { editingDeadline = null to selectedDay },
            containerColor = colors.accent,
            contentColor = colors.onAccent,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.calendar_add_deadline),
            )
        }
    }

    editingDeadline?.let { (existing, defaultDay) ->
        DeadlineEditorDialog(
            existing = existing,
            defaultDate = defaultDay,
            courses = allCourses,
            preferences = preferences,
            now = now,
            zone = zone,
            onSave = { saved ->
                deadlineStore.upsert(saved)
                editingDeadline = null
            },
            onDelete = existing?.let { target ->
                {
                    deadlineStore.remove(target.id)
                    editingDeadline = null
                }
            },
            onDismiss = { editingDeadline = null },
        )
    }

    importPreview?.let { candidates ->
        ImportPreviewDialog(
            candidates = candidates,
            existingSourceUids = remember(book) {
                book.deadlines.mapNotNullTo(HashSet()) { it.sourceUID }
            },
            coursesById = coursesById,
            onImport = { chosen ->
                deadlineStore.importDeadlines(chosen)
                importPreview = null
                status = CalendarStatus.ImportedCount(chosen.size)
            },
            onDismiss = { importPreview = null },
        )
    }

    if (showSubscriptionsDialog) {
        SubscriptionsDialog(
            subscriptions = subscriptions,
            isRefreshing = isRefreshingSubs,
            zone = zone,
            onAdd = { name, address -> subscriptionStore.add(name, address) },
            onRefresh = { id -> subscriptionStore.refresh(id, byRequest = true) },
            onSetShowsOnToday = { id, shows -> subscriptionStore.setShowsOnToday(id, shows) },
            onRemove = { id -> subscriptionStore.remove(id) },
            onDismiss = { showSubscriptionsDialog = false },
        )
    }

    status?.let { currentStatus ->
        val msg = when (currentStatus) {
            CalendarStatus.ImportError -> stringResource(R.string.calendar_import_error)
            CalendarStatus.ImportNoEvents -> stringResource(R.string.calendar_import_no_events)
            CalendarStatus.ImportNoneInWindow -> stringResource(R.string.calendar_import_none_in_window)
            CalendarStatus.ExportFailed -> stringResource(R.string.timetable_export_failed)
            is CalendarStatus.ImportedCount -> stringResource(R.string.calendar_import_count_fmt, currentStatus.count)
        }
        AlertDialog(
            onDismissRequest = { status = null },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { status = null }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

@Composable
private fun CalendarModeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    Surface(
        onClick = onClick,
        modifier = modifier
            .sizeIn(minHeight = 42.dp)
            .semantics { this.selected = selected },
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.accent else colors.surfaceElevated,
        contentColor = if (selected) colors.onAccent else colors.ink,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NoticeCard(
    text: String,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    ThemedCard(containerColor = colors.surfaceElevated) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_dismiss))
            }
        }
    }
}

@Composable
private fun MonthCalendarCard(
    grid: MonthGrid,
    today: LocalDate,
    selectedDay: LocalDate,
    firstWeekday: Weekday,
    book: DeadlineBook,
    subscriptionCounts: Map<LocalDate, Int>,
    zone: ZoneId,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    val monthPattern = stringResource(R.string.calendar_month_year_pattern)
    val monthHeading = remember(grid.month, locale, monthPattern) {
        val ym = YearMonth.of(grid.month.year, grid.month.month)
        ym.format(DateTimeFormatter.ofPattern(monthPattern, locale))
    }
    val columns = remember(firstWeekday) { MonthGrid.columnOrder(firstWeekday) }

    ThemedCard(contentPadding = PaddingValues(12.dp)) {
        // Month header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onPrevMonth) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.calendar_prev_month),
                    tint = colors.ink,
                )
            }
            Text(
                text = monthHeading,
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
            )
            IconButton(onClick = onNextMonth) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.calendar_next_month),
                    tint = colors.ink,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Weekday column headers
        Row(modifier = Modifier.fillMaxWidth()) {
            for (wd in columns) {
                val label = wd.toJavaDayOfWeek().getDisplayName(TextStyle.NARROW, locale)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Weeks grid
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (week in grid.weeks) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (day in week) {
                        val inMonth = grid.contains(day)
                        val isSelected = day == selectedDay
                        val isToday = day == today
                        val openKinds = book.openKinds(day)
                        val hasDone = book.on(day, zone).any { it.isDone }
                        val hasExternal = (subscriptionCounts[day] ?: 0) > 0

                        val dayCd = day.displayText()
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minHeight = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isSelected -> colors.accent
                                        isToday -> colors.accentSoft
                                        else -> Color.Transparent
                                    },
                                )
                                .clickable { onSelectDay(day) }
                                .semantics {
                                    contentDescription = dayCd
                                    this.selected = isSelected
                                }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = day.day.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        isSelected -> colors.onAccent
                                        isToday -> colors.accent
                                        inMonth -> colors.ink
                                        else -> colors.inkMuted.copy(alpha = 0.45f)
                                    },
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.height(7.dp),
                                ) {
                                    for (kind in openKinds.distinct().take(3)) {
                                        val dotColor = if (isSelected) {
                                            colors.onAccent
                                        } else {
                                            kind.indicatorColor(colors)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                    }
                                    if (openKinds.isEmpty() && hasDone) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) {
                                                        colors.onAccent.copy(alpha = 0.7f)
                                                    } else {
                                                        colors.inkMuted.copy(alpha = 0.65f)
                                                    },
                                                ),
                                        )
                                    }
                                    if (hasExternal) {
                                        val ringColor = if (isSelected) colors.onAccent else colors.accent
                                        Canvas(modifier = Modifier.size(6.dp)) {
                                            drawCircle(
                                                color = ringColor,
                                                style = Stroke(width = 1.4.dp.toPx()),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayAgendaSection(
    selectedDay: LocalDate,
    library: TimetableLibrary,
    activeTerm: Timetable?,
    book: DeadlineBook,
    coursesById: Map<UUID, Course>,
    subscribedEvents: List<SubscribedOccurrence>,
    zone: ZoneId,
    onToggleDone: (Deadline) -> Unit,
    onEditDeadline: (Deadline) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    val dayTitle = remember(selectedDay, locale) {
        selectedDay.toJavaLocalDate().format(
            DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale),
        )
    }

    val termMarkers = remember(library, selectedDay) {
        buildList {
            for (term in library.ordered) {
                val title = term.title.ifBlank { "" }
                if (title.isBlank()) continue
                if (term.startDate == selectedDay) add(title to true)
                if (term.endDate == selectedDay) add(title to false)
            }
        }
    }

    val dayTerm = remember(library, activeTerm, selectedDay) {
        library.ordered.firstOrNull { !it.isGradesOnly && it.hasDates && it.contains(selectedDay) }
            ?: activeTerm
    }
    val daySlots = remember(dayTerm, selectedDay) {
        dayTerm?.slots(on = selectedDay).orEmpty()
    }
    val dayDeadlines = remember(book, selectedDay, zone) {
        book.on(selectedDay, zone)
    }

    SectionHeading(title = dayTitle)

    if (termMarkers.isEmpty() && daySlots.isEmpty() && dayDeadlines.isEmpty() && subscribedEvents.isEmpty()) {
        ThemedCard {
            Text(
                text = stringResource(R.string.calendar_nothing_on_day),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
            )
        }
        return
    }

    if (termMarkers.isNotEmpty()) {
        ThemedCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((title, isStart) in termMarkers) {
                    Text(
                        text = stringResource(
                            if (isStart) R.string.calendar_term_begins_fmt else R.string.calendar_term_ends_fmt,
                            title,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent,
                    )
                }
            }
        }
    }

    if (dayDeadlines.isNotEmpty()) {
        ThemedCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dayDeadlines.forEachIndexed { idx, deadline ->
                    DeadlineRow(
                        deadline = deadline,
                        course = deadline.courseID?.let { coursesById[it] },
                        showDate = false,
                        onToggleDone = { onToggleDone(deadline) },
                        onClick = { onEditDeadline(deadline) },
                    )
                    if (idx < dayDeadlines.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                    }
                }
            }
        }
    }

    if (daySlots.isNotEmpty()) {
        ThemedCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                daySlots.forEachIndexed { idx, slot ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(slot.course.color.strongColor()),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "${slot.meeting.start.text}–${slot.meeting.end.text}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary,
                            modifier = Modifier.width(88.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = slot.course.code.ifBlank { slot.course.title },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(
                                slot.meeting.label.takeIf { it.isNotBlank() },
                                slot.meeting.location.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (idx < daySlots.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                    }
                }
            }
        }
    }

    if (subscribedEvents.isNotEmpty()) {
        ThemedCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                subscribedEvents.forEachIndexed { idx, occ ->
                    SubscribedOccurrenceRow(occ = occ, zone = zone)
                    if (idx < subscribedEvents.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscribedOccurrenceRow(
    occ: SubscribedOccurrence,
    zone: ZoneId,
) {
    val colors = LocalKitbagColors.current
    val timeLabel = if (occ.event.isAllDay) {
        stringResource(R.string.calendar_all_day)
    } else {
        val startZdt = occ.start.atZone(zone)
        val startStr = TimeOfDay.of(startZdt.hour, startZdt.minute).text
        val endZdt = occ.end?.atZone(zone)
        if (endZdt != null && endZdt.toLocalDate() == startZdt.toLocalDate()) {
            "$startStr–${TimeOfDay.of(endZdt.hour, endZdt.minute).text}"
        } else {
            startStr
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(10.dp)) {
            drawCircle(
                color = colors.accent,
                style = Stroke(width = 1.8.dp.toPx()),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = occ.event.title.ifBlank { occ.subscriptionName },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                occ.subscriptionName,
                timeLabel,
                occ.event.location.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UpcomingDeadlinesSection(
    book: DeadlineBook,
    coursesById: Map<UUID, Course>,
    now: Instant,
    zone: ZoneId,
    doneExpanded: Boolean,
    onToggleDoneSection: () -> Unit,
    onToggleDone: (Deadline) -> Unit,
    onEditDeadline: (Deadline) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val groups = remember(book, now, zone) { book.grouped(now, zone) }
    val doneItems = remember(book, zone) { book.done(zone) }

    if (groups.isEmpty() && doneItems.isEmpty()) {
        ThemedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.calendar_no_deadlines),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                )
                Text(
                    text = stringResource(R.string.calendar_no_deadlines_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    for (group in groups) {
        val bucketTitle = when (group.bucket) {
            DeadlineBucket.OVERDUE -> stringResource(R.string.calendar_bucket_overdue)
            DeadlineBucket.TODAY -> stringResource(R.string.calendar_bucket_today)
            DeadlineBucket.TOMORROW -> stringResource(R.string.calendar_bucket_tomorrow)
            DeadlineBucket.THIS_WEEK -> stringResource(R.string.calendar_bucket_this_week)
            DeadlineBucket.LATER -> stringResource(R.string.calendar_bucket_later)
        }
        SectionHeading(title = bucketTitle)
        ThemedCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                group.deadlines.forEachIndexed { idx, deadline ->
                    DeadlineRow(
                        deadline = deadline,
                        course = deadline.courseID?.let { coursesById[it] },
                        showDate = true,
                        isOverdue = group.bucket == DeadlineBucket.OVERDUE,
                        onToggleDone = { onToggleDone(deadline) },
                        onClick = { onEditDeadline(deadline) },
                    )
                    if (idx < group.deadlines.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                    }
                }
            }
        }
    }

    if (doneItems.isNotEmpty()) {
        ThemedCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleDoneSection)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "${stringResource(R.string.calendar_done_section)} (${doneItems.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.inkSecondary,
                )
                Icon(
                    imageVector = if (doneExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.inkSecondary,
                )
            }
            if (doneExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    doneItems.forEachIndexed { idx, deadline ->
                        DeadlineRow(
                            deadline = deadline,
                            course = deadline.courseID?.let { coursesById[it] },
                            showDate = true,
                            onToggleDone = { onToggleDone(deadline) },
                            onClick = { onEditDeadline(deadline) },
                        )
                        if (idx < doneItems.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeadlineRow(
    deadline: Deadline,
    course: Course?,
    showDate: Boolean,
    isOverdue: Boolean = false,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val kindColor = deadline.kind.indicatorColor(colors)
    val doneCd = stringResource(
        if (deadline.isDone) R.string.calendar_mark_not_done else R.string.calendar_mark_done,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (deadline.isDone) 0.6f else 1f)
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onToggleDone,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(
                imageVector = if (deadline.isDone) {
                    Icons.Rounded.CheckCircle
                } else {
                    Icons.Rounded.RadioButtonUnchecked
                },
                contentDescription = doneCd,
                tint = if (deadline.isDone) colors.success else kindColor,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = deadline.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (deadline.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (deadline.alerts.isEmpty() && !deadline.isDone) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            val timePart = deadline.time?.text ?: stringResource(R.string.calendar_due_any_time)
            val whenPart = if (showDate) "${deadline.date.displayText()} · $timePart" else timePart
            val courseLabel = course?.code?.takeIf { it.isNotBlank() }
            val meta = listOfNotNull(
                deadlineKindLabel(deadline.kind),
                courseLabel,
                whenPart,
            ).joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = if (isOverdue && !deadline.isDone) colors.danger else colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (course != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(course.color.strongColor()),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DeadlineEditorDialog(
    existing: Deadline?,
    defaultDate: LocalDate,
    courses: List<Course>,
    preferences: NotificationPreferences,
    now: Instant,
    zone: ZoneId,
    onSave: (Deadline) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val context = LocalContext.current
    var notificationsAllowed by remember {
        mutableStateOf(AndroidReminderAlarmBackend.canPostNotifications(context))
    }
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = AndroidReminderAlarmBackend.canPostNotifications(context)
        onPauseOrDispose {}
    }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: DeadlineKind.ASSIGNMENT) }
    var courseId by remember { mutableStateOf(existing?.courseID) }
    var date by remember { mutableStateOf(existing?.date ?: defaultDate) }
    var hasTime by remember { mutableStateOf(existing?.time != null) }
    var time by remember { mutableStateOf(existing?.time ?: TimeOfDay.of(23, 59)) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var isDone by remember { mutableStateOf(existing?.isDone ?: false) }
    var alertsEdited by remember { mutableStateOf(existing != null) }
    var alerts by remember {
        mutableStateOf(
            existing?.alerts ?: DeadlineAlert.normalized(
                preferences.alerts(DeadlineKind.ASSIGNMENT),
                hasTime = false,
            ),
        )
    }

    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var showAddAlertMenu by remember { mutableStateOf(false) }
    var showCustomAlertDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val dueInstant = remember(date, hasTime, time, zone) {
        Deadline(
            title = "",
            date = date,
            time = if (hasTime) time else null,
        ).dueInstant(zone)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (existing == null) R.string.deadline_new_title else R.string.deadline_edit_title,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.deadline_title_label)) },
                    placeholder = { Text(stringResource(R.string.deadline_title_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(R.string.deadline_kind_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (item in DeadlineKind.entries) {
                        FilterChip(
                            selected = kind == item,
                            onClick = {
                                kind = item
                                if (!alertsEdited) {
                                    alerts = DeadlineAlert.normalized(
                                        preferences.alerts(item),
                                        hasTime = hasTime,
                                    )
                                }
                            },
                            label = { Text(deadlineKindLabel(item)) },
                        )
                    }
                }

                if (courses.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.deadline_course_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = courseId == null,
                            onClick = { courseId = null },
                            label = { Text(stringResource(R.string.deadline_course_none)) },
                        )
                        for (course in courses) {
                            FilterChip(
                                selected = courseId == course.id,
                                onClick = { courseId = course.id },
                                label = {
                                    Text(
                                        text = course.code.ifBlank { course.title },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { pickingDate = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("${stringResource(R.string.deadline_date_label)}: ${date.displayText()}")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.deadline_set_time),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                    )
                    Switch(
                        checked = hasTime,
                        onCheckedChange = { checked ->
                            hasTime = checked
                            alerts = if (!alertsEdited) {
                                DeadlineAlert.normalized(preferences.alerts(kind), hasTime = checked)
                            } else {
                                DeadlineAlert.normalized(alerts, hasTime = checked)
                            }
                        },
                    )
                }

                if (hasTime) {
                    OutlinedButton(
                        onClick = { pickingTime = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("${stringResource(R.string.deadline_time_label)}: ${time.text}")
                    }
                }

                // Alerts section
                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.deadline_reminders_heading),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.inkSecondary,
                    )
                    Box {
                        TextButton(onClick = { showAddAlertMenu = true }) {
                            Text(stringResource(R.string.deadline_add_reminder))
                        }
                        DropdownMenu(
                            expanded = showAddAlertMenu,
                            onDismissRequest = { showAddAlertMenu = false },
                        ) {
                            val presets = if (hasTime) {
                                listOf(
                                    DeadlineAlert.minutes(0),
                                    DeadlineAlert.minutes(30),
                                    DeadlineAlert.hours(1),
                                    DeadlineAlert.hours(3),
                                    DeadlineAlert.days(1),
                                    DeadlineAlert.weeks(1),
                                )
                            } else {
                                listOf(
                                    DeadlineAlert.days(0),
                                    DeadlineAlert.days(1),
                                    DeadlineAlert.days(2),
                                    DeadlineAlert.weeks(1),
                                )
                            }
                            for (preset in presets) {
                                DropdownMenuItem(
                                    text = { Text(describeDeadlineAlert(preset, hasTime)) },
                                    onClick = {
                                        showAddAlertMenu = false
                                        alertsEdited = true
                                        alerts = DeadlineAlert.normalized(alerts + preset, hasTime = hasTime)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.deadline_alert_custom)) },
                                onClick = {
                                    showAddAlertMenu = false
                                    showCustomAlertDialog = true
                                },
                            )
                        }
                    }
                }

                if (!preferences.deadlinesEnabled) {
                    Text(
                        text = stringResource(R.string.deadline_reminders_disabled_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                    )
                } else if (kind !in preferences.deadlineKinds) {
                    Text(
                        text = stringResource(R.string.deadline_kind_disabled_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                    )
                } else if (!notificationsAllowed && alerts.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.deadline_notifications_off_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                    )
                    TextButton(onClick = { openNotificationSettings(context) }) {
                        Text(stringResource(R.string.action_open_settings))
                    }
                }

                if (alerts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.deadline_no_reminders),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                    )
                } else {
                    for (alert in alerts) {
                        val rawFire = alert.fireDate(
                            dueDay = date,
                            dueTime = if (hasTime) time else null,
                            defaultTime = preferences.allDayTime,
                            zone = zone,
                        )
                        val adjustedFire = preferences.adjusted(rawFire, notAfter = dueInstant, zone = zone)
                        val passed = !adjustedFire.isAfter(now)
                        val quietShifted = !passed && adjustedFire != rawFire

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = describeDeadlineAlert(alert, hasTime),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink,
                                )
                                when {
                                    passed -> Text(
                                        text = stringResource(R.string.deadline_alert_already_passed),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkMuted,
                                    )
                                    quietShifted -> {
                                        val shiftedZdt = adjustedFire.atZone(zone)
                                        val shiftedText = TimeOfDay.of(shiftedZdt.hour, shiftedZdt.minute).text
                                        Text(
                                            text = "${stringResource(R.string.deadline_alert_after_quiet)} ($shiftedText)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent,
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    alertsEdited = true
                                    alerts = alerts.filterNot { it == alert }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_remove),
                                    tint = colors.inkSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.deadline_notes_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (existing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.action_done),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                        )
                        Switch(checked = isDone, onCheckedChange = { isDone = it })
                    }
                    if (onDelete != null) {
                        TextButton(onClick = { confirmDelete = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = colors.danger,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.deadline_delete),
                                color = colors.danger,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.trim().isNotEmpty(),
                onClick = {
                    val saved = Deadline(
                        id = existing?.id ?: UUID.randomUUID(),
                        title = title.trim(),
                        kind = kind,
                        courseID = courseId,
                        date = date,
                        time = if (hasTime) time else null,
                        isDone = isDone,
                        note = note.trim(),
                        alerts = DeadlineAlert.normalized(alerts, hasTime = hasTime),
                        sourceUID = existing?.sourceUID,
                    )
                    onSave(saved)
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

    if (pickingDate) {
        val initialMillis = date.atStartOfDay(ZoneOffset.UTC).toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            date = LocalDate.from(Instant.ofEpochMilli(millis), ZoneOffset.UTC)
                        }
                        pickingDate = false
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingDate = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (pickingTime) {
        KitbagTimePickerDialog(
            initial = time,
            onPicked = { picked ->
                time = picked
                pickingTime = false
            },
            onDismiss = { pickingTime = false },
        )
    }

    if (showCustomAlertDialog) {
        AlertEditorDialog(
            hasTime = hasTime,
            onSave = { newAlert ->
                alertsEdited = true
                alerts = DeadlineAlert.normalized(alerts + newAlert, hasTime = hasTime)
                showCustomAlertDialog = false
            },
            onDismiss = { showCustomAlertDialog = false },
        )
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.deadline_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) {
                    Text(stringResource(R.string.action_delete), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ImportPreviewDialog(
    candidates: List<Deadline>,
    existingSourceUids: Set<String>,
    coursesById: Map<UUID, Course>,
    onImport: (List<Deadline>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val selectedMap = remember(candidates) {
        mutableStateMapOf<UUID, Boolean>().apply {
            for (c in candidates) put(c.id, true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.calendar_import_preview_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.calendar_import_preview_header),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { for (c in candidates) selectedMap[c.id] = true },
                    ) {
                        Text(stringResource(R.string.calendar_select_all))
                    }
                    TextButton(
                        onClick = { for (c in candidates) selectedMap[c.id] = false },
                    ) {
                        Text(stringResource(R.string.calendar_select_none))
                    }
                }
                for (item in candidates) {
                    val checked = selectedMap[item.id] == true
                    val isUpdate = item.sourceUID != null && item.sourceUID in existingSourceUids
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedMap[item.id] = !checked }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { selectedMap[item.id] = it },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isUpdate) {
                                    Surface(
                                        color = colors.accentSoft,
                                        contentColor = colors.accent,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.calendar_import_update_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            val courseCode = item.courseID?.let { coursesById[it]?.code }
                            val timeStr = item.time?.text ?: stringResource(R.string.calendar_all_day)
                            Text(
                                text = listOfNotNull(courseCode, item.date.displayText(), timeStr).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val chosen = candidates.filter { selectedMap[it.id] == true }
            TextButton(
                enabled = chosen.isNotEmpty(),
                onClick = { onImport(chosen) },
            ) {
                Text(stringResource(R.string.action_import))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun SubscriptionsDialog(
    subscriptions: List<CalendarSubscription>,
    isRefreshing: Boolean,
    zone: ZoneId,
    onAdd: suspend (String, String) -> CalendarSubscription,
    onRefresh: suspend (UUID) -> CalendarSubscription?,
    onSetShowsOnToday: (UUID, Boolean) -> Unit,
    onRemove: (UUID) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val scope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<UUID?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.subscriptions_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (subscriptions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.subscriptions_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                } else {
                    for (sub in subscriptions) {
                        Surface(
                            color = colors.surfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.rule),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = sub.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.ink,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (busyId == sub.id || isRefreshing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.subscriptions_events_count_fmt, sub.eventCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                )
                                sub.lastFetched?.let { fetched ->
                                    val zdt = fetched.atZone(zone)
                                    val timeFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                                        .withLocale(Locale.getDefault())
                                    Text(
                                        text = stringResource(R.string.subscriptions_updated_fmt, zdt.format(timeFmt)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkMuted,
                                    )
                                }
                                sub.lastError?.let { token ->
                                    val errText = subscriptionErrorMessageFromToken(token)
                                    Text(
                                        text = stringResource(R.string.subscriptions_failed_fmt, errText),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.danger,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.subscriptions_show_on_today),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.ink,
                                    )
                                    Switch(
                                        checked = sub.showsOnToday,
                                        onCheckedChange = { onSetShowsOnToday(sub.id, it) },
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        enabled = busyId == null,
                                        onClick = {
                                            busyId = sub.id
                                            scope.launch {
                                                try {
                                                    onRefresh(sub.id)
                                                } catch (_: SubscriptionError) {
                                                    // Error state is recorded onto the subscription card.
                                                } finally {
                                                    busyId = null
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.subscriptions_refresh))
                                    }
                                    TextButton(onClick = { onRemove(sub.id) }) {
                                        Text(stringResource(R.string.action_remove), color = colors.danger)
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.subscriptions_add))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_done))
            }
        },
    )

    if (showAddDialog) {
        AddSubscriptionDialog(
            onAdd = onAdd,
            onAdded = { showAddDialog = false },
            onDismiss = { showAddDialog = false },
        )
    }
}

@Composable
private fun AddSubscriptionDialog(
    onAdd: suspend (String, String) -> CalendarSubscription,
    onAdded: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<SubscriptionError?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(stringResource(R.string.subscriptions_add)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.subscriptions_name_label)) },
                    placeholder = { Text(stringResource(R.string.subscriptions_name_placeholder)) },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.subscriptions_address_label)) },
                    placeholder = { Text(stringResource(R.string.subscriptions_address_placeholder)) },
                    singleLine = true,
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { currentError ->
                    val msg = subscriptionErrorMessageFromToken(SubscriptionStore.errorToken(currentError))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
                Text(
                    text = stringResource(R.string.subscriptions_guide_canvas),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                Text(
                    text = stringResource(R.string.subscriptions_guide_google),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
                Text(
                    text = stringResource(R.string.subscriptions_guide_keystore),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
                if (isSaving) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && address.trim().isNotEmpty(),
                onClick = {
                    isSaving = true
                    error = null
                    scope.launch {
                        try {
                            onAdd(name, address)
                            onAdded()
                        } catch (e: SubscriptionError) {
                            error = e
                        } finally {
                            isSaving = false
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.action_add))
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSaving,
                onClick = onDismiss,
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun subscriptionErrorMessageFromToken(token: String): String = when {
    token == SubscriptionStore.ERR_NOT_CALENDAR -> stringResource(R.string.subscriptions_err_not_calendar)
    token == SubscriptionStore.ERR_NO_EVENTS -> stringResource(R.string.subscriptions_err_no_events)
    token == SubscriptionStore.ERR_SECRET_STORE -> stringResource(R.string.subscriptions_err_keystore)
    token == SubscriptionStore.ERR_NETWORK -> stringResource(R.string.calendar_import_error)
    token.startsWith(SubscriptionStore.ERR_SERVER_PREFIX) -> {
        val code = token.removePrefix(SubscriptionStore.ERR_SERVER_PREFIX).toIntOrNull() ?: 0
        stringResource(R.string.subscriptions_err_server_fmt, code)
    }
    token.startsWith(SubscriptionStore.ERR_BLOCKED_PREFIX) -> {
        when (token.removePrefix(SubscriptionStore.ERR_BLOCKED_PREFIX)) {
            FetchBlock.NOT_ON_MOBILE.name -> stringResource(R.string.data_use_blocked_not_on_mobile)
            FetchBlock.MONTHLY_LIMIT.name -> stringResource(R.string.data_use_blocked_monthly_limit)
            else -> stringResource(R.string.data_use_blocked_manual_mobile)
        }
    }
    else -> token
}

@Composable
fun deadlineKindLabel(kind: DeadlineKind): String = when (kind) {
    DeadlineKind.ASSIGNMENT -> stringResource(R.string.deadline_kind_assignment)
    DeadlineKind.EXAM -> stringResource(R.string.deadline_kind_exam)
    DeadlineKind.QUIZ -> stringResource(R.string.deadline_kind_quiz)
    DeadlineKind.PROJECT -> stringResource(R.string.deadline_kind_project)
    DeadlineKind.OTHER -> stringResource(R.string.deadline_kind_other)
}

fun DeadlineKind.indicatorColor(colors: KitbagColors): Color = when (this) {
    DeadlineKind.EXAM -> colors.danger
    DeadlineKind.QUIZ -> colors.warning
    DeadlineKind.ASSIGNMENT -> colors.accent
    DeadlineKind.PROJECT -> colors.success
    DeadlineKind.OTHER -> colors.inkSecondary
}

@Composable
fun describeDeadlineAlert(
    alert: DeadlineAlert,
    hasTime: Boolean = true,
): String {
    val base = when {
        alert.amount == 0 && hasTime -> stringResource(R.string.deadline_alert_when_due)
        alert.amount == 0 -> stringResource(R.string.deadline_alert_on_day)
        else -> when (alert.unit) {
            DeadlineAlert.Unit.MINUTES -> stringResource(R.string.deadline_alert_minutes_before_fmt, alert.amount)
            DeadlineAlert.Unit.HOURS -> stringResource(R.string.deadline_alert_hours_before_fmt, alert.amount)
            DeadlineAlert.Unit.DAYS -> pluralStringResource(R.plurals.deadline_alert_days_before, alert.amount, alert.amount)
            DeadlineAlert.Unit.WEEKS -> pluralStringResource(R.plurals.deadline_alert_weeks_before, alert.amount, alert.amount)
        }
    }
    return if (!hasTime && alert.timeOfDay != null) {
        "$base (${alert.timeOfDay!!.text})"
    } else {
        base
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertEditorDialog(
    hasTime: Boolean,
    initial: DeadlineAlert? = null,
    onSave: (DeadlineAlert) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val availableUnits = if (hasTime) {
        DeadlineAlert.Unit.entries
    } else {
        DeadlineAlert.Unit.entries.filter { it.isWholeDays }
    }
    var amountText by remember { mutableStateOf((initial?.amount ?: 1).toString()) }
    var unit by remember {
        mutableStateOf(
            initial?.unit?.takeIf { it in availableUnits }
                ?: if (hasTime) DeadlineAlert.Unit.HOURS else DeadlineAlert.Unit.DAYS,
        )
    }
    var customTimeEnabled by remember { mutableStateOf(!hasTime && initial?.timeOfDay != null) }
    var customTime by remember { mutableStateOf(initial?.timeOfDay ?: TimeOfDay.USUAL_REMINDER) }
    var pickingCustomTime by remember { mutableStateOf(false) }

    val parsedAmount = amountText.toIntOrNull()?.coerceIn(0, 999)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.deadline_alert_editor_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw -> amountText = raw.filter { it in '0'..'9' }.take(3) },
                    label = { Text(stringResource(R.string.deadline_alert_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (u in availableUnits) {
                        val unitLabel = when (u) {
                            DeadlineAlert.Unit.MINUTES -> stringResource(R.string.deadline_alert_unit_minutes)
                            DeadlineAlert.Unit.HOURS -> stringResource(R.string.deadline_alert_unit_hours)
                            DeadlineAlert.Unit.DAYS -> stringResource(R.string.deadline_alert_unit_days)
                            DeadlineAlert.Unit.WEEKS -> stringResource(R.string.deadline_alert_unit_weeks)
                        }
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(unitLabel) },
                        )
                    }
                }
                if (!hasTime) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.deadline_set_time),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                        )
                        Switch(checked = customTimeEnabled, onCheckedChange = { customTimeEnabled = it })
                    }
                    if (customTimeEnabled) {
                        OutlinedButton(
                            onClick = { pickingCustomTime = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${stringResource(R.string.deadline_time_label)}: ${customTime.text}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedAmount != null,
                onClick = {
                    val amt = parsedAmount ?: return@TextButton
                    onSave(
                        DeadlineAlert(
                            amount = amt,
                            unit = unit,
                            timeOfDay = if (!hasTime && customTimeEnabled) customTime else null,
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

    if (pickingCustomTime) {
        KitbagTimePickerDialog(
            initial = customTime,
            onPicked = { picked ->
                customTime = picked
                pickingCustomTime = false
            },
            onDismiss = { pickingCustomTime = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KitbagTimePickerDialog(
    initial: TimeOfDay,
    onPicked: (TimeOfDay) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initial.hour.coerceIn(0, 23),
        initialMinute = initial.minute.coerceIn(0, 59),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onPicked(TimeOfDay.of(state.hour, state.minute))
                },
            ) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        text = {
            TimePicker(state = state)
        },
    )
}
