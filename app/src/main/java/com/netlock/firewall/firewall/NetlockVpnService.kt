package com.netlock.firewall.firewall

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.netlock.firewall.R
import com.netlock.firewall.data.EventType
import com.netlock.firewall.graph
import com.netlock.firewall.system.Alarms
import com.netlock.firewall.system.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

/**
 * NETLOCK's firewall engine.
 *
 * Design: an app-restricted local VPN. Only blocked apps are added to the VPN with
 * [VpnService.Builder.addAllowedApplication]; Android then routes *all* of their IPv4 and IPv6
 * traffic (TCP, UDP, DNS, QUIC, …) into this tunnel, on every network, where it is dropped.
 * Every other app is outside the VPN and uses Wi-Fi / mobile data directly, untouched and
 * with zero overhead. No packet is ever forwarded, so no traffic leaves the device via NETLOCK.
 *
 * NETLOCK itself is always in the allowed list. It has no INTERNET permission, so this costs
 * nothing, and it keeps the allowed list non-empty (an empty list would route *every* app into
 * the tunnel and cut off the whole device).
 */
class NetlockVpnService : VpnService() {

    private class Tunnel(
        val pfd: ParcelFileDescriptor,
        val reader: TunnelReader,
        val requested: Set<String>,
        val applied: Set<String>,
    )

    private val graph by lazy { applicationContext.graph }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val serial = Dispatchers.Default.limitedParallelism(1)

    /** Guards tunnel swaps and teardown so a stop can never race with a rebuild. */
    private val tunnelLock = Any()
    @Volatile private var tunnel: Tunnel? = null
    @Volatile private var stopping = false
    private var failed = false
    private var lastActiveSchedules: Set<Long>? = null
    private var observers: Job? = null
    private lateinit var counter: BlockedTrafficCounter

