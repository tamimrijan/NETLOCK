package com.netlock.firewall.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netlock.firewall.data.EventType
import com.netlock.firewall.firewall.BlockedTrafficCounter
import com.netlock.firewall.ui.MainViewModel
import com.netlock.firewall.ui.ScreenPadding
import com.netlock.firewall.ui.components.FloatingNavSpace
import com.netlock.firewall.ui.components.AppIcon
import com.netlock.firewall.ui.components.EmptyState
import com.netlock.firewall.ui.components.NoticeCard
import com.netlock.firewall.ui.components.SectionTitle
import com.netlock.firewall.ui.theme.NetlockColors
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
fun ActivityScreen(vm: MainViewModel) {
    val summary by vm.activity.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    val locale = LocalConfiguration.current.locales[0]
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val perDay = days.map { d -> summary.counts.filter { it.day == d.toString() }.sumOf { it.total } }
    val todayCounts = summary.counts.filter { it.day == today.toString() }
    val topApps = summary.counts.groupBy { it.packageName }
        .mapValues { (_, v) -> v.sumOf { it.total } }
        .entries.sortedByDescending { it.value }.take(8)
    val maxApp = topApps.maxOfOrNull { it.value } ?: 1L

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 16.dp, bottom = FloatingNavSpace),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Activity", style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { confirmClear = true }) { Icon(Icons.Rounded.DeleteSweep, "Clear activity") }
            }
        }
        if (!settings.recordStats) {
            item(key = "statsOff") {
                NoticeCard(
                    icon = Icons.Rounded.PrivacyTip,
                    title = "Statistics recording is off",
                    body = "Blocked apps are still blocked. Turn statistics back on in Settings to see counts here.",
                )
            }
        } else if (!settings.activityNoteDismissed) {
            item(key = "countsNote") {
                NoticeCard(
                    icon = Icons.Rounded.PrivacyTip,
                    title = "Only counts are recorded",
                    body = "NETLOCK counts blocked attempts per app. It never records websites, addresses or content. Data older than 7 days is deleted.",
                    onClose = { vm.updateSettings { it.copy(activityNoteDismissed = true) } },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Blocked today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(todayCounts.sumOf { it.total }.toString(), style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Breakdown("Connections", todayCounts.sumOf { it.tcp })
                        Breakdown("DNS lookups", todayCounts.sumOf { it.dns })
                        Breakdown("UDP packets", todayCounts.sumOf { it.udp })
                    }
                    Spacer(Modifier.height(20.dp))
                    WeekChart(days.map { it.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) }, perDay)
                }
            }
        }

        item { SectionTitle("Most blocked apps this week") }
        if (topApps.isEmpty()) {
            item { EmptyState(Icons.Rounded.Timeline, "Nothing blocked yet", "When a blocked app tries to go online, it shows up here.") }
        }
        items(topApps, key = { "a:" + it.key }) { (pkg, total) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                if (pkg == BlockedTrafficCounter.UNATTRIBUTED) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Info, null, Modifier.size(18.dp))
                    }
                } else AppIcon(pkg, 36.dp, vm.labelOf(pkg))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(
                            if (pkg == BlockedTrafficCounter.UNATTRIBUTED) "Unidentified app" else vm.labelOf(pkg),
                            style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text(total.toString(), style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { total.toFloat() / maxApp },
                        modifier = Modifier.fillMaxWidth(),
                        color = NetlockColors.status.blocked,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        drawStopIndicator = {},
                    )
                }
            }
        }

        item { SectionTitle("Firewall events") }
        if (summary.events.isEmpty()) {
            item { Text("No events yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(summary.events.take(60), key = { "e:" + it.id }) { e ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                val (icon, tint) = when (e.type) {
                    EventType.STARTED -> Icons.Rounded.PlayArrow to MaterialTheme.colorScheme.primary
                    EventType.STOPPED -> Icons.Rounded.Stop to MaterialTheme.colorScheme.onSurfaceVariant
                    EventType.ERROR -> Icons.Rounded.Error to NetlockColors.status.blocked
                    EventType.RULES_APPLIED -> Icons.AutoMirrored.Rounded.Rule to MaterialTheme.colorScheme.secondary
                    EventType.SCHEDULE -> Icons.Rounded.Schedule to MaterialTheme.colorScheme.tertiary
                    EventType.INFO -> Icons.Rounded.Info to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Icon(icon, null, Modifier.size(20.dp), tint = tint)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.message, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        DateUtils.getRelativeTimeSpanString(e.timestamp, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear activity?") },
            text = { Text("Deletes all blocked-attempt counts and the event log. Your blocking rules are not affected. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { vm.clearActivity(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Breakdown(label: String, value: Long) {
    Column {
        Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WeekChart(labels: List<String>, values: List<Long>) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val bar = MaterialTheme.colorScheme.primary
    val today = NetlockColors.status.blocked
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Column {
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val slot = size.width / values.size
            val w = minOf(slot * 0.5f, 14.dp.toPx())
            values.forEachIndexed { i, v ->
                val x = slot * i + (slot - w) / 2
                drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2))
                val h = (v.toFloat() / max) * size.height
                if (v > 0) {
                    drawRoundRect(
                        if (i == values.lastIndex) today else bar,
                        Offset(x, size.height - h.coerceAtLeast(w)),
                        Size(w, h.coerceAtLeast(w)),
                        CornerRadius(w / 2),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach {
                Text(
                    it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
