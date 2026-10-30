package com.ymanager.app.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Modern 3D Solid Scaffold.
 * Clean, distraction-free solid background with high contrast and zero blur haze.
 */
@Composable
fun GlassScaffold(
    modifier: Modifier = Modifier,
    enableAuroraMesh: Boolean = false,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    val palette = LocalGlassPalette.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.backgroundBase)
    ) {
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
