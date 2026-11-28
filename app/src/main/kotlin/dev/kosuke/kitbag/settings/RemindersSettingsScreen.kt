package dev.kosuke.kitbag.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.calendar.AlertEditorDialog
import dev.kosuke.kitbag.calendar.AndroidReminderAlarmBackend
import dev.kosuke.kitbag.calendar.KitbagTimePickerDialog
import dev.kosuke.kitbag.calendar.NotificationPreferencesStore
import dev.kosuke.kitbag.calendar.PendingReminder
import dev.kosuke.kitbag.calendar.ReminderScheduler
import dev.kosuke.kitbag.calendar.deadlineKindLabel
import dev.kosuke.kitbag.calendar.describeDeadlineAlert
import dev.kosuke.kitbag.core.DeadlineAlert
import dev.kosuke.kitbag.core.DeadlineKind
import dev.kosuke.kitbag.core.NotificationPreferences
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.timetable.TimetableStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val CLASS_LEAD_OPTIONS = listOf(5, 10, 15, 20, 30, 45, 60)

/**
 * Notification & reminder preferences UI (Deadlines, Classes, Quiet Hours, Default Alerts per kind,
 * user-initiated API 33+ POST_NOTIFICATIONS permission flow, and PendingReminders inspector).
 * Android omits iOS 7-day signing reminders.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersSettingsScreen(
    preferencesStore: NotificationPreferencesStore,
    scheduler: ReminderScheduler,
    timetableStore: TimetableStore,
    onSyncReminders: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current

    val prefs by preferencesStore.preferences.collectAsState()
    val pending by scheduler.pending.collectAsState()
    val library by timetableStore.library.collectAsState()

    var showPendingInspector by remember { mutableStateOf(false) }
    var canPostNotifications by remember {
        mutableStateOf(AndroidReminderAlarmBackend.canPostNotifications(context))
    }
    var hasRequestedRuntimePermission by remember { mutableStateOf(false) }

    var pickingMorningTime by remember { mutableStateOf(false) }
    var pickingQuietStart by remember { mutableStateOf(false) }
    var pickingQuietEnd by remember { mutableStateOf(false) }
    var followUpMenuOpen by remember { mutableStateOf(false) }
    var leadMenuOpen by remember { mutableStateOf(false) }
    var editingDefaultAlertsKind by remember { mutableStateOf<DeadlineKind?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = AndroidReminderAlarmBackend.canPostNotifications(context)
                if (updated != canPostNotifications) {
                    canPostNotifications = updated
                    if (updated) onSyncReminders()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        canPostNotifications = AndroidReminderAlarmBackend.canPostNotifications(context)
        if (granted) {
            onSyncReminders()
        }
    }

    fun requestNotificationAccessOnUserTap() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val missing = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
            if (missing && !hasRequestedRuntimePermission) {
                hasRequestedRuntimePermission = true
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        openNotificationSettings(context)
    }

    if (showPendingInspector) {
        BackHandler { showPendingInspector = false }
        PendingRemindersScreen(
            pendingReminders = pending,
            onBack = { showPendingInspector = false },
            modifier = modifier,
        )
        return
    }

    val allCourses = remember(library) {
        library.ordered.flatMap { it.courses }.distinctBy { it.id }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 70.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = colors.ink,
                )
            }
            Text(
                text = stringResource(R.string.reminders_title),
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = titleFont),
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!canPostNotifications) {
                ThemedCard(containerColor = colors.surfaceElevated) {
                    Text(
                        text = stringResource(R.string.reminders_permission_banner),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { requestNotificationAccessOnUserTap() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.reminders_allow_notifications))
                    }
                }
            }

            // Deadlines section
            SectionHeading(title = stringResource(R.string.reminders_deadlines_section))
            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.reminders_enable_deadlines),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = prefs.deadlinesEnabled,
                        onCheckedChange = { enabled ->
                            preferencesStore.update { it.copy(deadlinesEnabled = enabled) }
                            if (enabled && !canPostNotifications) {
                                requestNotificationAccessOnUserTap()
                            }
                        },
                    )
                }

                if (prefs.deadlinesEnabled) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (kind in DeadlineKind.entries) {
                            val selected = kind in prefs.deadlineKinds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    preferencesStore.update { current ->
                                        val nextKinds = if (selected) {
                                            current.deadlineKinds - kind
                                        } else {
                                            current.deadlineKinds + kind
                                        }
                                        current.copy(deadlineKinds = nextKinds)
                                    }
                                },
                                label = { Text(deadlineKindLabel(kind)) },
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickingMorningTime = true }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.reminders_morning_time),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                        )
                        Text(
                            text = prefs.allDayTime.text,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.reminders_follow_up),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            TextButton(onClick = { followUpMenuOpen = true }) {
                                val followLabel = if (prefs.followUpDays == 0) {
                                    stringResource(R.string.reminders_follow_up_never)
                                } else {
                                    stringResource(R.string.reminders_follow_up_days_fmt, prefs.followUpDays)
                                }
                                Text(followLabel)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(
                                expanded = followUpMenuOpen,
                                onDismissRequest = { followUpMenuOpen = false },
                            ) {
                                for (days in 0..NotificationPreferences.MAX_FOLLOW_UPS) {
                                    val label = if (days == 0) {
                                        stringResource(R.string.reminders_follow_up_never)
                                    } else {
                                        stringResource(R.string.reminders_follow_up_days_fmt, days)
                                    }
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            followUpMenuOpen = false
                                            preferencesStore.update { it.copy(followUpDays = days) }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                    for (kind in DeadlineKind.entries) {
                        val kindAlerts = prefs.alerts(kind)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingDefaultAlertsKind = kind }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = deadlineKindLabel(kind),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val summary = if (kindAlerts.isEmpty()) {
                                    stringResource(R.string.deadline_no_reminders)
                                } else {
                                    "${kindAlerts.size}"
                                }
                                Text(
                                    text = summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colors.inkMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Scheduled on this device
            ThemedCard(onClick = { showPendingInspector = true }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.reminders_scheduled_on_device),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.reminders_scheduled_count_fmt, pending.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.inkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Classes section
            SectionHeading(title = stringResource(R.string.reminders_classes_section))
            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.reminders_enable_classes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = prefs.classesEnabled,
                        onCheckedChange = { enabled ->
                            preferencesStore.update { it.copy(classesEnabled = enabled) }
                            if (enabled && !canPostNotifications) {
                                requestNotificationAccessOnUserTap()
                            }
                        },
                    )
                }

                if (prefs.classesEnabled) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { leadMenuOpen = true }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.reminders_lead_minutes_fmt, prefs.classLeadMinutes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = leadMenuOpen,
                            onDismissRequest = { leadMenuOpen = false },
                        ) {
                            for (mins in CLASS_LEAD_OPTIONS) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.reminders_lead_minutes_fmt, mins)) },
                                    onClick = {
                                        leadMenuOpen = false
                                        preferencesStore.update { it.copy(classLeadMinutes = mins) }
                                    },
                                )
                            }
                        }
                    }

                    if (allCourses.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                        for (course in allCourses) {
                            val isEnabledForCourse = course.id !in prefs.mutedCourseIDs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = course.code.ifBlank { course.title },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (course.title.isNotBlank() && course.code.isNotBlank()) {
                                        Text(
                                            text = course.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Switch(
                                    checked = isEnabledForCourse,
                                    onCheckedChange = { enabled ->
                                        preferencesStore.update { current ->
                                            val nextMuted = if (enabled) {
                                                current.mutedCourseIDs - course.id
                                            } else {
                                                current.mutedCourseIDs + course.id
                                            }
                                            current.copy(mutedCourseIDs = nextMuted)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Quiet hours section
            SectionHeading(title = stringResource(R.string.reminders_quiet_hours_section))
            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.reminders_quiet_hours_section),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = prefs.quietHoursEnabled,
                        onCheckedChange = { enabled ->
                            preferencesStore.update { it.copy(quietHoursEnabled = enabled) }
                        },
                    )
                }

                if (prefs.quietHoursEnabled) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 1.dp, color = colors.rule)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickingQuietStart = true }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.reminders_quiet_from),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                        )
                        Text(
                            text = prefs.quietStart.text,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), thickness = 1.dp, color = colors.rule)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pickingQuietEnd = true }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.reminders_quiet_until),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                        )
                        Text(
                            text = prefs.quietEnd.text,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.reminders_quiet_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (pickingMorningTime) {
        KitbagTimePickerDialog(
            initial = prefs.allDayTime,
            onPicked = { picked ->
                pickingMorningTime = false
                preferencesStore.update { it.copy(allDayTime = picked) }
            },
            onDismiss = { pickingMorningTime = false },
        )
    }

    if (pickingQuietStart) {
        KitbagTimePickerDialog(
            initial = prefs.quietStart,
            onPicked = { picked ->
                pickingQuietStart = false
                preferencesStore.update { it.copy(quietStart = picked) }
            },
            onDismiss = { pickingQuietStart = false },
        )
    }

    if (pickingQuietEnd) {
        KitbagTimePickerDialog(
            initial = prefs.quietEnd,
            onPicked = { picked ->
                pickingQuietEnd = false
                preferencesStore.update { it.copy(quietEnd = picked) }
            },
            onDismiss = { pickingQuietEnd = false },
        )
    }

    editingDefaultAlertsKind?.let { kind ->
        KindDefaultAlertsDialog(
            kind = kind,
            initialAlerts = prefs.alerts(kind),
            onSave = { updated ->
                preferencesStore.update { it.withAlerts(updated, kind) }
                editingDefaultAlertsKind = null
            },
            onDismiss = { editingDefaultAlertsKind = null },
        )
    }
}

@Composable
private fun KindDefaultAlertsDialog(
    kind: DeadlineKind,
    initialAlerts: List<DeadlineAlert>,
    onSave: (List<DeadlineAlert>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var alerts by remember(kind, initialAlerts) { mutableStateOf(initialAlerts) }
    var addingAlert by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(deadlineKindLabel(kind)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (alerts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.deadline_no_reminders),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                    )
                } else {
                    for (alert in alerts) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = describeDeadlineAlert(alert, hasTime = true),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                            )
                            IconButton(
                                onClick = { alerts = alerts.filterNot { it == alert } },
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
                TextButton(onClick = { addingAlert = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.deadline_add_reminder))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(alerts) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

    if (addingAlert) {
        AlertEditorDialog(
            hasTime = true,
            onSave = { newAlert ->
                alerts = DeadlineAlert.normalized(alerts + newAlert, hasTime = null)
                addingAlert = false
            },
            onDismiss = { addingAlert = false },
        )
    }
}

/**
 * Inspector displaying every reminder currently armed in [ReminderScheduler] (`N of 64`).
 */
@Composable
fun PendingRemindersScreen(
    pendingReminders: List<PendingReminder>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    val zone = ZoneId.systemDefault()
    val formatter = remember {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(Locale.getDefault())
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 70.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = colors.ink,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.reminders_scheduled_on_device),
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = titleFont),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.reminders_scheduled_count_fmt, pendingReminders.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (pendingReminders.isEmpty()) {
                ThemedCard {
                    Text(
                        text = stringResource(R.string.reminders_scheduled_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                    )
                }
            } else {
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        pendingReminders.forEachIndexed { idx, item ->
                            val fireStr = Instant.ofEpochMilli(item.fireEpochMillis)
                                .atZone(zone)
                                .format(formatter)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val detail = listOfNotNull(
                                    item.subtitle.takeIf { it.isNotBlank() },
                                    item.body.takeIf { it.isNotBlank() },
                                    fireStr,
                                ).joinToString(" · ")
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                )
                            }
                            if (idx < pendingReminders.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        try {
            context.startActivity(fallback)
        } catch (_: ActivityNotFoundException) {
            // No settings handler available on this device.
        }
    }
}
