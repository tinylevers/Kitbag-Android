package dev.kosuke.kitbag.home

import androidx.activity.compose.BackHandler
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.backup.BackupFolderStore
import dev.kosuke.kitbag.backup.BackupManager
import dev.kosuke.kitbag.backup.BackupScreen
import dev.kosuke.kitbag.backup.IncomingBackupIntentState
import dev.kosuke.kitbag.calendar.CalendarScreen
import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.calendar.NotificationPreferencesStore
import dev.kosuke.kitbag.calendar.ReminderScheduler
import dev.kosuke.kitbag.calendar.SubscriptionStore
import dev.kosuke.kitbag.core.AuthorApp
import dev.kosuke.kitbag.core.GPA
import dev.kosuke.kitbag.core.LanguageChoice
import dev.kosuke.kitbag.core.LayoutWidth
import dev.kosuke.kitbag.gpa.GpaScreen
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.notes.NoteStore
import dev.kosuke.kitbag.notes.NotesScreen
import dev.kosuke.kitbag.settings.AboutScreen
import dev.kosuke.kitbag.settings.DataUseScreen
import dev.kosuke.kitbag.settings.LanguageStore
import dev.kosuke.kitbag.settings.RemindersSettingsScreen
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.theme.AppearanceMode
import dev.kosuke.kitbag.theme.KitbagThemeSpec
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagStyle
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.StyleId
import dev.kosuke.kitbag.theme.ThemeId
import dev.kosuke.kitbag.theme.ThemeStore
import dev.kosuke.kitbag.theme.ThemedBackground
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.ToolsLayout
import dev.kosuke.kitbag.timetable.TimetableScreen
import dev.kosuke.kitbag.timetable.TimetableStore
import dev.kosuke.kitbag.weather.UnitPreference
import dev.kosuke.kitbag.weather.WeatherFormat
import dev.kosuke.kitbag.weather.WeatherScreen
import dev.kosuke.kitbag.weather.WeatherStore
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/**
 * Primary Home screen with pinned [TodayHeader], customizable Today agenda, Tools launcher,
 * and companion [AuthorAppsRow].
 */
