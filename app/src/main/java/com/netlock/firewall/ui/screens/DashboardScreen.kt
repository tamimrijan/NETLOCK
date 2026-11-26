package com.netlock.firewall.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netlock.firewall.firewall.FirewallPhase
import com.netlock.firewall.firewall.FirewallStatus
import com.netlock.firewall.firewall.NetworkTransport
import com.netlock.firewall.ui.AppItem
import com.netlock.firewall.ui.MainViewModel
import com.netlock.firewall.ui.Navigator
import com.netlock.firewall.ui.ScreenPadding
import com.netlock.firewall.ui.Tab
import com.netlock.firewall.ui.components.AppIcon
import com.netlock.firewall.ui.components.MorphShape
import com.netlock.firewall.ui.components.NoticeCard
import com.netlock.firewall.ui.components.Pill
import com.netlock.firewall.ui.components.SectionTitle
import com.netlock.firewall.ui.components.FloatingNavSpace
import com.netlock.firewall.ui.components.StatTile
import com.netlock.firewall.ui.components.appStateColor
import com.netlock.firewall.ui.components.describeApp
import com.netlock.firewall.ui.theme.NetlockColors
import java.time.LocalDate

@Composable
fun DashboardScreen(vm: MainViewModel, nav: Navigator) {
    val status by vm.status.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val transport by vm.transport.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val activity by vm.activity.collectAsStateWithLifecycle()
    val hasUsage by vm.hasUsageAccess.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val list = apps.orEmpty()
    val today = LocalDate.now().toString()
    val attemptsToday = activity.counts.filter { it.day == today }.sumOf { it.total }
    val enforced = list.filter { it.enforced }
    val recentlyBlocked = remember(list) {
        list.filter { it.hasPermanentBlock || it.temp != null }
            .sortedByDescending { maxOf(it.rule?.updatedAt ?: 0L, it.temp?.createdAt ?: 0L) }
            .take(4)
    }
    val frequent = remember(list) {
        list.filter { (it.usage?.foregroundMillis ?: 0L) > 0 }.sortedByDescending { it.usage!!.foregroundMillis }.take(5)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 16.dp, bottom = FloatingNavSpace),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "NETLOCK",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 3.sp),
                    modifier = Modifier.weight(1f),
                )
                NetworkPill(transport)
            }
        }

        val stopReason = settings.lastStopReason
        if (!status.isRunning && (status.phase == FirewallPhase.ERROR || stopReason != null)) {
            item {
                NoticeCard(
                    icon = Icons.Rounded.Error,
                    title = "Firewall stopped unexpectedly",
                    body = status.message ?: stopReason ?: "Blocked apps are not protected.",
                    container = NetlockColors.status.blockedContainer,
                    content = NetlockColors.status.onBlockedContainer,
                    actionLabel = "Turn on",
                    onAction = { nav.toggleFirewall(true) },
                    dismissLabel = "Dismiss",
                    onDismiss = { vm.updateSettings { it.copy(lastStopReason = null) } },
                )
            }
        }

        item { FirewallHero(status, onToggle = nav.toggleFirewall) }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    value = if (status.isActive) enforced.size.toString() else "0",
                    label = "Blocked now",
                    icon = Icons.Rounded.Block,
                    tint = NetlockColors.status.blocked,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = list.size.toString(),
                    label = "Protected apps",
                    icon = Icons.Rounded.Apps,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    value = formatCount(attemptsToday),
                    label = "Stopped today",
                    icon = Icons.Rounded.QueryStats,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (enforced.isNotEmpty()) {
            item {
                SectionTitle("Currently blocked") {
                    TextButton(onClick = { nav.switchTab(Tab.APPS) }) { Text("Manage") }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(enforced, key = { it.packageName }) { item ->
                        Column(
                            Modifier.width(72.dp).clip(MaterialTheme.shapes.medium).clickable { nav.switchTab(Tab.APPS) }.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box {
                                AppIcon(item.packageName, 48.dp, item.app.label)
                                Box(
                                    Modifier.align(Alignment.BottomEnd).size(18.dp).clip(MaterialShapes.Cookie4Sided.toShape())
                                        .background(NetlockColors.status.blocked),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Lock, null, Modifier.size(11.dp), tint = NetlockColors.status.onBlocked) }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(item.app.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item { SectionTitle("Recently blocked by you") }
        if (recentlyBlocked.isEmpty()) {
            item {
                Text(
                    "No apps blocked by hand yet. Switch off internet access for any app in Apps, or set a timer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            item { AppCard(recentlyBlocked, vm, status, transport) }
        }

        item { SectionTitle("Frequently used") }
        if (!hasUsage) {
            item {
                NoticeCard(
                    icon = Icons.Rounded.Insights,
                    title = "See your most-used apps here",
                    body = "Optional: allow Usage Access so NETLOCK can list and sort apps by use. This information never leaves your phone.",
                    actionLabel = "Allow",
                    onAction = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    },
                )
            }
        } else if (frequent.isEmpty()) {
            item { Text("No usage recorded in the last 7 days.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item { AppCard(frequent, vm, status, transport) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun AppCard(items: List<AppItem>, vm: MainViewModel, status: FirewallStatus, transport: NetworkTransport) {
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        items.forEachIndexed { i, item ->
            val d = describeApp(item, status, transport)
            ListItem(
                modifier = Modifier.clip(com.netlock.firewall.ui.components.segmentShape(i, items.size)),
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                leadingContent = { AppIcon(item.packageName, 40.dp, item.app.label) },
                headlineContent = { Text(item.app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(d.text, color = appStateColor(d.state), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingContent = {
                    Switch(
                        checked = !item.hasPermanentBlock && item.temp == null,
                        onCheckedChange = { allow -> vm.setBlocked(listOf(item.packageName), blocked = !allow) },
                    )
                },
            )
        }
    }
}

@Composable
private fun NetworkPill(transport: NetworkTransport) {
    val (icon, label) = when (transport) {
        NetworkTransport.WIFI -> Icons.Rounded.Wifi to "Wi-Fi"
        NetworkTransport.CELLULAR -> Icons.Rounded.NetworkCell to "Mobile data"
        NetworkTransport.OTHER -> Icons.Rounded.SettingsEthernet to "Other network"
        NetworkTransport.NONE -> Icons.Rounded.SignalWifiOff to "Offline"
    }
    Pill(label, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface, icon = icon)
}

@Composable
private fun FirewallHero(status: FirewallStatus, onToggle: (Boolean) -> Unit) {
    val active = status.isActive
    val starting = status.phase == FirewallPhase.STARTING
    val on = status.isRunning
    val c = NetlockColors.status
    val progress by animateFloatAsState(if (active) 1f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "morph")
    val container by animateColorAsState(
        when {
            active -> c.protected
            status.phase == FirewallPhase.ERROR -> c.blockedContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        MaterialTheme.motionScheme.defaultEffectsSpec(), label = "heroColor",
    )
    val iconTint by animateColorAsState(
        when {
            active -> c.onProtected
            status.phase == FirewallPhase.ERROR -> c.onBlockedContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "heroIcon",
    )
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val (title, subtitle) = when (status.phase) {
        FirewallPhase.ACTIVE -> "PROTECTION ACTIVE" to when (val n = status.appliedPackages.size) {
            0 -> "Firewall is running with no apps blocked"
            1 -> "1 app blocked on ${status.transport.labelLower()}"
            else -> "$n apps blocked on ${status.transport.labelLower()}"
        }
        FirewallPhase.STARTING -> "STARTING…" to "Applying your rules"
        FirewallPhase.ERROR -> "FIREWALL STOPPED" to "Blocked apps are not protected"
        FirewallPhase.OFF -> "FIREWALL DISABLED" to "All apps can use the internet"
    }

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(168.dp)
                    .graphicsLayer { rotationZ = progress * 40f }
                    .clip(MorphShape(morph, progress))
                    .background(container)
                    .toggleable(value = on, enabled = !starting, role = Role.Switch, onValueChange = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.graphicsLayer { rotationZ = -progress * 40f }, contentAlignment = Alignment.Center) {
                    if (starting) {
                        LoadingIndicator(Modifier.size(72.dp))
                    } else {
                        Icon(
                            when {
                                active -> Icons.Rounded.GppGood
                                status.phase == FirewallPhase.ERROR -> Icons.Rounded.GppMaybe
                                else -> Icons.Rounded.LockOpen
                            },
                            contentDescription = if (on) "Turn firewall off" else "Turn firewall on",
                            tint = iconTint,
                            modifier = Modifier.size(64.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp),
                color = if (active) c.protected else if (status.phase == FirewallPhase.ERROR) c.blocked else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                if (on) "Tap the shield to turn off" else "Tap the shield to turn on",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

private fun NetworkTransport.labelLower() = when (this) {
    NetworkTransport.WIFI -> "Wi-Fi"
    NetworkTransport.CELLULAR -> "mobile data"
    NetworkTransport.OTHER -> "this network"
    NetworkTransport.NONE -> "every network"
}

private fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale.getDefault(), "%.1fM", n / 1_000_000.0)
    n >= 10_000 -> String.format(java.util.Locale.getDefault(), "%.0fk", n / 1_000.0)
    n >= 1_000 -> String.format(java.util.Locale.getDefault(), "%.1fk", n / 1_000.0)
    else -> n.toString()
}
