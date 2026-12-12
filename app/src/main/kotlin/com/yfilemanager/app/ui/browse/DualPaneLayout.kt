package com.yfilemanager.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yfilemanager.app.core.designsystem.LocalGlassPalette

@Composable
fun DualPaneLayout(
    primaryPane: @Composable () -> Unit,
    secondaryPane: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val dividerColor = LocalGlassPalette.current.borderColor

    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= 560.dp) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) { primaryPane() }
                Box(Modifier.width(2.dp).fillMaxHeight().background(dividerColor))
                Box(Modifier.weight(1f).fillMaxHeight()) { secondaryPane() }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) { primaryPane() }
                Box(Modifier.height(2.dp).fillMaxWidth().background(dividerColor))
                Box(Modifier.weight(1f).fillMaxWidth()) { secondaryPane() }
            }
        }
    }
}
