package dev.kosuke.kitbag.widgets

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException

/**
 * Safely refreshes bound Kitbag Glance home-screen widgets after store, restore, or locale changes.
 */
object WidgetUpdater {
    suspend fun refreshAll(context: Context) {
        refreshTimetable(context)
        refreshDeadlines(context)
    }

    suspend fun refreshTimetable(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            TimetableWidget().updateAll(appContext)
        }.onFailure { error ->
            if (error is CancellationException) throw error
        }
    }

    suspend fun refreshDeadlines(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            DeadlinesWidget().updateAll(appContext)
        }.onFailure { error ->
            if (error is CancellationException) throw error
        }
    }
}
