package com.yfilemanager.app.ui.clean

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.GlassTokens
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo
import com.yfilemanager.app.data.cleaner.CategoryCleanupResult
import com.yfilemanager.app.data.cleaner.CleanScanResult
import com.yfilemanager.app.data.cleaner.CleanupBucket
import com.yfilemanager.app.data.cleaner.CleanupCategory
import com.yfilemanager.app.data.cleaner.CleanupScanState
import com.yfilemanager.app.data.cleaner.CompressionMode
import com.yfilemanager.app.data.cleaner.CompressibleImageCandidate
import com.yfilemanager.app.data.cleaner.DryRunResult
import com.yfilemanager.app.data.cleaner.DuplicateGroup
import com.yfilemanager.app.data.cleaner.ScanStatus
import com.yfilemanager.app.data.cleaner.SimilarImageGroup

enum class ReviewType {
    WHATSAPP,
    DUPLICATES,
    LARGE_FILES,
    EMPTY_FOLDERS,
    OLD_DOWNLOADS
}

private enum class CleanTab(val title: String, val category: CleanupCategory?) {
    OVERVIEW("Overview", null),
    IMAGES("Images", CleanupCategory.IMAGES),
    VIDEOS("Videos", CleanupCategory.VIDEOS),
    DOCUMENTS("Docs", CleanupCategory.DOCUMENTS),
    MISC("Misc", CleanupCategory.MISCELLANEOUS)
}

private data class ActiveReviewSheet(
    val title: String,
    val items: List<FileItem>,
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val similarGroups: List<SimilarImageGroup> = emptyList()
)

