package com.yfilemanager.app.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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

    val base = if (elevation > 0.dp) {
        this.shadow(elevation = elevation, shape = shape, clip = false)
    } else {
        this
    }

    return base
        .clip(shape)
        .background(color = customSurfaceColor ?: palette.surfaceGlass)
        .border(
            width = borderWidth,
            brush = customBorderBrush ?: palette.borderBrush,
            shape = shape
        )
}

/**
 * Scroll-safe tactile 3D tilt response on pointer press without stealing vertical/horizontal scroll gestures.
 */
@Composable
fun Modifier.glassCardTilt(
    maxRotationDegrees: Float = 4.5f,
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
            cameraDistance = 18f * density
        }
        .pointerInput(maxRotationDegrees) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val halfW = (size.width / 2f).coerceAtLeast(1f)
                val halfH = (size.height / 2f).coerceAtLeast(1f)
                val normX = ((down.position.x - halfW) / halfW).coerceIn(-1f, 1f)
                val normY = ((down.position.y - halfH) / halfH).coerceIn(-1f, 1f)

                coroutineScope.launch {
                    rotY.animateTo(normX * maxRotationDegrees, spring(dampingRatio = 0.7f, stiffness = 500f))
                }
                coroutineScope.launch {
                    rotX.animateTo(-normY * maxRotationDegrees, spring(dampingRatio = 0.7f, stiffness = 500f))
                }

                // Wait for pointer release or cancel without consuming scroll deltas
                do {
                    val event = awaitPointerEvent()
                } while (event.changes.any { it.pressed })

                coroutineScope.launch {
                    rotX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f))
                }
                coroutineScope.launch {
                    rotY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f))
                }
            }
        }
}
