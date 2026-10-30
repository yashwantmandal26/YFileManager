package com.ymanager.app.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Aurora Mesh Background that gives life, refraction, and optical depth
 * to the translucent AuraGlass panels floating on top of it.
 */
@Composable
fun GlassScaffold(
    modifier: Modifier = Modifier,
    enableAuroraMesh: Boolean = true,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    val palette = LocalGlassPalette.current

    val infiniteTransition = rememberInfiniteTransition(label = "AuroraMeshTransition")
    val animOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "MeshShift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.backgroundBase)
    ) {
        // Dynamic Aurora Mesh Layer (Subtle moving gradients)
        if (enableAuroraMesh && !palette.reduceTransparency) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height

                // Orb 1: Primary Indigo Glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.accentGlow.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = Offset(width * (0.2f + 0.15f * animOffset), height * (0.15f + 0.1f * animOffset)),
                        radius = width * 0.75f
                    )
                )

                // Orb 2: Teal / Cyan Accent Glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF06B6D4).copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(width * (0.8f - 0.2f * animOffset), height * (0.6f + 0.15f * animOffset)),
                        radius = width * 0.85f
                    )
                )

                // Orb 3: Violet Deep Ambient Glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF8B5CF6).copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(width * (0.5f + 0.2f * animOffset), height * (0.85f - 0.15f * animOffset)),
                        radius = width * 0.9f
                    )
                )
            }
        }

        // Main Content Area
        Box(modifier = Modifier.fillMaxSize()) {
            content()
        }

        // Top Bar
        topBar()

        // Floating Bottom Dock
        bottomBar()

        // Floating Action Button
        floatingActionButton()
    }
}
