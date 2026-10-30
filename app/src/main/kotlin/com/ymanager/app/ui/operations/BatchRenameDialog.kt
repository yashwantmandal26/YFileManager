package com.ymanager.app.ui.operations

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ymanager.app.core.designsystem.GlassCard
import com.ymanager.app.core.designsystem.LocalGlassPalette
import com.ymanager.app.core.model.FileItem

enum class RenameMode {
    NUMBERING,
    FIND_REPLACE,
    CASE_CHANGE
}

enum class CaseType {
    LOWERCASE,
    UPPERCASE
}

@Composable
fun BatchRenameDialog(
    selectedFiles: List<FileItem>,
    onDismiss: () -> Unit,
    onApplyRename: (Map<FileItem, String>) -> Unit
) {
    val palette = LocalGlassPalette.current
    var mode by remember { mutableStateOf(RenameMode.NUMBERING) }

    // Numbering mode states
    var prefix by remember { mutableStateOf("file_") }
    var startNumber by remember { mutableStateOf("1") }

    // Find and Replace mode states
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }

    // Case change mode state
    var caseType by remember { mutableStateOf(CaseType.LOWERCASE) }

    // Computed preview mappings
    val previewMap = remember(selectedFiles, mode, prefix, startNumber, findText, replaceText, caseType) {
        val map = mutableMapOf<FileItem, String>()
        val start = startNumber.toIntOrNull() ?: 1

        selectedFiles.forEachIndexed { index, item ->
            val ext = if (item.extension.isNotEmpty()) ".${item.extension}" else ""
            val baseName = item.name.substringBeforeLast('.', item.name)

            val newName = when (mode) {
                RenameMode.NUMBERING -> {
                    val numStr = "%03d".format(start + index)
                    "$prefix$numStr$ext"
                }
                RenameMode.FIND_REPLACE -> {
                    if (findText.isNotEmpty()) {
                        baseName.replace(findText, replaceText) + ext
                    } else {
                        item.name
                    }
                }
                RenameMode.CASE_CHANGE -> {
                    when (caseType) {
                        CaseType.LOWERCASE -> baseName.lowercase() + ext.lowercase()
                        CaseType.UPPERCASE -> baseName.uppercase() + ext.lowercase()
                    }
                }
            }
            map[item] = newName
        }
        map
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Batch Rename (${selectedFiles.size} items)",
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Mode Selector Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == RenameMode.NUMBERING,
                        onClick = { mode = RenameMode.NUMBERING },
                        label = { Text("Numbering") }
                    )
                    FilterChip(
                        selected = mode == RenameMode.FIND_REPLACE,
                        onClick = { mode = RenameMode.FIND_REPLACE },
                        label = { Text("Find/Replace") }
                    )
                    FilterChip(
                        selected = mode == RenameMode.CASE_CHANGE,
                        onClick = { mode = RenameMode.CASE_CHANGE },
                        label = { Text("Case") }
                    )
                }

                when (mode) {
                    RenameMode.NUMBERING -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = prefix,
                                onValueChange = { prefix = it },
                                label = { Text("Prefix") },
                                singleLine = true,
                                modifier = Modifier.weight(2f)
                            )
                            OutlinedTextField(
                                value = startNumber,
                                onValueChange = { startNumber = it.filter { c -> c.isDigit() } },
                                label = { Text("Start #") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    RenameMode.FIND_REPLACE -> {
                        OutlinedTextField(
                            value = findText,
                            onValueChange = { findText = it },
                            label = { Text("Find Text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = replaceText,
                            onValueChange = { replaceText = it },
                            label = { Text("Replace With") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    RenameMode.CASE_CHANGE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = caseType == CaseType.LOWERCASE,
                                onClick = { caseType = CaseType.LOWERCASE },
                                label = { Text("lowercase") }
                            )
                            FilterChip(
                                selected = caseType == CaseType.UPPERCASE,
                                onClick = { caseType = CaseType.UPPERCASE },
                                label = { Text("UPPERCASE") }
                            )
                        }
                    }
                }

                Text(
                    text = "Live Preview",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                // Preview List (scrollable)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(selectedFiles) { item ->
                        val newName = previewMap[item] ?: item.name
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            customSurfaceColor = Color(0xFF1E2838),
                            elevation = 0.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = item.name,
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = palette.accentGlow,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = newName,
                                    color = palette.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApplyRename(previewMap)
                    onDismiss()
                }
            ) {
                Text("Apply", color = palette.accentGlow, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.textSecondary)
            }
        }
    )
}
