package dev.kosuke.kitbag

import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.settings.AppIcons
import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.kosuke.kitbag.calendar.AndroidReminderAlarmBackend
import dev.kosuke.kitbag.calendar.ReminderRefresh
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.NotificationPlanner
import dev.kosuke.kitbag.core.NotificationPreferences
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.backup.BackupFolderStore
import dev.kosuke.kitbag.backup.BackupManager
import dev.kosuke.kitbag.backup.DailyBackupRunner
import dev.kosuke.kitbag.backup.IncomingBackupIntentState
import dev.kosuke.kitbag.backup.InspectOutcome
import dev.kosuke.kitbag.backup.SafBackupFolderGateway
import dev.kosuke.kitbag.backup.inspectUriToTempFile
import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.calendar.NotificationPreferencesStore
import dev.kosuke.kitbag.calendar.ReminderReceiver
import dev.kosuke.kitbag.calendar.ReminderScheduler
import dev.kosuke.kitbag.calendar.SubscriptionStore
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.home.HomeScreen
import dev.kosuke.kitbag.home.LayoutStore
import dev.kosuke.kitbag.home.ModuleId
import dev.kosuke.kitbag.home.ModuleRoute
import dev.kosuke.kitbag.home.ModuleScreen
import dev.kosuke.kitbag.home.SubscribedTodayItem
import dev.kosuke.kitbag.home.TodayModel
import dev.kosuke.kitbag.notes.NoteStore
import dev.kosuke.kitbag.settings.LanguageStore
import dev.kosuke.kitbag.support.AndroidKeystoreSecretStore
import dev.kosuke.kitbag.support.AndroidNetworkMonitor
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.SecretStore
import dev.kosuke.kitbag.support.SharedPreferencesKeyValueStore
import dev.kosuke.kitbag.support.findActivity
import dev.kosuke.kitbag.theme.KitbagTheme
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.ThemeStore
import dev.kosuke.kitbag.theme.ThemedBackground
import dev.kosuke.kitbag.timetable.TimetableStore
import dev.kosuke.kitbag.weather.WeatherStore
import dev.kosuke.kitbag.widgets.TimetableWidget
import dev.kosuke.kitbag.widgets.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/**
 * Retained application ViewModel owning Kitbag's persistent stores and active module navigation.
 */
class KitbagViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(application) {
    private val keyValueStore = SharedPreferencesKeyValueStore(
        application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    val themeStore: ThemeStore = ThemeStore(keyValueStore)
    val layoutStore: LayoutStore = LayoutStore(keyValueStore)
    val timetableStore: TimetableStore = TimetableStore.forContext(application)
    val gradeScaleStore: GradeScaleStore = GradeScaleStore.forContext(
        context = application,
        storage = keyValueStore,
        termsProvider = { timetableStore.orderedTerms() },
    ).apply {
        adoptInUse()
    }

    val networkMonitor: AndroidNetworkMonitor = AndroidNetworkMonitor(application)
    val secretStore: SecretStore = AndroidKeystoreSecretStore(application)
    val dataUseStore: DataUseStore = DataUseStore(
        storage = keyValueStore,
        networkMonitor = networkMonitor,
    )
    val notificationPreferencesStore: NotificationPreferencesStore =
        NotificationPreferencesStore(storage = keyValueStore)
    val deadlineStore: DeadlineStore = DeadlineStore.forContext(application)
    val subscriptionStore: SubscriptionStore = SubscriptionStore.forContext(
        context = application,
        secretStore = secretStore,
        dataUse = dataUseStore,
    )
    val reminderScheduler: ReminderScheduler = ReminderScheduler.forContext(application)
    val noteStore: NoteStore = NoteStore.forContext(application)
    val weatherStore: WeatherStore = WeatherStore.forContext(
        context = application,
        storage = keyValueStore,
        dataUse = dataUseStore,
    )
    val languageStore: LanguageStore = LanguageStore(keyValueStore)
    val backupManager: BackupManager = BackupManager.forContext(application, keyValueStore)
    val backupFolderStore: BackupFolderStore = BackupFolderStore(keyValueStore)

    // The open screen is saved, so that it is still open after Android has ended the process in the background.
    private val _currentRoute = MutableStateFlow(
        savedState.get<String>(KEY_ROUTE)
            ?.let { name -> ModuleId.entries.firstOrNull { it.name == name } }
            ?.let(ModuleRoute::fromModuleId),
    )
    val currentRoute: StateFlow<ModuleRoute?> = _currentRoute.asStateFlow()

    private val _initialNoteId = MutableStateFlow<UUID?>(null)
    val initialNoteId: StateFlow<UUID?> = _initialNoteId.asStateFlow()

    private val _incomingBackup = MutableStateFlow<IncomingBackupIntentState?>(null)
    val incomingBackup: StateFlow<IncomingBackupIntentState?> = _incomingBackup.asStateFlow()

    private val _openBackupToken = MutableStateFlow(0)
    val openBackupToken: StateFlow<Int> = _openBackupToken.asStateFlow()

    private val _now = MutableStateFlow(Instant.now())
    val now: StateFlow<Instant> = _now.asStateFlow()

    private var lastKnownLocaleTag: String = Locale.getDefault().toLanguageTag()

    private val _askNotificationAccess = MutableStateFlow(false)

    /** True when there is a reminder to deliver, notifications are not allowed yet, and the user was never asked. */
    val askNotificationAccess: StateFlow<Boolean> = _askNotificationAccess.asStateFlow()

    init {
        viewModelScope.launch {
            _currentRoute.collect { savedState[KEY_ROUTE] = it?.moduleId?.name }
        }
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                timetableStore.library,
                deadlineStore.book,
                notificationPreferencesStore.preferences,
            ) { library, book, prefs ->
                Triple(library, book, prefs)
            }.collect { (library, book, prefs) ->
                reminderScheduler.sync(
                    deadlines = book,
                    library = library,
                    preferences = prefs,
                    courseCode = { id -> id?.let { timetableStore.course(it)?.code } },
                )
                _askNotificationAccess.value = wantsNotificationAccess(library, book, prefs)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            ReminderRefresh.scheduleDaily(getApplication())
        }
        viewModelScope.launch(Dispatchers.IO) {
            timetableStore.library.drop(1).collect {
                WidgetUpdater.refreshTimetable(getApplication())
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            deadlineStore.book.drop(1).collect {
                WidgetUpdater.refreshDeadlines(getApplication())
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            languageStore.choice.drop(1).collect {
                WidgetUpdater.refreshAll(getApplication())
            }
        }
    }

    fun syncReminders() {
        viewModelScope.launch(Dispatchers.IO) { syncRemindersNow() }
    }

    private fun syncRemindersNow() {
        reminderScheduler.sync(
            deadlines = deadlineStore.book.value,
            library = timetableStore.library.value,
            preferences = notificationPreferencesStore.preferences.value,
            courseCode = { id -> id?.let { timetableStore.course(it)?.code } },
        )
    }

    private fun wantsNotificationAccess(
        library: TimetableLibrary,
        book: DeadlineBook,
        preferences: NotificationPreferences,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (AndroidReminderAlarmBackend.canPostNotifications(getApplication())) return false
        if (keyValueStore.getBoolean(KEY_NOTIFICATION_ACCESS_ASKED)) return false
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        return NotificationPlanner.deadlineReminders(book, preferences, now, zone, limit = 1).isNotEmpty() ||
            NotificationPlanner.classReminders(library, preferences, now, zone, limit = 1).isNotEmpty()
    }

    fun markNotificationAccessAsked() {
        keyValueStore.putBoolean(KEY_NOTIFICATION_ACCESS_ASKED, true)
        _askNotificationAccess.value = false
    }

    fun refreshWidgets() {
        viewModelScope.launch(Dispatchers.IO) {
            WidgetUpdater.refreshAll(getApplication())
        }
    }

    fun syncLocaleAndWidgets() {
        val choiceChanged = languageStore.syncFromAppliedLocales()
        val currentLocaleTag = Locale.getDefault().toLanguageTag()
        val localeTagChanged = currentLocaleTag != lastKnownLocaleTag
        if (localeTagChanged) {
            lastKnownLocaleTag = currentLocaleTag
        }
        if (choiceChanged || localeTagChanged) {
            AndroidReminderAlarmBackend.ensureChannel(getApplication())
            syncReminders()
            refreshWidgets()
        }
    }

    fun refreshStaleSubscriptions() {
        viewModelScope.launch(Dispatchers.IO) {
            subscriptionStore.refreshStale()
        }
    }

    fun refreshWeatherIfNeeded(force: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            weatherStore.refresh(force = force)
        }
    }

    fun reloadFromBackground(runDailyBackupAfter: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            reminderScheduler.reload()
            deadlineStore.reload()
            notificationPreferencesStore.reload()
            backupFolderStore.reload()
            // Notification access may have been changed in the system settings while the app was away.
            syncRemindersNow()
            if (runDailyBackupAfter) {
                runDailyBackupIfDueLocked()
            }
        }
    }

