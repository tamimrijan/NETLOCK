package com.netlock.firewall.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.netlock.firewall.graph

/** Restarts the firewall after a reboot or an app update, if the user had it turned on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val graph = context.applicationContext.graph
        val s = graph.settings.current
        if (!s.firewallEnabled) return
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && !s.startOnBoot) {
            // Honest state: the firewall is not running after reboot.
            graph.settings.update { it.copy(firewallEnabled = false, lastStopReason = null) }
            return
        }
        graph.controller.ensureRunningFromBackground(context, "after restart")
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = context.applicationContext.graph
        when (intent.action) {
            Alarms.ACTION_BOUNDARY -> graph.controller.ensureRunningFromBackground(context, "schedule")
            Alarms.ACTION_WATCHDOG -> {
                if (!graph.settings.current.firewallEnabled) Alarms.cancelAll(context)
                else graph.controller.ensureRunningFromBackground(context, "watchdog")
            }
        }
    }
}
