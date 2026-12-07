package com.yfilemanager.app.ui.browse

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.GlassTokens
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import kotlinx.coroutines.launch
import java.io.File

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
    listState: LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState()
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val viewState = when {
        isLoading && items.isEmpty() -> FileViewState.LOADING
        items.isEmpty() -> FileViewState.EMPTY
        isGridView -> FileViewState.GRID
        else -> FileViewState.LIST
    }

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
        AnimatedContent(
            targetState = viewState,
            transitionSpec = {
                (fadeIn(tween(200)) + scaleIn(initialScale = 0.985f, animationSpec = tween(220)))
                    .togetherWith(fadeOut(tween(140)))
            },
            label = "FileListViewState"
        ) { state ->
            when (state) {
                FileViewState.LOADING -> {
                    ShimmerLoadingList(isGrid = isGridView)
                }

                FileViewState.EMPTY -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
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
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 140.dp),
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = tween(130),
                                        fadeOutSpec = tween(100),
                                        placementSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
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
                                            iconSizeDp = 28,
                                            context = context
                                        )

                                        if (isSelected) {
                                            SelectionOverlay(iconSizeDp = 24)
                                        }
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
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = items,
                            key = { it.path },
                            contentType = { if (it.isDirectory) "dir" else it.category.name }
                        ) { item ->
                            val isSelected = selectedItems.contains(item)
                            val cardShape = RoundedCornerShape(14.dp)
                            val cardBg = if (isSelected) palette.surfaceSelected else palette.surfaceGlass

                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = tween(130),
                                        fadeOutSpec = tween(100),
                                        placementSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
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
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.surfaceElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        FileThumbnail(
                                            item = item,
                                            targetSizePx = 144,
                                            iconSizeDp = 24,
                                            context = context
                                        )

                                        if (isSelected) {
                                            SelectionOverlay(iconSizeDp = 20)
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            color = palette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (item.formattedDate.isNotEmpty()) {
                                                "${item.formattedSize} • ${item.formattedDate}"
                                            } else {
                                                item.formattedSize
                                            },
                                            color = palette.textSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (onItemInfoClick != null && selectedItems.isEmpty()) {
                                        IconButton(
                                            onClick = { onItemInfoClick(item) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = "Details",
                                                tint = palette.textTertiary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Scroll-to-Top Pill
        AnimatedVisibility(
            visible = showScrollTop,
            enter = scaleIn(spring(dampingRatio = 0.78f)) + fadeIn(),
            exit = scaleOut(tween(150)) + fadeOut(),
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
private fun FileThumbnail(
    item: FileItem,
    targetSizePx: Int,
    iconSizeDp: Int,
    context: android.content.Context
) {
    if (item.category == FileCategory.IMAGES && !item.isDirectory) {
        val request = remember(item.path, item.lastModified, targetSizePx) {
            ImageRequest.Builder(context)
                .data(File(item.path))
                .size(targetSizePx)
                .memoryCacheKey("${item.path}_${item.lastModified}_$targetSizePx")
                .diskCacheKey("${item.path}_${item.lastModified}")
                .crossfade(true)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Icon(
            imageVector = if (item.isDirectory) Icons.Rounded.Folder else item.category.icon,
            contentDescription = null,
            tint = item.category.accentColor,
            modifier = Modifier.size(iconSizeDp.dp)
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.SelectionOverlay(iconSizeDp: Int) {
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(Color(0xFF4338CA).copy(alpha = 0.86f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSizeDp.dp)
        )
    }
}

@Composable
private fun ShimmerLoadingList(isGrid: Boolean) {
    val palette = LocalGlassPalette.current
    val transition = rememberInfiniteTransition(label = "Shimmer")
    val translate by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ShimmerOffset"
    )

    val brush = Brush.linearGradient(
        colors = listOf(
            palette.surfaceGlass,
            palette.surfaceElevated,
            palette.surfaceGlass
        ),
        start = Offset(translate - 300f, 0f),
        end = Offset(translate, 200f)
    )

    if (isGrid) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            userScrollEnabled = false
        ) {
            items(12) {
                Box(
                    modifier = Modifier
                        .height(112.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(brush)
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            userScrollEnabled = false
        ) {
            items(9) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surfaceGlass)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(brush)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .width(170.dp)
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(brush)
                        )
                        Box(
                            modifier = Modifier
                                .width(110.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(brush)
                        )
                    }
                }
            }
        }
    }
}
