package io.github.davidx3d.clawdusage.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check

/** A settings group: a title and Android 16 style segmented items with rounded ends. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Group(title: String, items: List<@Composable (ListItemShapes) -> Unit>) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 20.dp, top = 28.dp, bottom = 10.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            items.forEachIndexed { i, item -> item(ListItemDefaults.segmentedShapes(index = i, count = items.size)) }
        }
    }
}

/** An icon in one of the expressive shapes (cookie, clover, sunny...). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShapeIcon(icon: ImageVector, shape: RoundedPolygon = MaterialShapes.Cookie9Sided, container: Color = MaterialTheme.colorScheme.primaryContainer, tint: Color = MaterialTheme.colorScheme.onPrimaryContainer) {
    Box(Modifier.size(40.dp).clip(shape.toShape()).background(container), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ClickItem(shapes: ListItemShapes, icon: ImageVector?, title: String, subtitle: String? = null,
              shape: RoundedPolygon = MaterialShapes.Cookie9Sided, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        colors = segColors(),
        leadingContent = icon?.let { { ShapeIcon(it, shape) } },
        trailingContent = trailing,
        supportingContent = subtitle?.let { { Text(it) } },
    ) { Text(title) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SwitchItem(shapes: ListItemShapes, icon: ImageVector?, title: String, subtitle: String? = null, checked: Boolean,
               shape: RoundedPolygon = MaterialShapes.Cookie9Sided, onChange: (Boolean) -> Unit) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onChange,
        shapes = shapes,
        colors = segColors(),
        leadingContent = icon?.let { { ShapeIcon(it, shape) } },
        trailingContent = {
            Switch(
                checked = checked, onCheckedChange = null,
                thumbContent = if (checked) { { Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) } } else null,
            )
        },
        supportingContent = subtitle?.let { { Text(it) } },
    ) { Text(title) }
}

/** A segment with arbitrary content (sliders, chips, fields). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ContentItem(shapes: ListItemShapes, icon: ImageVector? = null, title: String? = null, subtitle: String? = null,
                shape: RoundedPolygon = MaterialShapes.Cookie9Sided, content: @Composable () -> Unit) {
    SegmentedListItem(
        shapes = shapes,
        colors = segColors(),
        leadingContent = icon?.let { { ShapeIcon(it, shape) } },
        supportingContent = {
            Column {
                if (subtitle != null) Text(subtitle, modifier = Modifier.padding(bottom = 8.dp))
                content()
            }
        },
    ) { if (title != null) Text(title) }
}

/** Items stand out from the page like Android 16 settings: bright cards on a tinted page. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun segColors() = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright)
