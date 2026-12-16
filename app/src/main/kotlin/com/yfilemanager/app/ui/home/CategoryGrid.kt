package com.yfilemanager.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.model.FileCategory

private val homeCategories = listOf(
    FileCategory.DOWNLOADS, FileCategory.IMAGES, FileCategory.DOCUMENTS,
    FileCategory.VIDEOS, FileCategory.AUDIO, FileCategory.APKS
)

@Composable
fun CategoryGrid(onCategoryClick: (FileCategory) -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier.fillMaxWidth().clip(shape).background(palette.surfaceGlass)
            .border(1.dp, palette.borderColor, shape)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        homeCategories.chunked(2).forEachIndexed { index, categories ->
            if (index > 0) HorizontalDivider(
                modifier = Modifier.padding(horizontal = 8.dp),
                color = palette.borderColor.copy(alpha = 0.55f)
            )
            Row(Modifier.fillMaxWidth()) {
                categories.forEach { category ->
                    CategoryTile(category, { onCategoryClick(category) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(category: FileCategory, onClick: () -> Unit, modifier: Modifier) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = modifier.heightIn(min = 62.dp).clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                .background(category.accentColor.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                category.icon,
                contentDescription = null,
                tint = category.accentColor,
                modifier = Modifier.size(21.dp)
            )
        }
        Text(
            text = category.title,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
