package com.netlock.firewall.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AppSort { NAME, RECENT_USE, RECENTLY_CHANGED }

data class Settings(
    /** The user's intent: should the firewall be running? (Not proof that it is running.) */
    val firewallEnabled: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val startOnBoot: Boolean = true,
    /** Answer blocked TCP/DNS attempts with an immediate refusal instead of silently dropping them. */
    val rejectFast: Boolean = true,
    val perNetworkControls: Boolean = false,
    val recordStats: Boolean = true,
    val notifyStops: Boolean = true,
    val notifySchedules: Boolean = true,
    val showSystemApps: Boolean = false,
    val appSort: AppSort = AppSort.NAME,
    val introSeen: Boolean = false,
    /** The user closed the "Only counts are recorded" note on the Activity screen. */
    val activityNoteDismissed: Boolean = false,
    /** Why the firewall last stopped without the user asking (null after a clean start/stop). */
    val lastStopReason: String? = null,
)

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("netlock_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()
    val current: Settings get() = _settings.value

    private fun read() = Settings(
        firewallEnabled = prefs.getBoolean(K_ENABLED, false),
        theme = enumOr(prefs.getString(K_THEME, null), ThemeMode.SYSTEM),
        dynamicColor = prefs.getBoolean(K_DYNAMIC, false),
        startOnBoot = prefs.getBoolean(K_BOOT, true),
        rejectFast = prefs.getBoolean(K_REJECT, true),
        perNetworkControls = prefs.getBoolean(K_PER_NETWORK, false),
        recordStats = prefs.getBoolean(K_STATS, true),
        notifyStops = prefs.getBoolean(K_NOTIFY_STOPS, true),
        notifySchedules = prefs.getBoolean(K_NOTIFY_SCHEDULES, true),
        showSystemApps = prefs.getBoolean(K_SYSTEM_APPS, false),
        appSort = enumOr(prefs.getString(K_SORT, null), AppSort.NAME),
        introSeen = prefs.getBoolean(K_INTRO, false),
        activityNoteDismissed = prefs.getBoolean(K_ACTIVITY_NOTE, false),
        lastStopReason = prefs.getString(K_STOP_REASON, null),
    )

    /** Atomically updates settings and persists them synchronously (commit) so no intent is lost on a crash. */
    @Synchronized
    fun update(transform: (Settings) -> Settings) {
        val old = _settings.value
        val new = transform(old)
        if (new == old) return
        prefs.edit(commit = true) {
            putBoolean(K_ENABLED, new.firewallEnabled)
            putString(K_THEME, new.theme.name)
            putBoolean(K_DYNAMIC, new.dynamicColor)
            putBoolean(K_BOOT, new.startOnBoot)
            putBoolean(K_REJECT, new.rejectFast)
            putBoolean(K_PER_NETWORK, new.perNetworkControls)
            putBoolean(K_STATS, new.recordStats)
            putBoolean(K_NOTIFY_STOPS, new.notifyStops)
            putBoolean(K_NOTIFY_SCHEDULES, new.notifySchedules)
            putBoolean(K_SYSTEM_APPS, new.showSystemApps)
            putString(K_SORT, new.appSort.name)
            putBoolean(K_INTRO, new.introSeen)
            putBoolean(K_ACTIVITY_NOTE, new.activityNoteDismissed)
            if (new.lastStopReason == null) remove(K_STOP_REASON) else putString(K_STOP_REASON, new.lastStopReason)
        }
        _settings.value = new
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

    private companion object {
        const val K_ENABLED = "firewall_enabled"
        const val K_THEME = "theme"
        const val K_DYNAMIC = "dynamic_color"
        const val K_BOOT = "start_on_boot"
        const val K_REJECT = "reject_fast"
        const val K_PER_NETWORK = "per_network_controls"
        const val K_STATS = "record_stats"
        const val K_NOTIFY_STOPS = "notify_stops"
        const val K_NOTIFY_SCHEDULES = "notify_schedules"
        const val K_SYSTEM_APPS = "show_system_apps"
        const val K_SORT = "app_sort"
        const val K_INTRO = "intro_seen"
        const val K_ACTIVITY_NOTE = "activity_note_dismissed"
        const val K_STOP_REASON = "last_stop_reason"
    }
}
