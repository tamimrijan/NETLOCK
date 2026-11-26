package com.netlock.firewall.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netlock.firewall.apps.AppUsage
import com.netlock.firewall.apps.InstalledApp
import com.netlock.firewall.data.AppRule
import com.netlock.firewall.data.Schedule
import com.netlock.firewall.data.Settings
import com.netlock.firewall.data.TempBlock
import com.netlock.firewall.firewall.BlockReason
import com.netlock.firewall.firewall.RuleEngine
import com.netlock.firewall.firewall.label
import com.netlock.firewall.graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.DateFormat
import java.util.Date

/** One row in the app list: the installed app plus every rule that touches it. */
data class AppItem(
    val app: InstalledApp,
    val rule: AppRule?,
    val temp: TempBlock?,
    val schedules: List<Schedule>,
    /** Reasons the app must be blocked right now on the current network. */
    val reasons: List<BlockReason>,
    /** True only when the live tunnel actually captures this app's traffic. */
    val enforced: Boolean,
    val usage: AppUsage?,
) {
    val packageName get() = app.packageName
    val shouldBlockNow get() = reasons.isNotEmpty()
    val hasPermanentBlock get() = rule?.blocksAnything == true
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = application.graph
    val settings: StateFlow<Settings> = graph.settings.settings
    val status = graph.controller.status
    val transport = graph.controller.transport
    val snapshot = graph.rules.snapshot
    val activity = graph.activity.summary
    val controller = graph.controller
    val catalog = graph.catalog

    private val _hasUsageAccess = MutableStateFlow(false)
    val hasUsageAccess: StateFlow<Boolean> = _hasUsageAccess
    private val usage = MutableStateFlow<Map<String, AppUsage>>(emptyMap())

    /** Re-evaluates time-based rules (countdowns, schedules) while the UI is visible. */
    val now: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(15_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    private val messages = Channel<String>(Channel.BUFFERED)
    val messageFlow: Flow<String> = messages.receiveAsFlow()

    val apps: StateFlow<List<AppItem>?> = combine(
        combine(catalog.apps, snapshot, status, transport, now) { a, b, c, d, e -> Inputs(a, b, c, d, e) },
        usage,
    ) { inp, use ->
        val list = inp.apps ?: return@combine null
        val reasons = RuleEngine.evaluate(inp.snapshot, inp.now, inp.transport)
        val schedulesByPkg = HashMap<String, MutableList<Schedule>>()
        for (s in inp.snapshot.schedules) for (p in s.packages) schedulesByPkg.getOrPut(p) { ArrayList() } += s
        list.map { app ->
            AppItem(
                app = app,
                rule = inp.snapshot.rules[app.packageName],
                temp = inp.snapshot.tempBlocks[app.packageName]?.takeIf { it.until > inp.now },
                schedules = schedulesByPkg[app.packageName].orEmpty(),
                reasons = reasons[app.packageName].orEmpty(),
                enforced = inp.status.isActive && app.packageName in inp.status.appliedPackages,
                usage = use[app.packageName],
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private data class Inputs(
        val apps: List<InstalledApp>?,
        val snapshot: com.netlock.firewall.data.RuleSnapshot,
        val status: com.netlock.firewall.firewall.FirewallStatus,
        val transport: com.netlock.firewall.firewall.NetworkTransport,
        val now: Long,
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            graph.rules.ensureLoaded()
            graph.rules.pruneExpired()
            graph.activity.refresh()
        }
        refreshApps()
    }

    fun refreshApps() {
        viewModelScope.launch {
            catalog.refresh()
            refreshUsage()
        }
    }

    fun refreshUsage() {
        viewModelScope.launch {
            _hasUsageAccess.value = catalog.hasUsageAccess()
            usage.value = catalog.usage()
        }
    }

    fun refreshActivity() {
        viewModelScope.launch { graph.activity.refresh() }
    }

    fun message(text: String) {
        messages.trySend(text)
    }

    fun labelOf(pkg: String): String =
        catalog.apps.value?.firstOrNull { it.packageName == pkg }?.label ?: pkg

    // ------------------------------------------------------------------ rules

    fun setBlocked(packages: Collection<String>, blocked: Boolean) = setRule(packages, blocked, blocked)

    fun setRule(packages: Collection<String>, blockWifi: Boolean, blockMobile: Boolean) {
        if (packages.isEmpty()) return
        viewModelScope.launch {
            graph.rules.setBlocked(packages, blockWifi, blockMobile)
            confirm(packages, wantBlocked = blockWifi || blockMobile)
        }
    }

    fun blockUntil(packages: Collection<String>, until: Long) {
        if (packages.isEmpty()) return
        viewModelScope.launch {
            graph.rules.blockTemporarily(packages, until)
            confirm(packages, wantBlocked = true, untilText = " until ${formatTime(until)}")
        }
    }

    fun cancelTemporary(packages: Collection<String>) {
        viewModelScope.launch {
            graph.rules.cancelTemporary(packages)
            confirm(packages, wantBlocked = false)
        }
    }

    /**
     * Reports the *enforced* outcome. When the firewall runs, waits until the live tunnel reflects
     * the change before saying an app is blocked; otherwise states that the rule is only saved.
     */
    private suspend fun confirm(packages: Collection<String>, wantBlocked: Boolean, untilText: String = "") {
        val names = describe(packages)
        val st = status.value
        if (!st.isRunning) {
            messages.send(
                if (wantBlocked) "Saved. $names will be blocked once the firewall is on."
                else "Saved. $names can use the internet."
            )
            return
        }
        val expected = RuleEngine.evaluate(snapshot.value, System.currentTimeMillis(), transport.value).keys
            .intersect(packages.toSet())
        val installed = catalog.apps.value?.map { it.packageName }?.toSet()
        val expectedInstalled = if (installed == null) expected else expected.intersect(installed)
        val applied = withTimeoutOrNull(5_000) {
            status.first { it.isActive && it.appliedPackages.intersect(packages.toSet()) == expectedInstalled }
        }
        val text = when {
            applied == null -> "Rule saved, but the firewall has not applied it yet. Check the dashboard."
            wantBlocked && expectedInstalled.size == packages.size -> "$names blocked$untilText"
            wantBlocked && expectedInstalled.isEmpty() ->
                "Saved. $names stays online on ${transport.value.label()} (blocked on the other network only)."
            wantBlocked -> "Rules applied to $names."
            expectedInstalled.isEmpty() -> "$names can use the internet again"
            else -> "$names is still blocked by a schedule or timer."
        }
        messages.send(text)
    }

    private fun describe(packages: Collection<String>): String =
        if (packages.size == 1) labelOf(packages.first()) else "${packages.size} apps"

    // ------------------------------------------------------------------ schedules

    fun saveSchedule(schedule: Schedule) {
        viewModelScope.launch {
            graph.rules.saveSchedule(schedule)
            messages.send("Schedule “${schedule.name}” saved")
        }
    }

    fun setScheduleEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { graph.rules.setScheduleEnabled(id, enabled) }
    }

    fun deleteSchedule(schedule: Schedule) {
        viewModelScope.launch {
            graph.rules.deleteSchedule(schedule.id)
            messages.send("Schedule “${schedule.name}” deleted")
        }
    }

    // ------------------------------------------------------------------ settings & activity

    fun updateSettings(transform: (Settings) -> Settings) = graph.settings.update(transform)

    fun clearActivity() {
        viewModelScope.launch {
            graph.activity.clear()
            messages.send("Activity data cleared")
        }
    }

    companion object {
        fun formatTime(millis: Long): String {
            val sameDay = (millis - System.currentTimeMillis()) < 20 * 60 * 60 * 1000L
            val f = if (sameDay) DateFormat.getTimeInstance(DateFormat.SHORT) else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            return f.format(Date(millis))
        }
    }
}
