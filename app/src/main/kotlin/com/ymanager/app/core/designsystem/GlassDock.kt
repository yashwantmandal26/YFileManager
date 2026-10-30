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
import androidx.compose.material3.ripple
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
 * Signature Floating Glass Pill Dock that floats gracefully over scrolling content.
 * Has native RenderEffect backdrop blur on API 31+.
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
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .glassSurface(
                    shape = RoundedCornerShape(GlassTokens.RadiusDock),
                    enableLiveBlur = true,
                    blurRadius = GlassTokens.BlurDock,
                    customSurfaceColor = if (palette.reduceTransparency) {
                        palette.surfaceGlass
                    } else {
                        palette.surfaceElevated
                    }
                )
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DockTab.values().forEach { tab ->
                val isSelected = tab == currentTab
                val tint by animateColorAsState(
                    targetValue = if (isSelected) palette.accentGlow else palette.textSecondary,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "DockIconTint"
                )

                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = palette.accentGlow.copy(alpha = 0.2f)),
                            onClick = { onTabSelected(tab) }
                        )
                        .background(
                            if (isSelected && !palette.reduceTransparency) {
                                palette.accentGlow.copy(alpha = 0.16f)
                            } else {
                                Color.Transparent
                            }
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
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
