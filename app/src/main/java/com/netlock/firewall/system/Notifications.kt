package com.netlock.firewall.system

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.netlock.firewall.R
import com.netlock.firewall.firewall.FirewallPhase
import com.netlock.firewall.firewall.FirewallStatus
import com.netlock.firewall.firewall.NetlockVpnService
import com.netlock.firewall.firewall.label
import com.netlock.firewall.ui.MainActivity

object Notifications {
    const val STATUS_ID = 1
    private const val STOPPED_ID = 2
    private const val SCHEDULE_ID_BASE = 1000

    private const val CH_STATUS = "status"
    private const val CH_ALERTS = "alerts"
    private const val CH_SCHEDULES = "schedules"

    private const val TEAL = 0xFF14B8A6.toInt()
    private const val CORAL = 0xFFF2645A.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW).apply {
                    description = context.getString(R.string.channel_status_desc)
                    setShowBadge(false)
                },
                NotificationChannel(CH_ALERTS, context.getString(R.string.channel_alerts), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.channel_alerts_desc)
                },
                NotificationChannel(CH_SCHEDULES, context.getString(R.string.channel_schedules), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = context.getString(R.string.channel_schedules_desc)
                },
            )
        )
    }

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
        context, 1,
        Intent(context, NetlockVpnService::class.java).setAction(NetlockVpnService.ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The persistent notification. Its text is derived only from the live tunnel state. */
    fun statusNotification(context: Context, status: FirewallStatus): Notification {
        val (title, text) = when (status.phase) {
            FirewallPhase.ACTIVE -> {
                val n = status.appliedPackages.size
                "Protection active" to when (n) {
                    0 -> "No apps blocked. Every app has normal internet access."
                    1 -> "1 app blocked on ${status.transport.label()}"
                    else -> "$n apps blocked on ${status.transport.label()}"
                }
            }
            FirewallPhase.STARTING -> "Starting firewall…" to "Applying your blocking rules"
            FirewallPhase.ERROR -> "Firewall stopped" to (status.message ?: "Blocked apps are not protected")
            FirewallPhase.OFF -> "Firewall disabled" to "Blocked apps can use the internet"
        }
        return NotificationCompat.Builder(context, CH_STATUS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(if (status.phase == FirewallPhase.ACTIVE) TEAL else CORAL)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(status.phase == FirewallPhase.ACTIVE || status.phase == FirewallPhase.STARTING)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent(context))
            .addAction(0, "Turn off", stopIntent(context))
            .build()
    }

    fun updateStatus(context: Context, status: FirewallStatus) =
        notify(context, STATUS_ID, statusNotification(context, status))

    fun postStatusFallback(context: Context, n: Notification) = notify(context, STATUS_ID, n)

    fun cancelStatus(context: Context) = NotificationManagerCompat.from(context).cancel(STATUS_ID)

    fun notifyStopped(context: Context, reason: String) {
        val n = NotificationCompat.Builder(context, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(CORAL)
            .setContentTitle("Firewall stopped. Apps are not blocked.")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$reason\n\nTap to open NETLOCK and turn protection back on."))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(openAppIntent(context))
            .build()
        notify(context, STOPPED_ID, n)
    }

    fun cancelStopped(context: Context) = NotificationManagerCompat.from(context).cancel(STOPPED_ID)

    fun notifySchedule(context: Context, scheduleId: Long, text: String) {
        val n = NotificationCompat.Builder(context, CH_SCHEDULES)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(TEAL)
            .setContentTitle("Schedule")
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        notify(context, SCHEDULE_ID_BASE + (scheduleId % 100_000).toInt(), n)
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun notify(context: Context, id: Int, n: Notification) {
        if (!canPost(context)) return
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
        }
    }
}
