package com.yfilemanager.app.ui.components

import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.data.provider.FileViewer
import com.yfilemanager.app.data.provider.OpenWithRequest

@Composable
internal fun OpenWithDialog(
    request: OpenWithRequest,
    onChoose: (FileViewer) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Open with") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(request.file.name, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (request.viewers.isEmpty()) {
                    Text("No compatible app is installed.")
                } else {
                    Text("Your choice is saved for this file.", color = palette.textSecondary)
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(request.viewers, key = { it.id }) { viewer ->
                            val icon = remember(viewer.component) {
                                viewer.component?.let {
                                    try {
                                        context.packageManager.getApplicationIcon(it.packageName)
                                    } catch (_: PackageManager.NameNotFoundException) {
                                        null
                                    }
                                }
                            }
                            ListItem(
                                headlineContent = { Text(viewer.label) },
                                supportingContent = if (viewer.id == request.savedViewerId) {
                                    { Text("Saved choice") }
                                } else null,
                                leadingContent = {
                                    if (icon != null) {
                                        AsyncImage(icon, null, modifier = Modifier.size(28.dp))
                                    } else {
                                        Icon(Icons.Rounded.Apps, null, tint = palette.accentGlow)
                                    }
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable(role = Role.Button) { onChoose(viewer) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun FileRemovalDialog(
    title: String,
    message: String,
    action: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalGlassPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text(title, color = palette.textPrimary) },
        text = { Text(message, color = palette.textSecondary) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(action, color = palette.dangerColor) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textSecondary) }
        }
    )
}
