package com.yfilemanager.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.GlassTokens
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.core.model.FileItem

internal data class SelectionAction(
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

@Composable
internal fun AnimatedSelectionPanel(
    selection: Set<FileItem>,
    modifier: Modifier = Modifier,
    content: @Composable (Set<FileItem>) -> Unit
) {
    AnimatedContent(
        targetState = selection,
        modifier = modifier,
        contentKey = { it.isNotEmpty() },
        transitionSpec = { (MotionTokens.panelEnter() togetherWith MotionTokens.panelExit()).using(null) },
        label = "Selection actions"
    ) { visibleSelection ->
        if (visibleSelection.isNotEmpty()) content(visibleSelection)
    }
}

@Composable
internal fun SelectionActionsPanel(
    title: String,
    actions: List<SelectionAction>,
    onSelectAll: (() -> Unit)?,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val palette = LocalGlassPalette.current
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        customSurfaceColor = palette.surfaceElevated,
        elevation = GlassTokens.ElevationDock
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 13.sp
                )
                if (onSelectAll != null) {
                    TextButton(onClick = onSelectAll, enabled = enabled) {
                        Icon(Icons.Rounded.SelectAll, null, modifier = Modifier.size(16.dp))
                        Text("Select all", modifier = Modifier.padding(start = 4.dp), fontSize = 12.sp)
                    }
                }
                TextButton(onClick = onClear, enabled = enabled) {
                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                    Text("Done", modifier = Modifier.padding(start = 4.dp), fontSize = 12.sp)
                }
            }
            actions.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { action ->
                        Box(modifier = Modifier.weight(1f)) {
                            val tint = if (action.destructive) palette.dangerColor else palette.textPrimary
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable(enabled = enabled, role = Role.Button, onClick = action.onClick)
                                    .padding(horizontal = 2.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(action.icon, null, tint = tint, modifier = Modifier.size(19.dp))
                                Text(
                                    text = action.label,
                                    color = tint,
                                    textAlign = TextAlign.Center,
                                    fontSize = 12.sp,
                                    lineHeight = 14.sp,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                    repeat(4 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}
