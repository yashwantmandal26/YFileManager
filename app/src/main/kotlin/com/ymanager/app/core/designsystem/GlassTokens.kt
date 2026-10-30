package com.ymanager.app.core.designsystem

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Exact Glassmorphism tokens for YManager's AuraGlass design system.
 * Tuned for optical fidelity (specular reflections, liquid acrylic depth)
 * and strict 120 FPS performance.
 */
object GlassTokens {
    // Glass surface opacity (12% to 22% alpha)
    const val SurfaceAlphaLight = 0.20f
    const val SurfaceAlphaDark = 0.14f
    const val SurfaceAlphaAmoled = 0.08f

    // Specular border gradient: 35% white to 8% white (light catches the top-left edge)
    val SpecularBorderLight = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.65f),
            Color.White.copy(alpha = 0.25f),
            Color.White.copy(alpha = 0.08f)
        )
    )

    val SpecularBorderDark = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.35f),
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.04f)
        )
    )

    val SpecularBorderAmoled = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.25f),
            Color.White.copy(alpha = 0.08f),
            Color.Transparent
        )
    )

    // Corner Radii
    val RadiusCard = 24.dp
    val RadiusTile = 20.dp
    val RadiusDock = 32.dp
    val RadiusSheet = 28.dp
    val RadiusChip = 12.dp

    // Live Backdrop Blur (RenderEffect on API 31+)
    // ONLY applied to static/floating surfaces (dock, top bar, sheets, storage orb)
    val BlurDock = 24.dp
    val BlurTopBar = 20.dp
    val BlurSheet = 28.dp
    val BlurOrb = 16.dp

    // Border Widths
    val BorderWidth = 1.dp
    val BorderWidthFocused = 1.5.dp
}
