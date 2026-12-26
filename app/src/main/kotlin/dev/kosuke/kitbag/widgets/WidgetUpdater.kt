package dev.kosuke.kitbag.widgets

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Safely refreshes bound Kitbag Glance home-screen widgets after store, restore, or locale changes.
 */
object WidgetUpdater {
    private val mutableRevision = MutableStateFlow(0)

    /**
     * Rises on every refresh. A widget that is already on screen keeps its Glance session, which does not call
     * `provideGlance` again, so its content watches this and reads the data anew.
     */
    val revision: StateFlow<Int> = mutableRevision.asStateFlow()

    suspend fun refreshAll(context: Context) {
        refreshTimetable(context)
        refreshDeadlines(context)
    }

    suspend fun refreshTimetable(context: Context) {
        val appContext = context.applicationContext
        mutableRevision.update { it + 1 }
        runCatching {
            TimetableWidget().updateAll(appContext)
        }.onFailure { error ->
            if (error is CancellationException) throw error
        }
    }

    suspend fun refreshDeadlines(context: Context) {
        val appContext = context.applicationContext
        mutableRevision.update { it + 1 }
        runCatching {
            DeadlinesWidget().updateAll(appContext)
        }.onFailure { error ->
            if (error is CancellationException) throw error
        }
    }
}
