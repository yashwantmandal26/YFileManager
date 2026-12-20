package com.yfilemanager.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.R
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo
import com.yfilemanager.app.ui.components.FileThumbnail
import com.yfilemanager.app.ui.components.AnimatedSelectionPanel
import com.yfilemanager.app.ui.components.SelectionAction
import com.yfilemanager.app.ui.components.SelectionActionsPanel
import com.yfilemanager.app.ui.operations.RenameDialog

@Composable
fun HomeScreen(
    storageInfo: StorageInfo,
    recentFiles: List<FileItem>?,
    isRefreshingRecents: Boolean,
    onRefreshRecents: () -> Unit,
    onCategoryClick: (FileCategory) -> Unit,
    onFileClick: (FileItem) -> Unit,
    onOpenWith: (FileItem) -> Unit,
    onRenameFile: (FileItem, String) -> Unit,
    onShareFiles: (Set<FileItem>) -> Unit,
    onShareWithPc: (Set<FileItem>) -> Unit,
    onTrashFiles: (Set<FileItem>, onConfirmed: () -> Unit) -> Unit,
    onSearchClick: () -> Unit,
    onStorageClick: () -> Unit,
    onOpenWebShare: () -> Unit,
    onSplitClick: () -> Unit,
    onCleanClick: () -> Unit,
    onTrashClick: () -> Unit,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    var selectedFiles by remember { mutableStateOf(emptySet<FileItem>()) }
    var recentFileToRename by remember { mutableStateOf<FileItem?>(null) }
    val visibleRecents = recentFiles.orEmpty()
    LaunchedEffect(recentFiles) {
        if (selectedFiles.isNotEmpty()) {
            val selectedPaths = selectedFiles.mapTo(hashSetOf()) { it.path }
            selectedFiles = visibleRecents.filterTo(linkedSetOf()) { it.path in selectedPaths }
        }
    }

    fun toggleSelection(file: FileItem) {
        selectedFiles = if (file in selectedFiles) selectedFiles - file else selectedFiles + file
    }

    BackHandler(isActive && selectedFiles.isNotEmpty()) { selectedFiles = emptySet() }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = if (selectedFiles.isEmpty()) 120.dp else 264.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(40.dp).background(Color(0xFF19163A), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painterResource(R.drawable.ic_launcher_foreground), null, tint = Color.Unspecified,
                                modifier = Modifier.size(48.dp))
                        }
                        Text(
                            text = "YFileManager",
                            color = palette.textPrimary,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.7).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onSplitClick) {
                        Icon(Icons.Rounded.Splitscreen, "Open split view", tint = palette.accentGlow)
                    }
                }
            }
            item(key = "search") {
                Surface(
                    onClick = onSearchClick,
                    shape = RoundedCornerShape(16.dp),
                    color = palette.searchSurface,
                    border = BorderStroke(1.dp, palette.borderColor),
                    shadowElevation = if (palette.isDark) 0.dp else 3.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accentOnContainer)
                        Text("Search files", color = palette.textSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            item(key = "categories") {
                CategoryGrid(onCategoryClick = onCategoryClick)
            }
            item(key = "recent") {
                RecentFilesCard(
                    files = recentFiles,
                    isRefreshing = isRefreshingRecents,
                    onRefresh = onRefreshRecents,
                    onViewAll = { onCategoryClick(FileCategory.RECENT) },
                    selectedFiles = selectedFiles,
                    onFileClick = { if (selectedFiles.isEmpty()) onFileClick(it) else toggleSelection(it) },
                    onFileLongClick = ::toggleSelection
                )
            }
            item(key = "storage") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeSectionTitle("Storage")
                    Surface(
                        onClick = onStorageClick,
                        shape = RoundedCornerShape(20.dp),
                        color = palette.surfaceGlass,
                        border = BorderStroke(1.dp, palette.borderColor)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = palette.accentGlow)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Internal storage", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                                    if (storageInfo.totalBytes > 0) {
                                        Text(
                                            "${storageInfo.formattedUsed} of ${storageInfo.formattedTotal} used",
                                            color = palette.textSecondary,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                HomeChevron()
                            }
                            if (storageInfo.totalBytes > 0) {
                                LinearProgressIndicator(
                                    progress = { storageInfo.usedPercentage },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                    color = palette.accentGlow,
                                    trackColor = palette.surfaceElevated,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                            }
                        }
                    }
                }
            }
            item(key = "utilities") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HomeSectionTitle("Utilities")
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .background(palette.surfaceGlass)
                            .border(1.dp, palette.borderColor, RoundedCornerShape(20.dp))
                    ) {
                        HomeShortcut("Manage storage", Icons.Rounded.Storage, onCleanClick)
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = palette.borderColor)
                        HomeShortcut("PC Web Share", Icons.Rounded.Wifi, onOpenWebShare)
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = palette.borderColor)
                        HomeShortcut("Recycle bin", Icons.Rounded.DeleteOutline, onTrashClick)
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = palette.borderColor)
                        HomeShortcut("Archives", FileCategory.ARCHIVES.icon) { onCategoryClick(FileCategory.ARCHIVES) }
                    }
                }
            }
        }
        AnimatedSelectionPanel(
            selection = selectedFiles,
            modifier = Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding().padding(bottom = 86.dp, start = 14.dp, end = 14.dp)
                .widthIn(max = 680.dp)
        ) { selection ->
            val single = selection.singleOrNull()
            val actions = buildList {
                if (single != null) {
                    add(SelectionAction("Open with", Icons.AutoMirrored.Rounded.OpenInNew) {
                        selectedFiles = emptySet()
                        onOpenWith(single)
                    })
                }
                add(SelectionAction("Share", Icons.Rounded.Share) { onShareFiles(selection) })
                add(SelectionAction("Share with PC", Icons.Rounded.Computer) { onShareWithPc(selection) })
                if (single != null) {
                    add(SelectionAction("Rename", Icons.Rounded.Edit) { recentFileToRename = single })
                }
                add(SelectionAction("Recycle Bin", Icons.Rounded.DeleteOutline, destructive = true) {
                    onTrashFiles(selection) { selectedFiles = emptySet() }
                })
            }
            SelectionActionsPanel(
                title = single?.name ?: "${selection.size} selected",
                actions = actions,
                onSelectAll = if (visibleRecents.any { it !in selectedFiles }) {
                    { selectedFiles = selectedFiles + visibleRecents }
                } else null,
                onClear = { selectedFiles = emptySet() },
                enabled = selectedFiles.isNotEmpty()
            )
        }
    }

    recentFileToRename?.let { file ->
        RenameDialog(
            initialName = file.name,
            onDismiss = { recentFileToRename = null },
            onConfirm = { name ->
                recentFileToRename = null
                selectedFiles = emptySet()
                onRenameFile(file, name)
            }
        )
    }
}

