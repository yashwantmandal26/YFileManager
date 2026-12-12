package com.yfilemanager.app.ui.browse

import android.content.ClipData
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.model.FileItem
import java.io.File

internal data class SplitTransfer(val items: Set<FileItem>, val target: File)

private data class FileDrag(val items: Set<FileItem>, val fromSecondary: Boolean)

internal fun canTransferTo(items: Set<FileItem>, targetPath: String): Boolean =
    items.isNotEmpty() && items.none { item ->
        val source = File(item.path)
        targetPath == source.parent || (item.isDirectory &&
            (targetPath == item.path || targetPath.startsWith(item.path + File.separator)))
    }

@Composable
internal fun SplitTransferHandle(
    items: Set<FileItem>,
    fromSecondary: Boolean,
    targetPath: String?,
    onTransfer: (SplitTransfer) -> Unit
) {
    if (targetPath == null || !canTransferTo(items, targetPath)) return
    val palette = LocalGlassPalette.current
    Box(
        modifier = Modifier.size(44.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = "Transfer to other pane") {
                    onTransfer(SplitTransfer(items, File(targetPath)))
                    true
                }
            }
            .dragAndDropSource { _ ->
                DragAndDropTransferData(
                    clipData = ClipData.newPlainText("YFileManager transfer", ""),
                    localState = FileDrag(items, fromSecondary)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.DragIndicator, "Drag to other pane", tint = palette.accentGlow)
    }
}

@Composable
internal fun SplitFolderPane(
    isSecondary: Boolean,
    targetPath: String?,
    onTransfer: (SplitTransfer) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    val currentPath by rememberUpdatedState(targetPath)
    val currentOnTransfer by rememberUpdatedState(onTransfer)
    var hovering by remember { mutableStateOf(false) }

    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                hovering = true
            }

            override fun onExited(event: DragAndDropEvent) {
                hovering = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                hovering = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                hovering = false
                val drag = event.toAndroidDragEvent().localState as? FileDrag ?: return false
                val path = currentPath ?: return false
                if (drag.fromSecondary == isSecondary || !canTransferTo(drag.items, path)) return false
                currentOnTransfer(SplitTransfer(drag.items, File(path)))
                return true
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    val drag = event.toAndroidDragEvent().localState as? FileDrag
                    val path = currentPath
                    drag != null && path != null && drag.fromSecondary != isSecondary &&
                        canTransferTo(drag.items, path)
                },
                target = target
            )
            .then(
                if (hovering) Modifier.border(2.dp, palette.accentGlow, RoundedCornerShape(12.dp))
                else Modifier
            )
            .padding(2.dp),
        content = content
    )
}

@Composable
internal fun SplitTransferDialog(
    transfer: SplitTransfer,
    rootPath: String,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDismiss: () -> Unit
) {
    val destination = if (transfer.target.path == rootPath) {
        "Internal storage"
    } else {
        "Internal storage${transfer.target.path.removePrefix(rootPath)}"
    }
    val label = transfer.items.singleOrNull()?.name ?: "${transfer.items.size} items"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transfer files") },
        text = { Text("$label\n\nDestination · $destination") },
        confirmButton = {
            TextButton(onClick = onCopy) { Text("Copy") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            TextButton(onClick = onMove) { Text("Move") }
        }
    )
}
