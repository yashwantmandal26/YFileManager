package com.yfilemanager.app.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.RadiusCard),
    enableLiveBlur: Boolean = false,
    blurRadius: Dp = GlassTokens.BlurDock,
    enableTilt: Boolean = false,
    enablePressScale: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    customSurfaceColor: Color? = null,
    customBorderBrush: Brush? = null,
    borderWidth: Dp = GlassTokens.BorderWidth,
    elevation: Dp = GlassTokens.ElevationCard,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalGlassPalette.current
    val isInteractive = onClick != null || onLongClick != null

    var cardModifier = modifier

    if (isInteractive) {
        val interactionSource = remember { MutableInteractionSource() }
        val rippleColor = if (palette.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)

        if (enablePressScale) {
            val isPressed by interactionSource.collectIsPressedAsState()
            val animatedScale by animateFloatAsState(
                targetValue = if (isPressed) 0.97f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "GlassCardPressBounce"
            )
            cardModifier = cardModifier.graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
        }

        cardModifier = cardModifier
            .let { if (enableTilt) it.glassCardTilt() else it }
            .glassSurface(
                shape = shape,
                enableLiveBlur = enableLiveBlur,
                blurRadius = blurRadius,
                customSurfaceColor = customSurfaceColor,
                customBorderBrush = customBorderBrush,
                borderWidth = borderWidth,
                elevation = elevation
            )

        cardModifier = if (onLongClick != null) {
            val haptics = LocalHapticFeedback.current
            cardModifier.combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClick = { onClick?.invoke() },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
        } else {
            cardModifier.clickable(
                interactionSource = interactionSource,
                indication = ripple(color = rippleColor),
                onClick = { onClick?.invoke() }
            )
        }
    } else {
        cardModifier = cardModifier
            .let { if (enableTilt) it.glassCardTilt() else it }
            .glassSurface(
                shape = shape,
                enableLiveBlur = enableLiveBlur,
                blurRadius = blurRadius,
                customSurfaceColor = customSurfaceColor,
                customBorderBrush = customBorderBrush,
                borderWidth = borderWidth,
                elevation = elevation
            )
    }

    Box(
        modifier = cardModifier,
        content = content
    )
}