@Composable
private fun RecentFilesCard(
    files: List<FileItem>?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onViewAll: () -> Unit,
    selectedFiles: Set<FileItem>,
    onFileClick: (FileItem) -> Unit,
    onFileLongClick: (FileItem) -> Unit
) {
    val palette = LocalGlassPalette.current
    val sectionShape = RoundedCornerShape(20.dp)
    val recentTileWidth = 116.dp
    val previewShape = RoundedCornerShape(12.dp)
    val previewSizePx = with(LocalDensity.current) { recentTileWidth.roundToPx() }.coerceAtMost(480)
    Column(
        modifier = Modifier.fillMaxWidth().clip(sectionShape).background(palette.surfaceGlass)
            .border(1.dp, palette.borderColor, sectionShape).padding(top = 6.dp, bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Recently added",
                modifier = Modifier.weight(1f),
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp
            )
            TextButton(onClick = onViewAll, enabled = !files.isNullOrEmpty()) {
                Text("View all", color = if (files.isNullOrEmpty()) palette.textTertiary else palette.accentOnContainer)
            }
            IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                if (isRefreshing && files != null) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = palette.accentGlow,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh recent files", tint = palette.textSecondary)
                }
            }
        }
        when {
            files == null -> CircularProgressIndicator(
                modifier = Modifier.padding(start = 16.dp, top = 4.dp).size(22.dp),
                color = palette.accentGlow,
                strokeWidth = 2.dp
            )
            files.isEmpty() -> Text(
                "New files will show up here",
                modifier = Modifier.padding(horizontal = 16.dp),
                color = palette.textSecondary,
                fontSize = 13.sp
            )
            else -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(files, key = { it.path }) { file ->
                    val isSelected = file in selectedFiles
                    val selectionBorder by animateColorAsState(
                        if (isSelected) palette.accentGlow else Color.Transparent,
                        tween(MotionTokens.Feedback),
                        label = "Recent file selection"
                    )
                    Column(
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(MotionTokens.Enter), fadeOutSpec = tween(MotionTokens.Exit)
                        ).width(recentTileWidth).clip(previewShape)
                            .semantics { selected = isSelected }
                            .combinedClickable(
                                role = Role.Button,
                                onLongClickLabel = "File actions",
                                onClick = { onFileClick(file) },
                                onLongClick = { onFileLongClick(file) }
                            ),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(88.dp)
                                .border(2.dp, selectionBorder, previewShape)
                                .clip(previewShape).background(palette.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            FileThumbnail(file, targetSizePx = previewSizePx, iconSizeDp = 36)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = isSelected,
                                enter = fadeIn(tween(MotionTokens.Feedback)),
                                exit = fadeOut(tween(MotionTokens.Feedback)),
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle, null, tint = palette.accentGlow,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            file.name,
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 17.sp,
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            file.formattedSize,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 3.dp),
        color = LocalGlassPalette.current.textSecondary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp
    )
}

@Composable
private fun HomeShortcut(title: String, icon: ImageVector, onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.accentGlow)
        Text(title, modifier = Modifier.weight(1f), color = palette.textPrimary, fontWeight = FontWeight.Medium)
        HomeChevron()
    }
}

@Composable
private fun HomeChevron() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = LocalGlassPalette.current.textSecondary
    )
}
