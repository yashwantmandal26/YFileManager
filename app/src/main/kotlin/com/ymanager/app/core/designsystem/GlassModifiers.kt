package com.ymanager.app.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Modern 3D Solid Surface Modifier.
 * 100% solid opacity with physical 3D elevation and light-catching bevel borders.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(GlassTokens.RadiusCard),
    enableLiveBlur: Boolean = false,
    blurRadius: Dp = 0.dp,
    customSurfaceColor: Color? = null,
    customBorderBrush: Brush? = null,
    borderWidth: Dp = GlassTokens.BorderWidth,
    elevation: Dp = GlassTokens.ElevationCard
): Modifier {
    val palette = LocalGlassPalette.current

    return this
        .shadow(elevation = elevation, shape = shape, clip = false)
        .clip(shape)
        .background(
            color = customSurfaceColor ?: palette.surfaceGlass
        )
        .border(
            width = borderWidth,
            brush = customBorderBrush ?: palette.borderBrush,
            shape = shape
        )
}

/**
 * Tactile 3D press/tilt response on interaction.
 */
@Composable
fun Modifier.glassCardTilt(
    maxRotationDegrees: Float = 6f,
    enabled: Boolean = true
): Modifier {
    if (!enabled) return this

    val coroutineScope = rememberCoroutineScope()
    val rotX = remember { Animatable(0f) }
    val rotY = remember { Animatable(0f) }

    return this
        .graphicsLayer {
            rotationX = rotX.value
            rotationY = rotY.value
            cameraDistance = 16f * density
        }
        .pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = {
                    coroutineScope.launch {
                        rotX.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 450f))
                        rotY.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 450f))
                    }
                },
                onDragCancel = {
                    coroutineScope.launch {
                        rotX.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 450f))
                        rotY.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 450f))
                    }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    coroutineScope.launch {
                        val targetY = (rotY.value + dragAmount.x * 0.04f).coerceIn(-maxRotationDegrees, maxRotationDegrees)
                        val targetX = (rotX.value - dragAmount.y * 0.04f).coerceIn(-maxRotationDegrees, maxRotationDegrees)
                        rotY.snapTo(targetY)
                        rotX.snapTo(targetX)
                    }
                }
            )
        }
}
