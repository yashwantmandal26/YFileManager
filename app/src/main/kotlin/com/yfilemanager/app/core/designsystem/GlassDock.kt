package com.yfilemanager.app.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

enum class DockTab(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    BROWSE("Browse", Icons.Rounded.Folder),
    CLEAN("Clean", Icons.Rounded.AutoAwesome),
    TRASH("Trash", Icons.Rounded.DeleteSweep),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun GlassDock(
    currentTab: DockTab,
    tabPosition: () -> Float,
    onTabSelected: (DockTab) -> Unit,
    modifier: Modifier = Modifier,
    trashBadgeCount: Int = 0
) {
    val palette = LocalGlassPalette.current
    val haptics = LocalHapticFeedback.current
    val tabShape = RoundedCornerShape(17.dp)

    Box(
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()
                .glassSurface(
                    shape = RoundedCornerShape(GlassTokens.RadiusDock),
                    customSurfaceColor = palette.surfaceElevated,
                    elevation = GlassTokens.ElevationDock
                )
                .padding(5.dp)
        ) {
            val slotWidth = maxWidth / DockTab.entries.size
            Box {
                Box(Modifier.matchParentSize()) {
                    Box(
                        Modifier.offset { IntOffset((slotWidth.toPx() * tabPosition()).roundToInt(), 0) }
                            .width(slotWidth).fillMaxHeight()
                            .background(palette.accentGlow, tabShape)
                    )
                }
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    DockTab.entries.forEach { tab ->
                        val selected = tab == currentTab
                        val tint by animateColorAsState(
                            targetValue = if (selected) Color.White else palette.textSecondary,
                            animationSpec = tween(MotionTokens.Feedback),
                            label = "Tab tint"
                        )
                        Column(
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                                .clip(tabShape)
                                .selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    onClick = {
                                        if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTabSelected(tab)
                                    }
                                )
                                .padding(horizontal = 2.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                                if (tab == DockTab.TRASH && trashBadgeCount > 0 && !selected) {
                                    Box(
                                        Modifier.offset(x = 3.dp, y = (-2).dp).size(7.dp)
                                            .background(palette.dangerColor, CircleShape)
                                    )
                                }
                            }
                            Text(
                                text = tab.title,
                                color = tint,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
