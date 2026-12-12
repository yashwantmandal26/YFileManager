package com.yfilemanager.app.ui.trash

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.data.provider.TrashItem
import com.yfilemanager.app.ui.components.FileRemovalDialog

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrashScreen(
    trashItems: List<TrashItem>,
    onRestoreItem: (TrashItem) -> Unit,
    onDeletePermanently: (TrashItem) -> Unit,
    onEmptyTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<TrashItem?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Recycle Bin",
                    color = palette.textPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Restore items or delete them permanently",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }

            if (trashItems.isNotEmpty()) {
                TextButton(
                    onClick = { showEmptyConfirm = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.dangerColor)
                ) {
                    Text("Empty All", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (trashItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 90.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        tint = palette.textTertiary,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Recycle bin is empty",
                        color = palette.textSecondary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = trashItems,
                    key = { it.id },
                    contentType = { if (it.isDirectory) "dir" else "file" }
                ) { item ->
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(fadeInSpec = tween(MotionTokens.Enter), fadeOutSpec = tween(MotionTokens.Exit)),
                        shape = RoundedCornerShape(16.dp),
                        customSurfaceColor = palette.surfaceGlass
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.dangerContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (item.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = palette.dangerColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${item.formattedSize} • Deleted ${item.formattedDeletionDate}",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(onClick = { onRestoreItem(item) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = "Restore",
                                    tint = palette.accentGlow
                                )
                            }

                            IconButton(onClick = { itemToDelete = item }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete",
                                    tint = palette.dangerColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    itemToDelete?.let { item ->
        FileRemovalDialog(
            title = "Delete permanently?",
            message = "\"${item.name}\" will be permanently deleted.",
            action = "Delete permanently",
            onConfirm = {
                itemToDelete = null
                onDeletePermanently(item)
            },
            onDismiss = { itemToDelete = null }
        )
    }

    if (showEmptyConfirm) {
        val itemCount = if (trashItems.size == 1) "1 item" else "${trashItems.size} items"
        FileRemovalDialog(
            title = "Empty Recycle Bin?",
            message = "Permanently delete $itemCount from the Recycle Bin?",
            action = "Empty Recycle Bin",
            onConfirm = {
                showEmptyConfirm = false
                onEmptyTrash()
            },
            onDismiss = { showEmptyConfirm = false }
        )
    }
}
