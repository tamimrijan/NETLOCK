package com.netlock.firewall.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import com.netlock.firewall.ui.MaxContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netlock.firewall.data.Schedule
import com.netlock.firewall.firewall.RuleEngine
import com.netlock.firewall.ui.MainViewModel
import com.netlock.firewall.ui.components.AppIcon
import com.netlock.firewall.ui.components.SectionTitle
import java.time.DayOfWeek
import java.time.format.TextStyle

@Composable
fun ScheduleEditorScreen(vm: MainViewModel, existing: Schedule?, onClose: () -> Unit) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var start by rememberSaveable { mutableIntStateOf(existing?.startMinute ?: (22 * 60)) }
    var end by rememberSaveable { mutableIntStateOf(existing?.endMinute ?: (8 * 60)) }
    var days by rememberSaveable { mutableIntStateOf(existing?.days ?: Schedule.ALL_DAYS) }
    var selected by remember { mutableStateOf(existing?.packages ?: emptySet()) }
    var query by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end
    var confirmDelete by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]

    val canSave = days != 0 && selected.isNotEmpty()
    val q = query.trim().lowercase()
    val candidates = apps.orEmpty()
        .filter { settings.showSystemApps || !it.app.isSystem || it.packageName in selected }
        .filter { q.isEmpty() || it.app.label.lowercase().contains(q) || it.packageName.contains(q) }
        .sortedWith(compareByDescending<com.netlock.firewall.ui.AppItem> { it.packageName in selected }.thenBy { it.app.label.lowercase() })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New schedule" else "Edit schedule") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close") } },
                actions = {
                    if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, "Delete schedule") }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    if (!canSave) {
                        Text(
                            if (selected.isEmpty()) "Choose at least one app." else "Choose at least one day.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    Button(
                        enabled = canSave,
                        onClick = {
                            vm.saveSchedule(
                                Schedule(
                                    id = existing?.id ?: 0,
                                    name = name.trim().ifEmpty { "Schedule" },
                                    enabled = existing?.enabled ?: true,
                                    days = days, startMinute = start, endMinute = end, packages = selected,
                                )
                            )
                            onClose()
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Save schedule") }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().wrapContentWidth().widthIn(max = MaxContentWidth),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) },
                    label = { Text("Name") }, placeholder = { Text("e.g. Night, Study time") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TimeCard("Starts", formatMinute(start), Modifier.weight(1f)) { picking = true }
                    TimeCard(if (end <= start && end != start) "Ends (next day)" else "Ends", formatMinute(end), Modifier.weight(1f)) { picking = false }
                }
                Text(
                    if (start == end) "Start and end are the same: blocks all day on the selected days."
                    else "Blocks for ${durationText(RuleEngine.durationMinutes(Schedule(0, "", true, days, start, end, emptySet())))} each selected day.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            item {
                SectionTitle("Days")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    DayOfWeek.entries.forEach { d ->
                        val on = RuleEngine.dayEnabled(days, d.value)
                        Surface(
                            shape = CircleShape,
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).aspectRatio(1f).clickable { days = days xor (1 shl (d.value - 1)) },
                        ) {
                            Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(d.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    AssistChip(onClick = { days = Schedule.ALL_DAYS }, label = { Text("Every day") })
                    AssistChip(onClick = { days = Schedule.WEEKDAYS }, label = { Text("Weekdays") })
                    AssistChip(onClick = { days = Schedule.WEEKEND }, label = { Text("Weekends") })
                }
            }
            item {
                SectionTitle("Apps to block (${selected.size})")
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Search apps") },
                    modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
                )
            }
            items(candidates, key = { it.packageName }) { item ->
                val checked = item.packageName in selected
                Row(
                    Modifier.fillMaxWidth().clickable { selected = if (checked) selected - item.packageName else selected + item.packageName }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(item.packageName, 36.dp, item.app.label)
                    Spacer(Modifier.width(12.dp))
                    Text(item.app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Checkbox(checked = checked, onCheckedChange = { selected = if (checked) selected - item.packageName else selected + item.packageName })
                }
            }
        }
    }

    picking?.let { isStart ->
        val initial = if (isStart) start else end
        val state = rememberTimePickerState(initial / 60, initial % 60, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text(if (isStart) "Start time" else "End time") },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    val m = state.hour * 60 + state.minute
                    if (isStart) start = m else end = m
                    picking = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } },
        )
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${existing.name}”?") },
            text = { Text("Apps in this schedule return to their normal rules.") },
            confirmButton = { TextButton(onClick = { vm.deleteSchedule(existing); confirmDelete = false; onClose() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TimeCard(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium)
        }
    }
}

private fun durationText(min: Int): String = when {
    min % 60 == 0 -> "${min / 60} h"
    min > 60 -> "${min / 60} h ${min % 60} min"
    else -> "$min min"
}
