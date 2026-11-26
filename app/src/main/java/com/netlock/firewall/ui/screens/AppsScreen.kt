package com.netlock.firewall.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netlock.firewall.data.AppSort
import com.netlock.firewall.firewall.FirewallStatus
import com.netlock.firewall.firewall.NetworkTransport
import com.netlock.firewall.ui.AppItem
import com.netlock.firewall.ui.MainViewModel
import com.netlock.firewall.ui.ScreenPadding
import com.netlock.firewall.ui.components.FloatingNavSpace
import com.netlock.firewall.ui.components.AppIcon
import com.netlock.firewall.ui.components.AppState
import com.netlock.firewall.ui.components.EmptyState
import com.netlock.firewall.ui.components.NoticeCard
import com.netlock.firewall.ui.components.Pill
import com.netlock.firewall.ui.components.appStateColor
import com.netlock.firewall.ui.components.describeApp
import com.netlock.firewall.ui.theme.NetlockColors
import java.time.LocalDate
import java.time.ZoneId

private enum class AppFilter(val label: String) { ALL("All"), ALLOWED("Allowed"), BLOCKED("Blocked") }

private fun AppItem.isBlockedForFilter() = hasPermanentBlock || temp != null || shouldBlockNow

@Composable
fun AppsScreen(vm: MainViewModel) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val transport by vm.transport.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val hasUsage by vm.hasUsageAccess.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ALL) }
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmBulk by remember { mutableStateOf<List<AppItem>?>(null) }
    var confirmCritical by remember { mutableStateOf<AppItem?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    val selecting = selection.isNotEmpty()

    val all = apps
    val visibleBase = remember(all, settings.showSystemApps) {
        all.orEmpty().filter { settings.showSystemApps || !it.app.isSystem || it.isBlockedForFilter() || it.schedules.isNotEmpty() }
    }
    val q = query.trim().lowercase()
    val searched = visibleBase.filter { q.isEmpty() || it.app.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    val filtered = searched.filter {
        when (filter) {
            AppFilter.ALL -> true
            AppFilter.ALLOWED -> !it.isBlockedForFilter()
            AppFilter.BLOCKED -> it.isBlockedForFilter()
        }
    }
    val effectiveSort = if (settings.appSort == AppSort.RECENT_USE && !hasUsage) AppSort.NAME else settings.appSort
    val sorted = when (effectiveSort) {
        AppSort.NAME -> filtered
        AppSort.RECENT_USE -> filtered.sortedByDescending { it.usage?.lastUsed ?: 0L }
        AppSort.RECENTLY_CHANGED -> filtered.sortedByDescending { maxOf(it.rule?.updatedAt ?: 0L, it.temp?.createdAt ?: 0L) }
    }

    fun toggle(item: AppItem, allow: Boolean) {
        if (!allow && (item.app.isCritical) && !item.hasPermanentBlock) {
            confirmCritical = item
        } else {
            vm.setBlocked(listOf(item.packageName), blocked = !allow)
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ---------------------------------------------------------------- top bar
        Row(
            Modifier.fillMaxWidth().padding(start = ScreenPadding, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                IconButton(onClick = { selection = emptySet() }) { Icon(Icons.Rounded.Close, "Cancel selection") }
                Text("${selection.size} selected", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { selection = sorted.map { it.packageName }.toSet() }) { Icon(Icons.Rounded.SelectAll, "Select all") }
            } else {
                Text("Apps", style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
                Row {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortItem("Name (A–Z)", effectiveSort == AppSort.NAME) { vm.updateSettings { it.copy(appSort = AppSort.NAME) }; sortMenu = false }
                        SortItem("Recently used", effectiveSort == AppSort.RECENT_USE) {
                            sortMenu = false
                            vm.updateSettings { it.copy(appSort = AppSort.RECENT_USE) }
                            if (!hasUsage) vm.message("Allow Usage Access in Settings to sort by recent use.")
                        }
                        SortItem("Recently changed rules", effectiveSort == AppSort.RECENTLY_CHANGED) {
                            vm.updateSettings { it.copy(appSort = AppSort.RECENTLY_CHANGED) }; sortMenu = false
                        }
                    }
                }
                Row {
                    IconButton(onClick = { moreMenu = true }) { Icon(Icons.Rounded.MoreVert, "More options") }
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (settings.showSystemApps) "Hide system apps" else "Show system apps") },
                            onClick = { vm.updateSettings { it.copy(showSystemApps = !it.showSystemApps) }; moreMenu = false },
                        )
                        DropdownMenuItem(text = { Text("Select apps") }, onClick = {
                            moreMenu = false
                            sorted.firstOrNull()?.let { selection = setOf(it.packageName) }
                        })
                        DropdownMenuItem(text = { Text("Refresh list") }, onClick = { vm.refreshApps(); moreMenu = false })
                    }
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding),
            placeholder = { Text("Search apps") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Clear, "Clear search") } },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedBorderColor = Color.Transparent,
            ),
        )
        Spacer(Modifier.height(12.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding)) {
            AppFilter.entries.forEachIndexed { i, f ->
                val count = when (f) {
                    AppFilter.ALL -> searched.size
                    AppFilter.ALLOWED -> searched.count { !it.isBlockedForFilter() }
                    AppFilter.BLOCKED -> searched.count { it.isBlockedForFilter() }
                }
                SegmentedButton(
                    selected = filter == f,
                    onClick = { filter = f },
                    shape = SegmentedButtonDefaults.itemShape(i, AppFilter.entries.size),
                    label = { Text("${f.label} · $count", maxLines = 1) },
                )
            }
        }

        AnimatedVisibility(selecting) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        val chosen = sorted.filter { it.packageName in selection }
                        if (chosen.any { it.app.isSystem }) confirmBulk = chosen
                        else { vm.setBlocked(chosen.map { it.packageName }, true); selection = emptySet() }
                    },
                    modifier = Modifier.weight(1f),
                ) { Icon(Icons.Rounded.Block, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Block") }
                OutlinedButton(
                    onClick = { vm.setBlocked(selection, false); selection = emptySet() },
                    modifier = Modifier.weight(1f),
                ) { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Allow") }
            }
        }

        if (all == null) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                LoadingIndicator()
                Text("Finding installed apps…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (sorted.isEmpty()) {
            EmptyState(
                Icons.Rounded.SearchOff,
                when (filter) {
                    AppFilter.BLOCKED -> "No blocked apps"
                    AppFilter.ALLOWED -> "No allowed apps"
                    AppFilter.ALL -> "No apps found"
                },
                if (q.isNotEmpty()) "Try a different search." else "Apps that can use the internet appear here.",
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 12.dp, bottom = FloatingNavSpace),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(sorted, key = { _, it -> it.packageName }) { index, item ->
                    AppRow(
                        item = item,
                        shape = com.netlock.firewall.ui.components.segmentShape(index, sorted.size),
                        status = status,
                        transport = transport,
                        selecting = selecting,
                        selected = item.packageName in selection,
                        onClick = {
                            if (selecting) selection = selection.toggle(item.packageName) else detail = item.packageName
                        },
                        onLongClick = { selection = selection.toggle(item.packageName) },
                        onToggle = { allow -> toggle(item, allow) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    val detailItem = detail?.let { pkg -> apps?.firstOrNull { it.packageName == pkg } }
    if (detailItem != null) {
        AppDetailSheet(
            item = detailItem,
            vm = vm,
            status = status,
            transport = transport,
            perNetwork = settings.perNetworkControls,
            onToggle = { allow -> toggle(detailItem, allow) },
            onDismiss = { detail = null },
        )
    }

    confirmBulk?.let { chosen ->
        val critical = chosen.filter { it.app.isCritical }
        val toBlock = chosen.filterNot { it.app.isCritical }
        AlertDialog(
            onDismissRequest = { confirmBulk = null },
            icon = { Icon(Icons.Rounded.Warning, null) },
            title = { Text("Block system apps?") },
            text = {
                Text(
                    buildString {
                        append("Your selection includes ${chosen.count { it.app.isSystem }} system app(s). Blocking them can stop phone features from working.")
                        if (critical.isNotEmpty()) {
                            append("\n\nThese essential components will be skipped: ")
                            append(critical.joinToString { it.app.label })
                            append(". Block them one by one if you really need to.")
                        }
                    }
                )
            },
            confirmButton = {
                TextButton(enabled = toBlock.isNotEmpty(), onClick = {
                    vm.setBlocked(toBlock.map { it.packageName }, true)
                    confirmBulk = null
                    selection = emptySet()
                }) { Text("Block ${toBlock.size} app(s)") }
            },
            dismissButton = { TextButton(onClick = { confirmBulk = null }) { Text("Cancel") } },
        )
    }

    confirmCritical?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmCritical = null },
            icon = { Icon(Icons.Rounded.Warning, null) },
            title = { Text("Block ${item.app.label}?") },
            text = { Text(criticalWarning(item.packageName)) },
            confirmButton = {
                TextButton(onClick = { vm.setBlocked(listOf(item.packageName), true); confirmCritical = null }) { Text("Block anyway") }
            },
            dismissButton = { TextButton(onClick = { confirmCritical = null }) { Text("Cancel") } },
        )
    }
}

private fun Set<String>.toggle(p: String) = if (p in this) this - p else this + p

private fun criticalWarning(pkg: String): String = when {
    pkg == "com.google.android.gms" || pkg == "com.google.android.gsf" ->
        "Google Play services delivers push notifications for most apps, plus location, sign-in and backups. Blocking it can stop notifications from all apps."
    pkg == "com.android.vending" -> "Blocking the Play Store stops app updates and some licence checks."
    pkg.contains("download") -> "Many apps hand downloads to this system component. Blocking it stops those downloads for every app."
    else -> "This is an essential Android component. Blocking it can break connectivity checks, calls, messages or other core features."
}

@Composable
private fun SortItem(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        trailingIcon = { if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) },
    )
}

