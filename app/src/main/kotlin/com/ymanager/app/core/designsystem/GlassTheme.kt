package com.ymanager.app.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class GlassThemeMode {
    LIGHT_GLASS,
    DARK_GLASS,
    AMOLED_BLACK
}

@Immutable
data class GlassColorPalette(
    val surfaceGlass: Color,
    val surfaceElevated: Color,
    val surfaceBrush: Brush,
    val borderBrush: Brush,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentGlow: Color,
    val backgroundBase: Color,
    val reduceTransparency: Boolean = true
)

val LocalGlassPalette = staticCompositionLocalOf {
    GlassColorPalette(
        surfaceGlass = GlassTokens.SolidSurface,
        surfaceElevated = GlassTokens.SolidSurfaceElevated,
        surfaceBrush = Brush.verticalGradient(listOf(GlassTokens.SolidSurface, GlassTokens.SolidSurface)),
        borderBrush = GlassTokens.BevelBorder3D,
        textPrimary = GlassTokens.TextPrimary,
        textSecondary = GlassTokens.TextSecondary,
        textTertiary = GlassTokens.TextTertiary,
        accentGlow = GlassTokens.AccentPrimary,
        backgroundBase = GlassTokens.SolidBackground,
        reduceTransparency = true
    )
}

@Composable
fun YManagerTheme(
    themeMode: GlassThemeMode = if (isSystemInDarkTheme()) GlassThemeMode.DARK_GLASS else GlassThemeMode.LIGHT_GLASS,
    dynamicColor: Boolean = false,
    reduceTransparency: Boolean = true,
    content: @Composable () -> Unit
) {
    val isLight = themeMode == GlassThemeMode.LIGHT_GLASS

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = Color(0xFF4F46E5),
            secondary = Color(0xFF0284C7),
            background = Color(0xFFF1F5F9),
            surface = Color(0xFFFFFFFF),
            onPrimary = Color.White,
            onBackground = Color(0xFF0F172A),
            onSurface = Color(0xFF0F172A)
        )
    } else {
        darkColorScheme(
            primary = GlassTokens.AccentPrimary,
            secondary = GlassTokens.AccentCyan,
            background = GlassTokens.SolidBackground,
            surface = GlassTokens.SolidSurface,
            onPrimary = Color.White,
            onBackground = GlassTokens.TextPrimary,
            onSurface = GlassTokens.TextPrimary
        )
    }

    val glassPalette = if (isLight) {
        GlassColorPalette(
            surfaceGlass = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFF8FAFC),
            surfaceBrush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9))),
            borderBrush = Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1))),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textTertiary = Color(0xFF94A3B8),
            accentGlow = Color(0xFF4F46E5),
            backgroundBase = Color(0xFFF1F5F9),
            reduceTransparency = true
        )
    } else {
        GlassColorPalette(
            surfaceGlass = GlassTokens.SolidSurface,
            surfaceElevated = GlassTokens.SolidSurfaceElevated,
            surfaceBrush = Brush.verticalGradient(
                listOf(
                    Color(0xFF182232),
                    Color(0xFF131A26)
                )
            ),
            borderBrush = GlassTokens.BevelBorder3D,
            textPrimary = GlassTokens.TextPrimary,
            textSecondary = GlassTokens.TextSecondary,
            textTertiary = GlassTokens.TextTertiary,
            accentGlow = GlassTokens.AccentPrimary,
            backgroundBase = GlassTokens.SolidBackground,
            reduceTransparency = true
        )
    }

    CompositionLocalProvider(LocalGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
