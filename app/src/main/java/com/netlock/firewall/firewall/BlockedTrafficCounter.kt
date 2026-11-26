package com.netlock.firewall.firewall

import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.SystemClock
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * Counts blocked connection attempts per app. Only counters are kept: no addresses, hostnames
 * or contents. Attribution uses ConnectivityManager.getConnectionOwnerUid (Android 10+, only
 * available to the active VPN app); on older Android versions counts are unattributed.
 */
class BlockedTrafficCounter(
    private val cm: ConnectivityManager,
    private val pm: PackageManager,
    private val appliedPackages: () -> Set<String>,
) {
    private val lock = Any()
    private var counts = HashMap<String, LongArray>()
    private val uidCache = HashMap<Int, CachedUid>(64)
    private val uidToPackage = HashMap<Int, String>(32)

    private class CachedUid(val uid: Int, val at: Long)

    fun record(p: PacketInfo) {
        val slot = when {
            p.isTcpConnectAttempt -> 0
            p.isDnsQuery -> 2
            p.isUdp -> 1
            p.isTcp -> return // mid-stream TCP segments are not new attempts
            // ICMP / ICMPv6 etc. are mostly kernel housekeeping on the tunnel interface
            // (router/neighbour solicitations), not app activity: never count them.
            else -> return
        }
        val pkg = owner(p)
        synchronized(lock) { counts.getOrPut(pkg) { LongArray(4) }[slot]++ }
    }

    /** Returns and resets the counters collected since the previous call. */
    fun drain(): Map<String, LongArray> = synchronized(lock) {
        val out = counts
        counts = HashMap()
        out
    }

    private fun owner(p: PacketInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || (!p.isTcp && !p.isUdp)) return UNATTRIBUTED
        val key = (p.protocol shl 17) or p.srcPort
        val now = SystemClock.elapsedRealtime()
        val cached = uidCache[key]
        val uid = if (cached != null && now - cached.at < CACHE_MS) cached.uid else {
            val resolved = try {
                cm.getConnectionOwnerUid(
                    p.protocol,
                    InetSocketAddress(InetAddress.getByAddress(p.src), p.srcPort),
                    InetSocketAddress(InetAddress.getByAddress(p.dst), p.dstPort),
                )
            } catch (e: Exception) {
                -1
            }
            if (uidCache.size > 512) uidCache.clear()
            uidCache[key] = CachedUid(resolved, now)
            resolved
        }
        if (uid < 0) return UNATTRIBUTED
        if (appsChanged) {
            appsChanged = false
            uidToPackage.clear()
        }
        uidToPackage[uid]?.let { return it }
        val pkgs = pm.getPackagesForUid(uid).orEmpty()
        val applied = appliedPackages()
        val pkg = pkgs.firstOrNull { it in applied } ?: pkgs.firstOrNull() ?: UNATTRIBUTED
        uidToPackage[uid] = pkg
        return pkg
    }

    @Volatile
    private var appsChanged = false

    /** Called when apps are installed/removed; the reader thread clears its cache lazily. */
    fun invalidateApps() {
        appsChanged = true
    }

    companion object {
        /** Stored package name for attempts whose app could not be identified. */
        const val UNATTRIBUTED = ""
        private const val CACHE_MS = 60_000L
    }
}
