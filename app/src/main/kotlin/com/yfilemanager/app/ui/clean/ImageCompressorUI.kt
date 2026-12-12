package com.yfilemanager.app.ui.clean

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo
import com.yfilemanager.app.data.cleaner.CompressibleImageCandidate
import com.yfilemanager.app.data.cleaner.CompressionMode
import com.yfilemanager.app.data.cleaner.DryRunResult
import com.yfilemanager.app.ui.components.FileRemovalDialog
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ImageCompressorSheet(
    candidates: List<CompressibleImageCandidate>,
    isScanning: Boolean,
    dryRunResults: Map<String, DryRunResult>,
    isMeasuringDryRun: Boolean,
    compressionMode: CompressionMode,
    compressionQuality: Int,
    onMeasureDryRun: (List<CompressibleImageCandidate>) -> Unit,
    onCompressSelected: (List<FileItem>) -> Unit,
    onCompressionModeChange: (CompressionMode) -> Unit,
    onCompressionQualityChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedPaths by remember(candidates) {
        mutableStateOf(
            candidates.filter { it.isSupported }.map { it.file.path }.toSet()
        )
    }
    var showInfoDialog by remember { mutableStateOf(false) }
    var previewCandidate by remember { mutableStateOf<CompressibleImageCandidate?>(null) }
    var pendingOptimization by remember { mutableStateOf<List<FileItem>>(emptyList()) }

    val supportedCandidates = remember(candidates, dryRunResults) {
        candidates.filter { it.isSupported && dryRunResults[it.file.path]?.isWorthwhile != false }
    }
    val selectedCandidates = remember(supportedCandidates, selectedPaths) {
        supportedCandidates.filter { selectedPaths.contains(it.file.path) }
    }

    val unmeasuredCandidates = remember(selectedCandidates, dryRunResults) {
        selectedCandidates.filter { it.file.path !in dryRunResults }
    }
    val totalMeasuredSavings = remember(selectedCandidates, dryRunResults) {
        selectedCandidates.sumOf { dryRunResults[it.file.path]?.measuredSavedBytes ?: 0L }
    }
    val allSelected = supportedCandidates.isNotEmpty() &&
        selectedCandidates.size == supportedCandidates.size
    val measuredSelectionIsReady = !isScanning && !isMeasuringDryRun &&
        selectedCandidates.isNotEmpty() && unmeasuredCandidates.isEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            // Header with 'i' Info Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Image Optimizer",
                        color = palette.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (compressionMode == CompressionMode.VISUALLY_LOSSLESS) {
                            "Visually-lossless JPEG where applicable at quality $compressionQuality • Keeps Date & GPS"
                        } else {
                            "Pixel-lossless metadata cleanup • Keeps Date & GPS"
                        },
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = !isScanning && supportedCandidates.isNotEmpty(),
                        onClick = {
                            selectedPaths = if (allSelected) {
                                emptySet()
                            } else {
                                supportedCandidates.map { it.file.path }.toSet()
                            }
                        }
                    ) {
                        Text(
                            text = if (allSelected) "None" else "All",
                            color = palette.accentGlow,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "How compression works",
                            tint = palette.accentGlow
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompressionMode.entries.forEach { mode ->
                    OutlinedButton(
                        onClick = { onCompressionModeChange(mode) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (compressionMode == mode) palette.accentContainer else Color.Transparent,
                            contentColor = if (compressionMode == mode) palette.accentOnContainer else palette.textSecondary
                        )
                    ) {
                        Text(mode.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (compressionMode == CompressionMode.VISUALLY_LOSSLESS) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(78, 84, 90).forEach { quality ->
                        OutlinedButton(
                            onClick = { onCompressionQualityChange(quality) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (compressionQuality == quality) palette.surfaceGlass else Color.Transparent,
                                contentColor = if (compressionQuality == quality) palette.accentGlow else palette.textTertiary
                            )
                        ) {
                            Text("Quality $quality", fontSize = 10.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            when {
                isScanning -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = palette.accentGlow)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Inspecting image headers & metadata...",
                                color = palette.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                candidates.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No images found to inspect",
                            color = palette.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(candidates, key = { it.file.path }) { candidate ->
                            val dryRun = dryRunResults[candidate.file.path]
                            val isChecked = candidate.file.path in selectedPaths &&
                                candidate.isSupported && dryRun?.isWorthwhile != false

                            CompressorCandidateRow(
                                candidate = candidate,
                                dryRun = dryRun,
                                isChecked = isChecked,
                                onToggle = {
                                    if (!candidate.isSupported) return@CompressorCandidateRow
                                    selectedPaths = if (isChecked) {
                                        selectedPaths - candidate.file.path
                                    } else {
                                        selectedPaths + candidate.file.path
                                    }
                                },
                                onOpenPreview = {
                                    previewCandidate = candidate
                                },
                                modifier = Modifier.animateItem(fadeInSpec = tween(150))
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onMeasureDryRun(unmeasuredCandidates) },
                    enabled = !isScanning && !isMeasuringDryRun && unmeasuredCandidates.isNotEmpty(),
                    modifier = Modifier.height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isMeasuringDryRun) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Dry Run", fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = {
                        pendingOptimization = selectedCandidates.map { it.file }
                    },
                    enabled = measuredSelectionIsReady,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentGlow)
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (measuredSelectionIsReady) {
                            "Optimize ${selectedCandidates.size} (${StorageInfo.formatBytes(totalMeasuredSavings)})"
                        } else {
                            "Optimize"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showInfoDialog) {
        CompressionInfoDialog(onDismiss = { showInfoDialog = false })
    }

    if (pendingOptimization.isNotEmpty()) {
        val image = pendingOptimization.singleOrNull()
        FileRemovalDialog(
            title = "Replace originals with optimized images?",
            message = if (image != null) {
                "The original \"${image.name}\" will move to the Recycle Bin."
            } else {
                "The ${pendingOptimization.size} original images will move to the Recycle Bin."
            },
            action = "Optimize",
            onConfirm = {
                val files = pendingOptimization
                pendingOptimization = emptyList()
                onDismiss()
                onCompressSelected(files)
            },
            onDismiss = { pendingOptimization = emptyList() }
        )
    }

    previewCandidate?.let { candidate ->
        val dryRun = dryRunResults[candidate.file.path]
        LaunchedEffect(candidate, dryRun, isScanning, isMeasuringDryRun) {
            if (candidate.isSupported && dryRun == null && !isScanning && !isMeasuringDryRun) {
                onMeasureDryRun(listOf(candidate))
            }
        }
        BeforeAfterPreviewDialog(
            candidate = candidate,
            dryRun = dryRun,
            onDismiss = { previewCandidate = null }
        )
    }
}

@Composable
private fun CompressorCandidateRow(
    candidate: CompressibleImageCandidate,
    dryRun: DryRunResult?,
    isChecked: Boolean,
    onToggle: () -> Unit,
    onOpenPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val effectiveSkip = dryRun?.skipReason ?: candidate.skipReason

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        customSurfaceColor = palette.surfaceGlass,
        onClick = onOpenPreview
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(
                checked = isChecked,
                enabled = candidate.isSupported && (dryRun == null || dryRun.isWorthwhile),
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(checkedColor = palette.accentGlow)
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceElevated)
            ) {
                val request = remember(candidate.file.path, candidate.file.lastModified) {
                    ImageRequest.Builder(context)
                        .data(candidate.file.uri ?: File(candidate.file.path))
                        .size(144)
                        .memoryCacheKey("${candidate.file.path}_${candidate.file.lastModified}_144")
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = candidate.file.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.file.name,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (effectiveSkip != null) {
                    Text(
                        text = "${StorageInfo.formatBytes(candidate.originalSize)} • $effectiveSkip",
                        color = palette.textTertiary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (dryRun != null) {
                    Text(
                        text = "${StorageInfo.formatBytes(dryRun.originalSize)} → Measured ${StorageInfo.formatBytes(dryRun.measuredSize)} (-${dryRun.measuredSavedPercent}%)",
                        color = palette.successColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "${StorageInfo.formatBytes(candidate.originalSize)} → Est. ${StorageInfo.formatBytes(candidate.estimatedCompressedSize)} (-${candidate.estimatedSavedPercent}%)",
                        color = palette.accentGlow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (candidate.hasDateMetadata || candidate.hasLocationMetadata) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (candidate.hasDateMetadata) {
                            MetadataPill(icon = Icons.Rounded.Schedule, label = "Date kept")
                        }
                        if (candidate.hasLocationMetadata) {
                            MetadataPill(icon = Icons.Rounded.LocationOn, label = "GPS kept")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surfaceElevated)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = null, tint = palette.successColor, modifier = Modifier.size(11.dp))
        Text(text = label, color = palette.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BeforeAfterPreviewDialog(
    candidate: CompressibleImageCandidate,
    dryRun: DryRunResult?,
    onDismiss: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = {
            Text(
                text = candidate.file.name,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surfaceGlass)
                ) {
                    val request = remember(candidate.file.path, candidate.file.lastModified) {
                        ImageRequest.Builder(context)
                            .data(candidate.file.uri ?: File(candidate.file.path))
                            .size(512)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = candidate.file.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    customSurfaceColor = palette.surfaceGlass,
                    elevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Format: ${candidate.formatLabel} (${candidate.compressionMode.label})",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Original size: ${StorageInfo.formatBytes(candidate.originalSize)}",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                        when {
                            !candidate.isSupported -> {
                                Text(
                                    text = "Skipped: ${candidate.skipReason}",
                                    color = palette.textTertiary,
                                    fontSize = 12.sp
                                )
                            }
                            dryRun == null -> {
                                Text(
                                    text = "Measuring exact output size...",
                                    color = palette.accentGlow,
                                    fontSize = 12.sp
                                )
                            }
                            !dryRun.isWorthwhile -> {
                                Text(
                                    text = dryRun.skipReason ?: "No worthwhile saving",
                                    color = palette.textTertiary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            else -> {
                                Text(
                                    text = "Measured size: ${StorageInfo.formatBytes(dryRun.measuredSize)} (Saves ${StorageInfo.formatBytes(dryRun.measuredSavedBytes)} / -${dryRun.measuredSavedPercent}%)",
                                    color = palette.successColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = palette.accentGlow, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun CompressionInfoDialog(onDismiss: () -> Unit) {
    val palette = LocalGlassPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = palette.accentOnContainer, modifier = Modifier.size(18.dp))
                }
                Text("How Compression Works", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoSection(
                    title = "Two compression modes",
                    body = "Pixel-lossless mode removes removable metadata bloat without re-encoding pixels. Visually-lossless mode re-encodes JPEG photos at the selected quality to achieve much larger savings while keeping visual quality high. PNG files remain PNG and keep their transparency."
                )
                InfoSection(
                    title = "Metadata Preserved",
                    body = "Original capture Date/Time, GPS Location (if available), Display Orientation, Color Profile, and file modification timestamps are preserved and synced to MediaStore."
                )
                InfoSection(
                    title = "Recycle Bin Safety",
                    body = "Each compressed file is validated before replacement. You can restore the original from the Recycle Bin."
                )
                InfoSection(
                    title = "Why Files May Be Skipped",
                    body = "CMYK or HDR JPEGs, HEIC/AVIF/GIF/RAW files, corrupt headers, and files with less than 15% measured savings are safely skipped."
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Got it", color = palette.accentGlow, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun InfoSection(title: String, body: String) {
    val palette = LocalGlassPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(text = body, color = palette.textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
    }
}
