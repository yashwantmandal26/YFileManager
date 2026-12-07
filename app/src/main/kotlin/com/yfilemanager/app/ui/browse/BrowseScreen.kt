package com.yfilemanager.app.ui.browse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.GlassTokens
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.SortDirection
import com.yfilemanager.app.core.model.SortField
import com.yfilemanager.app.core.model.SortOption
import com.yfilemanager.app.core.model.StorageInfo
import com.yfilemanager.app.data.archive.ArchiveEntry
import com.yfilemanager.app.data.provider.ConflictResolution
import com.yfilemanager.app.data.provider.FileChecksums
import com.yfilemanager.app.ui.BrowseMode
import com.yfilemanager.app.ui.ClipboardMode
import com.yfilemanager.app.ui.ClipboardState
import com.yfilemanager.app.ui.operations.BatchRenameDialog
import com.yfilemanager.app.ui.operations.NewFolderDialog
import com.yfilemanager.app.ui.operations.RenameDialog
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    currentPath: String,
    rootPath: String,
    browseMode: BrowseMode,
    files: List<FileItem>,
    isLoading: Boolean,
    isGridView: Boolean,
    onToggleGridView: () -> Unit,
    sortOption: SortOption,
    onSelectSortField: (SortField) -> Unit,
    onToggleFoldersFirst: () -> Unit,
    onNavigateToPath: (String) -> Unit,
    onFileClick: (FileItem) -> Unit,
    onStageClipboard: (Set<FileItem>, ClipboardMode) -> Unit,
    clipboard: ClipboardState?,
    onPasteClipboard: (File, ConflictResolution) -> Unit,
    onClearClipboard: () -> Unit,
    onDeleteSelected: (Set<FileItem>) -> Unit,
    onRenameItem: (FileItem, String) -> Unit,
    onBatchRename: (Map<FileItem, String>) -> Unit = {},
    onCompressSelected: (List<FileItem>) -> Unit = {},
    onOpenWebShare: () -> Unit = {},
    onCreateFolder: (String) -> Unit,
    onShareItems: (Set<FileItem>) -> Unit,
    // Deep Search
    deepSearchResults: List<FileItem>? = null,
    isSearchingDeep: Boolean = false,
    onRunDeepSearch: (String) -> Unit = {},
    onClearDeepSearch: () -> Unit = {},
    // Dual-Pane
    isDualPaneEnabled: Boolean = false,
    onToggleDualPane: () -> Unit = {},
    secondaryPath: String = rootPath,
    secondaryFiles: List<FileItem> = emptyList(),
    isLoadingSecondary: Boolean = false,
    onNavigateSecondaryPath: (String) -> Unit = {},
    onCopyToTargetFolder: (Set<FileItem>, File) -> Unit = { _, _ -> },
    onMoveToTargetFolder: (Set<FileItem>, File) -> Unit = { _, _ -> },
    // Zip Preview & File Details
    zipPreviewFile: File? = null,
    zipPreviewEntries: List<ArchiveEntry> = emptyList(),
    isLoadingZipPreview: Boolean = false,
    onExtractZip: (File, Boolean) -> Unit = { _, _ -> },
    onDismissZipPreview: () -> Unit = {},
    activeChecksums: Pair<String, FileChecksums?>? = null,
    onComputeChecksums: (FileItem) -> Unit = {},
    onClearChecksums: () -> Unit = {},
    initialSearchActive: Boolean = false,
    onConsumeInitialSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current

    var selectedItems by remember { mutableStateOf(setOf<FileItem>()) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showPasteOptions by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var itemToRename by remember { mutableStateOf<FileItem?>(null) }
    var inspectedItem by remember { mutableStateOf<FileItem?>(null) }

    var isSearchActive by remember { mutableStateOf(initialSearchActive) }
    var searchQuery by remember { mutableStateOf("") }
    var deepSearchEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(initialSearchActive) {
        if (initialSearchActive) {
            isSearchActive = true
            onConsumeInitialSearch()
        }
    }

    LaunchedEffect(searchQuery, deepSearchEnabled, isSearchActive) {
        if (isSearchActive && deepSearchEnabled && searchQuery.trim().length >= 2) {
            delay(280)
            onRunDeepSearch(searchQuery)
        } else if (!deepSearchEnabled || searchQuery.trim().length < 2) {
            onClearDeepSearch()
        }
    }

    // Clear selection when directory changes
    LaunchedEffect(currentPath, browseMode) {
        selectedItems = emptySet()
    }

    // Layered Back handling inside BrowseScreen
    BackHandler(enabled = inspectedItem != null || zipPreviewFile != null || selectedItems.isNotEmpty() || isSearchActive) {
        when {
            inspectedItem != null -> {
                inspectedItem = null
                onClearChecksums()
            }
            zipPreviewFile != null -> onDismissZipPreview()
            selectedItems.isNotEmpty() -> selectedItems = emptySet()
            isSearchActive -> {
                isSearchActive = false
                searchQuery = ""
                deepSearchEnabled = false
                onClearDeepSearch()
            }
        }
    }

    val activeSourceItems = if (deepSearchEnabled && deepSearchResults != null) {
        deepSearchResults
    } else {
        files
    }

    val sortedFiles = remember(activeSourceItems, sortOption) {
        sortOption.sort(activeSourceItems)
    }

    val displayedFiles = remember(sortedFiles, searchQuery, deepSearchEnabled, deepSearchResults) {
        if (searchQuery.isBlank() || (deepSearchEnabled && deepSearchResults != null)) {
            sortedFiles
        } else {
            val q = searchQuery.trim()
            sortedFiles.filter { it.name.contains(q, ignoreCase = true) }
        }
    }

    val sortedSecondaryFiles = remember(secondaryFiles, sortOption) {
        sortOption.sort(secondaryFiles)
    }

    val showFab = selectedItems.isEmpty() && clipboard == null && browseMode is BrowseMode.Folder

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Controls Bar (Breadcrumbs & Actions)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 4.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    BreadcrumbBar(
                        currentPath = currentPath,
                        rootPath = rootPath,
                        browseMode = browseMode,
                        onNavigateToPath = {
                            selectedItems = emptySet()
                            onNavigateToPath(it)
                        }
                    )
                }

                IconButton(
                    onClick = {
                        isSearchActive = !isSearchActive
                        if (!isSearchActive) {
                            searchQuery = ""
                            deepSearchEnabled = false
                            onClearDeepSearch()
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = if (isSearchActive) palette.accentGlow else palette.textPrimary
                    )
                }

                IconButton(onClick = onToggleDualPane) {
                    Icon(
                        imageVector = Icons.Rounded.Splitscreen,
                        contentDescription = "Dual Pane",
                        tint = if (isDualPaneEnabled) palette.accentGlow else palette.textPrimary
                    )
                }

                IconButton(onClick = onOpenWebShare) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = "PC Web Share",
                        tint = palette.accentGlow
                    )
                }

                IconButton(onClick = onToggleGridView) {
                    Icon(
                        imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = "Toggle View",
                        tint = palette.textPrimary
                    )
                }

                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort",
                            tint = palette.textPrimary
                        )
                    }

                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        SortFieldItem(
                            label = "Name",
                            field = SortField.NAME,
                            sortOption = sortOption,
                            onClick = {
                                onSelectSortField(SortField.NAME)
                                showSortMenu = false
                            }
                        )
                        SortFieldItem(
                            label = "Date Modified",
                            field = SortField.DATE,
                            sortOption = sortOption,
                            onClick = {
                                onSelectSortField(SortField.DATE)
                                showSortMenu = false
                            }
                        )
                        SortFieldItem(
                            label = "Size",
                            field = SortField.SIZE,
                            sortOption = sortOption,
                            onClick = {
                                onSelectSortField(SortField.SIZE)
                                showSortMenu = false
                            }
                        )
                        SortFieldItem(
                            label = "Type",
                            field = SortField.TYPE,
                            sortOption = sortOption,
                            onClick = {
                                onSelectSortField(SortField.TYPE)
                                showSortMenu = false
                            }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text("Folders First") },
                            trailingIcon = {
                                if (sortOption.foldersFirst) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accentGlow)
                                }
                            },
                            onClick = {
                                onToggleFoldersFirst()
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            // Expandable Search Bar + Deep Search Chip
            AnimatedVisibility(
                visible = isSearchActive,
                enter = expandVertically(animationSpec = spring(dampingRatio = 0.84f)) + fadeIn(),
                exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.84f)) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.borderColor, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.accentGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.weight(1f),
                            textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                            singleLine = true,
                            cursorBrush = SolidColor(palette.accentGlow),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = if (deepSearchEnabled) "Search all subfolders..." else "Filter current view...",
                                        color = palette.textTertiary,
                                        fontSize = 14.sp
                                    )
                                }
                                innerTextField()
                            }
                        )
                        if (isSearchingDeep) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = palette.accentGlow
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = deepSearchEnabled,
                            onClick = { deepSearchEnabled = !deepSearchEnabled },
                            label = {
                                Text(
                                    text = if (deepSearchEnabled) "Subfolders Included" else "Include Subfolders",
                                    fontSize = 12.sp
                                )
                            }
                        )
                        if (searchQuery.isNotBlank()) {
                            Text(
                                text = "${displayedFiles.size} matches",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Main Content: Single-Pane or Dual-Pane
            if (isDualPaneEnabled) {
                DualPaneLayout(
                    modifier = Modifier.weight(1f),
                    leftPane = {
                        FileListContent(
                            items = displayedFiles,
                            isGridView = false,
                            selectedItems = selectedItems,
                            isLoading = isLoading,
                            emptyMessage = if (searchQuery.isNotBlank()) "No matches found" else "This folder is empty",
                            onItemClick = { item ->
                                if (selectedItems.isNotEmpty()) {
                                    selectedItems = toggleSelection(selectedItems, item)
                                } else {
                                    onFileClick(item)
                                }
                            },
                            onItemLongClick = { item ->
                                selectedItems = toggleSelection(selectedItems, item)
                            },
                            onItemInfoClick = { item -> inspectedItem = item }
                        )
                    },
                    rightPane = {
                        Column(modifier = Modifier.fillMaxSize()) {
                            BreadcrumbBar(
                                currentPath = secondaryPath,
                                rootPath = rootPath,
                                onNavigateToPath = onNavigateSecondaryPath
                            )
                            FileListContent(
                                items = sortedSecondaryFiles,
                                isGridView = false,
                                selectedItems = emptySet(),
                                isLoading = isLoadingSecondary,
                                onItemClick = { item ->
                                    if (item.isDirectory) {
                                        onNavigateSecondaryPath(item.path)
                                    } else {
                                        onFileClick(item)
                                    }
                                },
                                onItemLongClick = {},
                                onItemInfoClick = { item -> inspectedItem = item },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                )
            } else {
                FileListContent(
                    items = displayedFiles,
                    isGridView = isGridView,
                    selectedItems = selectedItems,
                    isLoading = isLoading,
                    emptyMessage = if (searchQuery.isNotBlank()) "No matches found" else "This folder is empty",
                    onItemClick = { item ->
                        if (selectedItems.isNotEmpty()) {
                            selectedItems = toggleSelection(selectedItems, item)
                        } else {
                            onFileClick(item)
                        }
                    },
                    onItemLongClick = { item ->
                        selectedItems = toggleSelection(selectedItems, item)
                    },
                    onItemInfoClick = { item -> inspectedItem = item },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Clipboard Paste Floating Dock
        AnimatedVisibility(
            visible = clipboard != null && selectedItems.isEmpty() && browseMode is BrowseMode.Folder,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
        ) {
            clipboard?.let { clip ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    customSurfaceColor = palette.surfaceElevated,
                    customBorderBrush = palette.borderFocusedBrush,
                    borderWidth = 1.5.dp,
                    elevation = GlassTokens.ElevationDock
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${clip.items.size} item(s) on clipboard",
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = if (clip.mode == ClipboardMode.COPY) "Ready to copy here" else "Ready to move here",
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Button(
                                        onClick = { onPasteClipboard(File(currentPath), ConflictResolution.KEEP_BOTH) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.accentGlow)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentPaste,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = Color.White
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Paste", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    IconButton(
                                        onClick = { showPasteOptions = true },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = "Paste Options",
                                            tint = palette.textPrimary
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showPasteOptions,
                                    onDismissRequest = { showPasteOptions = false }
                                ) {
                                    ConflictResolution.entries.forEach { res ->
                                        DropdownMenuItem(
                                            text = { Text("Paste (${res.label})") },
                                            onClick = {
                                                showPasteOptions = false
                                                onPasteClipboard(File(currentPath), res)
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = onClearClipboard, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = palette.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Multi-Selection Floating Action Bar
        AnimatedVisibility(
            visible = selectedItems.isNotEmpty(),
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 14.dp, end = 14.dp)
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                customSurfaceColor = palette.surfaceElevated,
                elevation = GlassTokens.ElevationDock
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { selectedItems = emptySet() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = palette.textPrimary)
                            }
                            Text(
                                text = "${selectedItems.size} selected",
                                color = palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    selectedItems = if (selectedItems.size == displayedFiles.size) {
                                        emptySet()
                                    } else {
                                        displayedFiles.toSet()
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.SelectAll, contentDescription = "Select All", tint = palette.accentGlow)
                            }
                            if (isDualPaneEnabled) {
                                IconButton(
                                    onClick = {
                                        onCopyToTargetFolder(selectedItems, File(secondaryPath))
                                        selectedItems = emptySet()
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy to Right Pane", tint = palette.accentGlow)
                                }
                                IconButton(
                                    onClick = {
                                        onMoveToTargetFolder(selectedItems, File(secondaryPath))
                                        selectedItems = emptySet()
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = "Move to Right Pane", tint = palette.accentGlow)
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        onStageClipboard(selectedItems, ClipboardMode.COPY)
                                        selectedItems = emptySet()
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = palette.textPrimary)
                                }
                                IconButton(
                                    onClick = {
                                        onStageClipboard(selectedItems, ClipboardMode.MOVE)
                                        selectedItems = emptySet()
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCut, contentDescription = "Cut", tint = palette.textPrimary)
                                }
                            }
                            if (selectedItems.size == 1) {
                                IconButton(
                                    onClick = { itemToRename = selectedItems.first() },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = palette.textPrimary)
                                }
                            } else {
                                IconButton(
                                    onClick = { showBatchRenameDialog = true },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Batch Rename", tint = palette.accentGlow)
                                }
                            }
                            IconButton(
                                onClick = {
                                    onCompressSelected(selectedItems.toList())
                                    selectedItems = emptySet()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.FolderZip, contentDescription = "Compress", tint = palette.textPrimary)
                            }
                            IconButton(
                                onClick = { onShareItems(selectedItems) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = palette.textPrimary)
                            }
                            IconButton(
                                onClick = {
                                    onDeleteSelected(selectedItems)
                                    selectedItems = emptySet()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = palette.dangerColor)
                            }
                        }
                    }
                }
            }
        }

        // Animated Floating Action Button (New Folder)
        AnimatedVisibility(
            visible = showFab,
            enter = scaleIn(spring(dampingRatio = 0.78f)) + fadeIn(),
            exit = scaleOut(tween(150)) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(bottom = 90.dp, end = 20.dp)
        ) {
            FloatingActionButton(
                onClick = { showNewFolderDialog = true },
                containerColor = palette.accentGlow,
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New Folder", tint = Color.White)
            }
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

        // File Details / Properties Bottom Sheet
        inspectedItem?.let { item ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val checksumForItem = activeChecksums?.takeIf { it.first == item.path }?.second
            val isComputingChecksum = activeChecksums?.first == item.path && checksumForItem == null

            ModalBottomSheet(
                onDismissRequest = {
                    inspectedItem = null
                    onClearChecksums()
                },
                sheetState = sheetState,
                containerColor = palette.surfaceElevated
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceGlass),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (item.isDirectory) Icons.Rounded.Folder else item.category.icon,
                                contentDescription = null,
                                tint = item.category.accentColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                color = palette.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (item.isDirectory) item.formattedSize else "${item.formattedSize} (${item.size} bytes)",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        customSurfaceColor = palette.surfaceGlass,
                        elevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DetailRow(label = "Path", value = item.path, onCopy = {
                                copyText(context, "Path", item.path)
                            })
                            if (item.formattedDate.isNotEmpty()) {
                                DetailRow(label = "Modified", value = item.formattedDate)
                            }
                            DetailRow(
                                label = "Type",
                                value = item.mimeType ?: if (item.isDirectory) "Directory" else item.extension.uppercase().ifEmpty { "Unknown" }
                            )
                        }
                    }

                    if (!item.isDirectory) {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            customSurfaceColor = palette.surfaceGlass,
                            elevation = 0.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = palette.accentGlow, modifier = Modifier.size(18.dp))
                                        Text("File Checksums", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    if (checksumForItem == null && !isComputingChecksum) {
                                        OutlinedButton(onClick = { onComputeChecksums(item) }) {
                                            Text("Calculate", fontSize = 12.sp)
                                        }
                                    } else if (isComputingChecksum) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accentGlow)
                                    }
                                }

                                checksumForItem?.let { sums ->
                                    DetailRow(label = "MD5", value = sums.md5, mono = true, onCopy = {
                                        copyText(context, "MD5", sums.md5)
                                    })
                                    DetailRow(label = "SHA-256", value = sums.sha256, mono = true, onCopy = {
                                        copyText(context, "SHA-256", sums.sha256)
                                    })
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                inspectedItem = null
                                onFileClick(item)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open")
                        }
                        OutlinedButton(
                            onClick = {
                                inspectedItem = null
                                itemToRename = item
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rename")
                        }
                        OutlinedButton(
                            onClick = {
                                inspectedItem = null
                                onShareItems(setOf(item))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }

        // ZIP Archive Inspector Sheet
        zipPreviewFile?.let { archive ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val totalUncompressed = remember(zipPreviewEntries) { zipPreviewEntries.sumOf { it.size } }

            ModalBottomSheet(
                onDismissRequest = onDismissZipPreview,
                sheetState = sheetState,
                containerColor = palette.surfaceElevated
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceGlass),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = Color(0xFFF97316))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = archive.name,
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isLoadingZipPreview) "Inspecting archive..."
                                else "${zipPreviewEntries.size} entries • ${StorageInfo.formatBytes(totalUncompressed)}",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    if (isLoadingZipPreview) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = palette.accentGlow)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(zipPreviewEntries, key = { it.name }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surfaceGlass)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = if (entry.isDirectory) Color(0xFFF59E0B) else palette.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = entry.name,
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!entry.isDirectory) {
                                        Text(
                                            text = StorageInfo.formatBytes(entry.size),
                                            color = palette.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onExtractZip(archive, false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Extract Here", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { onExtractZip(archive, true) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentGlow)
                        ) {
                            Text("Extract to Folder", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SortFieldItem(
    label: String,
    field: SortField,
    sortOption: SortOption,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val isSelected = sortOption.field == field
    DropdownMenuItem(
        text = { Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
        trailingIcon = {
            if (isSelected) {
                Icon(
                    imageVector = if (sortOption.direction == SortDirection.ASCENDING) {
                        Icons.Rounded.ArrowUpward
                    } else {
                        Icons.Rounded.ArrowDownward
                    },
                    contentDescription = null,
                    tint = palette.accentGlow,
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        onClick = onClick
    )
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    mono: Boolean = false,
    onCopy: (() -> Unit)? = null
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onCopy != null) it.clickable { onCopy() } else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = palette.textTertiary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = value,
                color = palette.textPrimary,
                fontSize = 12.sp,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
            )
        }
        if (onCopy != null) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy $label",
                tint = palette.accentGlow,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun toggleSelection(current: Set<FileItem>, item: FileItem): Set<FileItem> {
    return if (current.contains(item)) current - item else current + item
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
