package com.ymanager.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ymanager.app.core.designsystem.GlassTokens
import com.ymanager.app.core.designsystem.LocalGlassPalette

@Composable
fun DualPaneLayout(
    leftPane: @Composable () -> Unit,
    rightPane: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current

    Row(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            leftPane()
        }

        // Glass Divider
        Box(
            modifier = Modifier
                .width(GlassTokens.BorderWidthFocused)
                .fillMaxHeight()
                .background(palette.borderBrush)
        )

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            rightPane()
        }
    }
}
