package com.netlock.firewall.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.netlock.firewall.BuildConfig
import com.netlock.firewall.R
import com.netlock.firewall.ui.components.SectionLabel
import com.netlock.firewall.ui.components.SegmentedGroup
import com.netlock.firewall.ui.components.ShapeBadge

private const val GITHUB = "https://github.com/tamimrijan"
private const val INSTAGRAM = "https://www.instagram.com/tamim_ahmed_rijan/"
private const val REPO = "https://github.com/tamimrijan/NETLOCK"

private data class Credit(val name: String, val role: String, val license: String, val url: String)

private val credits = listOf(
    Credit("Jetpack Compose and Material 3", "The interface and its Expressive design", "Apache-2.0", "https://developer.android.com/jetpack/compose"),
    Credit("AndroidX", "Core, Activity and Lifecycle libraries", "Apache-2.0", "https://developer.android.com/jetpack/androidx"),
    Credit("Kotlin and kotlinx.coroutines", "The language and its background work", "Apache-2.0", "https://kotlinlang.org"),
    Credit("Material Symbols", "Icons", "Apache-2.0", "https://fonts.google.com/icons"),
    Credit("Android VpnService", "The platform API that makes per-app blocking possible", "Android", "https://developer.android.com/reference/android/net/VpnService"),
)

@Composable
fun AboutContent(onOpenInfo: (InfoTopic) -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth()) {
        Column {
            // ---- identity, centred
            Column(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppLogo(88.dp)
                Spacer(Modifier.height(16.dp))
                Text("NETLOCK", style = MaterialTheme.typography.displaySmall)
                Text(
                    "Version ${BuildConfig.VERSION_NAME.substringBefore('-')}",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "A free, open source firewall for Android. Block any app's internet on Wi-Fi and mobile data while everything else stays online. No root, no servers, no tracking.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 420.dp),
                )
                Spacer(Modifier.height(20.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(onClick = { context.openUrl(REPO) }, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Code, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Source code")
                    }
                    OutlinedButton(onClick = { context.openUrl("$REPO/issues") }, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.BugReport, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Report a problem")
                    }
                }
            }

            // ---- developer
            SectionLabel("Developer", Modifier.padding(top = 8.dp))
            SegmentedGroup {
                row {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        ShapeBadge(MaterialShapes.Cookie9Sided, cs.primaryContainer, size = 56.dp) {
                            Text(
                                "TR", color = cs.onPrimaryContainer,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Tamim Ahmed Rijan", style = MaterialTheme.typography.titleMedium)
                            Text("Design and development", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                    }
                }
                row { LinkRow(Icons.Rounded.Code, "GitHub", "@tamimrijan") { context.openUrl(GITHUB) } }
                row { LinkRow(Icons.Rounded.PhotoCamera, "Instagram", "@tamim_ahmed_rijan") { context.openUrl(INSTAGRAM) } }
            }

            // ---- acknowledgements
            SectionLabel("Acknowledgements", Modifier.padding(top = 8.dp))
            Text(
                "NETLOCK is built on these open-source projects and platform APIs.",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
            )
            SegmentedGroup {
                credits.forEach { c -> row { CreditRow(c) { context.openUrl(c.url) } } }
            }

            // ---- legal
            SectionLabel("Legal", Modifier.padding(top = 8.dp))
            SegmentedGroup {
                row { LinkRow(Icons.Rounded.Gavel, "License", "MIT License") { context.openUrl("$REPO/blob/main/LICENSE") } }
                row { LinkRow(Icons.Rounded.Policy, "Privacy policy", "How NETLOCK uses the VPN permission") { onOpenInfo(InfoTopic.PRIVACY) } }
                row { LinkRow(Icons.AutoMirrored.Rounded.HelpOutline, "What NETLOCK can and can't block", "Android limitations, explained") { onOpenInfo(InfoTopic.LIMITATIONS) } }
                row { InfoRow(Icons.Rounded.Lock, "Privacy", "No accounts, ads or tracking, and no internet permission. Your rules never leave this phone.") }
            }

            Text(
                "© 2026 Tamim Ahmed Rijan",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp),
            )
        }
    }
}

/** NETLOCK's launcher icon (adaptive icon layers drawn with Compose). */
@Composable
fun AppLogo(size: Dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    Box(
        Modifier.size(size).clip(shape).background(Color(0xFF0E2A38))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(size * 1.5f))
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Open", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.Top) {
        RowIcon(icon)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CreditRow(c: Credit, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyLarge)
            Text(c.role, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Surface(shape = RoundedCornerShape(8.dp), color = cs.surfaceContainerHighest) {
            Text(c.license, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
        }
    }
}

/** Opens a link in the user's browser (NETLOCK itself has no internet access). */
fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
