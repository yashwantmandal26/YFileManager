package com.ymanager.app.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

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
    val reduceTransparency: Boolean = false
)

val LocalGlassPalette = staticCompositionLocalOf {
    GlassColorPalette(
        surfaceGlass = Color(0x33FFFFFF),
        surfaceElevated = Color(0x4DFFFFFF),
        surfaceBrush = Brush.linearGradient(listOf(Color(0xFF1E2640).copy(alpha = 0.75f), Color(0xFF111827).copy(alpha = 0.60f))),
        borderBrush = GlassTokens.SpecularBorderDark,
        textPrimary = Color.White,
        textSecondary = Color(0xB3FFFFFF),
        textTertiary = Color(0x80FFFFFF),
        accentGlow = Color(0xFF64B5F6),
        backgroundBase = Color(0xFF0F172A),
        reduceTransparency = false
    )
}

@Composable
fun YManagerTheme(
    themeMode: GlassThemeMode = if (isSystemInDarkTheme()) GlassThemeMode.DARK_GLASS else GlassThemeMode.LIGHT_GLASS,
    dynamicColor: Boolean = true,
    reduceTransparency: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isDark = themeMode != GlassThemeMode.LIGHT_GLASS

    // Material 3 Color base
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> darkColorScheme(
            primary = Color(0xFF818CF8),
            secondary = Color(0xFF38BDF8),
            background = if (themeMode == GlassThemeMode.AMOLED_BLACK) Color.Black else Color(0xFF090D16),
            surface = Color(0xFF131B2E)
        )
        else -> lightColorScheme(
            primary = Color(0xFF4F46E5),
            secondary = Color(0xFF0284C7),
            background = Color(0xFFF1F5F9),
            surface = Color.White
        )
    }

    val glassPalette = when {
        reduceTransparency -> GlassColorPalette(
            surfaceGlass = if (isDark) Color(0xFF1E293B) else Color(0xFFFFFFFF),
            surfaceElevated = if (isDark) Color(0xFF334155) else Color(0xFFF8FAFC),
            surfaceBrush = Brush.linearGradient(
                if (isDark) listOf(Color(0xFF1E293B), Color(0xFF1E293B))
                else listOf(Color(0xFFFFFFFF), Color(0xFFFFFFFF))
            ),
            borderBrush = Brush.linearGradient(listOf(Color.Gray.copy(alpha = 0.3f), Color.Gray.copy(alpha = 0.1f))),
            textPrimary = if (isDark) Color.White else Color(0xFF0F172A),
            textSecondary = if (isDark) Color(0xCCFFFFFF) else Color(0xFF475569),
            textTertiary = if (isDark) Color(0x80FFFFFF) else Color(0xFF94A3B8),
            accentGlow = colorScheme.primary,
            backgroundBase = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC),
            reduceTransparency = true
        )
        themeMode == GlassThemeMode.AMOLED_BLACK -> GlassColorPalette(
            surfaceGlass = Color(0xFF121212),
            surfaceElevated = Color(0xFF1E1E1E),
            surfaceBrush = Brush.linearGradient(listOf(Color(0xFF18181B), Color(0xFF09090B))),
            borderBrush = GlassTokens.SpecularBorderAmoled,
            textPrimary = Color.White,
            textSecondary = Color(0xCCFFFFFF),
            textTertiary = Color(0x80FFFFFF),
            accentGlow = Color(0xFF38BDF8),
            backgroundBase = Color.Black,
            reduceTransparency = false
        )
        themeMode == GlassThemeMode.DARK_GLASS -> GlassColorPalette(
            surfaceGlass = Color.White.copy(alpha = GlassTokens.SurfaceAlphaDark),
            surfaceElevated = Color.White.copy(alpha = 0.22f),
            surfaceBrush = Brush.linearGradient(
                listOf(
                    Color(0xFF1E293B).copy(alpha = 0.82f),
                    Color(0xFF0F172A).copy(alpha = 0.68f)
                )
            ),
            borderBrush = GlassTokens.SpecularBorderDark,
            textPrimary = Color.White,
            textSecondary = Color(0xCCFFFFFF),
            textTertiary = Color(0x99FFFFFF),
            accentGlow = Color(0xFF818CF8),
            backgroundBase = Color(0xFF090D16),
            reduceTransparency = false
        )
        else -> GlassColorPalette(
            surfaceGlass = Color.White.copy(alpha = GlassTokens.SurfaceAlphaLight),
            surfaceElevated = Color.White.copy(alpha = 0.35f),
            surfaceBrush = Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.92f),
                    Color.White.copy(alpha = 0.82f)
                )
            ),
            borderBrush = GlassTokens.SpecularBorderLight,
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF334155),
            textTertiary = Color(0xFF64748B),
            accentGlow = Color(0xFF4F46E5),
            backgroundBase = Color(0xFFF1F5F9),
            reduceTransparency = false
        )
    }

    CompositionLocalProvider(LocalGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
