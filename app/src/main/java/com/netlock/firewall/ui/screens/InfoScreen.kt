package com.netlock.firewall.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import com.netlock.firewall.ui.MaxContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class InfoTopic(val title: String) { PRIVACY("Privacy policy"), LIMITATIONS("What NETLOCK can and can't block") }

private class InfoSection(val heading: String, val body: String)

private val privacySections = listOf(
    InfoSection(
        "Summary",
        "NETLOCK works entirely on your phone. It has no servers, no accounts, no analytics, no ads and no tracking. " +
            "It does not even request Android's INTERNET permission, so it cannot send anything anywhere.",
    ),
    InfoSection(
        "Why NETLOCK uses the VPN permission",
        "Android does not let regular apps turn off another app's Wi-Fi or mobile data. The only supported way for an app to block " +
            "other apps is a VPN. NETLOCK creates a local VPN on your device and adds only the apps you block to it. Their network " +
            "traffic arrives inside NETLOCK and is dropped (optionally answered with an immediate \"refused\"). It is never forwarded, " +
            "stored or sent to any server. Apps you have not blocked are outside the VPN and NETLOCK never sees their traffic.",
    ),
    InfoSection(
        "What is stored on your device",
        "• Your blocking rules, timers and schedules.\n" +
            "• Optional counters: how many connection attempts each blocked app made per day (numbers only).\n" +
            "• A short log of firewall events, such as \"Firewall started\" or \"Schedule ended\".\n\n" +
            "NETLOCK never records websites, hostnames, IP addresses, message content, passwords or browsing history. " +
            "Counters and events are deleted automatically after 7 days, and you can clear them at any time in Settings.",
    ),
    InfoSection(
        "Other permissions",
        "• Query all packages: to list every installed app that can use the internet.\n" +
            "• Usage access (optional, you grant it in Android settings): to sort apps by recent use. The data stays on your phone.\n" +
            "• Notifications: to show the firewall status and warn you if protection stops.\n" +
            "• Alarms & reminders (optional): so schedules start and end on time.\n" +
            "• Start at boot: to turn protection back on after a restart if you enabled that.",
    ),
    InfoSection(
        "Backups and sharing",
        "NETLOCK opts out of Android cloud backup and device-to-device transfer. Your data is never shared with anyone. " +
            "Uninstalling NETLOCK deletes all of its data.",
    ),
    InfoSection(
        "Contact",
        "NETLOCK is open source. You can read the complete source code and report issues on the project's GitHub page.",
    ),
)

private val limitationSections = listOf(
    InfoSection(
        "How blocking works",
        "When you block an app, Android routes all of its internet traffic (IPv4 and IPv6, TCP, UDP, DNS and QUIC) into NETLOCK's " +
            "local VPN, where it is dropped. This applies on Wi-Fi, mobile data and any other network, and keeps working when you " +
            "switch networks because the VPN sits above them. Apps that bypass the system DNS (for example with DNS-over-HTTPS or a " +
            "hard-coded DNS server) are blocked too, because all of their traffic goes into the VPN.",
    ),
    InfoSection(
        "Only one VPN at a time",
        "Android allows a single active VPN. If you turn on another VPN app, Android disconnects NETLOCK (you will get a " +
            "notification), and turning on NETLOCK disconnects the other VPN. NETLOCK asks before replacing a VPN that is running.",
    ),
    InfoSection(
        "When the firewall is off, nothing is blocked",
        "Blocking only works while the firewall runs (key icon in the status bar). After a restart, NETLOCK starts again " +
            "automatically if \"Start after restart\" is on, but there can be a short gap while the phone boots. Setting NETLOCK as " +
            "Android's Always-on VPN makes restarts most reliable. Some manufacturers stop background apps aggressively; set " +
            "NETLOCK's battery usage to Unrestricted on such phones.",
    ),
    InfoSection(
        "Traffic that goes through another app",
        "Android identifies network traffic by the app that sends it. If a blocked app asks another app or system service to do the " +
            "work, that traffic is not blocked. Examples:\n" +
            "• Push notifications are delivered by Google Play services, so a blocked app can still receive notifications.\n" +
            "• Files handed to Android's Download Manager are downloaded by the system.\n" +
            "• Links opened in your browser are loaded by the browser.\n" +
            "Block those components only if you understand the consequences: blocking Google Play services stops notifications for all apps.",
    ),
    InfoSection(
        "Apps that share an identity",
        "A few apps (mostly from the same manufacturer) share one Linux user ID. Android applies VPN rules per ID, so blocking one " +
            "of them blocks all of them. NETLOCK shows a warning on such apps. Core Android system processes cannot be blocked.",
    ),
    InfoSection(
        "Separate Wi-Fi and mobile data rules",
        "Per-network rules are applied whenever Android changes the default network. There can be a moment (usually under a " +
            "second) right after a switch before the new rule is applied, and an app that deliberately requests the non-default network " +
            "while both are connected can still use it. For a guaranteed block, use the main switch, which blocks every network.",
    ),
    InfoSection(
        "Existing connections and local network",
        "Connections an app opened before it was blocked may stay open until the app closes them; reopen the app if it still seems " +
            "online. A blocked app also loses access to your local network (printers, casting) because all of its traffic is blocked.",
    ),
    InfoSection(
        "Statistics",
        "On Android 10 and newer, blocked attempts are attributed to the app that made them. On Android 8 and 9 Android does not " +
            "provide this, so attempts are counted as \"Unidentified app\". Counts reflect attempts that reached the firewall, not data usage.",
    ),
    InfoSection(
        "Not included in this version",
        "Domain / hostname blocking is not offered. Filtering by domain would require NETLOCK to route and forward every app's " +
            "traffic through itself, which costs battery, adds a point of failure for all apps and would need the INTERNET permission. " +
            "NETLOCK deliberately keeps allowed apps completely untouched instead.",
    ),
)

@Composable
fun InfoScreen(topic: InfoTopic, onClose: () -> Unit) {
    val sections = if (topic == InfoTopic.PRIVACY) privacySections else limitationSections
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(topic.title) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().wrapContentWidth().widthIn(max = MaxContentWidth),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (topic == InfoTopic.PRIVACY) {
                item { Text("Effective 26 November 2026, version 1.0", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline) }
            }
            items(sections, key = { it.heading }) { s ->
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(s.heading, style = MaterialTheme.typography.titleMedium)
                        Text(s.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}
