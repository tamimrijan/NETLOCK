package com.netlock.firewall

import android.app.Application
import android.content.Context
import com.netlock.firewall.apps.AppCatalog
import com.netlock.firewall.data.ActivityRepository
import com.netlock.firewall.data.NetlockDatabase
import com.netlock.firewall.data.RuleRepository
import com.netlock.firewall.data.SettingsRepository
import com.netlock.firewall.firewall.FirewallController
import com.netlock.firewall.firewall.NetworkMonitor
import com.netlock.firewall.system.Notifications

/** Application-wide object graph (manual dependency injection – no DI framework needed). */
class NetlockApp : Application() {
    val database by lazy { NetlockDatabase(this) }
    val settings by lazy { SettingsRepository(this) }
    val rules by lazy { RuleRepository(database) }
    val activity by lazy { ActivityRepository(database) }
    val catalog by lazy { AppCatalog(this) }
    val controller by lazy { FirewallController(this, settings) }
    private val networkMonitor by lazy { NetworkMonitor(this) { controller.publishTransport(it) } }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        networkMonitor.start()
    }
}

val Context.graph: NetlockApp get() = applicationContext as NetlockApp
