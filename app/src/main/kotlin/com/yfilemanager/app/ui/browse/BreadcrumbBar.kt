package com.yfilemanager.app.ui.browse

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.core.designsystem.GlassTokens
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.ui.BrowseMode

internal data class Breadcrumb(
    val name: String,
    val path: String
)

internal fun folderBreadcrumbs(currentPath: String, rootPath: String): List<Breadcrumb> = buildList {
    val root = rootPath.trimEnd('/')
    val current = currentPath.trimEnd('/')
    add(Breadcrumb(name = "Internal", path = rootPath))
    if (current == root) return@buildList

    val prefix = "$root/"
    if (!current.startsWith(prefix)) {
        add(Breadcrumb(name = current.substringAfterLast('/'), path = currentPath))
        return@buildList
    }

    var path = root
    current.removePrefix(prefix).split('/').filter(String::isNotEmpty).forEach { name ->
        path = "$path/$name"
        add(Breadcrumb(name, path))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BreadcrumbBar(
    currentPath: String,
    rootPath: String,
    onNavigateToPath: (String) -> Unit,
    modifier: Modifier = Modifier,
    browseMode: BrowseMode = BrowseMode.Folder(currentPath)
) {
    val palette = LocalGlassPalette.current

    if (browseMode is BrowseMode.Category) {
        val cat = browseMode.category
        Row(
            modifier = modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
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
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        return
    }

    val crumbs = remember(currentPath, rootPath) { folderBreadcrumbs(currentPath, rootPath) }
    val pathScroll = rememberScrollState()
    var pathHeight by remember { mutableIntStateOf(0) }
    val viewportHeight = pathScroll.viewportSize
    LaunchedEffect(currentPath, pathHeight, viewportHeight) {
        if (viewportHeight > 0) {
            pathScroll.animateScrollTo((pathHeight - viewportHeight).coerceAtLeast(0))
        }
    }

    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 132.dp)
            .verticalScroll(pathScroll)
            .onSizeChanged { pathHeight = it.height }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        crumbs.forEachIndexed { index, crumb ->
            key(crumb.path) {
                FolderBreadcrumb(
                    crumb = crumb,
                    isRoot = index == 0,
                    isCurrent = index == crumbs.lastIndex,
                    onClick = { onNavigateToPath(crumb.path) }
                )
            }
        }
    }
}

@Composable
private fun FolderBreadcrumb(
    crumb: Breadcrumb,
    isRoot: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(GlassTokens.RadiusChip)
    val background by animateColorAsState(
        if (isCurrent) palette.accentContainer else palette.surfaceGlass.copy(alpha = 0.65f),
        tween(180), label = "Breadcrumb background"
    )
    val border by animateColorAsState(
        if (isCurrent) palette.accentGlow else palette.borderColor.copy(alpha = 0.55f),
        tween(180), label = "Breadcrumb border"
    )
    val textColor by animateColorAsState(
        if (isCurrent) palette.accentOnContainer else palette.textSecondary,
        tween(180), label = "Breadcrumb text"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!isRoot) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(14.dp)
            )
        }
        Row(
            modifier = Modifier
                .clip(shape)
                .background(background)
                .border(1.dp, border, shape)
                .semantics { selected = isCurrent }
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isRoot) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(crumb.name, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
