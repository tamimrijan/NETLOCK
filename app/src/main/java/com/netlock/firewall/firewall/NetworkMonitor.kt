package com.netlock.firewall.firewall

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Tracks which *physical* network (Wi-Fi, mobile data, other) carries the device's traffic,
 * ignoring VPNs – including NETLOCK's own tunnel. Used for per-network rules and the dashboard.
 */
class NetworkMonitor(context: Context, private val onChange: (NetworkTransport) -> Unit) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val networks = LinkedHashMap<Network, NetworkCapabilities>()
    private var best: Network? = null
    private var last: NetworkTransport? = null
    private var registered = false

    private val request = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            networks[network] = caps
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) best = network
            emit()
        }

        override fun onLost(network: Network) {
            networks.remove(network)
            if (best == network) best = null
            emit()
        }
    }

    fun start() {
        if (registered || cm == null) return
        registered = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // The system reports exactly one network: the best physical one, i.e. the real default.
            cm.registerBestMatchingNetworkCallback(request, callback, handler)
        } else {
            cm.registerNetworkCallback(request, callback, handler)
        }
        handler.post { emit() }
    }

    fun stop() {
        if (!registered || cm == null) return
        registered = false
        runCatching { cm.unregisterNetworkCallback(callback) }
        networks.clear()
        best = null
    }

    fun current(): NetworkTransport = last ?: NetworkTransport.NONE

    private fun emit() {
        val t = compute()
        if (t != last) {
            last = t
            onChange(t)
        }
    }

    private fun compute(): NetworkTransport {
        val caps: NetworkCapabilities? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            best?.let { networks[it] }
        } else {
            // Android prefers validated Wi-Fi/Ethernet over mobile data for the default network.
            networks.values.firstOrNull { it.isUnmetered() && it.validated() }
                ?: networks.values.firstOrNull { it.validated() }
                ?: networks.values.firstOrNull()
        }
        return when {
            caps == null -> NetworkTransport.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            else -> NetworkTransport.OTHER
        }
    }

    private fun NetworkCapabilities.validated() = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    private fun NetworkCapabilities.isUnmetered() =
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}