@Composable
fun HomeScreen(
    todayModel: TodayModel,
    layoutStore: LayoutStore,
    timetableStore: TimetableStore,
    gradeScaleStore: GradeScaleStore,
    onOpenModule: (ModuleRoute) -> Unit,
    modifier: Modifier = Modifier,
    noteStore: NoteStore? = null,
    weatherStore: WeatherStore? = null,
    deadlineStore: DeadlineStore? = null,
    onOpenNote: ((UUID) -> Unit)? = null,
    drawBackground: Boolean = true,
) {
    val visibleSections by layoutStore.visibleSections.collectAsState()
    val visibleTools by layoutStore.visibleTools.collectAsState()
    val library by timetableStore.library.collectAsState()
    val chosenScaleId by gradeScaleStore.chosenId.collectAsState()
    val customScales by gradeScaleStore.scales.collectAsState()
    val noteBookState = noteStore?.book?.collectAsState()
    val weatherForecastState = weatherStore?.forecast?.collectAsState()
    val unitPreferenceState = weatherStore?.unitPreference?.collectAsState()
    val deadlineBookState = deadlineStore?.book?.collectAsState()

    val locale = Locale.getDefault()
    val weatherFormat = remember(unitPreferenceState?.value, locale) {
        val pref = unitPreferenceState?.value ?: UnitPreference.AUTOMATIC
        WeatherFormat(usesUSUnits = pref.usesUSUnits(locale))
    }

    val cumulativeGpaText = remember(library, chosenScaleId, customScales) {
        val inputs = library.ordered.map { term ->
            val scale = gradeScaleStore.scale(term.gradeScaleID)
            val entries = term.courses.map { course ->
                GPA.Entry(
                    credits = course.credits ?: 0.0,
                    grade = course.grade,
                    mode = course.gpaMode,
                )
            }
            GPA.TermInput(entries = entries, scale = scale, included = term.countsInCumulativeGPA)
        }
        GPA.cumulative(inputs)?.let { String.format(Locale.ROOT, "%.2f", it.gpa) }
    }
    val activeTermTitle = todayModel.activeTerm?.title?.takeIf { it.isNotBlank() }
    val openDeadlineCount = deadlineBookState?.value?.deadlines?.count { !it.isDone }
    val noteCount = noteBookState?.value?.notes?.count { !it.isEmpty }
    val currentForecast = weatherForecastState?.value ?: todayModel.forecast
    val weatherSubtitle = currentForecast?.let {
        "${weatherFormat.temperature(it.current.temperature)} · ${it.place.name}"
    }

    val bodyContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            TodayHeader(model = todayModel)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val layoutWidth = LayoutWidth.fromWidth(maxWidth.value.toDouble())
                if (layoutWidth.hasTwoPanes) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.15f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            TodayBody(
                                model = todayModel,
                                visibleSections = visibleSections,
                                onOpenModule = onOpenModule,
                                weatherFormat = weatherFormat,
                                onOpenNote = onOpenNote,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.85f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            ToolsView(
                                tools = visibleTools,
                                activeTermTitle = activeTermTitle,
                                cumulativeGpaText = cumulativeGpaText,
                                onSelectTool = { onOpenModule(ModuleRoute.fromModuleId(it)) },
                                openDeadlineCount = openDeadlineCount,
                                noteCount = noteCount,
                                weatherSubtitle = weatherSubtitle,
                            )
                            AuthorAppsRow()
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        TodayBody(
                            model = todayModel,
                            visibleSections = visibleSections,
                            onOpenModule = onOpenModule,
                            weatherFormat = weatherFormat,
                            onOpenNote = onOpenNote,
                        )
                        ToolsView(
                            tools = visibleTools,
                            activeTermTitle = activeTermTitle,
                            cumulativeGpaText = cumulativeGpaText,
                            onSelectTool = { onOpenModule(ModuleRoute.fromModuleId(it)) },
                            openDeadlineCount = openDeadlineCount,
                            noteCount = noteCount,
                            weatherSubtitle = weatherSubtitle,
                        )
                        AuthorAppsRow()
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    if (drawBackground) {
        ThemedBackground(modifier = modifier) {
            bodyContent()
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            bodyContent()
        }
    }
}

/**
 * Tool launcher rendered across ICONS, SMALL_ICONS, TILES, and LIST layouts.
 */
@Composable
fun ToolsView(
    tools: List<ModuleId>,
    activeTermTitle: String?,
    cumulativeGpaText: String?,
    onSelectTool: (ModuleId) -> Unit,
    modifier: Modifier = Modifier,
    openDeadlineCount: Int? = null,
    noteCount: Int? = null,
    weatherSubtitle: String? = null,
) {
    val style = LocalKitbagStyle.current
    val colors = LocalKitbagColors.current
    val heading = stringResource(R.string.app_name)

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeading(title = heading)
        Spacer(modifier = Modifier.height(10.dp))
        when (style.toolsLayout) {
            ToolsLayout.ICONS -> {
                ToolGrid(
                    tools = tools,
                    columns = 3,
                    spacing = 10.dp,
                ) { tool ->
                    ThemedCard(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 14.dp, horizontal = 8.dp),
                        onClick = { onSelectTool(tool) },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = tool.icon(),
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = stringResource(tool.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.ink,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            ToolsLayout.SMALL_ICONS -> {
                ToolGrid(
                    tools = tools,
                    columns = 3,
                    spacing = 6.dp,
                ) { tool ->
                    ThemedCard(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp),
                        onClick = { onSelectTool(tool) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tool.icon(),
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(tool.labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            ToolsLayout.TILES -> {
                ToolGrid(
                    tools = tools,
                    columns = 2,
                    spacing = 10.dp,
                ) { tool ->
                    val subtitle = toolSubtitle(
                        tool = tool,
                        activeTermTitle = activeTermTitle,
                        cumulativeGpaText = cumulativeGpaText,
                        openDeadlineCount = openDeadlineCount,
                        noteCount = noteCount,
                        weatherSubtitle = weatherSubtitle,
                    )
                    ThemedCard(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(14.dp),
                        onClick = { onSelectTool(tool) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Icon(
                                imageVector = tool.icon(),
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp),
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.inkMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(tool.labelRes),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            ToolsLayout.LIST -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    tools.forEachIndexed { index, tool ->
                        val subtitle = toolSubtitle(
                            tool = tool,
                            activeTermTitle = activeTermTitle,
                            cumulativeGpaText = cumulativeGpaText,
                            openDeadlineCount = openDeadlineCount,
                            noteCount = noteCount,
                            weatherSubtitle = weatherSubtitle,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTool(tool) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = tool.icon(),
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(tool.labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.ink,
                                modifier = Modifier.weight(1f),
                            )
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.inkMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (index < tools.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolGrid(
    tools: List<ModuleId>,
    columns: Int,
    spacing: androidx.compose.ui.unit.Dp,
    cell: @Composable RowScope.(ModuleId) -> Unit,
) {
    val rows = tools.chunked(columns)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                for (tool in row) {
                    cell(tool)
                }
                repeat(columns - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private fun toolSubtitle(
    tool: ModuleId,
    activeTermTitle: String?,
    cumulativeGpaText: String?,
    openDeadlineCount: Int?,
    noteCount: Int?,
    weatherSubtitle: String?,
): String? = when (tool) {
    ModuleId.TIMETABLE -> activeTermTitle
    ModuleId.CALENDAR -> openDeadlineCount?.takeIf { it > 0 }?.toString()
    ModuleId.NOTES -> noteCount?.takeIf { it > 0 }?.toString()
    ModuleId.WEATHER -> weatherSubtitle
    ModuleId.GPA -> cumulativeGpaText
    ModuleId.SETTINGS -> null
}

/**
 * Companion launcher row strictly for `dev.kosuke.routeline` and `dev.kosuke.mantissa`
 * via [android.content.pm.PackageManager.getLaunchIntentForPackage].
 */
@Composable
fun AuthorAppsRow(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val pm = context.packageManager

    val items = remember(pm) {
        AuthorApp.all.mapNotNull { app ->
            val launchIntent = try {
                app.validPackageName?.let { pm?.getLaunchIntentForPackage(it) }
            } catch (_: Exception) {
                null
            }
            val action = app.action(installed = launchIntent != null)
            if (action is AuthorApp.Action.Nothing) {
                null
            } else {
                Triple(app, launchIntent, action)
            }
        }
    }
    if (items.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.author_app_open_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for ((app, launchIntent, action) in items) {
                ThemedCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    onClick = {
                        when (action) {
                            is AuthorApp.Action.Open -> {
                                val intent = launchIntent ?: pm?.getLaunchIntentForPackage(action.packageName)
                                if (intent != null) {
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: ActivityNotFoundException) {
                                        // App became unavailable between render and tap.
                                    }
                                }
                            }
                            is AuthorApp.Action.Store -> {
                                val storeIntent = Intent(Intent.ACTION_VIEW, action.url.toUri())
                                try {
                                    context.startActivity(storeIntent)
                                } catch (_: ActivityNotFoundException) {
                                    // No browser or store client installed.
                                }
                            }
                            AuthorApp.Action.Nothing -> Unit
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val iconRes = when (app.id) {
                            "routeline" -> R.drawable.ic_app_routeline
                            "mantissa" -> R.drawable.ic_app_mantissa
                            else -> null
                        }
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (iconRes != null) {
                                Image(
                                    painter = painterResource(iconRes),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                            }
                            Text(
                                text = app.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

private enum class SettingsSubRoute {
    MAIN,
    DATA_USE,
    REMINDERS,
    BACKUP,
    ABOUT,
}

/**
 * Container shell for all module screens featuring a top-right floating Home button (>= 48dp target).
 */
@Composable
fun ModuleScreen(
    route: ModuleRoute,
    now: Instant,
    themeStore: ThemeStore,
    layoutStore: LayoutStore,
    timetableStore: TimetableStore,
    gradeScaleStore: GradeScaleStore,
    onConsumeInitialCourse: () -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
    deadlineStore: DeadlineStore? = null,
    subscriptionStore: SubscriptionStore? = null,
    notificationPreferencesStore: NotificationPreferencesStore? = null,
    reminderScheduler: ReminderScheduler? = null,
    dataUseStore: DataUseStore? = null,
    onSyncReminders: SettingsRouteCallback = {},
    noteStore: NoteStore? = null,
    weatherStore: WeatherStore? = null,
    initialNoteId: UUID? = null,
    onConsumeInitialNote: () -> Unit = {},
    languageStore: LanguageStore? = null,
    backupManager: BackupManager? = null,
    backupFolderStore: BackupFolderStore? = null,
    onRestored: (suspend () -> Unit)? = null,
    incomingBackup: IncomingBackupIntentState? = null,
    onConsumeIncomingBackup: (Boolean) -> Unit = {},
    openBackupToken: Int = 0,
    drawBackground: Boolean = true,
) {
    val colors = LocalKitbagColors.current
    var settingsSubRoute by rememberSaveable(route.moduleId.name) { mutableStateOf(SettingsSubRoute.MAIN) }
    var calendarShowingReminders by rememberSaveable(route.moduleId.name) { mutableStateOf(false) }
    var handledBackupToken by rememberSaveable { mutableIntStateOf(0) }
    val settingsScrollState = rememberScrollState()

    LaunchedEffect(route, openBackupToken) {
        if (route == ModuleRoute.Settings && openBackupToken > handledBackupToken && incomingBackup != null) {
            handledBackupToken = openBackupToken
            settingsSubRoute = SettingsSubRoute.BACKUP
        }
    }

    BackHandler(
        enabled = (route == ModuleRoute.Settings && settingsSubRoute != SettingsSubRoute.MAIN) ||
            (route == ModuleRoute.Calendar && calendarShowingReminders),
    ) {
        if (route == ModuleRoute.Settings) {
            settingsSubRoute = SettingsSubRoute.MAIN
        } else if (route == ModuleRoute.Calendar) {
            calendarShowingReminders = false
        }
    }

    val moduleContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            when (route) {
                is ModuleRoute.Timetable -> {
                    TimetableScreen(
                        store = timetableStore,
                        gradeScaleStore = gradeScaleStore,
                        now = now,
                        zone = ZoneId.systemDefault(),
                        initialCourseId = route.courseId,
                        onConsumeInitialCourse = onConsumeInitialCourse,
                    )
                }

                ModuleRoute.Gpa -> {
                    GpaScreen(
                        timetableStore = timetableStore,
                        gradeScaleStore = gradeScaleStore,
                    )
                }

                ModuleRoute.Calendar -> {
                    AnimatedContent(
                        targetState = calendarShowingReminders,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val forward = targetState && !initialState
                            val enter = slideInHorizontally(
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                initialOffsetX = { w -> if (forward) (w * 0.08f).toInt() else -(w * 0.06f).toInt() },
                            ) + fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing))
                            val exit = slideOutHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                targetOffsetX = { w -> if (forward) -(w * 0.06f).toInt() else (w * 0.08f).toInt() },
                            ) + fadeOut(tween(durationMillis = 140, easing = FastOutSlowInEasing))
                            enter.togetherWith(exit)
                        },
                        label = "calendar_sub_navigation",
                    ) { showingReminders ->
                        if (showingReminders &&
                            notificationPreferencesStore != null &&
                            reminderScheduler != null
                        ) {
                            RemindersSettingsScreen(
                                preferencesStore = notificationPreferencesStore,
                                scheduler = reminderScheduler,
                                timetableStore = timetableStore,
                                onSyncReminders = onSyncReminders,
                                onBack = { calendarShowingReminders = false },
                            )
                        } else if (deadlineStore != null &&
                            subscriptionStore != null &&
                            notificationPreferencesStore != null
                        ) {
                            CalendarScreen(
                                deadlineStore = deadlineStore,
                                subscriptionStore = subscriptionStore,
                                timetableStore = timetableStore,
                                notificationPreferencesStore = notificationPreferencesStore,
                                now = now,
                                onOpenReminders = {
                                    if (reminderScheduler != null) {
                                        calendarShowingReminders = true
                                    }
                                },
                                zone = ZoneId.systemDefault(),
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize())
                        }
                    }
                }

                ModuleRoute.Notes -> {
                    if (noteStore != null) {
                        NotesScreen(
                            noteStore = noteStore,
                            timetableStore = timetableStore,
                            now = now,
                            zone = ZoneId.systemDefault(),
                            initialNoteId = initialNoteId,
                            onConsumeInitialNote = onConsumeInitialNote,
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }

                ModuleRoute.Weather -> {
                    if (weatherStore != null && dataUseStore != null) {
                        WeatherScreen(
                            weatherStore = weatherStore,
                            dataUseStore = dataUseStore,
                            now = now,
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize())
                    }
                }

                ModuleRoute.Settings -> {
                    AnimatedContent(
                        targetState = settingsSubRoute,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val forward = targetState != SettingsSubRoute.MAIN && initialState == SettingsSubRoute.MAIN
                            val backward = targetState == SettingsSubRoute.MAIN && initialState != SettingsSubRoute.MAIN
                            val enterOffset: (Int) -> Int = when {
                                forward -> { w -> (w * 0.08f).toInt() }
                                backward -> { w -> -(w * 0.06f).toInt() }
                                else -> { _ -> 0 }
                            }
                            val exitOffset: (Int) -> Int = when {
                                forward -> { w -> -(w * 0.06f).toInt() }
                                backward -> { w -> (w * 0.08f).toInt() }
                                else -> { _ -> 0 }
                            }
                            val enter = slideInHorizontally(
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                initialOffsetX = enterOffset,
                            ) + fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing))
                            val exit = slideOutHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                targetOffsetX = exitOffset,
                            ) + fadeOut(tween(durationMillis = 140, easing = FastOutSlowInEasing))
                            enter.togetherWith(exit)
                        },
                        label = "settings_sub_navigation",
                    ) { subRoute ->
                        if (subRoute == SettingsSubRoute.DATA_USE && dataUseStore != null) {
                            DataUseScreen(
                                dataUseStore = dataUseStore,
                                onBack = { settingsSubRoute = SettingsSubRoute.MAIN },
                                now = now,
                                zone = ZoneId.systemDefault(),
                            )
                        } else if (subRoute == SettingsSubRoute.REMINDERS &&
                            notificationPreferencesStore != null &&
                            reminderScheduler != null
                        ) {
                            RemindersSettingsScreen(
                                preferencesStore = notificationPreferencesStore,
                                scheduler = reminderScheduler,
                                timetableStore = timetableStore,
                                onSyncReminders = onSyncReminders,
                                onBack = { settingsSubRoute = SettingsSubRoute.MAIN },
                            )
                        } else if (subRoute == SettingsSubRoute.BACKUP &&
                            backupManager != null &&
                            backupFolderStore != null
                        ) {
                            BackupScreen(
                                backupManager = backupManager,
                                folderStore = backupFolderStore,
                                onRestored = { onRestored?.invoke() },
                                onBack = { settingsSubRoute = SettingsSubRoute.MAIN },
                                incomingBackup = incomingBackup,
                                onConsumeIncomingBackup = onConsumeIncomingBackup,
                            )
                        } else if (subRoute == SettingsSubRoute.ABOUT) {
                            AboutScreen(
                                onBack = { settingsSubRoute = SettingsSubRoute.MAIN },
                            )
                        } else {
                            SettingsScreen(
                                themeStore = themeStore,
                                layoutStore = layoutStore,
                                languageStore = languageStore,
                                scrollState = settingsScrollState,
                                onSyncReminders = onSyncReminders,
                                onOpenDataUse = if (dataUseStore != null) {
                                    { settingsSubRoute = SettingsSubRoute.DATA_USE }
                                } else {
                                    null
                                },
                                onOpenReminders = if (notificationPreferencesStore != null && reminderScheduler != null) {
                                    { settingsSubRoute = SettingsSubRoute.REMINDERS }
                                } else {
                                    null
                                },
                                onOpenBackup = if (backupManager != null && backupFolderStore != null) {
                                    { settingsSubRoute = SettingsSubRoute.BACKUP }
                                } else {
                                    null
                                },
                                onOpenAbout = { settingsSubRoute = SettingsSubRoute.ABOUT },
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = onGoHome,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 8.dp, end = 12.dp)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .size(48.dp),
                shape = CircleShape,
                color = colors.surface,
                contentColor = colors.accent,
                border = BorderStroke(1.dp, colors.ruleStrong),
                shadowElevation = 4.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = stringResource(R.string.nav_today),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }

    if (drawBackground) {
        ThemedBackground(modifier = modifier) {
            moduleContent()
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            moduleContent()
        }
    }
}

/**
 * Shared top header bar for module screens, reserving trailing space for the floating Home button.
 */
@Composable
fun ModuleTopBar(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 70.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = titleFont),
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = actions,
        )
    }
}

typealias SettingsRouteCallback = () -> Unit

/**
 * Live Settings screen for Theme, Appearance, Style, and Today/Tools layout customization.
 * Android omits iOS 7-day sideload signing expiry UI.
 */
@Composable
fun SettingsScreen(
    themeStore: ThemeStore,
    layoutStore: LayoutStore,
    modifier: Modifier = Modifier,
    languageStore: LanguageStore? = null,
    scrollState: ScrollState = rememberScrollState(),
    onSyncReminders: SettingsRouteCallback = {},
    onOpenDataUse: SettingsRouteCallback? = null,
    onOpenReminders: SettingsRouteCallback? = null,
    onOpenBackup: SettingsRouteCallback? = null,
    onOpenAbout: SettingsRouteCallback? = null,
) {
    val colors = LocalKitbagColors.current
    val themeId by themeStore.themeId.collectAsState()
    val appearance by themeStore.appearance.collectAsState()
    val styleId by themeStore.styleId.collectAsState()
    val orderedSections by layoutStore.orderedSections.collectAsState()
    val visibleSections by layoutStore.visibleSections.collectAsState()
    val orderedTools by layoutStore.orderedTools.collectAsState()
    val visibleTools by layoutStore.visibleTools.collectAsState()
    val languageChoiceState = languageStore?.choice?.collectAsState()

    val currentThemeSpec = KitbagThemeSpec.of(themeId)

    Column(modifier = modifier.fillMaxSize()) {
        ModuleTopBar(title = stringResource(R.string.module_settings))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
            // Appearance
            SectionHeading(title = stringResource(R.string.settings_appearance))
            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (mode in AppearanceMode.entries) {
                        val selected = appearance == mode
                        val enabled = currentThemeSpec.forcedDark == null
                        Surface(
                            onClick = { if (enabled) themeStore.setAppearance(mode) },
                            enabled = enabled,
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minHeight = 44.dp)
                                .semantics { this.selected = selected },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected && enabled) colors.accent else colors.surfaceElevated,
                            contentColor = if (selected && enabled) colors.onAccent else colors.ink,
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = stringResource(mode.labelRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Theme
            SectionHeading(title = stringResource(R.string.settings_theme))
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ThemeId.entries.forEachIndexed { index, id ->
                        val spec = KitbagThemeSpec.of(id)
                        val selected = themeId == id
                        val swatchPalette = if (colors.isDark || spec.forcedDark == true) spec.dark else spec.light
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { themeStore.setTheme(id) },
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(swatchPalette.background),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatchPalette.accent),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(id.labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.ink,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.accent,
                                )
                            }
                        }
                        if (index < ThemeId.entries.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        }
                    }
                }
            }

            // Style
            SectionHeading(title = stringResource(R.string.settings_style))
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StyleId.entries.forEachIndexed { index, id ->
                        val selected = styleId == id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { themeStore.setStyle(id) },
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id.labelRes),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = colors.ink,
                                )
                                Text(
                                    text = stringResource(id.summaryRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                )
                            }
                            if (selected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.accent,
                                )
                            }
                        }
                        if (index < StyleId.entries.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        }
                    }
                }
            }

            if (languageStore != null) {
                val activeLanguage = languageChoiceState?.value ?: LanguageChoice.SYSTEM
                SectionHeading(title = stringResource(R.string.settings_language))
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LanguageChoice.entries.forEachIndexed { index, choice ->
                            val selected = activeLanguage == choice
                            val labelRes = when (choice) {
                                LanguageChoice.SYSTEM -> R.string.settings_language_system
                                LanguageChoice.ENGLISH -> R.string.settings_language_en
                                LanguageChoice.JAPANESE -> R.string.settings_language_ja
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .selectable(
                                        selected = selected,
                                        role = Role.RadioButton,
                                        onClick = {
                                            languageStore.setChoice(choice)
                                            onSyncReminders()
                                        },
                                    )
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.ink,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colors.accent,
                                    )
                                }
                            }
                            if (index < LanguageChoice.entries.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                            }
                        }
                    }
                }
            }

            val navItems = buildList<Triple<androidx.compose.ui.graphics.vector.ImageVector, Int, () -> Unit>> {
                if (onOpenDataUse != null) {
                    add(Triple(Icons.Rounded.DataUsage, R.string.settings_data_usage, onOpenDataUse))
                }
                if (onOpenReminders != null) {
                    add(Triple(Icons.Rounded.Notifications, R.string.settings_reminders, onOpenReminders))
                }
                if (onOpenBackup != null) {
                    add(Triple(Icons.Rounded.Backup, R.string.settings_backup, onOpenBackup))
                }
                if (onOpenAbout != null) {
                    add(Triple(Icons.Rounded.Info, R.string.settings_about, onOpenAbout))
                }
            }
            if (navItems.isNotEmpty()) {
                ThemedCard {
                    Column {
                        navItems.forEachIndexed { index, (icon, labelRes, onClick) ->
                            SettingsNavRow(
                                icon = icon,
                                label = stringResource(labelRes),
                                onClick = onClick,
                            )
                            if (index < navItems.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                            }
                        }
                    }
                }
            }

            // Today Sections Order & Visibility
            SectionHeading(
                title = stringResource(R.string.today_heading_today),
                action = {
                    TextButton(onClick = { layoutStore.resetSections() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(R.string.action_reset))
                    }
                },
            )
            ThemedCard {
                Column {
                    orderedSections.forEachIndexed { index, section ->
                        val visible = section in visibleSections
                        ReorderableVisibilityRow(
                            label = stringResource(section.labelRes),
                            visible = visible,
                            canToggle = true,
                            canMoveUp = index > 0,
                            canMoveDown = index < orderedSections.lastIndex,
                            onToggle = { newVisible -> layoutStore.setSectionHidden(section, !newVisible) },
                            onMoveUp = { layoutStore.moveSections(setOf(index), index - 1) },
                            onMoveDown = { layoutStore.moveSections(setOf(index), index + 2) },
                        )
                        if (index < orderedSections.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        }
                    }
                }
            }

            // Tools Order & Visibility
            SectionHeading(
                title = stringResource(R.string.app_name),
                action = {
                    TextButton(onClick = { layoutStore.resetTools() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(R.string.action_reset))
                    }
                },
            )
            ThemedCard {
                Column {
                    orderedTools.forEachIndexed { index, tool ->
                        val visible = tool in visibleTools
                        ReorderableVisibilityRow(
                            label = stringResource(tool.labelRes),
                            visible = visible,
                            canToggle = tool.canHide,
                            canMoveUp = index > 0,
                            canMoveDown = index < orderedTools.lastIndex,
                            onToggle = { newVisible -> layoutStore.setToolHidden(tool, !newVisible) },
                            onMoveUp = { layoutStore.moveTools(setOf(index), index - 1) },
                            onMoveDown = { layoutStore.moveTools(setOf(index), index + 2) },
                        )
                        if (index < orderedTools.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ReorderableVisibilityRow(
    label: String,
    visible: Boolean,
    canToggle: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
            Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = stringResource(R.string.action_move_up),
                tint = if (canMoveUp) colors.inkSecondary else colors.inkMuted.copy(alpha = 0.35f),
            )
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = stringResource(R.string.action_move_down),
                tint = if (canMoveDown) colors.inkSecondary else colors.inkMuted.copy(alpha = 0.35f),
            )
        }
        Switch(
            checked = visible,
            onCheckedChange = onToggle,
            enabled = canToggle,
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.ink,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.inkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}
