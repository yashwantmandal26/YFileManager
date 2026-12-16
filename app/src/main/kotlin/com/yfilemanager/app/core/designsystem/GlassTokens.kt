package com.yfilemanager.app.core.designsystem

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Modern 3D Solid Design System Tokens.
 * 100% Solid Opacity - Zero Transparency.
 * Physical 3D tactile depth, specular top bevels, and crisp high-contrast readability.
 */
object GlassTokens {
    // Solid Backgrounds & Surfaces (Dark Slate)
    val SolidBackground = Color(0xFF111116)
    val SolidBackgroundEnd = Color(0xFF1A1921)
    val SolidSurface = Color(0xFF24242D)
    val SolidSurfaceElevated = Color(0xFF30303C)
    val SolidSurfacePressed = Color(0xFF1A1A23)

    // Solid Text Colors (Dark)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF94A3B8)
    val TextTertiary = Color(0xFF64748B)

    // Vibrant Solid Accent Colors
    val AccentPrimary = Color(0xFF6366F1) // Indigo 3D
    val AccentCyan = Color(0xFF06B6D4)
    val AccentGreen = Color(0xFF10B981)
    val AccentRed = Color(0xFFEF4444)
    val AccentOrange = Color(0xFFF97316)

    // 3D Bevel Border (Light catches the top edge in physical space)
    val BevelBorder3D = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF2E3D56), // Top specular rim highlight
            Color(0xFF192231), // Mid body
            Color(0xFF0D131C)  // Bottom recessed shadow
        )
    )

    val BevelBorderFocused = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF818CF8),
            Color(0xFF4F46E5)
        )
    )

    val BevelBorderAmoled = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF27272A),
            Color(0xFF141418),
            Color(0xFF09090B)
        )
    )

    val BevelBorderLight = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFFFFF),
            Color(0xFFE2E8F0),
            Color(0xFFCBD5E1)
        )
    )

    // Corner Radii (Modern Soft Squircle)
    val RadiusCard = 20.dp
    val RadiusTile = 16.dp
    val RadiusDock = 28.dp
    val RadiusSheet = 24.dp
    val RadiusChip = 10.dp

    // Border Widths
    val BorderWidth = 1.dp
    val BorderWidthFocused = 1.5.dp

    // Real 3D Physical Elevations
    val ElevationFlat = 0.dp
    val ElevationCard = 4.dp
    val ElevationElevated = 8.dp
    val ElevationDock = 12.dp

    // Legacy compatibility aliases
    val BlurDock = 0.dp
    val BlurTopBar = 0.dp
    val BlurSheet = 0.dp
    val BlurOrb = 0.dp
}
