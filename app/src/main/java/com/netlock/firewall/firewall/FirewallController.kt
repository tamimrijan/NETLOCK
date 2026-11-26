package com.netlock.firewall.firewall

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.netlock.firewall.data.SettingsRepository
import com.netlock.firewall.system.Notifications
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FirewallPhase { OFF, STARTING, ACTIVE, ERROR }

/**
 * The firewall's *actual* state, published only by [NetlockVpnService].
 * [appliedPackages] contains exactly the apps whose traffic the live tunnel captures –
 * the UI never reports an app as blocked unless it is in this set.
 */
data class FirewallStatus(
    val phase: FirewallPhase = FirewallPhase.OFF,
    val appliedPackages: Set<String> = emptySet(),
    /** Rule targets that could not be applied because the app is not installed. */
    val skippedPackages: Set<String> = emptySet(),
    val transport: NetworkTransport = NetworkTransport.NONE,
    val activeSince: Long = 0L,
    val message: String? = null,
) {
    val isActive get() = phase == FirewallPhase.ACTIVE
    val isRunning get() = phase == FirewallPhase.ACTIVE || phase == FirewallPhase.STARTING
}

sealed interface StartResult {
    data object Started : StartResult
    /** The user must approve the VPN connection request first ([intent] is the system dialog). */
    data class NeedsConsent(val intent: Intent) : StartResult
    data class Failed(val reason: String) : StartResult
}

class FirewallController(
    private val appContext: Context,
    private val settings: SettingsRepository,
) {
    private val _status = MutableStateFlow(FirewallStatus())
    val status: StateFlow<FirewallStatus> = _status.asStateFlow()

    private val _applyRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val applyRequests: SharedFlow<Unit> = _applyRequests.asSharedFlow()

    /** Current physical network, maintained by the app even while the firewall is off. */
    private val _transport = MutableStateFlow(NetworkTransport.NONE)
    val transport: StateFlow<NetworkTransport> = _transport.asStateFlow()

    internal fun publish(status: FirewallStatus) {
        _status.value = status
    }

    internal fun publishTransport(t: NetworkTransport) {
        _transport.value = t
    }

    /** Ask the running service to recompute and (if needed) re-apply rules. Cheap; coalesced. */
    fun requestApply() {
        _applyRequests.tryEmit(Unit)
    }

    fun hasVpnConsent(): Boolean = VpnService.prepare(appContext) == null

    /**
     * True if a VPN from another app currently carries this device's traffic. Android allows only
     * one VPN at a time, so starting NETLOCK would disconnect it – the UI asks the user first.
     */
    fun otherVpnActive(): Boolean {
        if (_status.value.isRunning) return false
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    /** Starts the firewall from a foreground context (an Activity the user is interacting with). */
    fun start(context: Context): StartResult {
        val consent = VpnService.prepare(context)
        if (consent != null) return StartResult.NeedsConsent(consent)
        return try {
            _status.value = _status.value.copy(phase = FirewallPhase.STARTING, message = null)
            ContextCompat.startForegroundService(context, Intent(context, NetlockVpnService::class.java).setAction(NetlockVpnService.ACTION_START))
            StartResult.Started
        } catch (e: RuntimeException) {
            _status.value = FirewallStatus(FirewallPhase.ERROR, message = "Android refused to start the firewall service: ${e.message}")
            StartResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun stop(context: Context) {
        if (_status.value.isRunning) {
            context.startService(Intent(context, NetlockVpnService::class.java).setAction(NetlockVpnService.ACTION_STOP))
        } else {
            settings.update { it.copy(firewallEnabled = false, lastStopReason = null) }
            _status.value = FirewallStatus(FirewallPhase.OFF, transport = _status.value.transport)
        }
    }

    /**
     * Used by boot/alarm/watchdog receivers: if the user wants the firewall on but it is not
     * running, try to start it; if Android does not allow that from the background, tell the user
     * with a notification instead of pretending protection is active.
     */
    fun ensureRunningFromBackground(context: Context, trigger: String) {
        val s = settings.current
        if (!s.firewallEnabled || _status.value.isRunning) {
            if (_status.value.isRunning) requestApply()
            return
        }
        if (!hasVpnConsent()) {
            val reason = "VPN permission was revoked or another VPN app is set as always-on."
            settings.update { it.copy(firewallEnabled = false, lastStopReason = reason) }
            if (s.notifyStops) Notifications.notifyStopped(context, reason)
            return
        }
        try {
            ContextCompat.startForegroundService(context, Intent(context, NetlockVpnService::class.java).setAction(NetlockVpnService.ACTION_START))
        } catch (e: RuntimeException) {
            val reason = "Android did not allow NETLOCK to restart in the background ($trigger). Open NETLOCK to turn protection back on."
            settings.update { it.copy(lastStopReason = reason) }
            if (s.notifyStops) Notifications.notifyStopped(context, reason)
        }
    }
}
