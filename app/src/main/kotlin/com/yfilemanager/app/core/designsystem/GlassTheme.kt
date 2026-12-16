package com.yfilemanager.app.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class GlassThemeMode(val label: String, val subtitle: String) {
    DARK_GLASS("Midnight Slate", "Charcoal surfaces with violet accents"),
    AMOLED_BLACK("AMOLED Pitch", "Pure #000000 battery-saving black"),
    LIGHT_GLASS("Porcelain Light", "Crisp bright daylight contrast")
}

@Immutable
data class GlassColorPalette(
    val surfaceGlass: Color,
    val surfaceElevated: Color,
    val surfacePressed: Color,
    val surfaceSelected: Color,
    val borderColor: Color,
    val surfaceBrush: Brush,
    val borderBrush: Brush,
    val borderFocusedBrush: Brush,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accentGlow: Color,
    val accentContainer: Color,
    val accentOnContainer: Color,
    val backgroundBrush: Brush,
    val successColor: Color,
    val successContainer: Color,
    val dangerColor: Color,
    val dangerContainer: Color,
    val isDark: Boolean,
    val reduceTransparency: Boolean = true
) {
    val searchSurface: Color get() = if (isDark) surfaceElevated else surfaceGlass
}

val LocalGlassPalette = staticCompositionLocalOf {
    GlassColorPalette(
        surfaceGlass = GlassTokens.SolidSurface,
        surfaceElevated = GlassTokens.SolidSurfaceElevated,
        surfacePressed = GlassTokens.SolidSurfacePressed,
        surfaceSelected = Color(0xFF26334F),
        borderColor = Color(0xFF263345),
        surfaceBrush = Brush.verticalGradient(listOf(GlassTokens.SolidSurface, GlassTokens.SolidSurface)),
        borderBrush = GlassTokens.BevelBorder3D,
        borderFocusedBrush = GlassTokens.BevelBorderFocused,
        textPrimary = GlassTokens.TextPrimary,
        textSecondary = GlassTokens.TextSecondary,
        textTertiary = GlassTokens.TextTertiary,
        accentGlow = GlassTokens.AccentPrimary,
        accentContainer = Color(0xFF312E81),
        accentOnContainer = Color(0xFFA5B4FC),
        backgroundBrush = Brush.verticalGradient(listOf(GlassTokens.SolidBackground, GlassTokens.SolidBackgroundEnd)),
        successColor = Color(0xFF34D399),
        successContainer = Color(0xFF064E3B),
        dangerColor = Color(0xFFEF4444),
        dangerContainer = Color(0xFF3B1219),
        isDark = true,
        reduceTransparency = true
    )
}

