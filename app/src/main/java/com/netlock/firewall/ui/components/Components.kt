package com.netlock.firewall.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.netlock.firewall.firewall.BlockReason
import com.netlock.firewall.firewall.FirewallStatus
import com.netlock.firewall.firewall.NetworkTransport
import com.netlock.firewall.graph
import com.netlock.firewall.ui.AppItem
import com.netlock.firewall.ui.MainViewModel
import com.netlock.firewall.ui.theme.NetlockColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape

/** A [Shape] that renders a Material shape morph at [progress], scaled to the layout bounds. */
class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

@Composable
fun AppIcon(packageName: String, size: Dp = 44.dp, label: String = packageName) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState<Bitmap?>(null, packageName, px) {
        value = withContext(Dispatchers.IO) { context.graph.catalog.icon(packageName, px) }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(size))
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size / 3.2f)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Text(label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 2.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun StatTile(value: String, label: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier.size(40.dp).clip(androidx.compose.material3.MaterialShapes.Cookie6Sided.toShape()).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.height(12.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            Text(
                label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun Pill(text: String, container: Color, content: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Surface(color = container, contentColor = content, shape = CircleShape, modifier = modifier) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
fun NoticeCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
    /** Shows a close (✕) button in the top corner. */
    onClose: (() -> Unit)? = null,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(icon, null, Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(2.dp))
                    Text(body, style = MaterialTheme.typography.bodyMedium)
                }
                if (onClose != null) {
                    IconButton(onClick = onClose, modifier = Modifier.size(32.dp).offset(x = 8.dp, y = (-6).dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (actionLabel != null || dismissLabel != null) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    if (dismissLabel != null && onDismiss != null) TextButton(onClick = onDismiss) { Text(dismissLabel, color = content) }
                    if (actionLabel != null && onAction != null) {
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 16.dp)) { Text(actionLabel) }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

enum class AppState { BLOCKED, PENDING, PARTIAL, ALLOWED }

data class AppStatusText(val state: AppState, val text: String, val icon: ImageVector)

/** Human explanation of an app's state, based on what the live tunnel actually enforces. */
fun describeApp(item: AppItem, status: FirewallStatus, transport: NetworkTransport): AppStatusText {
    val reasons = item.reasons
    if (reasons.isNotEmpty()) {
        val detail = reasons.firstNotNullOfOrNull { (it as? BlockReason.Temporary)?.let { t -> "until ${MainViewModel.formatTime(t.until)}" } }
            ?: reasons.firstNotNullOfOrNull { (it as? BlockReason.Scheduled)?.let { s -> "by ${s.name} until ${MainViewModel.formatTime(s.endsAt)}" } }
            ?: reasons.firstNotNullOfOrNull {
                (it as? BlockReason.Permanent)?.rule?.let { r ->
                    when {
                        r.blocksEverything -> "on Wi-Fi and mobile data"
                        r.blockWifi -> "on Wi-Fi only"
                        else -> "on mobile data only"
                    }
                }
            } ?: ""
        val icon = when {
            reasons.any { it is BlockReason.Temporary } -> Icons.Rounded.HourglassTop
            reasons.any { it is BlockReason.Scheduled } -> Icons.Rounded.Schedule
            else -> Icons.Rounded.Block
        }
        return when {
            item.enforced -> AppStatusText(AppState.BLOCKED, "Blocked $detail", icon)
            !status.isRunning -> AppStatusText(AppState.PENDING, "Not blocked while the firewall is off", icon)
            else -> AppStatusText(AppState.PENDING, "Applying rule…", icon)
        }
    }
    val rule = item.rule
    if (rule != null && rule.blocksAnything) {
        val other = if (rule.blockWifi) "Wi-Fi" else "mobile data"
        return AppStatusText(AppState.PARTIAL, "Allowed on ${transport.shortLabel()}, blocked on $other", Icons.Rounded.CheckCircle)
    }
    return AppStatusText(AppState.ALLOWED, "Internet allowed", Icons.Rounded.CheckCircle)
}

fun NetworkTransport.shortLabel() = when (this) {
    NetworkTransport.WIFI -> "Wi-Fi"
    NetworkTransport.CELLULAR -> "mobile data"
    NetworkTransport.OTHER -> "this network"
    NetworkTransport.NONE -> "no network"
}

@Composable
fun appStateColor(state: AppState): Color = when (state) {
    AppState.BLOCKED -> NetlockColors.status.blocked
    AppState.PENDING -> NetlockColors.status.blocked.copy(alpha = 0.72f)
    AppState.PARTIAL -> MaterialTheme.colorScheme.secondary
    AppState.ALLOWED -> MaterialTheme.colorScheme.onSurfaceVariant
}