    private val systemEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_PACKAGE_ADDED || intent.action == Intent.ACTION_PACKAGE_REMOVED) {
                counter.invalidateApps()
            }
            graph.controller.requestApply()
        }
    }

    override fun onCreate() {
        super.onCreate()
        counter = BlockedTrafficCounter(
            getSystemService(ConnectivityManager::class.java),
            packageManager,
        ) { tunnel?.applied.orEmpty() }
        ContextCompat.registerReceiver(this, systemEvents, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, systemEvents, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopFirewall()
            return START_NOT_STICKY
        }
        // ACTION_START from the app, a null intent after the system restarted us (START_STICKY),
        // or SERVICE_INTERFACE when Android starts us as the always-on VPN.
        stopping = false
        failed = false
        graph.settings.update { it.copy(firewallEnabled = true, lastStopReason = null) }
        val current = graph.controller.status.value
        if (!current.isActive) {
            graph.controller.publish(FirewallStatus(FirewallPhase.STARTING, transport = graph.controller.transport.value))
        }
        goForeground(Notifications.statusNotification(this, graph.controller.status.value))
        startObservers()
        graph.controller.requestApply()
        Alarms.scheduleWatchdog(this)
        return START_STICKY
    }

    private fun startObservers() {
        if (observers?.isActive == true) return
        observers = scope.launch {
            launch {
                merge(
                    graph.controller.applyRequests,
                    graph.rules.snapshot.drop(1).map { },
                    graph.controller.transport.drop(1).map { },
                ).onStart { emit(Unit) } // initial apply: requests sent before we subscribed are not replayed
                    .collect { withContext(serial) { apply() } }
            }
            launch {
                // Persist statistics in batches to keep disk writes (and battery) low.
                while (isActive) {
                    delay(STATS_FLUSH_MS)
                    flushStats()
                }
            }
            launch { graph.activity.prune() }
        }
    }

    private suspend fun flushStats() {
        val drained = counter.drain()
        if (drained.isNotEmpty() && graph.settings.current.recordStats) {
            graph.activity.addCounts(LocalDate.now().toString(), drained)
        }
    }

    /** Recomputes the blocked set and rebuilds the tunnel if it changed. Runs serialized. */
    private suspend fun apply() {
        if (stopping || failed) return
        val rules = graph.rules
        withContext(Dispatchers.IO) {
            rules.ensureLoaded()
            rules.pruneExpired()
        }
        val now = System.currentTimeMillis()
        val transport = graph.controller.transport.value
        val snapshot = rules.snapshot.value
        val evaluation = RuleEngine.evaluate(snapshot, now, transport)
        val desired = evaluation.keys - packageName

        val existing = tunnel
        if (existing == null || existing.requested != desired) {
            if (!establish(desired, transport)) return
        }
        val t = tunnel ?: return
        val status = FirewallStatus(
            phase = FirewallPhase.ACTIVE,
            appliedPackages = t.applied,
            skippedPackages = t.requested - t.applied,
            transport = transport,
            activeSince = graph.controller.status.value.activeSince.takeIf { it > 0 && existing != null } ?: now,
        )
        synchronized(tunnelLock) {
            if (stopping || failed || tunnel !== t) return
            graph.controller.publish(status)
        }
        Notifications.updateStatus(this, status)
        announceScheduleChanges(snapshot.schedules.filter { RuleEngine.isActive(it, now) }.map { it.id }.toSet(), snapshot)
        Alarms.scheduleBoundary(this, RuleEngine.nextBoundary(snapshot, now))
    }

    private suspend fun establish(desired: Set<String>, transport: NetworkTransport): Boolean {
        val applied = LinkedHashSet<String>()
        val builder = Builder()
            .setSession(getString(R.string.vpn_session_name))
            .addAddress(TUN_V4, 32)
            .addAddress(TUN_V6, 128)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            .addDnsServer(DNS_V4)
            .addDnsServer(DNS_V6)
            .setMtu(MTU)
            .setConfigureIntent(Notifications.openAppIntent(this))
        try {
            builder.addAllowedApplication(packageName)
        } catch (e: PackageManager.NameNotFoundException) {
            fail("Internal error: NETLOCK could not add itself to the tunnel.")
            return false
        }
        for (pkg in desired) {
            try {
                builder.addAllowedApplication(pkg)
                applied += pkg
            } catch (e: PackageManager.NameNotFoundException) {
                // Rule kept for when the app is (re)installed; not reported as blocked meanwhile.
            }
        }
        val pfd = try {
            builder.establish()
        } catch (e: RuntimeException) {
            Log.w(TAG, "establish failed", e)
            null
        }
        if (pfd == null) {
            fail("Android did not allow the VPN to start. VPN permission may have been revoked, or another app is set as the always-on VPN.")
            return false
        }
        val old: Tunnel?
        synchronized(tunnelLock) {
            if (stopping || failed) {
                // The user turned the firewall off while we were building: never leave a tunnel behind.
                runCatching { pfd.close() }
                return false
            }
            val reader = TunnelReader(pfd, { graph.settings.current.rejectFast }, counter::record).start()
            old = tunnel
            tunnel = Tunnel(pfd, reader, desired, applied)
        }
        // Close the previous interface only after the new one is live: no gap for blocked apps.
        old?.reader?.close()
        val previous = old?.applied
        if (previous != applied) {
            val msg = when {
                old == null -> "Firewall started. Blocking ${applied.size} app(s) on ${transport.label()}."
                else -> "Rules updated. Blocking ${applied.size} app(s) on ${transport.label()}."
            }
            graph.activity.log(if (old == null) EventType.STARTED else EventType.RULES_APPLIED, msg)
        }
        return true
    }

    private suspend fun announceScheduleChanges(active: Set<Long>, snapshot: com.netlock.firewall.data.RuleSnapshot) {
        val previous = lastActiveSchedules
        lastActiveSchedules = active
        if (previous == null) return
        val byId = snapshot.schedules.associateBy { it.id }
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        for (id in active - previous) {
            val s = byId[id] ?: continue
            val end = RuleEngine.activeWindowEnd(s, java.time.ZonedDateTime.now())
            val text = "${s.name} started. ${s.packages.size} app(s) blocked" +
                (end?.let { " until ${fmt.format(Date(it))}." } ?: "")
            graph.activity.log(EventType.SCHEDULE, text)
            if (graph.settings.current.notifySchedules) Notifications.notifySchedule(this, id, text)
        }
        for (id in previous - active) {
            val s = byId[id] ?: continue
            val text = "${s.name} ended. Apps are back to their normal rules."
            graph.activity.log(EventType.SCHEDULE, text)
            if (graph.settings.current.notifySchedules) Notifications.notifySchedule(this, id, text)
        }
    }

    private fun goForeground(n: Notification) {
        val types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else listOf(0)
        for (type in types) {
            try {
                ServiceCompat.startForeground(this, Notifications.STATUS_ID, n, type)
                return
            } catch (e: Exception) {
                Log.w(TAG, "startForeground(type=$type) refused", e)
            }
        }
        // The VPN stays alive regardless (Android binds to active VPN services);
        // still show the user an accurate status notification.
        Notifications.postStatusFallback(this, n)
    }

    /** Fatal problem: tell the user and stop rather than pretend protection is active. */
    private fun fail(reason: String) {
        if (failed) return
        failed = true
        graph.settings.update { it.copy(firewallEnabled = false, lastStopReason = reason) }
        graph.controller.publish(FirewallStatus(FirewallPhase.ERROR, transport = graph.controller.transport.value, message = reason))
        graph.activity.logBlocking(EventType.ERROR, reason)
        if (graph.settings.current.notifyStops) Notifications.notifyStopped(this, reason)
        teardown()
        Alarms.cancelAll(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopFirewall() {
        stopping = true
        graph.settings.update { it.copy(firewallEnabled = false, lastStopReason = null) }
        runBlocking(Dispatchers.IO) { runCatching { flushStats() } }
        teardown()
        graph.activity.logBlocking(EventType.STOPPED, "Firewall turned off")
        graph.controller.publish(FirewallStatus(FirewallPhase.OFF, transport = graph.controller.transport.value))
        Alarms.cancelAll(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        Notifications.cancelStatus(this)
        stopSelf()
    }

    private fun teardown() {
        observers?.cancel()
        observers = null
        synchronized(tunnelLock) {
            tunnel?.reader?.close()
            tunnel = null
        }
        lastActiveSchedules = null
    }

    override fun onRevoke() {
        // Another VPN app was activated, or the user disconnected NETLOCK in system settings.
        fail("NETLOCK was disconnected because another VPN was turned on or VPN access was revoked in system settings. Blocked apps can use the internet until you turn the firewall on again.")
    }

    override fun onDestroy() {
        if (!stopping && !failed && graph.settings.current.firewallEnabled) {
            val reason = "The firewall service was stopped by Android. Blocked apps may have internet access until NETLOCK restarts."
            graph.settings.update { it.copy(lastStopReason = reason) }
            graph.controller.publish(FirewallStatus(FirewallPhase.ERROR, transport = graph.controller.transport.value, message = reason))
            graph.activity.logBlocking(EventType.ERROR, reason)
            if (graph.settings.current.notifyStops) Notifications.notifyStopped(this, reason)
        }
        teardown()
        runCatching { unregisterReceiver(systemEvents) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.netlock.firewall.action.START"
        const val ACTION_STOP = "com.netlock.firewall.action.STOP"
        private const val TAG = "NetlockVpn"
        // Private, non-routable addresses used only inside the on-device tunnel.
        private const val TUN_V4 = "10.111.222.1"
        private const val TUN_V6 = "fd00:6e6c:6f63:6b::1"
        private const val DNS_V4 = "10.111.222.53"
        private const val DNS_V6 = "fd00:6e6c:6f63:6b::53"
        private const val MTU = 1500
        private const val STATS_FLUSH_MS = 30_000L
    }
}

fun NetworkTransport.label(): String = when (this) {
    NetworkTransport.WIFI -> "Wi-Fi"
    NetworkTransport.CELLULAR -> "mobile data"
    NetworkTransport.OTHER -> "other network"
    NetworkTransport.NONE -> "no network"
}
