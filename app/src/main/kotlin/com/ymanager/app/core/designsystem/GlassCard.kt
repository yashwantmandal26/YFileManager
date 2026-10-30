package com.ymanager.app.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.RadiusCard),
    enableLiveBlur: Boolean = false,
    blurRadius: Dp = GlassTokens.BlurDock,
    enableTilt: Boolean = false,
    onClick: (() -> Unit)? = null,
    customSurfaceColor: Color? = null,
    customBorderBrush: Brush? = null,
    borderWidth: Dp = GlassTokens.BorderWidth,
    elevation: Dp = GlassTokens.ElevationCard,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }

    var cardModifier = modifier
        .glassCardTilt(enabled = enableTilt)
        .glassSurface(
            shape = shape,
            enableLiveBlur = enableLiveBlur,
            blurRadius = blurRadius,
            customSurfaceColor = customSurfaceColor,
            customBorderBrush = customBorderBrush,
            borderWidth = borderWidth,
            elevation = elevation
        )

    if (onClick != null) {
        cardModifier = cardModifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = Color.White.copy(alpha = 0.2f)),
            onClick = onClick
        )
    }

    Box(
        modifier = cardModifier,
        content = content
    )
}
