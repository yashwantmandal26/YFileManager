package com.ymanager.app.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ymanager.app.core.designsystem.GlassTokens
import com.ymanager.app.core.designsystem.LocalGlassPalette

data class Breadcrumb(
    val name: String,
    val path: String
)

@Composable
fun BreadcrumbBar(
    currentPath: String,
    rootPath: String,
    onNavigateToPath: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalGlassPalette.current
    val scrollState = rememberScrollState()

    // Parse breadcrumbs
    val crumbs = mutableListOf<Breadcrumb>()
    crumbs.add(Breadcrumb(name = "Internal", path = rootPath))

    if (currentPath.startsWith(rootPath) && currentPath != rootPath) {
        val relative = currentPath.removePrefix(rootPath).trimStart('/')
        val segments = relative.split('/')
        var accumulated = rootPath
        for (seg in segments) {
            if (seg.isNotEmpty()) {
                accumulated += "/$seg"
                crumbs.add(Breadcrumb(name = seg, path = accumulated))
            }
        }
    }

    LaunchedEffect(crumbs.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        crumbs.forEachIndexed { index, crumb ->
            val isLast = index == crumbs.lastIndex

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(GlassTokens.RadiusChip))
                    .background(
                        if (isLast) GlassTokens.SolidSurfaceElevated else GlassTokens.SolidSurface
                    )
                    .border(
                        width = 1.dp,
                        color = if (isLast) palette.accentGlow else Color(0xFF263345),
                        shape = RoundedCornerShape(GlassTokens.RadiusChip)
                    )
                    .clickable { onNavigateToPath(crumb.path) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (index == 0) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = null,
                            tint = if (isLast) palette.accentGlow else palette.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = crumb.name,
                        color = if (isLast) Color.White else palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }

            if (!isLast) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = palette.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
