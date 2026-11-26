package com.netlock.firewall.apps

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Process
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

data class InstalledApp(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystem: Boolean,
    /** Other packages share this app's Linux UID; Android VPN rules apply to the whole UID. */
    val sharedWith: List<String>,
    /** Blocking this app can break core phone features (push messages, downloads, connectivity checks…). */
    val isCritical: Boolean,
    val installedAt: Long,
)

data class AppUsage(val lastUsed: Long, val foregroundMillis: Long)

/**
 * Discovers every installed app that can use the network (declares the INTERNET permission).
 * Requires QUERY_ALL_PACKAGES on Android 11+ – a firewall must see all apps to be trustworthy.
 */
class AppCatalog(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)
    val apps: StateFlow<List<InstalledApp>?> = _apps.asStateFlow()

    private val icons = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    suspend fun refresh(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val own = context.packageName
        val packages: List<PackageInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        }
        val withInternet = packages.filter { info ->
            val ai = info.applicationInfo ?: return@filter false
            info.packageName != own && ai.uid >= Process.FIRST_APPLICATION_UID &&
                info.requestedPermissions?.contains(Manifest.permission.INTERNET) == true
        }
        val byUid = withInternet.groupBy { it.applicationInfo!!.uid }
        val list = withInternet.map { info ->
            val ai = info.applicationInfo!!
            InstalledApp(
                packageName = info.packageName,
                label = ai.loadLabel(pm).toString().ifBlank { info.packageName },
                uid = ai.uid,
                isSystem = ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                sharedWith = byUid[ai.uid].orEmpty().map { it.packageName }.filter { it != info.packageName },
                isCritical = isCritical(info.packageName),
                installedAt = info.firstInstallTime,
            )
        }.sortedBy { it.label.lowercase() }
        _apps.value = list
        list
    }

    /** Loads a small, cached icon bitmap. Call off the main thread. */
    fun icon(packageName: String, sizePx: Int): Bitmap? {
        val key = "$packageName@$sizePx"
        icons.get(key)?.let { return it }
        return try {
            pm.getApplicationIcon(packageName).toBitmap(sizePx, sizePx).also { icons.put(key, it) }
        } catch (e: Exception) {
            null
        }
    }

    fun hasUsageAccess(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Usage over the last 7 days, or empty if the user has not granted Usage Access. */
    suspend fun usage(): Map<String, AppUsage> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext emptyMap()
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return@withContext emptyMap()
        val end = System.currentTimeMillis()
        val start = end - TimeUnit.DAYS.toMillis(7)
        runCatching {
            usm.queryAndAggregateUsageStats(start, end).mapValues { (_, s) -> AppUsage(s.lastTimeUsed, s.totalTimeInForeground) }
        }.getOrDefault(emptyMap())
    }

    companion object {
        private val CRITICAL = setOf(
            "com.google.android.gms", // Play services: push notifications for all apps, location, sign-in
            "com.google.android.gsf",
            "com.android.vending",
            "com.android.providers.downloads",
            "com.android.providers.media",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.systemui",
            "com.android.shell",
            "com.android.bluetooth",
            "com.android.captiveportallogin",
            "com.google.android.captiveportallogin",
            "com.android.networkstack",
            "com.google.android.networkstack",
            "com.android.networkstack.tethering",
            "com.google.android.networkstack.tethering",
            "com.android.cellbroadcastreceiver",
            "com.google.android.cellbroadcastreceiver",
            "com.android.ims",
            "com.google.android.ims",
            "com.android.mms.service",
            "com.android.carrierconfig",
        )

        fun isCritical(pkg: String) = pkg in CRITICAL || pkg.startsWith("com.android.networkstack") ||
            pkg.startsWith("com.google.android.networkstack")
    }
}
