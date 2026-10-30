package com.ymanager.app.ui.clean

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ymanager.app.core.designsystem.GlassCard
import com.ymanager.app.core.designsystem.GlassTokens
import com.ymanager.app.core.designsystem.LocalGlassPalette
import com.ymanager.app.core.model.FileItem
import com.ymanager.app.core.model.StorageInfo
import com.ymanager.app.data.cleaner.CleanScanResult

enum class ReviewType {
    WHATSAPP,
    DUPLICATES,
    LARGE_FILES,
    EMPTY_FOLDERS,
    OLD_DOWNLOADS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanScreen(
    scanResult: CleanScanResult?,
    isScanning: Boolean,
    onRefreshScan: () -> Unit,
    onCleanFiles: (List<FileItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    var activeReviewType by remember { mutableStateOf<ReviewType?>(null) }
    var selectedForDeletion by remember { mutableStateOf(setOf<FileItem>()) }

    val totalCleanable = remember(scanResult) {
        if (scanResult == null) 0L
        else scanResult.whatsappJunkTotalSize + scanResult.duplicateWastedSize + scanResult.oldDownloadsTotalSize
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 48.dp, bottom = 120.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Storage Cleaner",
                            color = palette.textPrimary,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Review suggestions • Zero auto-deletion",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }

                    IconButton(
                        onClick = onRefreshScan,
                        enabled = !isScanning,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceElevated)
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = palette.accentGlow,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Scan", tint = palette.textPrimary)
                        }
                    }
                }
            }

            // Total Cleanable Hero Card
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(GlassTokens.RadiusCard),
                    customSurfaceColor = GlassTokens.SolidSurfaceElevated,
                    elevation = GlassTokens.ElevationElevated
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF312E81)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFF818CF8),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = "Cleanable Space",
                                color = GlassTokens.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = if (isScanning) "Analyzing..." else StorageInfo.formatBytes(totalCleanable),
                            color = GlassTokens.TextPrimary,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Text(
                            text = "Safe-to-clean junk, duplicates and sent media",
                            color = GlassTokens.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (scanResult != null) {
                // WhatsApp Cleaner Card
                item {
                    CleanerActionCard(
                        title = "WhatsApp Sent Media",
                        subtitle = "${scanResult.whatsappJunkFiles.size} forwarded videos & voice notes",
                        sizeText = StorageInfo.formatBytes(scanResult.whatsappJunkTotalSize),
                        icon = Icons.Rounded.VideoLibrary,
                        accentColor = Color(0xFF25D366),
                        onClick = {
                            selectedForDeletion = scanResult.whatsappJunkFiles.toSet()
                            activeReviewType = ReviewType.WHATSAPP
                        }
                    )
                }

                // Duplicate Finder Card
                item {
                    CleanerActionCard(
                        title = "Duplicate Files",
                        subtitle = "${scanResult.duplicateGroups.size} groups of identical files",
                        sizeText = StorageInfo.formatBytes(scanResult.duplicateWastedSize),
                        icon = Icons.Rounded.ContentCopy,
                        accentColor = Color(0xFF8B5CF6),
                        onClick = {
                            // Safe-select: select all except the first/original in each group
                            selectedForDeletion = scanResult.duplicateGroups.flatMap { it.files.drop(1) }.toSet()
                            activeReviewType = ReviewType.DUPLICATES
                        }
                    )
                }

                // Large Files Card
                item {
                    CleanerActionCard(
                        title = "Large Files (>100 MB)",
                        subtitle = "${scanResult.largeFiles.size} files consuming heavy storage",
                        sizeText = StorageInfo.formatBytes(scanResult.largeFilesTotalSize),
                        icon = Icons.Rounded.FolderOpen,
                        accentColor = Color(0xFFF43F5E),
                        onClick = {
                            selectedForDeletion = emptySet()
                            activeReviewType = ReviewType.LARGE_FILES
                        }
                    )
                }

                // Empty Folders Card
                item {
                    CleanerActionCard(
                        title = "Empty Folders",
                        subtitle = "${scanResult.emptyFolders.size} useless empty directories",
                        sizeText = "${scanResult.emptyFolders.size} items",
                        icon = Icons.Rounded.Folder,
                        accentColor = Color(0xFFF59E0B),
                        onClick = {
                            selectedForDeletion = scanResult.emptyFolders.toSet()
                            activeReviewType = ReviewType.EMPTY_FOLDERS
                        }
                    )
                }
            }
        }

        // Review Bottom Sheet
        activeReviewType?.let { type ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val filesToReview = when (type) {
                ReviewType.WHATSAPP -> scanResult?.whatsappJunkFiles ?: emptyList()
                ReviewType.DUPLICATES -> scanResult?.duplicateGroups?.flatMap { it.files } ?: emptyList()
                ReviewType.LARGE_FILES -> scanResult?.largeFiles ?: emptyList()
                ReviewType.EMPTY_FOLDERS -> scanResult?.emptyFolders ?: emptyList()
                ReviewType.OLD_DOWNLOADS -> scanResult?.oldDownloads ?: emptyList()
            }

            ModalBottomSheet(
                onDismissRequest = { activeReviewType = null },
                sheetState = sheetState,
                containerColor = palette.backgroundBase
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Review & Clean",
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        TextButton(
                            onClick = {
                                selectedForDeletion = if (selectedForDeletion.size == filesToReview.size) {
                                    emptySet()
                                } else {
                                    filesToReview.toSet()
                                }
                            }
                        ) {
                            Text(
                                text = if (selectedForDeletion.size == filesToReview.size) "Deselect All" else "Select All",
                                color = palette.accentGlow,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filesToReview, key = { it.path }) { item ->
                            val isChecked = selectedForDeletion.contains(item)
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                onClick = {
                                    selectedForDeletion = if (isChecked) {
                                        selectedForDeletion - item
                                    } else {
                                        selectedForDeletion + item
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedForDeletion = if (checked) {
                                                selectedForDeletion + item
                                            } else {
                                                selectedForDeletion - item
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = palette.accentGlow)
                                    )

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            color = palette.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${item.formattedSize} • ${item.path}",
                                            color = palette.textSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            val itemsToDelete = selectedForDeletion.toList()
                            activeReviewType = null
                            if (itemsToDelete.isNotEmpty()) {
                                onCleanFiles(itemsToDelete)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                        enabled = selectedForDeletion.isNotEmpty()
                    ) {
                        Text(
                            text = "Move ${selectedForDeletion.size} items to Trash",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun CleanerActionCard(
    title: String,
    subtitle: String,
    sizeText: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        customSurfaceColor = GlassTokens.SolidSurface,
        elevation = GlassTokens.ElevationCard,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(GlassTokens.SolidSurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = GlassTokens.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = sizeText,
                    color = accentColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = GlassTokens.TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
