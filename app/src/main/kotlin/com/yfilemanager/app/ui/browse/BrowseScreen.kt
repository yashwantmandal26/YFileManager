package com.yfilemanager.app.ui.browse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.material.icons.rounded.Computer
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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.core.model.FileCategory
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
import com.yfilemanager.app.ui.components.FileRemovalDialog
import com.yfilemanager.app.ui.components.AnimatedSelectionPanel
import com.yfilemanager.app.ui.components.SelectionAction
import com.yfilemanager.app.ui.components.SelectionActionsPanel
import com.yfilemanager.app.ui.operations.BatchRenameDialog
import com.yfilemanager.app.ui.operations.NewFolderDialog
import com.yfilemanager.app.ui.operations.RenameDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
    secondarySortOption: SortOption = sortOption,
    onSelectSortField: (SortField) -> Unit,
    onToggleFoldersFirst: () -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateToPath: (String) -> Unit,
    onFileClick: (FileItem) -> Unit,
    onOpenWith: (FileItem) -> Unit,
    onStageClipboard: (Set<FileItem>, ClipboardMode) -> Unit,
    clipboard: ClipboardState?,
    onPasteClipboard: (File, ConflictResolution) -> Unit,
    onClearClipboard: () -> Unit,
    onDeleteSelected: (Set<FileItem>, onConfirmed: () -> Unit) -> Unit,
    onRenameItem: (FileItem, String) -> Unit,
    onBatchRename: (Map<FileItem, String>) -> Unit = {},
    onCompressSelected: (List<FileItem>) -> Unit = {},
    onOpenWebShare: () -> Unit = {},
    onCreateFolder: (String) -> Unit,
    onShareItems: (Set<FileItem>) -> Unit,
    onShareWithPc: (Set<FileItem>) -> Unit,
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
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current

    var selectedItems by remember { mutableStateOf(setOf<FileItem>()) }
    var selectionFromSecondary by remember { mutableStateOf(false) }
    var pendingTransfer by remember { mutableStateOf<SplitTransfer?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showBrowseMenu by remember { mutableStateOf(false) }
    var showPasteOptions by remember { mutableStateOf(false) }
    var replacePasteTarget by remember { mutableStateOf<File?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var itemToRename by remember { mutableStateOf<FileItem?>(null) }
    var inspectedItem by remember { mutableStateOf<FileItem?>(null) }

    var isSearchActive by rememberSaveable { mutableStateOf(initialSearchActive) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var deepSearchEnabled by rememberSaveable { mutableStateOf(initialSearchActive) }
    var requestSearchFocus by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val isRecent = browseMode == BrowseMode.Category(FileCategory.RECENT)
    val searchSubfolders = deepSearchEnabled && !isRecent

    LaunchedEffect(isActive, initialSearchActive) {
        if (isActive && initialSearchActive) {
            isSearchActive = true
            deepSearchEnabled = true
            requestSearchFocus = true
            onConsumeInitialSearch()
        }
    }

    LaunchedEffect(searchQuery, searchSubfolders, isSearchActive, currentPath, browseMode, isActive) {
        if (!isActive) return@LaunchedEffect
        if (isSearchActive && searchSubfolders && searchQuery.trim().length >= 2) {
            delay(280)
            onRunDeepSearch(searchQuery)
        } else {
            onClearDeepSearch()
        }
    }

    LaunchedEffect(currentPath, browseMode) {
        if (!selectionFromSecondary) selectedItems = emptySet()
    }
    LaunchedEffect(secondaryPath, isDualPaneEnabled) {
        if (selectionFromSecondary) selectedItems = emptySet()
        if (!isDualPaneEnabled) pendingTransfer = null
    }

    fun goBack() {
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
            else -> onNavigateUp()
        }
    }

    BackHandler(
        enabled = isActive &&
            (inspectedItem != null || zipPreviewFile != null || selectedItems.isNotEmpty() || isSearchActive),
        onBack = ::goBack
    )

    val deepResults = deepSearchResults.takeIf { searchSubfolders }
    val primaryDisplay = rememberVisibleFiles(
        items = deepResults ?: files,
        sort = sortOption,
        query = if (deepResults == null) searchQuery.trim() else "",
        useDateAdded = isRecent && deepResults == null
    )
    val secondaryDisplay = if (isDualPaneEnabled) rememberVisibleFiles(secondaryFiles, secondarySortOption) else emptyList()
    val displayedFiles = primaryDisplay.orEmpty()
    val sortedSecondaryFiles = secondaryDisplay.orEmpty()

    val primaryFolderPath = currentPath.takeIf { browseMode is BrowseMode.Folder }
    val selectionFiles = if (selectionFromSecondary) sortedSecondaryFiles else displayedFiles
    val selectionBottomPadding = if (selectedItems.isNotEmpty()) 264.dp else null
    val selectionDestination = if (selectionFromSecondary) primaryFolderPath else secondaryPath
    val acceptTransfer: (SplitTransfer) -> Unit = { pendingTransfer = it }

    fun selectItem(item: FileItem, inSecondaryPane: Boolean) {
        if (selectionFromSecondary != inSecondaryPane) {
            selectedItems = emptySet()
            selectionFromSecondary = inSecondaryPane
        }
        selectedItems = toggleSelection(selectedItems, item)
    }

    val showFab = selectedItems.isEmpty() && clipboard == null && browseMode is BrowseMode.Folder
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = ::goBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = palette.textPrimary)
                }
                Text(
                    text = if (isDualPaneEnabled) "Split view" else "Browse",
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = {
                        isSearchActive = !isSearchActive
                        if (isSearchActive) {
                            requestSearchFocus = true
                        } else {
                            searchQuery = ""
                            deepSearchEnabled = false
                            onClearDeepSearch()
                        }
                    }
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        if (isSearchActive) "Close search" else "Search",
                        tint = if (isSearchActive) palette.accentOnContainer else palette.textPrimary
                    )
                }
                Box {
                    IconButton(onClick = { showBrowseMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, "Browse options", tint = palette.textPrimary)
                    }
                    DropdownMenu(expanded = showBrowseMenu, onDismissRequest = { showBrowseMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (isDualPaneEnabled) "Close split view" else "Open split view") },
                            leadingIcon = { Icon(Icons.Rounded.Splitscreen, null) },
                            onClick = {
                                showBrowseMenu = false
                                onToggleDualPane()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("PC Web Share") },
                            leadingIcon = { Icon(Icons.Rounded.Wifi, null) },
                            onClick = {
                                showBrowseMenu = false
                                onOpenWebShare()
                            }
                        )
                        if (primaryFolderPath != null) {
                            DropdownMenuItem(
                                text = { Text(if (isDualPaneEnabled) "New folder in first pane" else "New folder") },
                                leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                onClick = {
                                    showBrowseMenu = false
                                    showNewFolderDialog = true
                                }
                            )
                        }
                    }
                }
            }

            if (!isDualPaneEnabled) {
                BreadcrumbBar(
                    currentPath = currentPath,
                    rootPath = rootPath,
                    browseMode = browseMode,
                    onNavigateToPath = onNavigateToPath
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, null, modifier = Modifier.size(18.dp),
                            tint = palette.textSecondary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = sortOption.field.browseLabel(isRecent),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(Icons.Rounded.ArrowDropDown, "Sort by", tint = palette.textSecondary)
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortField.entries.forEach { field ->
                            SortFieldItem(field.browseLabel(isRecent), field, sortOption) {
                                onSelectSortField(field)
                                showSortMenu = false
                            }
                        }
                        if (!isRecent) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Folders first") },
                                trailingIcon = {
                                    if (sortOption.foldersFirst) {
                                        Icon(Icons.Rounded.Check, null, tint = palette.accentGlow)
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
                val ascending = sortOption.direction == SortDirection.ASCENDING
                IconButton(onClick = { onSelectSortField(sortOption.field) }) {
                    Icon(
                        if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        if (ascending) "Sort descending" else "Sort ascending",
                        tint = palette.textSecondary
                    )
                }
                if (!isDualPaneEnabled) {
                    IconButton(onClick = onToggleGridView) {
                        Icon(
                            if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            if (isGridView) "Switch to list" else "Switch to grid",
                            tint = palette.textSecondary
                        )
                    }
                }
            }

            // Expandable Search Bar + Deep Search Chip
            AnimatedVisibility(
                visible = isSearchActive,
                enter = expandVertically(tween(MotionTokens.Enter), expandFrom = Alignment.Top) +
                    fadeIn(tween(MotionTokens.Enter)),
                exit = shrinkVertically(tween(MotionTokens.Exit), shrinkTowards = Alignment.Top) +
                    fadeOut(tween(MotionTokens.Exit))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LaunchedEffect(isActive, requestSearchFocus) {
                        if (isActive && requestSearchFocus) {
                            searchFocusRequester.requestFocus()
                            requestSearchFocus = false
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.searchSurface)
                            .border(1.dp, palette.borderColor, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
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
                            modifier = Modifier.weight(1f).focusRequester(searchFocusRequester),
                            textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                            singleLine = true,
                            cursorBrush = SolidColor(palette.accentGlow),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = when {
                                            isRecent -> "Filter recent files..."
                                            searchSubfolders -> "Search all subfolders..."
                                            else -> "Filter current view..."
                                        },
                                        color = palette.textSecondary,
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
                                modifier = Modifier.size(40.dp)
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
                        if (!isRecent) {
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
                        }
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

            val emptyMessage = when {
                searchQuery.isNotBlank() -> "No matches found"
                isRecent -> "No recently added files"
                else -> "This folder is empty"
            }
            if (isDualPaneEnabled) {
                Text(
                    if (primaryFolderPath == secondaryPath) {
                        "Open a different folder in each pane to transfer files"
                    } else {
                        "Hold a grip and drag to the other folder"
                    },
                    modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                val selectionDockVisible = selectedItems.isNotEmpty() || clipboard != null
                DualPaneLayout(
                    modifier = Modifier.weight(1f).navigationBarsPadding()
                        .padding(bottom = if (selectionDockVisible) 148.dp else 82.dp),
                    primaryPane = {
                        SplitFolderPane(false, primaryFolderPath, acceptTransfer) {
                            BreadcrumbBar(
                                currentPath = currentPath,
                                rootPath = rootPath,
                                browseMode = browseMode,
                                onNavigateToPath = onNavigateToPath
                            )
                            key(currentPath, browseMode) {
                                FileListContent(
                                    items = displayedFiles,
                                    isGridView = false,
                                    selectedItems = if (selectionFromSecondary) emptySet() else selectedItems,
                                    isLoading = isLoading || primaryDisplay == null,
                                    emptyMessage = emptyMessage,
                                    onItemClick = { item ->
                                        if (!selectionFromSecondary && selectedItems.isNotEmpty()) {
                                            selectItem(item, inSecondaryPane = false)
                                        } else {
                                            onFileClick(item)
                                        }
                                    },
                                    onItemLongClick = { selectItem(it, inSecondaryPane = false) },
                                    onItemInfoClick = { inspectedItem = it },
                                    compactList = true,
                                    bottomContentPadding = selectionBottomPadding,
                                    showDateAdded = isRecent,
                                    trailingContent = { item ->
                                        val items = if (!selectionFromSecondary && item in selectedItems) {
                                            selectedItems
                                        } else {
                                            setOf(item)
                                        }
                                        SplitTransferHandle(items, false, secondaryPath, acceptTransfer)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    },
                    secondaryPane = {
                        SplitFolderPane(true, secondaryPath, acceptTransfer) {
                            BreadcrumbBar(
                                currentPath = secondaryPath,
                                rootPath = rootPath,
                                onNavigateToPath = onNavigateSecondaryPath
                            )
                            key(secondaryPath) {
                                FileListContent(
                                    items = sortedSecondaryFiles,
                                    isGridView = false,
                                    selectedItems = if (selectionFromSecondary) selectedItems else emptySet(),
                                    isLoading = isLoadingSecondary || secondaryDisplay == null,
                                    onItemClick = { item ->
                                        when {
                                            selectionFromSecondary && selectedItems.isNotEmpty() ->
                                                selectItem(item, inSecondaryPane = true)
                                            item.isDirectory -> onNavigateSecondaryPath(item.path)
                                            else -> onFileClick(item)
                                        }
                                    },
                                    onItemLongClick = { selectItem(it, inSecondaryPane = true) },
                                    onItemInfoClick = { inspectedItem = it },
                                    compactList = true,
                                    bottomContentPadding = selectionBottomPadding,
                                    trailingContent = { item ->
                                        val items = if (selectionFromSecondary && item in selectedItems) {
                                            selectedItems
                                        } else {
                                            setOf(item)
                                        }
                                        SplitTransferHandle(items, true, primaryFolderPath, acceptTransfer)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                )
            } else {
                FileListContent(
                    items = displayedFiles,
                    isGridView = isGridView,
                    selectedItems = selectedItems,
                    isLoading = isLoading || primaryDisplay == null,
                    emptyMessage = emptyMessage,
                    onItemClick = { item ->
                        if (selectedItems.isNotEmpty()) {
                            selectItem(item, inSecondaryPane = false)
                        } else {
                            onFileClick(item)
                        }
                    },
                    onItemLongClick = { selectItem(it, inSecondaryPane = false) },
                    onItemInfoClick = { inspectedItem = it },
                    showDateAdded = isRecent,
                    directoryPath = currentPath,
                    bottomContentPadding = selectionBottomPadding,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Clipboard Paste Floating Dock
        AnimatedVisibility(
            visible = clipboard != null && selectedItems.isEmpty() && browseMode is BrowseMode.Folder,
            enter = MotionTokens.panelEnter(),
            exit = MotionTokens.panelExit(),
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
                                                    val target = File(currentPath)
                                                    if (res == ConflictResolution.REPLACE) {
                                                        replacePasteTarget = target
                                                    } else {
                                                        onPasteClipboard(target, res)
                                                    }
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
        AnimatedSelectionPanel(
            selection = selectedItems,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 14.dp, end = 14.dp)
        ) { selection ->
            val single = selection.singleOrNull()
            val transferDestination = selectionDestination?.takeIf {
                isDualPaneEnabled && canTransferTo(selection, it)
            }
            val actions = buildList {
                if (single != null && !single.isDirectory) {
                    add(SelectionAction("Open with", Icons.AutoMirrored.Rounded.OpenInNew) {
                        selectedItems = emptySet()
                        onOpenWith(single)
                    })
                }
                add(SelectionAction("Share", Icons.Rounded.Share) { onShareItems(selection) })
                add(SelectionAction("Share with PC", Icons.Rounded.Computer) { onShareWithPc(selection) })
                if (single != null) {
                    add(SelectionAction("Rename", Icons.Rounded.Edit) { itemToRename = single })
                } else {
                    add(SelectionAction("Batch rename", Icons.Rounded.DriveFileRenameOutline) {
                        showBatchRenameDialog = true
                    })
                }
                if (transferDestination != null) {
                    add(SelectionAction("Transfer", Icons.AutoMirrored.Rounded.DriveFileMove) {
                        acceptTransfer(SplitTransfer(selection, File(transferDestination)))
                    })
                } else {
                    add(SelectionAction("Copy", Icons.Rounded.ContentCopy) {
                        onStageClipboard(selection, ClipboardMode.COPY)
                        selectedItems = emptySet()
                    })
                    add(SelectionAction("Cut", Icons.Rounded.ContentCut) {
                        onStageClipboard(selection, ClipboardMode.MOVE)
                        selectedItems = emptySet()
                    })
                }
                add(SelectionAction("Compress", Icons.Rounded.FolderZip) {
                    onCompressSelected(selection.toList())
                    selectedItems = emptySet()
                })
                add(SelectionAction("Recycle Bin", Icons.Rounded.Delete, destructive = true) {
                    onDeleteSelected(selection) { selectedItems = emptySet() }
                })
            }
            SelectionActionsPanel(
                title = single?.name ?: "${selection.size} selected",
                actions = actions,
                onSelectAll = if (selectionFiles.any { it !in selectedItems }) {
                    { selectedItems = selectedItems + selectionFiles }
                } else null,
                onClear = { selectedItems = emptySet() },
                enabled = selectedItems.isNotEmpty()
            )
        }

        // Animated Floating Action Button (New Folder)
        AnimatedVisibility(
            visible = showFab && !isDualPaneEnabled,
            enter = scaleIn(tween(MotionTokens.Enter), initialScale = 0.9f) + fadeIn(tween(MotionTokens.Enter)),
            exit = scaleOut(tween(MotionTokens.Exit), targetScale = 0.9f) + fadeOut(tween(MotionTokens.Exit)),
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

        pendingTransfer?.let { transfer ->
            SplitTransferDialog(
                transfer = transfer,
                rootPath = rootPath,
                onCopy = {
                    pendingTransfer = null
                    selectedItems = emptySet()
                    onCopyToTargetFolder(transfer.items, transfer.target)
                },
                onMove = {
                    pendingTransfer = null
                    selectedItems = emptySet()
                    onMoveToTargetFolder(transfer.items, transfer.target)
                },
                onDismiss = { pendingTransfer = null }
            )
        }

        // Dialogs
        replacePasteTarget?.let { target ->
            FileRemovalDialog(
                title = "Replace existing items?",
                message = "Items with matching names in \"${target.name}\" will be replaced.",
                action = "Paste and replace",
                onConfirm = {
                    replacePasteTarget = null
                    onPasteClipboard(target, ConflictResolution.REPLACE)
                },
                onDismiss = { replacePasteTarget = null }
            )
        }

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
        zipPreviewFile?.takeIf { isActive }?.let { archive ->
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
private fun rememberVisibleFiles(
    items: List<FileItem>,
    sort: SortOption,
    query: String = "",
    useDateAdded: Boolean = false
): List<FileItem>? {
    fun buildList(): List<FileItem> {
        val matches = if (query.isEmpty()) items else items.filter { it.name.contains(query, ignoreCase = true) }
        return sort.sort(matches, useDateAdded)
    }

    if (items.size <= 128) return remember(items, sort, query, useDateAdded) { buildList() }

    var result by remember(items, sort, query, useDateAdded) { mutableStateOf<List<FileItem>?>(null) }
    LaunchedEffect(items, sort, query, useDateAdded) {
        result = withContext(Dispatchers.Default) { buildList() }
    }
    return result
}

private fun SortField.browseLabel(isRecent: Boolean): String = when (this) {
    SortField.NAME -> "Name"
    SortField.DATE -> if (isRecent) "Date added" else "Date modified"
    SortField.SIZE -> "Size"
    SortField.TYPE -> "Type"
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
