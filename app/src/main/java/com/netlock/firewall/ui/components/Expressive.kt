package com.netlock.firewall.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon

/*
 * Material 3 Expressive building blocks shared with Otter, so both apps feel like one family.
 */

/** Content inside one of the Material 3 Expressive shapes (cookie, clover, sunny…). */
@Composable
fun ShapeBadge(
    polygon: RoundedPolygon,
    container: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    content: @Composable () -> Unit,
) {
    Box(modifier.size(size).clip(polygon.toShape()).background(container), contentAlignment = Alignment.Center) { content() }
}

@Composable
fun IconShape(
    icon: ImageVector,
    polygon: RoundedPolygon,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) = ShapeBadge(polygon, container, modifier, size) { Icon(icon, null, tint = content, modifier = Modifier.size(size * 0.48f)) }

/** Corner shape of row [index] out of [count] in a segmented group: big outer corners, tight inner ones. */
fun segmentShape(index: Int, count: Int): Shape {
    val top = if (index == 0) 24.dp else 6.dp
    val bottom = if (index == count - 1) 24.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * Expressive segmented list: rows split by a small gap instead of a divider, with big rounded
 * outer corners and tight inner ones (like Android 16 Settings).
 */
@Composable
fun SegmentedGroup(modifier: Modifier = Modifier, content: SegmentScope.() -> Unit) {
    val rows = SegmentScope().apply(content).rows
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { i, row ->
            Surface(
                shape = segmentShape(i, rows.size),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) { row() }
        }
    }
}

class SegmentScope {
    val rows = mutableListOf<@Composable () -> Unit>()
    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/** One row of a [SegmentedGroup]: tonal shape icon, title, subtitle, optional trailing control. */
@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    polygon: RoundedPolygon = MaterialShapes.Cookie9Sided,
    iconContainer: Color = MaterialTheme.colorScheme.primaryContainer,
    iconContent: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconShape(icon, polygon, iconContainer, iconContent, size = 42.dp)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 4.dp, top = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

/** Page header: big emphasised title, like the Expressive top app bars. */
@Composable
fun PageTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
            action?.invoke()
        }
        if (subtitle != null) {
            Text(
                subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, end = 4.dp),
            )
        }
    }
}

data class NavItem(val key: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/** Space screens leave at the bottom so content can scroll clear of the floating navigation. */
val FloatingNavSpace = 104.dp

/**
 * Material 3 Expressive floating toolbar navigation (same as Otter): a pill floating above the
 * bottom edge. The selected tab grows into a filled pill with its label; the others are icons.
 * Items share the available width so five tabs also fit narrow phones.
 */
@Composable
fun FloatingNav(items: List<NavItem>, selected: String, onSelect: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape, color = cs.surfaceContainerHighest, shadowElevation = 8.dp, tonalElevation = 2.dp,
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        ) {
            Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val crowded = items.size >= 6
                items.forEach { item ->
                    val on = item.key == selected
                    val bg by animateColorAsState(if (on) cs.primary else Color.Transparent, label = "navBg")
                    val fg by animateColorAsState(if (on) cs.onPrimary else cs.onSurfaceVariant, label = "navFg")
                    val weight by animateFloatAsState(if (on) (if (crowded) 2.9f else 2.4f) else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "navWeight")
                    Row(
                        Modifier.weight(weight).clip(CircleShape).background(bg)
                            .selectable(selected = on, role = Role.Tab) { onSelect(item.key) }
                            .height(54.dp)
                            .padding(horizontal = if (crowded) 6.dp else 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (on) item.selectedIcon else item.icon, contentDescription = item.label, tint = fg)
                        if (on) {
                            Spacer(Modifier.width(if (crowded) 4.dp else 6.dp))
                            Text(
                                item.label,
                                style = (if (crowded) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
                                    .copy(fontWeight = FontWeight.Bold),
                                color = fg,
                                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}
