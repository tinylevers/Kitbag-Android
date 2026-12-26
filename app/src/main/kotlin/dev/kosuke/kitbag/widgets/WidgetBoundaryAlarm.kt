package dev.kosuke.kitbag.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant

/**
 * Redraws the timetable widget when what it shows changes: a class starts or ends, or the day turns over. The
 * half-hourly update Android gives widgets is too coarse for that. The alarm does not wake a sleeping device; it
 * is delivered as soon as the device is next awake.
 */
object WidgetBoundaryAlarm {
    const val ACTION = "dev.kosuke.kitbag.action.WIDGET_BOUNDARY"

    fun schedule(context: Context, at: Instant) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, TimetableWidgetReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
            manager.setExact(AlarmManager.RTC, at.toEpochMilli(), pending)
        } else {
            manager.set(AlarmManager.RTC, at.toEpochMilli(), pending)
        }
    }
}
