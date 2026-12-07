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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo
import com.yfilemanager.app.data.cleaner.DuplicateGroup
import com.yfilemanager.app.data.cleaner.SimilarImageGroup
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CleanupReviewModalSheet(
    title: String,
    items: List<FileItem>,
    duplicateGroups: List<DuplicateGroup>,
    similarGroups: List<SimilarImageGroup> = emptyList(),
    selectedForDeletion: Set<FileItem>,
    onSelectionChange: (Set<FileItem>) -> Unit,
    onConfirmMoveToTrash: (List<FileItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalSelectedBytes = remember(selectedForDeletion) { selectedForDeletion.sumOf { it.size } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surfaceElevated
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${items.size} item(s) • ${StorageInfo.formatBytes(totalSelectedBytes)} selected",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }

                TextButton(
                    onClick = {
                        if (duplicateGroups.isNotEmpty()) {
                            val copies = duplicateGroups.flatMap { it.files.drop(1) }.toSet()
                            onSelectionChange(if (selectedForDeletion == copies) emptySet() else copies)
                        } else {
                            onSelectionChange(
                                if (selectedForDeletion.size == items.size && items.isNotEmpty()) emptySet()
                                else items.toSet()
                            )
                        }
                    }
                ) {
                    val label = if (duplicateGroups.isNotEmpty()) {
                        val copiesCount = duplicateGroups.sumOf { (it.files.size - 1).coerceAtLeast(0) }
                        if (selectedForDeletion.size == copiesCount && copiesCount > 0) "Deselect All" else "Select Copies"
                    } else {
                        if (selectedForDeletion.size == items.size && items.isNotEmpty()) "Deselect All" else "Select All"
                    }
                    Text(text = label, color = palette.accentGlow, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (items.isEmpty() && duplicateGroups.isEmpty() && similarGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Nothing to clean in this category!", color = palette.textSecondary, fontSize = 14.sp)
                }
            } else if (similarGroups.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(similarGroups, key = { it.id }) { group ->
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(fadeInSpec = tween(160)),
                            shape = RoundedCornerShape(14.dp),
                            customSurfaceColor = palette.surfaceGlass
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${group.files.size} visually similar photos",
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Select manually",
                                        color = palette.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }

                                group.files.forEach { file ->
                                    val isChecked = selectedForDeletion.contains(file)
                                    val isBest = file.path == group.suggestedKeepPath
                                    ReviewFileRow(
                                        item = file,
                                        isChecked = isChecked,
                                        badgeText = if (isBest) "Best Shot" else null,
                                        badgeColor = palette.successColor,
                                        onToggle = {
                                            onSelectionChange(
                                                if (isChecked) selectedForDeletion - file
                                                else selectedForDeletion + file
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (duplicateGroups.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(duplicateGroups, key = { it.hash }) { group ->
                        val wasted = (group.files.size - 1).coerceAtLeast(0) * group.size
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(fadeInSpec = tween(160)),
                            shape = RoundedCornerShape(14.dp),
                            customSurfaceColor = palette.surfaceGlass
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${group.files.size} identical copies",
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Save ${StorageInfo.formatBytes(wasted)}",
                                        color = palette.accentGlow,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                group.files.forEachIndexed { idx, file ->
                                    val isChecked = selectedForDeletion.contains(file)
                                    ReviewFileRow(
                                        item = file,
                                        isChecked = isChecked,
                                        badgeText = if (idx == 0) "Original" else "Copy",
                                        badgeColor = if (idx == 0) palette.successColor else palette.textTertiary,
                                        onToggle = {
                                            onSelectionChange(
                                                if (isChecked) selectedForDeletion - file
                                                else selectedForDeletion + file
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.path }) { item ->
                        val isChecked = selectedForDeletion.contains(item)
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(fadeInSpec = tween(150)),
                            shape = RoundedCornerShape(12.dp),
                            customSurfaceColor = palette.surfaceGlass,
                            onClick = {
                                onSelectionChange(
                                    if (isChecked) selectedForDeletion - item
                                    else selectedForDeletion + item
                                )
                            }
                        ) {
                            Box(modifier = Modifier.padding(10.dp)) {
                                ReviewFileRow(
                                    item = item,
                                    isChecked = isChecked,
                                    badgeText = null,
                                    badgeColor = palette.textTertiary,
                                    onToggle = {
                                        onSelectionChange(
                                            if (isChecked) selectedForDeletion - item
                                            else selectedForDeletion + item
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { onConfirmMoveToTrash(selectedForDeletion.toList()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.dangerColor),
                enabled = selectedForDeletion.isNotEmpty()
            ) {
                Text(
                    text = "Move ${selectedForDeletion.size} item(s) to Trash (${StorageInfo.formatBytes(totalSelectedBytes)})",
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReviewFileRow(
    item: FileItem,
    isChecked: Boolean,
    badgeText: String?,
    badgeColor: Color,
    onToggle: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Checkbox(
            checked = isChecked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = palette.accentGlow)
        )

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (item.category == FileCategory.IMAGES && !item.isDirectory) {
                val request = remember(item.path, item.lastModified) {
                    ImageRequest.Builder(context)
                        .data(item.uri ?: File(item.path))
                        .size(144)
                        .memoryCacheKey("${item.path}_${item.lastModified}_144")
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (item.isDirectory) Icons.Rounded.Folder else item.category.icon,
                    contentDescription = null,
                    tint = item.category.accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.name,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = if (item.formattedDate.isNotEmpty()) {
                    "${item.formattedSize} • ${item.formattedDate}"
                } else {
                    "${item.formattedSize} • ${item.path}"
                },
                color = palette.textSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
