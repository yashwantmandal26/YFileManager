package com.yfilemanager.app.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Modern 3D Solid Scaffold.
 * Clean, distraction-free solid background with theme-aware base surface.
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
            .background(palette.backgroundBrush)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            content()
        }

        topBar()
        bottomBar()
        floatingActionButton()
    }
}
