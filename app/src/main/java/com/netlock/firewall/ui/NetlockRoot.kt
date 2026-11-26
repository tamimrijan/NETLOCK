package com.netlock.firewall.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.statusBarsPadding
import com.netlock.firewall.ui.components.FloatingNav
import com.netlock.firewall.ui.components.NavItem
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.netlock.firewall.data.Schedule
import com.netlock.firewall.ui.screens.ActivityScreen
import com.netlock.firewall.ui.screens.AppsScreen
import com.netlock.firewall.ui.screens.DashboardScreen
import com.netlock.firewall.ui.screens.InfoScreen
import com.netlock.firewall.ui.screens.InfoTopic
import com.netlock.firewall.ui.screens.ScheduleEditorScreen
import com.netlock.firewall.ui.screens.SchedulesScreen
import com.netlock.firewall.ui.screens.SettingsScreen

enum class Tab(val label: String, val selected: ImageVector, val unselected: ImageVector) {
    DASHBOARD("Dashboard", Icons.Rounded.Shield, Icons.Outlined.Shield),
    APPS("Apps", Icons.Rounded.Apps, Icons.Outlined.Apps),
    SCHEDULES("Schedules", Icons.Rounded.Schedule, Icons.Outlined.Schedule),
    ACTIVITY("Activity", Icons.Rounded.Insights, Icons.Outlined.Insights),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

/** Full-screen destinations opened on top of the tabs. */
sealed interface Overlay {
    data class EditSchedule(val schedule: Schedule?) : Overlay
    data class Info(val topic: InfoTopic) : Overlay
}

/** Lets screens open overlays and switch tabs without knowing about navigation internals. */
class Navigator(
    val open: (Overlay) -> Unit,
    val switchTab: (Tab) -> Unit,
    val toggleFirewall: (Boolean) -> Unit,
)

@Composable
fun NetlockRoot(
    vm: MainViewModel,
    pendingDialog: PendingDialog?,
    onDismissDialog: () -> Unit,
    onIntroAccepted: () -> Unit,
    onOtherVpnAccepted: () -> Unit,
    onToggleFirewall: (Boolean) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.DASHBOARD) }
    val overlays = remember { mutableStateListOf<Overlay>() }
    val overlay = overlays.lastOrNull()
    val closeOverlay: () -> Unit = { overlays.removeLastOrNull() }
    val snackbar = remember { SnackbarHostState() }
    val nav = remember(onToggleFirewall) {
        Navigator(open = { overlays.add(it) }, switchTab = { tab = it }, toggleFirewall = onToggleFirewall)
    }

    LaunchedEffect(Unit) {
        vm.messageFlow.collect { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(it) }
    }

    BackHandler(enabled = overlay != null || tab != Tab.DASHBOARD) {
        if (overlay != null) closeOverlay() else tab = Tab.DASHBOARD
    }

    AnimatedContent(
        targetState = overlay,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut()
            } else {
                fadeIn() togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
            }
        },
        label = "overlay",
    ) { current ->
        when (current) {
            is Overlay.EditSchedule -> ScheduleEditorScreen(vm, current.schedule, onClose = closeOverlay)
            is Overlay.Info -> InfoScreen(current.topic, onClose = closeOverlay)
            null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                // Phone-width column on tablets, Chromebooks and desktop windows instead of stretching.
                Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
                    AnimatedContent(
                        modifier = Modifier.widthIn(max = MaxContentWidth).fillMaxSize(),
                        targetState = tab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tab",
                    ) { t ->
                        when (t) {
                            Tab.DASHBOARD -> DashboardScreen(vm, nav)
                            Tab.APPS -> AppsScreen(vm)
                            Tab.SCHEDULES -> SchedulesScreen(vm, nav)
                            Tab.ACTIVITY -> ActivityScreen(vm)
                            Tab.SETTINGS -> SettingsScreen(vm, nav)
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter)) {
                    SnackbarHost(snackbar, Modifier.padding(horizontal = 8.dp))
                    FloatingNav(
                        items = Tab.entries.map { NavItem(it.name, it.label, it.unselected, it.selected) },
                        selected = tab.name,
                        onSelect = { key -> tab = Tab.valueOf(key) },
                    )
                }
            }
        }
    }

    when (pendingDialog) {
        PendingDialog.INTRO -> AlertDialog(
            onDismissRequest = onDismissDialog,
            icon = { Icon(Icons.Rounded.VpnKey, null) },
            title = { Text("How NETLOCK blocks apps") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Android does not let regular apps switch off another app's Wi-Fi or mobile data directly. " +
                            "NETLOCK therefore creates a local VPN on this phone.\n\n" +
                            "• Only the apps you block are sent into it, and their traffic is dropped.\n" +
                            "• Every other app uses the internet normally and never touches NETLOCK.\n" +
                            "• Nothing is sent to any server. NETLOCK does not even have internet permission.\n\n" +
                            "Next, Android will ask you to allow the VPN connection. A key icon appears in the status bar while the firewall runs.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = { TextButton(onClick = onIntroAccepted) { Text("Continue") } },
            dismissButton = { TextButton(onClick = onDismissDialog) { Text("Not now") } },
        )
        PendingDialog.OTHER_VPN -> AlertDialog(
            onDismissRequest = onDismissDialog,
            icon = { Icon(Icons.Rounded.VpnKey, null) },
            title = { Text("Another VPN is active") },
            text = {
                Text(
                    "Android allows only one VPN at a time. Turning on NETLOCK will disconnect the VPN that is running now, " +
                        "and that VPN may in turn disconnect NETLOCK later.\n\nDo you want to continue?",
                )
            },
            confirmButton = { TextButton(onClick = onOtherVpnAccepted) { Text("Turn on NETLOCK") } },
            dismissButton = { TextButton(onClick = onDismissDialog) { Text("Keep current VPN") } },
        )
        PendingDialog.CONSENT_DENIED -> AlertDialog(
            onDismissRequest = onDismissDialog,
            icon = { Icon(Icons.Rounded.VpnKey, null) },
            title = { Text("Firewall can't run") },
            text = {
                Text(
                    "NETLOCK needs your permission to create its local VPN. That is the only way Android allows an app to block " +
                        "other apps' internet access. Without it the firewall stays off and no app is blocked.\n\n" +
                        "If another app is set as \"Always-on VPN\" in system settings, turn that off first.",
                )
            },
            confirmButton = { TextButton(onClick = { onDismissDialog(); onToggleFirewall(true) }) { Text("Try again") } },
            dismissButton = { TextButton(onClick = onDismissDialog) { Text("Close") } },
        )
        null -> Unit
    }
}

internal val ScreenPadding = 20.dp
internal val MaxContentWidth = 720.dp
