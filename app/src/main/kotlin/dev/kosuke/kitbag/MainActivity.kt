package dev.kosuke.kitbag

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.home.HomeScreen
import dev.kosuke.kitbag.home.LayoutStore
import dev.kosuke.kitbag.home.ModuleRoute
import dev.kosuke.kitbag.home.ModuleScreen
import dev.kosuke.kitbag.home.TodayModel
import dev.kosuke.kitbag.support.SharedPreferencesKeyValueStore
import dev.kosuke.kitbag.theme.KitbagTheme
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.ThemeStore
import dev.kosuke.kitbag.timetable.TimetableStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId

/**
 * Retained application ViewModel owning Kitbag's persistent stores and active module navigation.
 */
class KitbagViewModel(application: Application) : AndroidViewModel(application) {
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

    private val _currentRoute = MutableStateFlow<ModuleRoute?>(null)
    val currentRoute: StateFlow<ModuleRoute?> = _currentRoute.asStateFlow()

    private val _now = MutableStateFlow(Instant.now())
    val now: StateFlow<Instant> = _now.asStateFlow()

    fun openModule(route: ModuleRoute) {
        _currentRoute.value = route
    }

    fun consumeInitialCourse() {
        val current = _currentRoute.value
        if (current is ModuleRoute.Timetable && current.courseId != null) {
            _currentRoute.value = ModuleRoute.Timetable(courseId = null)
        }
    }

    fun goHome() {
        _currentRoute.value = null
    }

    fun refreshClock() {
        _now.value = Instant.now()
    }

    companion object {
        private const val PREFS_NAME = "kitbag_preferences"
    }
}

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: KitbagViewModel = viewModel()
            val currentRoute by vm.currentRoute.collectAsState()
            val now by vm.now.collectAsState()
            val library by vm.timetableStore.library.collectAsState()

            LaunchedEffect(Unit) {
                while (true) {
                    vm.refreshClock()
                    delay(30_000L)
                }
            }

            BackHandler(enabled = currentRoute != null) {
                vm.goHome()
            }

            KitbagTheme(themeStore = vm.themeStore) {
                val colors = LocalKitbagColors.current
                val view = LocalView.current
                if (!view.isInEditMode) {
                    SideEffect {
                        val window = (view.context as? Activity)?.window ?: return@SideEffect
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.isAppearanceLightStatusBars = !colors.isDark
                        controller.isAppearanceLightNavigationBars = !colors.isDark
                    }
                }

                val zone = ZoneId.systemDefault()
                val todayModel = remember(library, now, zone) {
                    TodayModel.from(library = library, now = now, zone = zone)
                }

                Crossfade(
                    targetState = currentRoute,
                    modifier = Modifier.fillMaxSize(),
                    label = "kitbag_navigation",
                ) { route ->
                    if (route == null) {
                        HomeScreen(
                            todayModel = todayModel,
                            layoutStore = vm.layoutStore,
                            timetableStore = vm.timetableStore,
                            gradeScaleStore = vm.gradeScaleStore,
                            onOpenModule = vm::openModule,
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
                        )
                    }
                }
            }
        }
    }
}
