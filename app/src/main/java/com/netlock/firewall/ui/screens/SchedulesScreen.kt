package com.netlock.firewall.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netlock.firewall.data.Schedule
import com.netlock.firewall.firewall.RuleEngine
import com.netlock.firewall.system.Alarms
import com.netlock.firewall.ui.MainViewModel
import com.netlock.firewall.ui.Navigator
import com.netlock.firewall.ui.Overlay
import com.netlock.firewall.ui.ScreenPadding
import com.netlock.firewall.ui.components.FloatingNavSpace
import com.netlock.firewall.ui.components.AppIcon
import com.netlock.firewall.ui.components.EmptyState
import com.netlock.firewall.ui.components.NoticeCard
import com.netlock.firewall.ui.components.Pill
import com.netlock.firewall.ui.components.SectionTitle
import com.netlock.firewall.ui.theme.NetlockColors
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun SchedulesScreen(vm: MainViewModel, nav: Navigator) {
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val temps = snapshot.tempBlocks.values.filter { it.until > now }.sortedBy { it.until }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 16.dp, bottom = FloatingNavSpace + 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Schedules", style = MaterialTheme.typography.displaySmall) }
            item {
                Text(
                    "Block apps automatically at set times, like social media at night or games during study hours.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!status.isRunning) {
                item {
                    NoticeCard(
                        icon = Icons.Rounded.PowerSettingsNew,
                        title = "The firewall is off",
                        body = "Schedules and timers only block apps while the firewall is on.",
                        container = NetlockColors.status.blockedContainer,
                        content = NetlockColors.status.onBlockedContainer,
                        actionLabel = "Turn on",
                        onAction = { nav.toggleFirewall(true) },
                    )
                }
            }
            if (!Alarms.canScheduleExact(context) && snapshot.schedules.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item {
                    NoticeCard(
                        icon = Icons.Rounded.AlarmOn,
                        title = "Start schedules on the minute",
                        body = "Without “Alarms & reminders” access, Android may start or end a schedule a few minutes late while the phone sleeps.",
                        actionLabel = "Allow",
                        onAction = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                    )
                }
            }

            if (temps.isNotEmpty()) {
                item { SectionTitle("Timers") }
                items(temps, key = { "t:" + it.packageName }) { t ->
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(t.packageName, 40.dp, vm.labelOf(t.packageName))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(vm.labelOf(t.packageName), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Blocked until ${MainViewModel.formatTime(t.until)}, ${remaining(t.until - now)} left",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { vm.cancelTemporary(listOf(t.packageName)) }) { Text("End") }
                        }
                    }
                }
            }

            item { SectionTitle("Recurring schedules") }
            if (snapshot.schedules.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Rounded.EventBusy, "No schedules yet",
                        "Tap “New schedule” to block selected apps automatically during chosen hours.",
                    )
                }
            }
            items(snapshot.schedules, key = { "s:" + it.id }) { s ->
                val active = RuleEngine.isActive(s, now)
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = if (active && s.enabled) NetlockColors.status.protectedContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    modifier = Modifier.clickable { nav.open(Overlay.EditSchedule(s)) },
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (active && s.enabled) {
                                        Spacer(Modifier.width(8.dp))
                                        Pill("Active now", NetlockColors.status.protected, NetlockColors.status.onProtected)
                                    }
                                }
                                Text(formatWindow(s), style = MaterialTheme.typography.headlineSmall)
                                Text(formatDays(s.days), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = s.enabled, onCheckedChange = { vm.setScheduleEnabled(s.id, it) })
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            s.packages.take(6).forEachIndexed { i, p ->
                                Box(Modifier.offset(x = (-8 * i).dp)) { AppIcon(p, 28.dp, vm.labelOf(p)) }
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "${s.packages.size} app(s)",
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.offset(x = (-8 * (s.packages.take(6).size - 1).coerceAtLeast(0)).dp),
                            )
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { nav.open(Overlay.EditSchedule(null)) },
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text("New schedule") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = FloatingNavSpace + 4.dp),
        )
    }
}

private fun remaining(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0) + 1
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

internal fun formatMinute(minute: Int): String =
    LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

internal fun formatWindow(s: Schedule): String =
    if (s.startMinute == s.endMinute) "All day" else "${formatMinute(s.startMinute)} to ${formatMinute(s.endMinute)}"

internal fun formatDays(days: Int): String = when (days) {
    Schedule.ALL_DAYS -> "Every day"
    Schedule.WEEKDAYS -> "Weekdays"
    Schedule.WEEKEND -> "Weekends"
    0 -> "No days selected"
    else -> DayOfWeek.entries.filter { RuleEngine.dayEnabled(days, it.value) }
        .joinToString { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
}
