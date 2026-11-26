package com.netlock.firewall.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationImportant
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netlock.firewall.BuildConfig
import com.netlock.firewall.data.ThemeMode
import com.netlock.firewall.system.Alarms
import com.netlock.firewall.system.Notifications
import com.netlock.firewall.ui.MainViewModel
import com.netlock.firewall.ui.Navigator
import com.netlock.firewall.ui.Overlay
import com.netlock.firewall.ui.ScreenPadding
import com.netlock.firewall.ui.components.FloatingNavSpace
import com.netlock.firewall.ui.components.IconShape
import com.netlock.firewall.ui.components.ListRow
import com.netlock.firewall.ui.components.PageTitle
import com.netlock.firewall.ui.components.SectionLabel
import com.netlock.firewall.ui.components.SegmentedGroup
import com.netlock.firewall.ui.theme.NetlockColors

enum class SettingsTab(val label: String) {
    FIREWALL("Firewall"), APPEARANCE("Theme"), NOTIFICATIONS("Alerts"), PRIVACY("Privacy"), ABOUT("About"),
}

/** Otter-style pill tabs sharing the full width, so every section is always visible. */
@Composable
private fun SettingsTabs(selected: SettingsTab, onSelect: (SettingsTab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SettingsTab.entries.forEach { t ->
            val on = t == selected
            val bg by animateColorAsState(if (on) cs.primary else cs.surfaceContainerHigh, label = "tabBg")
            val fg by animateColorAsState(if (on) cs.onPrimary else cs.onSurfaceVariant, label = "tabFg")
            Text(
                t.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = fg,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(CircleShape).background(bg)
                    .selectable(selected = on, role = Role.Tab) { onSelect(t) }
                    .padding(horizontal = 2.dp, vertical = 11.dp),
            )
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, nav: Navigator) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val hasUsage by vm.hasUsageAccess.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }
    val batteryExempt = remember(resumeTick) { context.isIgnoringBatteryOptimizations() }
    val exactAlarms = remember(resumeTick) { Alarms.canScheduleExact(context) }
    val canNotify = remember(resumeTick) { Notifications.canPost(context) }
    var confirmClear by remember { mutableStateOf(false) }
    val chevron: @Composable () -> Unit = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = cs.onSurfaceVariant) }

    var tab by rememberSaveable { mutableStateOf(SettingsTab.FIREWALL) }

    Column(Modifier.fillMaxSize()) {
        PageTitle("Settings", Modifier.padding(horizontal = ScreenPadding))
        SettingsTabs(tab, onSelect = { tab = it })
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "settingsTab",
            modifier = Modifier.fillMaxSize(),
        ) { current ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = ScreenPadding).padding(top = 8.dp, bottom = FloatingNavSpace),
            ) {
                when (current) {
                    SettingsTab.FIREWALL -> {
                SectionLabel("Firewall")
                SegmentedGroup {
                    row {
                        ListRow(
                            "Firewall", if (status.isActive) "Running" else "Off", Icons.Rounded.Shield,
                            iconContainer = if (status.isActive) cs.primaryContainer else NetlockColors.status.blockedContainer,
                            iconContent = if (status.isActive) cs.onPrimaryContainer else NetlockColors.status.onBlockedContainer,
                        ) { Switch(checked = status.isRunning, onCheckedChange = { nav.toggleFirewall(it) }) }
                    }
                    row {
                        ListRow("Start after restart", "Turn protection back on automatically when the phone restarts", Icons.Rounded.RestartAlt) {
                            Switch(checked = s.startOnBoot, onCheckedChange = { v -> vm.updateSettings { it.copy(startOnBoot = v) } })
                        }
                    }
                    row {
                        ListRow(
                            "Reject blocked connections instantly",
                            "Blocked apps get an immediate answer instead of waiting for a timeout, so they stop retrying and save battery",
                            Icons.Rounded.Block,
                        ) { Switch(checked = s.rejectFast, onCheckedChange = { v -> vm.updateSettings { it.copy(rejectFast = v) } }) }
                    }
                    row {
                        ListRow("Separate Wi-Fi / mobile data rules", "Show controls to block an app on only one network type", Icons.Rounded.NetworkCheck) {
                            Switch(checked = s.perNetworkControls, onCheckedChange = { v -> vm.updateSettings { it.copy(perNetworkControls = v) } })
                        }
                    }
                }

                SectionLabel("Reliability")
                SegmentedGroup {
                    row {
                        ListRow(
                            "Always-on VPN",
                            "The most reliable option. Android itself keeps NETLOCK running. Choose NETLOCK and turn on Always-on, but leave Block connections without VPN off or every other app loses internet.",
                            Icons.Rounded.VpnLock, MaterialShapes.Sunny,
                            iconContainer = cs.secondaryContainer, iconContent = cs.onSecondaryContainer,
                            onClick = { context.open(Intent(Settings.ACTION_VPN_SETTINGS)) },
                        ) { chevron() }
                    }
                    row {
                        ListRow(
                            "Battery optimisation",
                            if (batteryExempt) "Unrestricted, so Android won't stop NETLOCK to save battery"
                            else "Optimised. Some phones may stop the firewall in the background, so set NETLOCK to Unrestricted.",
                            Icons.Rounded.BatteryChargingFull, MaterialShapes.Sunny,
                            iconContainer = cs.secondaryContainer, iconContent = cs.onSecondaryContainer,
                            onClick = { context.open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                        ) { chevron() }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        row {
                            ListRow(
                                "Precise schedule timing",
                                if (exactAlarms) "Allowed, so schedules start and end on time" else "Not allowed, so schedules may start a few minutes late while the phone sleeps",
                                Icons.Rounded.AlarmOn, MaterialShapes.Sunny,
                                iconContainer = cs.secondaryContainer, iconContent = cs.onSecondaryContainer,
                                onClick = { context.open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())) },
                            ) { chevron() }
                        }
                    }
                }

                    }
                    SettingsTab.APPEARANCE -> {
                SegmentedGroup {
                    row {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconShape(Icons.Rounded.DarkMode, MaterialShapes.Cookie9Sided, cs.primaryContainer, cs.onPrimaryContainer, size = 42.dp)
                                Spacer(Modifier.width(16.dp))
                                Text("Theme", style = MaterialTheme.typography.titleMedium)
                            }
                            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                val modes = listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                                modes.forEachIndexed { i, (mode, label) ->
                                    SegmentedButton(
                                        selected = s.theme == mode,
                                        onClick = { vm.updateSettings { it.copy(theme = mode) } },
                                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        row {
                            ListRow("Wallpaper colours", "Use colours from your wallpaper instead of NETLOCK's teal", Icons.Rounded.Palette) {
                                Switch(checked = s.dynamicColor, onCheckedChange = { v -> vm.updateSettings { it.copy(dynamicColor = v) } })
                            }
                        }
                    }
                }

                    }
                    SettingsTab.NOTIFICATIONS -> {
                SegmentedGroup {
                    if (!canNotify) {
                        row {
                            ListRow(
                                "Notifications are blocked", "Allow them so NETLOCK can show the firewall status and warn you if it stops",
                                Icons.Rounded.Notifications,
                                iconContainer = NetlockColors.status.blockedContainer, iconContent = NetlockColors.status.onBlockedContainer,
                                onClick = { context.open(appNotificationSettings(context)) },
                            ) { chevron() }
                        }
                    }
                    row {
                        ListRow("Warn if the firewall stops", "Alert when protection stops unexpectedly", Icons.Rounded.NotificationImportant) {
                            Switch(checked = s.notifyStops, onCheckedChange = { v -> vm.updateSettings { it.copy(notifyStops = v) } })
                        }
                    }
                    row {
                        ListRow("Schedule notices", "Tell me when a schedule starts or ends", Icons.Rounded.Schedule) {
                            Switch(checked = s.notifySchedules, onCheckedChange = { v -> vm.updateSettings { it.copy(notifySchedules = v) } })
                        }
                    }
                }

                    }
                    SettingsTab.PRIVACY -> {
                SegmentedGroup {
                    row {
                        ListRow("Record blocked-attempt counts", "Counts per app only. No websites, addresses or content.", Icons.Rounded.BarChart) {
                            Switch(checked = s.recordStats, onCheckedChange = { v -> vm.updateSettings { it.copy(recordStats = v) } })
                        }
                    }
                    row {
                        ListRow(
                            "Usage access",
                            if (hasUsage) "Allowed. Only used to sort apps by recent use, on this phone."
                            else "Optional. Turns on Recently used sorting and the Frequently used list.",
                            Icons.Rounded.Insights, onClick = { context.open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                        ) { chevron() }
                    }
                    row { ListRow("Clear activity data", "Delete all counts and events", Icons.Rounded.DeleteSweep, onClick = { confirmClear = true }) }
                    row { ListRow("Privacy policy", "How NETLOCK uses the VPN permission", Icons.Rounded.Policy, onClick = { nav.open(Overlay.Info(InfoTopic.PRIVACY)) }) { chevron() } }
                    row {
                        ListRow(
                            "What NETLOCK can and can't block", "Android limitations, explained", Icons.AutoMirrored.Rounded.HelpOutline,
                            onClick = { nav.open(Overlay.Info(InfoTopic.LIMITATIONS)) },
                        ) { chevron() }
                    }
                }

                Text(
                    "NETLOCK ${BuildConfig.VERSION_NAME}. Open source and fully offline.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp),
                )
                    }
                    SettingsTab.ABOUT -> AboutContent(onOpenInfo = { nav.open(Overlay.Info(it)) })
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear activity?") },
            text = { Text("Deletes all blocked-attempt counts and the event log. Your rules and schedules stay. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { vm.clearActivity(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

private fun Context.isIgnoringBatteryOptimizations(): Boolean =
    getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true

private fun appNotificationSettings(context: Context) =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