    fun flushNotes() {
        viewModelScope.launch(Dispatchers.IO) {
            noteStore.saveNow()
        }
    }

    suspend fun reloadAllAfterRestore() {
        withContext(Dispatchers.IO) {
            themeStore.reload()
            layoutStore.reload()
            timetableStore.reload()
            gradeScaleStore.reload()
            deadlineStore.reload()
            notificationPreferencesStore.reload()
            noteStore.reload()
            weatherStore.reload()
            dataUseStore.reload()
        }
        languageStore.reload(apply = true)
        syncReminders()
        withContext(Dispatchers.IO) {
            WidgetUpdater.refreshAll(getApplication())
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        if (intent.getBooleanExtra(EXTRA_INTENT_CONSUMED, false)) return
        if (intent.getBooleanExtra(TimetableWidget.EXTRA_OPEN_TIMETABLE, false)) {
            intent.removeExtra(TimetableWidget.EXTRA_OPEN_TIMETABLE)
            intent.putExtra(EXTRA_INTENT_CONSUMED, true)
            openModule(ModuleRoute.Timetable())
            return
        }
        if (intent.getBooleanExtra(ReminderReceiver.EXTRA_OPEN_CALENDAR, false)) {
            intent.removeExtra(ReminderReceiver.EXTRA_OPEN_CALENDAR)
            intent.putExtra(EXTRA_INTENT_CONSUMED, true)
            openModule(ModuleRoute.Calendar())
            return
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            intent.data = null
            intent.putExtra(EXTRA_INTENT_CONSUMED, true)
            // `kitbag://<tool>` opens a tool, as on iOS; anything else is a backup file to open.
            if (uri.scheme == "kitbag") {
                uri.host?.let(ModuleId::fromRawValue)?.let { openModule(ModuleRoute.fromModuleId(it)) }
                return
            }
            viewModelScope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    inspectUriToTempFile(getApplication(), backupManager, uri)
                }
                (_incomingBackup.value as? IncomingBackupIntentState.Ready)?.pending?.file?.let { prev ->
                    runCatching { prev.delete() }
                }
                _incomingBackup.value = when (outcome) {
                    is InspectOutcome.Success -> IncomingBackupIntentState.Ready(outcome.pending)
                    is InspectOutcome.Error -> IncomingBackupIntentState.Failed(outcome.failure)
                }
                _openBackupToken.value += 1
                _currentRoute.value = ModuleRoute.Settings
            }
        }
    }

    fun consumeIncomingBackup(deleteFile: Boolean = true) {
        val current = _incomingBackup.value
        _incomingBackup.value = null
        if (deleteFile && current is IncomingBackupIntentState.Ready) {
            runCatching { current.pending.file.delete() }
        }
    }

    fun runDailyBackupIfDue() {
        viewModelScope.launch(Dispatchers.IO) {
            backupFolderStore.reload()
            runDailyBackupIfDueLocked()
        }
    }

    private fun runDailyBackupIfDueLocked() {
        val folderUri = backupFolderStore.state.value.folderUri
        if (folderUri.isNullOrBlank() || !backupFolderStore.isDue()) return
        val runner = DailyBackupRunner(
            backupManager = backupManager,
            folderStore = backupFolderStore,
            gatewayProvider = { uri -> SafBackupFolderGateway.fromUriString(getApplication(), uri) },
        )
        runner.runIfDue(force = false)
    }

    fun openModule(route: ModuleRoute) {
        _initialNoteId.value = null
        _currentRoute.value = route
    }

    fun openNote(noteId: UUID) {
        _initialNoteId.value = noteId
        _currentRoute.value = ModuleRoute.Notes
    }

    fun consumeInitialNote() {
        _initialNoteId.value = null
    }

    fun consumeInitialCourse() {
        val current = _currentRoute.value
        if (current is ModuleRoute.Timetable && current.courseId != null) {
            _currentRoute.value = ModuleRoute.Timetable(courseId = null)
        }
    }

    fun goHome() {
        _initialNoteId.value = null
        _currentRoute.value = null
    }

    fun refreshClock() {
        _now.value = Instant.now()
    }

    override fun onCleared() {
        super.onCleared()
        (_incomingBackup.value as? IncomingBackupIntentState.Ready)?.pending?.file?.let { file ->
            runCatching { file.delete() }
        }
        noteStore.close()
        networkMonitor.unregister()
    }

    companion object {
        private const val PREFS_NAME = "kitbag_preferences"
        private const val KEY_ROUTE = "kitbag.route"
        private const val EXTRA_INTENT_CONSUMED = "dev.kosuke.kitbag.extra.INTENT_CONSUMED"
        private const val KEY_NOTIFICATION_ACCESS_ASKED = "kitbag.reminders.accessAsked"
    }
}

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialVm = ViewModelProvider(this)[KitbagViewModel::class.java]
        if (savedInstanceState == null) {
            initialVm.handleIncomingIntent(intent)
        }
        setContent {
            val vm: KitbagViewModel = viewModel()
            val lifecycleOwner = LocalLifecycleOwner.current
            val currentRoute by vm.currentRoute.collectAsState()
            val now by vm.now.collectAsState()
            val library by vm.timetableStore.library.collectAsState()
            val deadlineBook by vm.deadlineStore.book.collectAsState()
            val subscriptions by vm.subscriptionStore.subscriptions.collectAsState()
            val eventsVersion by vm.subscriptionStore.eventsVersion.collectAsState()
            val noteBook by vm.noteStore.book.collectAsState()
            val forecast by vm.weatherStore.forecast.collectAsState()
            val initialNoteId by vm.initialNoteId.collectAsState()
            val incomingBackup by vm.incomingBackup.collectAsState()
            val openBackupToken by vm.openBackupToken.collectAsState()
            val askNotificationAccess by vm.askNotificationAccess.collectAsState()
            val notificationPermission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { vm.syncReminders() }

            LaunchedEffect(askNotificationAccess) {
                if (askNotificationAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    vm.markNotificationAccessAsked()
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            LaunchedEffect(Unit) {
                vm.syncLocaleAndWidgets()
                vm.refreshStaleSubscriptions()
                vm.refreshWeatherIfNeeded(force = false)
                while (true) {
                    vm.refreshClock()
                    delay(30_000L)
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            vm.refreshClock()
                            vm.syncLocaleAndWidgets()
                            vm.reloadFromBackground(runDailyBackupAfter = true)
                            vm.refreshStaleSubscriptions()
                            vm.refreshWeatherIfNeeded(force = false)
                        }
                        Lifecycle.Event.ON_STOP -> {
                            vm.flushNotes()
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            BackHandler(enabled = currentRoute != null) {
                vm.goHome()
            }

            KitbagTheme(themeStore = vm.themeStore) {
                val colors = LocalKitbagColors.current
                val view = LocalView.current
                if (!view.isInEditMode) {
                    LaunchedEffect(colors.background, colors.isDark) {
                        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
                        window.setBackgroundDrawable(ColorDrawable(colors.background.toArgb()))
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.isAppearanceLightStatusBars = !colors.isDark
                        controller.isAppearanceLightNavigationBars = !colors.isDark
                    }
                }

                val zone = ZoneId.systemDefault()
                val subscribedToday = remember(subscriptions, eventsVersion, now, zone) {
                    vm.subscriptionStore.upcomingForToday(now = now, zone = zone, daysAhead = TodayModel.DAYS_AHEAD)
                        .filterNot { it.event.isCompleted }
                        .map { SubscribedTodayItem.from(it, zone, LocalDate.from(now, zone)) }
                }
                val todayModel = remember(library, deadlineBook, noteBook, forecast, subscribedToday, now, zone) {
                    TodayModel.from(
                        library = library,
                        now = now,
                        zone = zone,
                        deadlines = deadlineBook.deadlines,
                        notes = noteBook.notes,
                        forecast = forecast,
                        subscribedEvents = subscribedToday,
                    )
                }

                ThemedBackground(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = currentRoute,
                        modifier = Modifier.fillMaxSize(),
                        contentKey = { it?.moduleId },
                        transitionSpec = {
                            val forward = targetState != null && initialState == null
                            val backward = targetState == null && initialState != null
                            val enterOffset: (Int) -> Int = when {
                                forward -> { fullWidth -> (fullWidth * 0.08f).toInt() }
                                backward -> { fullWidth -> -(fullWidth * 0.06f).toInt() }
                                else -> { _ -> 0 }
                            }
                            val exitOffset: (Int) -> Int = when {
                                forward -> { fullWidth -> -(fullWidth * 0.06f).toInt() }
                                backward -> { fullWidth -> (fullWidth * 0.08f).toInt() }
                                else -> { _ -> 0 }
                            }
                            val enter = slideInHorizontally(
                                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                initialOffsetX = enterOffset,
                            ) + fadeIn(
                                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                            )
                            val exit = slideOutHorizontally(
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                                targetOffsetX = exitOffset,
                            ) + fadeOut(
                                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                            )
                            enter.togetherWith(exit)
                        },
                        label = "kitbag_navigation",
                    ) { route ->
                        if (route == null) {
                            HomeScreen(
                                todayModel = todayModel,
                                layoutStore = vm.layoutStore,
                                timetableStore = vm.timetableStore,
                                onOpenModule = vm::openModule,
                                weatherStore = vm.weatherStore,
                                onOpenNote = vm::openNote,
                                drawBackground = false,
                            )
                        } else {
                            ModuleScreen(
                                route = route,
                                now = now,
                                themeStore = vm.themeStore,
                                layoutStore = vm.layoutStore,
                                timetableStore = vm.timetableStore,
                                gradeScaleStore = vm.gradeScaleStore,
                                onConsumeInitialCourse = vm::consumeInitialCourse,
                                onGoHome = vm::goHome,
                                deadlineStore = vm.deadlineStore,
                                subscriptionStore = vm.subscriptionStore,
                                notificationPreferencesStore = vm.notificationPreferencesStore,
                                reminderScheduler = vm.reminderScheduler,
                                dataUseStore = vm.dataUseStore,
                                onSyncReminders = vm::syncReminders,
                                noteStore = vm.noteStore,
                                weatherStore = vm.weatherStore,
                                initialNoteId = initialNoteId,
                                onConsumeInitialNote = vm::consumeInitialNote,
                                languageStore = vm.languageStore,
                                backupManager = vm.backupManager,
                                backupFolderStore = vm.backupFolderStore,
                                onRestored = vm::reloadAllAfterRestore,
                                incomingBackup = incomingBackup,
                                onConsumeIncomingBackup = vm::consumeIncomingBackup,
                                openBackupToken = openBackupToken,
                                onOpenModule = vm::openModule,
                                onOpenNote = vm::openNote,
                                drawBackground = false,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppIcons.applyPending(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val vm = ViewModelProvider(this)[KitbagViewModel::class.java]
        vm.handleIncomingIntent(intent)
    }
}