@Composable
fun CleanScreen(
    scanResult: CleanScanResult?,
    isScanning: Boolean,
    onRefreshScan: () -> Unit,
    onCleanFiles: (List<FileItem>, onConfirmed: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    cleanupScanState: CleanupScanState = CleanupScanState(),
    compressorCandidates: List<CompressibleImageCandidate> = emptyList(),
    isScanningCompressor: Boolean = false,
    dryRunResults: Map<String, DryRunResult> = emptyMap(),
    isMeasuringDryRun: Boolean = false,
    compressionMode: CompressionMode = CompressionMode.VISUALLY_LOSSLESS,
    compressionQuality: Int = 84,
    onOpenCompressor: () -> Unit = {},
    onMeasureDryRun: (List<CompressibleImageCandidate>) -> Unit = {},
    onCompressImages: (List<FileItem>) -> Unit = {},
    onCompressionModeChange: (CompressionMode) -> Unit = {},
    onCompressionQualityChange: (Int) -> Unit = {}
) {
    val palette = LocalGlassPalette.current
    var selectedTab by remember { mutableStateOf(CleanTab.OVERVIEW) }
    var activeReviewSheet by remember { mutableStateOf<ActiveReviewSheet?>(null) }
    var selectedForDeletion by remember { mutableStateOf(setOf<FileItem>()) }
    var showCompressorSheet by remember { mutableStateOf(false) }

    val effectiveLegacy = cleanupScanState.legacyResult ?: scanResult
    val totalCleanable = remember(cleanupScanState, effectiveLegacy) {
        when {
            cleanupScanState.categories.isNotEmpty() -> cleanupScanState.totalReclaimableBytes
            effectiveLegacy != null -> effectiveLegacy.whatsappJunkTotalSize + effectiveLegacy.duplicateWastedSize + effectiveLegacy.oldDownloadsTotalSize
            else -> 0L
        }
    }

    val isActivelyScanning = isScanning ||
        cleanupScanState.status == ScanStatus.SCANNING ||
        cleanupScanState.status == ScanStatus.PARTIAL

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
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
                        enabled = !isActivelyScanning,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.surfaceElevated)
                    ) {
                        if (isActivelyScanning) {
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

            item(key = "hero") {
                val smoothProgress by animateFloatAsState(
                    targetValue = cleanupScanState.progress.fraction.coerceIn(0f, 1f),
                    animationSpec = tween(MotionTokens.Progress),
                    label = "CleanScanProgress"
                )

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(GlassTokens.RadiusCard),
                    customSurfaceColor = palette.surfaceElevated,
                    elevation = GlassTokens.ElevationElevated
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.accentOnContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = "Cleanable Space",
                                color = palette.textSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = if (isActivelyScanning && totalCleanable == 0L) {
                                "Analyzing..."
                            } else {
                                StorageInfo.formatBytes(totalCleanable)
                            },
                            color = palette.textPrimary,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Text(
                            text = if (isActivelyScanning && cleanupScanState.progress.stageLabel.isNotEmpty()) {
                                cleanupScanState.progress.stageLabel
                            } else {
                                "Safe-to-clean junk, duplicates and sent media"
                            },
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )

                        AnimatedVisibility(visible = isActivelyScanning) {
                            Column {
                                Spacer(modifier = Modifier.height(12.dp))
                                LinearProgressIndicator(
                                    progress = { smoothProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = palette.accentGlow,
                                    trackColor = palette.surfaceGlass,
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }

            // Category Pill Tabs
            item(key = "category_tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CleanTab.entries.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) palette.accentGlow else palette.surfaceGlass,
                            animationSpec = tween(MotionTokens.Feedback),
                            label = "CleanTabBg"
                        )
                        val borderColor by animateColorAsState(
                            targetValue = if (isSelected) palette.accentGlow else palette.borderColor,
                            animationSpec = tween(MotionTokens.Feedback),
                            label = "CleanTabBorder"
                        )
                        val catResult = tab.category?.let { cleanupScanState.categories[it] }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(bg)
                                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                                .clickable { selectedTab = tab }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tab.title,
                                color = if (isSelected) Color.White else palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (catResult != null && catResult.buckets.isNotEmpty()) {
                                Text(
                                    text = StorageInfo.formatBytes(catResult.totalReclaimableBytes),
                                    color = if (isSelected) Color.White.copy(alpha = 0.85f) else palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            item(key = "tab_content") {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = { fadeIn(tween(MotionTokens.Enter)) togetherWith fadeOut(tween(MotionTokens.Exit)) },
                    label = "CleanTabBody"
                ) { tab ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (tab == CleanTab.OVERVIEW) {
                            // Category Summary Cards (Partial + Completed)
                            if (cleanupScanState.categories.isNotEmpty()) {
                                CleanupCategory.entries.forEach { cat ->
                                    val catResult = cleanupScanState.categories[cat]
                                    if (catResult != null) {
                                        CategorySummaryCard(
                                            category = cat,
                                            result = catResult,
                                            onClick = {
                                                selectedTab = CleanTab.entries.first { it.category == cat }
                                            }
                                        )
                                    }
                                }
                            }

                            // Legacy Quick Review Cards preserved 100%
                            if (effectiveLegacy != null) {
                                Text(
                                    text = "Quick Cleanup",
                                    color = palette.accentGlow,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                )

                                CleanerActionCard(
                                    title = "WhatsApp Sent Media",
                                    subtitle = "${effectiveLegacy.whatsappJunkFiles.size} forwarded videos & voice notes",
                                    sizeText = StorageInfo.formatBytes(effectiveLegacy.whatsappJunkTotalSize),
                                    icon = Icons.Rounded.VideoLibrary,
                                    accentColor = Color(0xFF25D366),
                                    onClick = {
                                        selectedForDeletion = effectiveLegacy.whatsappJunkFiles.toSet()
                                        activeReviewSheet = ActiveReviewSheet(
                                            title = "WhatsApp Sent Media",
                                            items = effectiveLegacy.whatsappJunkFiles
                                        )
                                    }
                                )

                                CleanerActionCard(
                                    title = "Duplicate Files",
                                    subtitle = "${effectiveLegacy.duplicateGroups.size} verified identical groups",
                                    sizeText = StorageInfo.formatBytes(effectiveLegacy.duplicateWastedSize),
                                    icon = Icons.Rounded.ContentCopy,
                                    accentColor = Color(0xFF8B5CF6),
                                    onClick = {
                                        selectedForDeletion = effectiveLegacy.duplicateGroups
                                            .flatMap { it.files.drop(1) }
                                            .toSet()
                                        activeReviewSheet = ActiveReviewSheet(
                                            title = "Duplicate Files",
                                            items = effectiveLegacy.duplicateGroups.flatMap { it.files },
                                            duplicateGroups = effectiveLegacy.duplicateGroups
                                        )
                                    }
                                )

                                CleanerActionCard(
                                    title = "Old Downloads (>90 days)",
                                    subtitle = "${effectiveLegacy.oldDownloads.size} aged downloads",
                                    sizeText = StorageInfo.formatBytes(effectiveLegacy.oldDownloadsTotalSize),
                                    icon = Icons.Rounded.History,
                                    accentColor = Color(0xFF06B6D4),
                                    onClick = {
                                        selectedForDeletion = effectiveLegacy.oldDownloads.toSet()
                                        activeReviewSheet = ActiveReviewSheet(
                                            title = "Old Downloads (>90 days)",
                                            items = effectiveLegacy.oldDownloads
                                        )
                                    }
                                )

                                CleanerActionCard(
                                    title = "Large Files (>100 MB)",
                                    subtitle = "${effectiveLegacy.largeFiles.size} files consuming heavy storage",
                                    sizeText = StorageInfo.formatBytes(effectiveLegacy.largeFilesTotalSize),
                                    icon = Icons.Rounded.FolderOpen,
                                    accentColor = Color(0xFFF43F5E),
                                    onClick = {
                                        selectedForDeletion = emptySet()
                                        activeReviewSheet = ActiveReviewSheet(
                                            title = "Large Files (>100 MB)",
                                            items = effectiveLegacy.largeFiles
                                        )
                                    }
                                )

                                CleanerActionCard(
                                    title = "Empty Folders",
                                    subtitle = "${effectiveLegacy.emptyFolders.size} empty directories",
                                    sizeText = "${effectiveLegacy.emptyFolders.size} items",
                                    icon = Icons.Rounded.Folder,
                                    accentColor = Color(0xFFF59E0B),
                                    onClick = {
                                        selectedForDeletion = effectiveLegacy.emptyFolders.toSet()
                                        activeReviewSheet = ActiveReviewSheet(
                                            title = "Empty Folders",
                                            items = effectiveLegacy.emptyFolders
                                        )
                                    }
                                )
                            }
                        } else {
                            val cat = tab.category!!
                            val catResult = cleanupScanState.categories[cat]
                            if (cat == CleanupCategory.IMAGES) {
                                CleanerActionCard(
                                    title = "Image Optimizer",
                                    subtitle = "Compress images and keep date and location",
                                    sizeText = "Optimize",
                                    icon = Icons.Rounded.AutoFixHigh,
                                    accentColor = Color(0xFFA855F7),
                                    onClick = {
                                        onOpenCompressor()
                                        showCompressorSheet = true
                                    }
                                )
                            }
                            CategoryTabContent(
                                category = cat,
                                result = catResult,
                                onBucketClick = { bucket ->
                                    selectedForDeletion = if (bucket.similarGroups.isNotEmpty()) {
                                        emptySet()
                                    } else if (bucket.duplicateGroups.isNotEmpty()) {
                                        bucket.duplicateGroups.flatMap { it.files.drop(1) }.toSet()
                                    } else if (bucket.defaultSelected) {
                                        bucket.items.toSet()
                                    } else {
                                        emptySet()
                                    }
                                    activeReviewSheet = ActiveReviewSheet(
                                        title = bucket.title,
                                        items = bucket.items,
                                        duplicateGroups = bucket.duplicateGroups,
                                        similarGroups = bucket.similarGroups
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        activeReviewSheet?.let { sheet ->
            CleanupReviewModalSheet(
                title = sheet.title,
                items = sheet.items,
                duplicateGroups = sheet.duplicateGroups,
                similarGroups = sheet.similarGroups,
                selectedForDeletion = selectedForDeletion,
                onSelectionChange = { selectedForDeletion = it },
                onConfirmMoveToTrash = { itemsToDelete ->
                    if (itemsToDelete.isNotEmpty()) {
                        onCleanFiles(itemsToDelete) { activeReviewSheet = null }
                    }
                },
                onDismiss = { activeReviewSheet = null }
            )
        }

        if (showCompressorSheet) {
            ImageCompressorSheet(
                candidates = compressorCandidates,
                isScanning = isScanningCompressor,
                dryRunResults = dryRunResults,
                isMeasuringDryRun = isMeasuringDryRun,
                compressionMode = compressionMode,
                compressionQuality = compressionQuality,
                onMeasureDryRun = onMeasureDryRun,
                onCompressSelected = onCompressImages,
                onCompressionModeChange = onCompressionModeChange,
                onCompressionQualityChange = onCompressionQualityChange,
                onDismiss = { showCompressorSheet = false }
            )
        }
    }
}

@Composable
private fun CategorySummaryCard(
    category: CleanupCategory,
    result: CategoryCleanupResult,
    onClick: () -> Unit
) {
    val (icon, accent) = categoryStyle(category)
    val subtitle = when {
        result.isScanning -> "Scanning ${category.title.lowercase()}..."
        result.buckets.isEmpty() -> "No cleanup items found"
        else -> "${result.buckets.size} suggestion group(s)"
    }
    val sizeText = if (result.isScanning) "..." else StorageInfo.formatBytes(result.totalReclaimableBytes)

    CleanerActionCard(
        title = category.title,
        subtitle = subtitle,
        sizeText = sizeText,
        icon = icon,
        accentColor = accent,
        onClick = onClick
    )
}

@Composable
private fun CategoryTabContent(
    category: CleanupCategory,
    result: CategoryCleanupResult?,
    onBucketClick: (CleanupBucket) -> Unit
) {
    val palette = LocalGlassPalette.current
    val (icon, accent) = categoryStyle(category)

    when {
        result == null || result.isScanning -> {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(GlassTokens.RadiusCard),
                customSurfaceColor = palette.surfaceGlass
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = accent
                    )
                    Text(
                        text = "Scanning ${category.title.lowercase()}...",
                        color = palette.textSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        }
        result.buckets.isEmpty() -> {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(GlassTokens.RadiusCard),
                customSurfaceColor = palette.surfaceGlass
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = palette.successColor,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = "${category.title} look clean",
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "No duplicates, junk, or aged items detected here.",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        else -> {
            result.buckets.forEach { bucket ->
                CleanerActionCard(
                    title = bucket.title,
                    subtitle = bucket.subtitle,
                    sizeText = if (bucket.totalSize > 0L) StorageInfo.formatBytes(bucket.totalSize) else "${bucket.items.size} items",
                    icon = icon,
                    accentColor = accent,
                    onClick = { onBucketClick(bucket) }
                )
            }
        }
    }
}

private fun categoryStyle(category: CleanupCategory): Pair<ImageVector, Color> = when (category) {
    CleanupCategory.IMAGES -> Icons.Rounded.Image to Color(0xFFA855F7)
    CleanupCategory.VIDEOS -> Icons.Rounded.Videocam to Color(0xFFF43F5E)
    CleanupCategory.DOCUMENTS -> Icons.Rounded.Description to Color(0xFF3B82F6)
    CleanupCategory.MISCELLANEOUS -> Icons.Rounded.Extension to Color(0xFFF59E0B)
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
        customSurfaceColor = palette.surfaceGlass,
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
                        .background(palette.surfaceElevated),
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
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = palette.textSecondary,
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
                    tint = palette.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