@Composable
private fun AppRow(
    item: AppItem,
    shape: androidx.compose.ui.graphics.Shape,
    status: FirewallStatus,
    transport: NetworkTransport,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val d = describeApp(item, status, transport)
    val c = NetlockColors.status
    val container by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            d.state == AppState.BLOCKED -> c.blockedContainer.copy(alpha = 0.6f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        label = "rowColor",
    )
    Surface(
        color = container,
        shape = shape,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(item.packageName, 44.dp, item.app.label)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (item.app.isSystem) {
                        Spacer(Modifier.width(6.dp))
                        Pill("System", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(item.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(d.icon, null, Modifier.size(14.dp), tint = appStateColor(d.state))
                    Spacer(Modifier.width(4.dp))
                    Text(d.text, style = MaterialTheme.typography.labelMedium, color = appStateColor(d.state), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            if (selecting) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
            } else {
                InternetSwitch(allowed = !item.hasPermanentBlock && item.temp == null, onToggle = onToggle)
            }
        }
    }
}

@Composable
private fun InternetSwitch(allowed: Boolean, onToggle: (Boolean) -> Unit) {
    val c = NetlockColors.status
    Switch(
        checked = allowed,
        onCheckedChange = onToggle,
        thumbContent = {
            Icon(if (allowed) Icons.Rounded.Wifi else Icons.Rounded.Block, null, Modifier.size(SwitchDefaults.IconSize))
        },
        colors = SwitchDefaults.colors(
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            uncheckedTrackColor = c.blockedContainer,
            uncheckedThumbColor = c.blocked,
            uncheckedIconColor = c.onBlocked,
            uncheckedBorderColor = c.blocked.copy(alpha = 0.6f),
        ),
    )
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppDetailSheet(
    item: AppItem,
    vm: MainViewModel,
    status: FirewallStatus,
    transport: NetworkTransport,
    perNetwork: Boolean,
    onToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity by vm.activity.collectAsStateWithLifecycle()
    val today = LocalDate.now().toString()
    val attempts = activity.counts.filter { it.day == today && it.packageName == item.packageName }.sumOf { it.total }
    val d = describeApp(item, status, transport)
    val pkgs = listOf(item.packageName)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(item.packageName, 56.dp, item.app.label)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.app.label, style = MaterialTheme.typography.titleLarge)
                    Text(item.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            }
            Spacer(Modifier.height(12.dp))
            Pill(d.text, appStateColor(d.state).copy(alpha = 0.14f), appStateColor(d.state), icon = d.icon)
            Spacer(Modifier.height(20.dp))

            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Internet access", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (item.hasPermanentBlock) "Blocked until you allow it again" else "Allowed on Wi-Fi and mobile data",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    InternetSwitch(allowed = !item.hasPermanentBlock && item.temp == null, onToggle = onToggle)
                }
            }

            if (perNetwork) {
                Spacer(Modifier.height(16.dp))
                Text("Block on specific networks", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                val wifi = item.rule?.blockWifi == true
                val mobile = item.rule?.blockMobile == true
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = wifi, onClick = { vm.setRule(pkgs, !wifi, mobile) },
                        label = { Text("Wi-Fi") }, leadingIcon = { Icon(Icons.Rounded.Wifi, null, Modifier.size(18.dp)) },
                    )
                    FilterChip(
                        selected = mobile, onClick = { vm.setRule(pkgs, wifi, !mobile) },
                        label = { Text("Mobile data") }, leadingIcon = { Icon(Icons.Rounded.NetworkCell, null, Modifier.size(18.dp)) },
                    )
                }
                Text(
                    "Applied when Android switches networks. While both are connected, an app that explicitly requests the other network may still reach it. Use the main switch for a complete block.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            Spacer(Modifier.height(20.dp))
            Text("Quick block", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            val temp = item.temp
            if (temp != null) {
                NoticeCard(
                    icon = Icons.Rounded.Block,
                    title = "Blocked until ${MainViewModel.formatTime(temp.until)}",
                    body = "Internet access is restored automatically afterwards.",
                    actionLabel = "End now",
                    onAction = { vm.cancelTemporary(pkgs) },
                )
                Spacer(Modifier.height(8.dp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val now = System.currentTimeMillis()
                OutlinedButton(onClick = { vm.blockUntil(pkgs, now + 30 * 60_000L) }) { Text("30 minutes") }
                OutlinedButton(onClick = { vm.blockUntil(pkgs, now + 60 * 60_000L) }) { Text("1 hour") }
                OutlinedButton(onClick = {
                    val tomorrow = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    vm.blockUntil(pkgs, tomorrow)
                }) { Text("Until tomorrow") }
                OutlinedButton(onClick = { onToggle(false) }) { Text("Indefinitely") }
            }

            if (item.schedules.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text("Schedules", style = MaterialTheme.typography.titleSmall)
                item.schedules.forEach { s ->
                    Text(
                        "• ${s.name}: ${formatWindow(s)}${if (!s.enabled) " (paused)" else ""}",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Text("Blocked attempts today: $attempts", style = MaterialTheme.typography.bodyMedium)

            val warnings = buildList {
                if (item.app.isCritical) add(criticalWarning(item.packageName))
                else if (item.app.isSystem) add("System app: blocking it may affect related phone features.")
                if (item.app.sharedWith.isNotEmpty()) {
                    add("Shares its network identity with ${item.app.sharedWith.size} other package(s) (${item.app.sharedWith.take(3).joinToString()}). Android applies VPN rules per identity, so blocking one blocks all of them.")
                }
                add("If the app still seems online right after blocking, close and reopen it so it drops connections it opened earlier.")
            }
            warnings.forEach { w ->
                Row(Modifier.padding(top = 10.dp)) {
                    Icon(Icons.Rounded.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(w, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", item.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }) { Text("Open Android app info") }
        }
    }
}
