package com.yfilemanager.app.ui.browse

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.core.designsystem.GlassTokens
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.ui.BrowseMode

data class Breadcrumb(
    val name: String,
    val path: String
)

@Composable
fun BreadcrumbBar(
    currentPath: String,
    rootPath: String,
    onNavigateToPath: (String) -> Unit,
    modifier: Modifier = Modifier,
    browseMode: BrowseMode = BrowseMode.Folder(currentPath)
) {
    val palette = LocalGlassPalette.current
    val scrollState = rememberScrollState()

    if (browseMode is BrowseMode.Category) {
        val cat = browseMode.category
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(GlassTokens.RadiusChip))
                    .background(palette.surfaceGlass)
                    .border(1.dp, palette.borderColor, RoundedCornerShape(GlassTokens.RadiusChip))
                    .clickable { onNavigateToPath(rootPath) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = "Internal Storage",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(16.dp)
            )

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(GlassTokens.RadiusChip))
                    .background(palette.surfaceElevated)
                    .border(1.dp, cat.accentColor, RoundedCornerShape(GlassTokens.RadiusChip))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = cat.icon,
                    contentDescription = null,
                    tint = cat.accentColor,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = cat.title,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        return
    }

    val crumbs = remember(currentPath, rootPath) {
        val list = mutableListOf<Breadcrumb>()
        list.add(Breadcrumb(name = "Internal", path = rootPath))

        if (currentPath.startsWith(rootPath) && currentPath != rootPath) {
            val relative = currentPath.removePrefix(rootPath).trimStart('/')
            val segments = relative.split('/')
            var accumulated = rootPath
            for (seg in segments) {
                if (seg.isNotEmpty()) {
                    accumulated += "/$seg"
                    list.add(Breadcrumb(name = seg, path = accumulated))
                }
            }
        }
        list
    }

    LaunchedEffect(crumbs.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .animateContentSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        crumbs.forEachIndexed { index, crumb ->
            val isLast = index == crumbs.lastIndex
            val bg by animateColorAsState(
                targetValue = if (isLast) palette.surfaceElevated else palette.surfaceGlass,
                animationSpec = tween(180),
                label = "CrumbBg"
            )
            val border by animateColorAsState(
                targetValue = if (isLast) palette.accentGlow else palette.borderColor,
                animationSpec = tween(180),
                label = "CrumbBorder"
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(GlassTokens.RadiusChip))
                    .background(bg)
                    .border(
                        width = 1.dp,
                        color = border,
                        shape = RoundedCornerShape(GlassTokens.RadiusChip)
                    )
                    .clickable { onNavigateToPath(crumb.path) }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                        color = if (isLast) palette.textPrimary else palette.textSecondary,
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
