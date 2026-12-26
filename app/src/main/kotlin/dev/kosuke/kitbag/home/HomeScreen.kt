package dev.kosuke.kitbag.home

import androidx.compose.foundation.layout.heightIn
import dev.kosuke.kitbag.settings.TodayLayoutScreen
import dev.kosuke.kitbag.settings.ToolsLayoutScreen
import dev.kosuke.kitbag.settings.SettingsScreen
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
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
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagStyle
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.ThemeStore
import dev.kosuke.kitbag.theme.ThemedBackground
import dev.kosuke.kitbag.theme.TodayLayout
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
    onOpenModule: (ModuleRoute) -> Unit,
    modifier: Modifier = Modifier,
    weatherStore: WeatherStore? = null,
    onOpenNote: ((UUID) -> Unit)? = null,
    drawBackground: Boolean = true,
) {
    val visibleSections by layoutStore.visibleSections.collectAsState()
    val visibleTools by layoutStore.visibleTools.collectAsState()
    val library by timetableStore.library.collectAsState()
    val unitPreferenceState = weatherStore?.unitPreference?.collectAsState()

    val locale = Locale.getDefault()
    val weatherFormat = remember(unitPreferenceState?.value, locale) {
        val pref = unitPreferenceState?.value ?: UnitPreference.AUTOMATIC
        WeatherFormat(usesUSUnits = pref.usesUSUnits(locale))
    }
    val courseCode: (UUID) -> String? = { id ->
        library.ordered.firstNotNullOfOrNull { term -> term.courses.firstOrNull { it.id == id } }?.code
    }
    val style = LocalKitbagStyle.current
    val sectionGap = if (style.todayLayout == TodayLayout.EDITORIAL) 24.dp else 30.dp

    val today: @Composable () -> Unit = {
        TodayBody(
            model = todayModel,
            visibleSections = visibleSections,
            onOpenModule = onOpenModule,
            weatherFormat = weatherFormat,
            onOpenNote = onOpenNote,
            courseCode = courseCode,
        )
    }
    val tools: @Composable () -> Unit = {
        ToolsView(
            tools = visibleTools,
            onSelectTool = { onOpenModule(ModuleRoute.fromModuleId(it)) },
        )
        AuthorAppsRow()
    }

    val bodyContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            val scroll = rememberScrollState()
            TodayHeader(model = todayModel, onOpenCalendar = { onOpenModule(ModuleRoute.Calendar(todayModel.today)) })
            // An edge for the date to sit on once something passes under it.
            HorizontalDivider(
                thickness = 1.dp,
                color = if (scroll.value > 0) LocalKitbagColors.current.rule else Color.Transparent,
            )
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
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.15f)
                                .fillMaxHeight()
                                .verticalScroll(scroll)
                                .padding(vertical = 8.dp),
                        ) {
                            today()
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.85f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(sectionGap),
                        ) {
                            tools()
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
                        verticalArrangement = Arrangement.spacedBy(sectionGap),
                    ) {
                        today()
                        tools()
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

private enum class SettingsSubRoute {
    MAIN,
    TOOLS,
    TODAY,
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
    onOpenModule: (ModuleRoute) -> Unit = {},
    onOpenNote: (UUID) -> Unit = {},
    drawBackground: Boolean = true,
) {
    val colors = LocalKitbagColors.current
    var settingsSubRoute by rememberSaveable(route.moduleId.name) { mutableStateOf(SettingsSubRoute.MAIN) }
    var handledBackupToken by rememberSaveable { mutableIntStateOf(0) }
    val settingsScrollState = rememberScrollState()

    LaunchedEffect(route, openBackupToken) {
        if (route == ModuleRoute.Settings && openBackupToken > handledBackupToken && incomingBackup != null) {
            handledBackupToken = openBackupToken
            settingsSubRoute = SettingsSubRoute.BACKUP
        }
    }

    BackHandler(enabled = route == ModuleRoute.Settings && settingsSubRoute != SettingsSubRoute.MAIN) {
        settingsSubRoute = SettingsSubRoute.MAIN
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
                        deadlineStore = deadlineStore,
                        noteStore = noteStore,
                        preferencesStore = notificationPreferencesStore,
                        onOpenCalendar = { onOpenModule(ModuleRoute.Calendar()) },
                        onOpenNote = onOpenNote,
                    )
                }

                ModuleRoute.Gpa -> {
                    GpaScreen(
                        timetableStore = timetableStore,
                        gradeScaleStore = gradeScaleStore,
                    )
                }

                is ModuleRoute.Calendar -> {
                    if (deadlineStore != null && subscriptionStore != null && notificationPreferencesStore != null) {
                        CalendarScreen(
                            deadlineStore = deadlineStore,
                            subscriptionStore = subscriptionStore,
                            timetableStore = timetableStore,
                            notificationPreferencesStore = notificationPreferencesStore,
                            now = now,
                            zone = ZoneId.systemDefault(),
                            initialDay = route.day,
                        )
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
                        } else if (subRoute == SettingsSubRoute.TOOLS) {
                            ToolsLayoutScreen(
                                layoutStore = layoutStore,
                                onBack = { settingsSubRoute = SettingsSubRoute.MAIN },
                            )
                        } else if (subRoute == SettingsSubRoute.TODAY) {
                            TodayLayoutScreen(
                                layoutStore = layoutStore,
                                onBack = { settingsSubRoute = SettingsSubRoute.MAIN },
                            )
                        } else {
                            SettingsScreen(
                                themeStore = themeStore,
                                now = now,
                                languageStore = languageStore,
                                dataUseStore = dataUseStore,
                                scrollState = settingsScrollState,
                                onSyncReminders = onSyncReminders,
                                onOpenTools = { settingsSubRoute = SettingsSubRoute.TOOLS },
                                onOpenToday = { settingsSubRoute = SettingsSubRoute.TODAY },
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
            .padding(start = 20.dp, end = 70.dp, top = 8.dp, bottom = 8.dp)
            // As tall as the floating Home button, so that nothing below starts under it.
            .heightIn(min = 48.dp),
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
