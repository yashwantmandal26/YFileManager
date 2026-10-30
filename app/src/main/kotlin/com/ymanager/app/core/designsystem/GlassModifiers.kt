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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Applies AuraGlass surface frosting and specular gradient border.
 * Delivers genuine translucent 3D optical depth while keeping all text, icons,
 * and controls razor-sharp and 100% readable.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(GlassTokens.RadiusCard),
    enableLiveBlur: Boolean = false,
    blurRadius: Dp = GlassTokens.BlurDock,
    customSurfaceColor: Color? = null,
    customBorderBrush: Brush? = null,
    borderWidth: Dp = GlassTokens.BorderWidth
): Modifier {
    val palette = LocalGlassPalette.current

    val surfaceBrush = if (customSurfaceColor != null) {
        Brush.linearGradient(listOf(customSurfaceColor, customSurfaceColor))
    } else {
        palette.surfaceBrush
    }

    return this
        .clip(shape)
        .background(brush = surfaceBrush)
        .border(
            width = borderWidth,
            brush = customBorderBrush ?: palette.borderBrush,
            shape = shape
        )
}

/**
 * Applies interactive 3D perspective tilt to a glass card when touched/dragged,
 * springing back smoothly when released.
 */
@Composable
fun Modifier.glassCardTilt(
    maxRotationDegrees: Float = 10f,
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
            cameraDistance = 14f * density
        }
        .pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = {
                    coroutineScope.launch {
                        rotX.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 380f))
                        rotY.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 380f))
                    }
                },
                onDragCancel = {
                    coroutineScope.launch {
                        rotX.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 380f))
                        rotY.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 380f))
                    }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    coroutineScope.launch {
                        val targetY = (rotY.value + dragAmount.x * 0.06f).coerceIn(-maxRotationDegrees, maxRotationDegrees)
                        val targetX = (rotX.value - dragAmount.y * 0.06f).coerceIn(-maxRotationDegrees, maxRotationDegrees)
                        rotY.snapTo(targetY)
                        rotX.snapTo(targetX)
                    }
                }
            )
        }
}
