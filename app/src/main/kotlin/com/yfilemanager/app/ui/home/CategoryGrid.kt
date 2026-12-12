package com.yfilemanager.app.ui.home

import androidx.compose.foundation.background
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
    FileCategory.DOWNLOADS, FileCategory.IMAGES, FileCategory.VIDEOS,
    FileCategory.DOCUMENTS, FileCategory.AUDIO, FileCategory.APKS
)

@Composable
fun CategoryGrid(onCategoryClick: (FileCategory) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        homeCategories.chunked(3).forEach { categories ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier.heightIn(min = 80.dp).clip(shape).background(palette.surfaceGlass)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 2.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
    ) {
        Box(
            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