@Composable
fun YFileManagerTheme(
    themeMode: GlassThemeMode = if (isSystemInDarkTheme()) GlassThemeMode.DARK_GLASS else GlassThemeMode.LIGHT_GLASS,
    dynamicColor: Boolean = false,
    reduceTransparency: Boolean = true,
    content: @Composable () -> Unit
) {
    val isLight = themeMode == GlassThemeMode.LIGHT_GLASS
    val isAmoled = themeMode == GlassThemeMode.AMOLED_BLACK

    val targetBackground = when (themeMode) {
        GlassThemeMode.LIGHT_GLASS -> Color(0xFFEEEEF3)
        GlassThemeMode.AMOLED_BLACK -> Color(0xFF000000)
        GlassThemeMode.DARK_GLASS -> GlassTokens.SolidBackground
    }
    val targetBackgroundEnd = when (themeMode) {
        GlassThemeMode.LIGHT_GLASS -> Color(0xFFE0E1EB)
        GlassThemeMode.AMOLED_BLACK -> Color(0xFF000000)
        GlassThemeMode.DARK_GLASS -> GlassTokens.SolidBackgroundEnd
    }
    val targetSurface = when (themeMode) {
        GlassThemeMode.LIGHT_GLASS -> Color(0xFFFFFFFF)
        GlassThemeMode.AMOLED_BLACK -> Color(0xFF15151B)
        GlassThemeMode.DARK_GLASS -> GlassTokens.SolidSurface
    }
    val targetElevated = when (themeMode) {
        GlassThemeMode.LIGHT_GLASS -> Color(0xFFE9E9F2)
        GlassThemeMode.AMOLED_BLACK -> Color(0xFF202029)
        GlassThemeMode.DARK_GLASS -> GlassTokens.SolidSurfaceElevated
    }
    val targetPressed = when (themeMode) {
        GlassThemeMode.LIGHT_GLASS -> Color(0xFFE2E8F0)
        GlassThemeMode.AMOLED_BLACK -> Color(0xFF09090B)
        GlassThemeMode.DARK_GLASS -> GlassTokens.SolidSurfacePressed
    }
    val targetSelected = when (themeMode) {
        GlassThemeMode.LIGHT_GLASS -> Color(0xFFE0E7FF)
        GlassThemeMode.AMOLED_BLACK -> Color(0xFF1E1B4B)
        GlassThemeMode.DARK_GLASS -> Color(0xFF26334F)
    }
    val targetBorder = when (themeMode) {
        GlassThemeMode.LIGHT_GLASS -> Color(0xFFC9CAD8)
        GlassThemeMode.AMOLED_BLACK -> Color(0xFF30303A)
        GlassThemeMode.DARK_GLASS -> Color(0xFF414251)
    }
    val targetTextPrimary = if (isLight) Color(0xFF0F172A) else Color(0xFFFFFFFF)
    val targetTextSecondary = if (isLight) Color(0xFF475569) else Color(0xFF94A3B8)
    val targetTextTertiary = if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
    val targetAccent = if (isLight) Color(0xFF4F46E5) else GlassTokens.AccentPrimary
    val targetAccentContainer = when (themeMode) {
        GlassThemeMode.LIGHT_GLASS -> Color(0xFFE0E7FF)
        GlassThemeMode.AMOLED_BLACK -> Color(0xFF1E1B4B)
        GlassThemeMode.DARK_GLASS -> Color(0xFF312E81)
    }
    val targetAccentOnContainer = if (isLight) Color(0xFF3730A3) else Color(0xFFA5B4FC)

    val animSpec = tween<Color>(durationMillis = MotionTokens.Theme)
    val backgroundBase by animateColorAsState(targetBackground, animSpec, label = "ThemeBg")
    val backgroundEnd by animateColorAsState(targetBackgroundEnd, animSpec, label = "ThemeBgEnd")
    val surfaceGlass by animateColorAsState(targetSurface, animSpec, label = "ThemeSurf")
    val surfaceElevated by animateColorAsState(targetElevated, animSpec, label = "ThemeElev")
    val surfacePressed by animateColorAsState(targetPressed, animSpec, label = "ThemePress")
    val surfaceSelected by animateColorAsState(targetSelected, animSpec, label = "ThemeSel")
    val borderColor by animateColorAsState(targetBorder, animSpec, label = "ThemeBorder")
    val textPrimary by animateColorAsState(targetTextPrimary, animSpec, label = "ThemeTxt1")
    val textSecondary by animateColorAsState(targetTextSecondary, animSpec, label = "ThemeTxt2")
    val textTertiary by animateColorAsState(targetTextTertiary, animSpec, label = "ThemeTxt3")
    val accentGlow by animateColorAsState(targetAccent, animSpec, label = "ThemeAccent")
    val accentContainer by animateColorAsState(targetAccentContainer, animSpec, label = "ThemeAccentC")
    val accentOnContainer by animateColorAsState(targetAccentOnContainer, animSpec, label = "ThemeAccentOnC")

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = targetAccent,
            secondary = Color(0xFF0284C7),
            background = targetBackground,
            surface = targetSurface,
            surfaceVariant = targetElevated,
            onPrimary = Color.White,
            onBackground = targetTextPrimary,
            onSurface = targetTextPrimary,
            onSurfaceVariant = targetTextSecondary
        )
    } else {
        darkColorScheme(
            primary = targetAccent,
            secondary = GlassTokens.AccentCyan,
            background = targetBackground,
            surface = targetSurface,
            surfaceVariant = targetElevated,
            onPrimary = Color.White,
            onBackground = targetTextPrimary,
            onSurface = targetTextPrimary,
            onSurfaceVariant = targetTextSecondary
        )
    }

    val borderBrush = when {
        isLight -> GlassTokens.BevelBorderLight
        isAmoled -> GlassTokens.BevelBorderAmoled
        else -> GlassTokens.BevelBorder3D
    }

    val glassPalette = GlassColorPalette(
        surfaceGlass = surfaceGlass,
        surfaceElevated = surfaceElevated,
        surfacePressed = surfacePressed,
        surfaceSelected = surfaceSelected,
        borderColor = borderColor,
        surfaceBrush = Brush.verticalGradient(listOf(surfaceElevated, surfaceGlass)),
        borderBrush = borderBrush,
        borderFocusedBrush = GlassTokens.BevelBorderFocused,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textTertiary = textTertiary,
        accentGlow = accentGlow,
        accentContainer = accentContainer,
        accentOnContainer = accentOnContainer,
        backgroundBrush = Brush.verticalGradient(listOf(backgroundBase, backgroundEnd)),
        successColor = if (isLight) Color(0xFF059669) else Color(0xFF34D399),
        successContainer = if (isLight) Color(0xFFD1FAE5) else Color(0xFF064E3B),
        dangerColor = if (isLight) Color(0xFFDC2626) else Color(0xFFEF4444),
        dangerContainer = if (isLight) Color(0xFFFEE2E2) else Color(0xFF3B1219),
        isDark = !isLight,
        reduceTransparency = reduceTransparency
    )

    CompositionLocalProvider(LocalGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
