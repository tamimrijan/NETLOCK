package com.netlock.firewall.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock

/**
 * Wakes NETLOCK when a schedule window starts/ends or a temporary block expires, plus a cheap
 * non-waking watchdog that notices if the firewall died while the user wants it on.
 */
object Alarms {
    const val ACTION_BOUNDARY = "com.netlock.firewall.action.BOUNDARY"
    const val ACTION_WATCHDOG = "com.netlock.firewall.action.WATCHDOG"
    private const val WATCHDOG_INTERVAL = AlarmManager.INTERVAL_FIFTEEN_MINUTES

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    private fun pending(context: Context, action: String, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? =
        PendingIntent.getBroadcast(
            context, action.hashCode(),
            Intent(context, AlarmReceiver::class.java).setAction(action),
            flags or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Schedules (or clears, when [atMillis] is null) the next rule-change wake-up. */
    fun scheduleBoundary(context: Context, atMillis: Long?) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context, ACTION_BOUNDARY) ?: return
        if (atMillis == null) {
            am.cancel(pi)
            return
        }
        try {
            if (canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else {
                // Without exact-alarm access Android may delay this by several minutes in Doze.
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }

    fun scheduleWatchdog(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context, ACTION_WATCHDOG) ?: return
        am.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME, // non-waking: costs no battery while the device sleeps
            SystemClock.elapsedRealtime() + WATCHDOG_INTERVAL,
            WATCHDOG_INTERVAL,
            pi,
        )
    }

    fun cancelAll(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        pending(context, ACTION_BOUNDARY)?.let(am::cancel)
        pending(context, ACTION_WATCHDOG)?.let(am::cancel)
    }
}
