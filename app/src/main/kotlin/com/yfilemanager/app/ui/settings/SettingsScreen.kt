package com.yfilemanager.app.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.BuildConfig
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.GlassThemeMode
import com.yfilemanager.app.core.designsystem.GlassTokens
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.core.model.StorageInfo

@Composable
fun SettingsScreen(
    storageInfo: StorageInfo,
    themeMode: GlassThemeMode,
    onThemeModeChange: (GlassThemeMode) -> Unit,
    showHiddenFiles: Boolean,
    onToggleShowHiddenFiles: () -> Unit,
    isGridView: Boolean,
    onToggleGridView: () -> Unit,
    foldersFirst: Boolean,
    onToggleFoldersFirst: () -> Unit,
    onOpenWebShare: () -> Unit,
    onOpenCleaner: () -> Unit,
    onCheckForUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 120.dp, start = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Preferences",
                        color = palette.textPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Control appearance, storage & engine",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accentContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        color = palette.accentOnContainer,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Section: Appearance
        item(key = "sec_appearance") {
            Text(
                text = "Appearance",
                color = palette.accentGlow,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp)
            )
        }

        item(key = "theme_picker") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(GlassTokens.RadiusTile),
                customSurfaceColor = palette.surfaceGlass,
                elevation = GlassTokens.ElevationCard
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = palette.accentGlow,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Surface Theme",
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = themeMode.subtitle,
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassThemeMode.entries.forEach { mode ->
                            val selected = mode == themeMode
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) palette.accentGlow else palette.surfaceElevated,
                                animationSpec = tween(MotionTokens.Feedback),
                                label = "ThemeChipBg"
                            )
                            val chipBorder by animateColorAsState(
                                targetValue = if (selected) palette.accentGlow else palette.borderColor,
                                animationSpec = tween(MotionTokens.Feedback),
                                label = "ThemeChipBorder"
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(chipBg)
                                    .border(1.dp, chipBorder, RoundedCornerShape(12.dp))
                                    .clickable { onThemeModeChange(mode) }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (mode) {
                                        GlassThemeMode.DARK_GLASS -> "Slate"
                                        GlassThemeMode.AMOLED_BLACK -> "AMOLED"
                                        GlassThemeMode.LIGHT_GLASS -> "Light"
                                    },
                                    color = if (selected) Color.White else palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section: Display & Browsing
        item(key = "sec_browsing") {
            Text(
                text = "Browsing & Files",
                color = palette.accentGlow,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp)
            )
        }

        item(key = "toggle_hidden") {
            SettingsToggleCard(
                title = "Show Hidden Files",
                subtitle = "Display .nomedia, hidden configs, and dotfiles",
                icon = Icons.Rounded.Visibility,
                isChecked = showHiddenFiles,
                onCheckedChange = { onToggleShowHiddenFiles() }
            )
        }

        item(key = "toggle_grid") {
            SettingsToggleCard(
                title = "Grid View Mode",
                subtitle = "Display items in responsive 3D solid tiles",
                icon = Icons.Rounded.GridView,
                isChecked = isGridView,
                onCheckedChange = { onToggleGridView() }
            )
        }

        item(key = "toggle_folders_first") {
            SettingsToggleCard(
                title = "Folders Always First",
                subtitle = "Pin directories above files regardless of sort",
                icon = Icons.Rounded.Folder,
                isChecked = foldersFirst,
                onCheckedChange = { onToggleFoldersFirst() }
            )
        }

        // Section: Tools & Network
        item(key = "sec_tools") {
            Text(
                text = "Tools & Utilities",
                color = palette.accentGlow,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp)
            )
        }

        item(key = "web_share") {
            SettingsActionCard(
                title = "PC Wi-Fi Transfer Server",
                subtitle = "Wirelessly browse, download & upload from browser",
                icon = Icons.Rounded.Wifi,
                accentColor = Color(0xFF06B6D4),
                onClick = onOpenWebShare
            )
        }

        item(key = "cleaner") {
            SettingsActionCard(
                title = "Run Deep Storage Cleaner",
                subtitle = "Scan WhatsApp sent media, duplicates & old downloads",
                icon = Icons.Rounded.CleaningServices,
                accentColor = Color(0xFF10B981),
                onClick = onOpenCleaner
            )
        }

        // Section: Privacy & Storage Guarantee
        item(key = "sec_privacy") {
            Text(
                text = "Privacy & System",
                color = palette.accentGlow,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp)
            )
        }

        item(key = "app_updates") {
            SettingsActionCard(
                title = "Check for updates",
                subtitle = "Installed version ${BuildConfig.VERSION_NAME}",
                icon = Icons.Rounded.Refresh,
                accentColor = palette.accentGlow,
                onClick = onCheckForUpdates
            )
        }

        item(key = "privacy_card") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(GlassTokens.RadiusCard),
                customSurfaceColor = palette.surfaceElevated,
                elevation = GlassTokens.ElevationCard
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.successContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = palette.successColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "100% Local & Private",
                                color = palette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Zero tracking • Zero cloud uploads • Offline first",
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "YFileManager runs directly on your device's native hardware (${storageInfo.formattedFree} free of ${storageInfo.formattedTotal}). All file operations, hashing, and zip processing execute locally.",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalGlassPalette.current

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GlassTokens.RadiusTile),
        customSurfaceColor = palette.surfaceGlass,
        elevation = GlassTokens.ElevationCard
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.accentGlow,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column {
                    Text(
                        text = title,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Switch(
                checked = isChecked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = palette.accentGlow,
                    uncheckedThumbColor = palette.textSecondary,
                    uncheckedTrackColor = palette.surfaceElevated
                )
            )
        }
    }
}

@Composable
private fun SettingsActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GlassTokens.RadiusTile),
        customSurfaceColor = palette.surfaceGlass,
        elevation = GlassTokens.ElevationCard,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}
