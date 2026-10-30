package com.ymanager.app.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class DockTab(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    BROWSE("Browse", Icons.Rounded.Folder),
    CLEAN("Clean", Icons.Rounded.AutoAwesome),
    TRASH("Trash", Icons.Rounded.DeleteSweep),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

/**
 * Modern 3D Solid Floating Dock.
 * 100% Solid, crisp tactile pill with physical 3D elevation.
 */
@Composable
fun GlassDock(
    currentTab: DockTab,
    onTabSelected: (DockTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .glassSurface(
                    shape = RoundedCornerShape(GlassTokens.RadiusDock),
                    customSurfaceColor = GlassTokens.SolidSurfaceElevated,
                    elevation = GlassTokens.ElevationDock
                )
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DockTab.values().forEach { tab ->
                val isSelected = tab == currentTab
                val tint by animateColorAsState(
                    targetValue = if (isSelected) Color.White else palette.textSecondary,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "DockIconTint"
                )

                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isSelected) palette.accentGlow else Color.Transparent
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = Color.White.copy(alpha = 0.2f)),
                            onClick = { onTabSelected(tab) }
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.title,
                            tint = tint
                        )
                        if (isSelected) {
                            Text(
                                text = tab.title,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
