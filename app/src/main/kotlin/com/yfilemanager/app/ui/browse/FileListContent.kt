package com.yfilemanager.app.ui.browse

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.ui.components.FileThumbnail
import kotlinx.coroutines.launch

private enum class FileViewState {
    LOADING,
    EMPTY,
    GRID,
    LIST
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListContent(
    items: List<FileItem>,
    isGridView: Boolean,
    selectedItems: Set<FileItem>,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    emptyMessage: String = "This folder is empty",
    onItemInfoClick: ((FileItem) -> Unit)? = null,
    compactList: Boolean = false,
    bottomContentPadding: Dp? = null,
    showDateAdded: Boolean = false,
    directoryPath: String? = null,
    trailingContent: (@Composable (FileItem) -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState()
) {
    val palette = LocalGlassPalette.current
    val coroutineScope = rememberCoroutineScope()

    val viewState = when {
        isLoading && items.isEmpty() -> FileViewState.LOADING
        items.isEmpty() -> FileViewState.EMPTY
        isGridView -> FileViewState.GRID
        else -> FileViewState.LIST
    }

    val contentOpacity = remember(directoryPath, viewState) {
        Animatable(if (viewState == FileViewState.LOADING) 1f else 0.84f)
    }
    LaunchedEffect(contentOpacity) {
        if (contentOpacity.value < 1f) contentOpacity.animateTo(1f, tween(MotionTokens.Enter))
    }
    val revealContent = Modifier.graphicsLayer { alpha = contentOpacity.value }

    val showScrollTop by remember(viewState, listState, gridState) {
        derivedStateOf {
            when (viewState) {
                FileViewState.LIST -> listState.firstVisibleItemIndex > 5
                FileViewState.GRID -> gridState.firstVisibleItemIndex > 8
                else -> false
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (viewState) {
            FileViewState.LOADING -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.dp,
                        color = palette.accentGlow
                    )
                }
            }

            FileViewState.EMPTY -> {
                Box(
                    modifier = Modifier.fillMaxSize().then(revealContent),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = emptyMessage,
                            color = palette.textSecondary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            FileViewState.GRID -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    modifier = Modifier.fillMaxSize().then(revealContent),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding ?: 140.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = items,
                        key = { it.path },
                        contentType = { if (it.isDirectory) "dir" else it.category.name }
                    ) { item ->
                        val isSelected = selectedItems.contains(item)
                        val cardShape = RoundedCornerShape(16.dp)
                        val cardBg = if (isSelected) palette.surfaceSelected else palette.surfaceGlass

                        GlassCard(
                            modifier = Modifier.fillMaxWidth().animateItem(
                                fadeInSpec = null, fadeOutSpec = null, placementSpec = tween(MotionTokens.Enter)
                            ),
                            shape = cardShape,
                            enablePressScale = false,
                            elevation = 0.dp,
                            customSurfaceColor = cardBg,
                            customBorderBrush = if (isSelected) palette.borderFocusedBrush else null,
                            borderWidth = if (isSelected) 1.5.dp else 1.dp,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.surfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FileThumbnail(
                                        item = item,
                                        targetSizePx = 192,
                                        iconSizeDp = 28
                                    )

                                    SelectionOverlay(isSelected, iconSizeDp = 24)
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = item.name,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Text(
                                    text = item.formattedSize,
                                    color = palette.textSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            FileViewState.LIST -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().then(revealContent),
                    contentPadding = if (compactList) {
                        PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = bottomContentPadding ?: 16.dp)
                    } else {
                        PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding ?: 140.dp)
                    }
                ) {
                    itemsIndexed(
                        items = items,
                        key = { _, item -> item.path },
                        contentType = { _, item -> if (item.isDirectory) "dir" else item.category.name }
                    ) { index, item ->
                        val isSelected = selectedItems.contains(item)
                        val top = if (index == 0) 16.dp else 0.dp
                        val bottom = if (index == items.lastIndex) 16.dp else 0.dp
                        val date = if (showDateAdded && item.dateAdded > 0) {
                            FileItem.formatTimestamp(item.dateAdded)
                        } else {
                            item.formattedDate
                        }
                        val cardShape = if (isSelected) RoundedCornerShape(10.dp) else {
                            RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
                        }
                        val cardBg = if (isSelected) palette.surfaceSelected else palette.surfaceGlass

                        GlassCard(
                            modifier = Modifier.fillMaxWidth().animateItem(
                                fadeInSpec = null, fadeOutSpec = null, placementSpec = tween(MotionTokens.Enter)
                            ),
                            shape = cardShape,
                            enablePressScale = false,
                            elevation = 0.dp,
                            customSurfaceColor = cardBg,
                            customBorderBrush = if (isSelected) palette.borderFocusedBrush else SolidColor(Color.Transparent),
                            borderWidth = if (isSelected) 1.5.dp else 1.dp,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (compactList) 8.dp else 10.dp,
                                        end = if (compactList) 2.dp else 4.dp,
                                        top = if (compactList) 4.dp else 8.dp,
                                        bottom = if (compactList) 4.dp else 8.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (compactList) 6.dp else 10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (compactList) 36.dp else 42.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (item.isDirectory) palette.surfacePressed else palette.surfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FileThumbnail(
                                        item = item,
                                        targetSizePx = 144,
                                        iconSizeDp = if (compactList) 24 else 29
                                    )

                                    SelectionOverlay(isSelected, iconSizeDp = 20)
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        color = palette.textPrimary,
                                        fontSize = if (compactList) 14.sp else 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (compactList && date.isNotEmpty()) {
                                            "${item.formattedSize} • $date"
                                        } else {
                                            date.ifEmpty { item.formattedSize }
                                        },
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (!compactList && date.isNotEmpty()) {
                                    Text(
                                        item.formattedSize,
                                        color = palette.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }

                                trailingContent?.invoke(item)

                                if (onItemInfoClick != null && selectedItems.isEmpty()) {
                                    IconButton(
                                        onClick = { onItemInfoClick(item) },
                                        modifier = Modifier.size(if (compactList) 36.dp else 42.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "Details",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (index != items.lastIndex && !isSelected) {
                                HorizontalDivider(
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                        .padding(start = if (compactList) 50.dp else 62.dp, end = 12.dp),
                                    color = palette.borderColor.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Scroll-to-Top Pill
        AnimatedVisibility(
            visible = showScrollTop,
            enter = scaleIn(tween(MotionTokens.Enter), initialScale = 0.9f) + fadeIn(tween(MotionTokens.Enter)),
            exit = scaleOut(tween(MotionTokens.Exit), targetScale = 0.9f) + fadeOut(tween(MotionTokens.Exit)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        ) {
            SmallFloatingActionButton(
                onClick = {
                    coroutineScope.launch {
                        if (isGridView) gridState.animateScrollToItem(0)
                        else listState.animateScrollToItem(0)
                    }
                },
                shape = CircleShape,
                containerColor = palette.surfaceElevated,
                contentColor = palette.accentGlow
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Scroll to top"
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.SelectionOverlay(visible: Boolean, iconSizeDp: Int) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(MotionTokens.Feedback)),
        exit = fadeOut(tween(MotionTokens.Feedback)),
        modifier = Modifier.matchParentSize()
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF4338CA).copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(iconSizeDp.dp))
        }
    }
}
