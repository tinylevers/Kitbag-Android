package dev.kosuke.kitbag.home

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.LocalDate
import java.util.UUID

/**
 * Top-level tool modules available from the Home screen.
 * Order matches default tool ordering and LayoutStore tests.
 */
enum class ModuleId(
    val rawValue: String,
    @param:StringRes val labelRes: Int,
) {
    TIMETABLE("timetable", R.string.module_timetable),
    CALENDAR("calendar", R.string.module_calendar),
    NOTES("notes", R.string.module_notes),
    WEATHER("weather", R.string.module_weather),
    GPA("gpa", R.string.module_gpa),
    SETTINGS("settings", R.string.module_settings),
    ;

    val canHide: Boolean
        get() = this != SETTINGS

    /** The symbol drawn in white on [color], as on iOS. */
    fun icon(): ImageVector = when (this) {
        TIMETABLE -> Icons.Rounded.TableChart
        CALENDAR -> Icons.Rounded.CalendarMonth
        NOTES -> Icons.Rounded.Description
        WEATHER -> Icons.Rounded.WbCloudy
        GPA -> Icons.Rounded.School
        SETTINGS -> Icons.Rounded.Settings
    }

    val color: Color
        get() = when (this) {
            TIMETABLE -> Color(0xFF5C57D6)
            CALENDAR -> Color(0xFFED4F4D)
            NOTES -> Color(0xFFF5AD1A)
            WEATHER -> Color(0xFF3885F2)
            GPA -> Color(0xFF299E73)
            SETTINGS -> Color(0xFF737887)
        }

    companion object {
        fun fromRawValue(rawValue: String): ModuleId? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

/**
 * Sections shown on the Today home feed.
 * Order matches default section ordering and LayoutStore tests.
 */
enum class TodaySection(
    val rawValue: String,
    @param:StringRes val labelRes: Int,
) {
    WEATHER("weather", R.string.today_section_weather),
    NEXT_CLASS("nextClass", R.string.today_section_next_class),
    TODAYS_CLASSES("todaysClasses", R.string.today_section_todays_classes),
    DUE_SOON("dueSoon", R.string.today_section_due_soon),
    PINNED_NOTES("pinnedNotes", R.string.today_section_pinned_notes),
    ;

    companion object {
        fun fromRawValue(rawValue: String): TodaySection? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

/**
 * Navigation target for opening a module screen from Home/Today.
 */
sealed interface ModuleRoute {
    val moduleId: ModuleId

    data class Timetable(val courseId: UUID? = null) : ModuleRoute {
        override val moduleId: ModuleId = ModuleId.TIMETABLE
    }

    /** [day] opens the calendar on that day rather than on today. */
    data class Calendar(val day: LocalDate? = null) : ModuleRoute {
        override val moduleId: ModuleId = ModuleId.CALENDAR
    }

    data object Notes : ModuleRoute {
        override val moduleId: ModuleId = ModuleId.NOTES
    }

    data object Weather : ModuleRoute {
        override val moduleId: ModuleId = ModuleId.WEATHER
    }

    data object Gpa : ModuleRoute {
        override val moduleId: ModuleId = ModuleId.GPA
    }

    data object Settings : ModuleRoute {
        override val moduleId: ModuleId = ModuleId.SETTINGS
    }

    companion object {
        fun fromModuleId(id: ModuleId): ModuleRoute = when (id) {
            ModuleId.TIMETABLE -> Timetable()
            ModuleId.CALENDAR -> Calendar()
            ModuleId.NOTES -> Notes
            ModuleId.WEATHER -> Weather
            ModuleId.GPA -> Gpa
            ModuleId.SETTINGS -> Settings
        }
    }
}
