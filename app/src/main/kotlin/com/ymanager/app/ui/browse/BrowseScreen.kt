package com.ymanager.app.ui.browse

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ymanager.app.core.designsystem.GlassCard
import com.ymanager.app.core.designsystem.GlassTokens
import com.ymanager.app.core.designsystem.LocalGlassPalette
import com.ymanager.app.core.model.FileItem
import com.ymanager.app.core.model.SortDirection
import com.ymanager.app.core.model.SortField
import com.ymanager.app.core.model.SortOption
import com.ymanager.app.ui.operations.BatchRenameDialog
import com.ymanager.app.ui.operations.NewFolderDialog
import com.ymanager.app.ui.operations.RenameDialog

@Composable
fun BrowseScreen(
    currentPath: String,
    rootPath: String,
    files: List<FileItem>,
    isGridView: Boolean,
    onToggleGridView: () -> Unit,
    sortOption: SortOption,
    onSortChange: (SortOption) -> Unit,
    onNavigateToPath: (String) -> Unit,
    onFileClick: (FileItem) -> Unit,
    onDeleteSelected: (Set<FileItem>) -> Unit,
    onCopySelected: (Set<FileItem>) -> Unit,
    onMoveSelected: (Set<FileItem>) -> Unit,
    onRenameItem: (FileItem, String) -> Unit,
    onBatchRename: (Map<FileItem, String>) -> Unit = {},
    onCompressSelected: (List<FileItem>) -> Unit = {},
    onOpenWebShare: () -> Unit = {},
    onCreateFolder: (String) -> Unit,
    onShareItems: (Set<FileItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var selectedItems by remember { mutableStateOf(setOf<FileItem>()) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var itemToRename by remember { mutableStateOf<FileItem?>(null) }

    val sortedFiles = remember(files, sortOption) {
        sortOption.sort(files)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Controls Bar (Breadcrumbs & Actions)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 40.dp, start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    BreadcrumbBar(
                        currentPath = currentPath,
                        rootPath = rootPath,
                        onNavigateToPath = {
                            selectedItems = emptySet()
                            onNavigateToPath(it)
                        }
                    )
                }

                // Wi-Fi Web Share Quick Action
                IconButton(onClick = onOpenWebShare) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = "PC Web Share",
                        tint = palette.accentGlow
                    )
                }

                // Grid / List toggle
                IconButton(onClick = onToggleGridView) {
                    Icon(
                        imageVector = if (isGridView) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = "Toggle View",
                        tint = palette.textPrimary
                    )
                }

                // Sort Menu
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Sort,
                            contentDescription = "Sort",
                            tint = palette.textPrimary
                        )
                    }

                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Sort by Name") },
                            onClick = {
                                onSortChange(sortOption.copy(field = SortField.NAME))
                                showSortMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Sort by Date") },
                            onClick = {
                                onSortChange(sortOption.copy(field = SortField.DATE, direction = SortDirection.DESCENDING))
                                showSortMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Sort by Size") },
                            onClick = {
                                onSortChange(sortOption.copy(field = SortField.SIZE, direction = SortDirection.DESCENDING))
                                showSortMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Sort by Type") },
                            onClick = {
                                onSortChange(sortOption.copy(field = SortField.TYPE))
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            // File Listing
            FileListContent(
                items = sortedFiles,
                isGridView = isGridView,
                selectedItems = selectedItems,
                onItemClick = { item ->
                    if (selectedItems.isNotEmpty()) {
                        selectedItems = if (selectedItems.contains(item)) {
                            selectedItems - item
                        } else {
                            selectedItems + item
                        }
                    } else {
                        onFileClick(item)
                    }
                },
                onItemLongClick = { item ->
                    selectedItems = if (selectedItems.contains(item)) {
                        selectedItems - item
                    } else {
                        selectedItems + item
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }

        // Multi-Selection Floating Action Bar
        AnimatedVisibility(
            visible = selectedItems.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 90.dp, start = 16.dp, end = 16.dp)
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                enableLiveBlur = true,
                blurRadius = 24.dp,
                customSurfaceColor = palette.surfaceElevated
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = { selectedItems = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = palette.textPrimary)
                        }
                        Text(
                            text = "${selectedItems.size} selected",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = { onCopySelected(selectedItems) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = palette.textPrimary)
                        }
                        IconButton(onClick = { onMoveSelected(selectedItems) }) {
                            Icon(Icons.Rounded.DriveFileMove, contentDescription = "Move", tint = palette.textPrimary)
                        }
                        if (selectedItems.size == 1) {
                            IconButton(onClick = { itemToRename = selectedItems.first() }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = palette.textPrimary)
                            }
                        } else {
                            IconButton(onClick = { showBatchRenameDialog = true }) {
                                Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Batch Rename", tint = palette.accentGlow)
                            }
                        }
                        IconButton(onClick = {
                            onCompressSelected(selectedItems.toList())
                            selectedItems = emptySet()
                        }) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = "Compress", tint = palette.textPrimary)
                        }
                        IconButton(onClick = { onShareItems(selectedItems) }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share", tint = palette.textPrimary)
                        }
                        IconButton(onClick = {
                            onDeleteSelected(selectedItems)
                            selectedItems = emptySet()
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444))
                        }
                    }
                }
            }
        }

        // Floating Action Button (New Folder)
        FloatingActionButton(
            onClick = { showNewFolderDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 96.dp, end = 20.dp),
            containerColor = palette.accentGlow,
            shape = CircleShape
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New Folder", tint = palette.backgroundBase)
        }

        // Dialogs
        if (showNewFolderDialog) {
            NewFolderDialog(
                onDismiss = { showNewFolderDialog = false },
                onConfirm = { name ->
                    showNewFolderDialog = false
                    onCreateFolder(name)
                }
            )
        }

        if (showBatchRenameDialog && selectedItems.isNotEmpty()) {
            BatchRenameDialog(
                selectedFiles = selectedItems.toList(),
                onDismiss = { showBatchRenameDialog = false },
                onApplyRename = { mappings ->
                    onBatchRename(mappings)
                    selectedItems = emptySet()
                }
            )
        }

        itemToRename?.let { item ->
            RenameDialog(
                initialName = item.name,
                onDismiss = { itemToRename = null },
                onConfirm = { newName ->
                    onRenameItem(item, newName)
                    itemToRename = null
                    selectedItems = emptySet()
                }
            )
        }
    }
}
