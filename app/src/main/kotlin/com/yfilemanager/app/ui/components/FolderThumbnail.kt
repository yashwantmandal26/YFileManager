package com.yfilemanager.app.ui.components

import android.webkit.MimeTypeMap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

@Composable
internal fun FolderThumbnail(folder: FileItem, targetSizePx: Int, iconSizeDp: Int) {
    val palette = LocalGlassPalette.current
    val folderTint = if (palette.isDark) Color(0xFFF0BA73) else Color(0xFFA96622)
    val media by produceState(emptyList<FileItem>(), folder.path, folder.lastModified) {
        value = loadFolderMedia(folder.path)
    }

    if (media.isEmpty()) {
        Icon(Icons.Rounded.Folder, null, modifier = Modifier.size(iconSizeDp.dp), tint = folderTint)
        return
    }

    val description = "Folder preview: " + media.joinToString { it.name }
    val rows = media.chunked(2)
    BoxWithConstraints(modifier = Modifier.fillMaxSize().semantics { contentDescription = description }) {
        Icon(
            Icons.Rounded.Folder,
            contentDescription = null,
            tint = folderTint,
            modifier = Modifier.fillMaxSize()
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = maxHeight * 0.09f)
                .fillMaxWidth(0.64f)
                .fillMaxHeight(0.42f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    row.forEach { file ->
                        Box(
                            modifier = Modifier.weight(1f).fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            FileThumbnail(file, targetSizePx = targetSizePx / 2, iconSizeDp = 8)
                        }
                    }
                }
            }
        }
    }
}

private val folderPreviewDispatcher = Dispatchers.IO.limitedParallelism(4)

private suspend fun loadFolderMedia(path: String): List<FileItem> = withContext(folderPreviewDispatcher) {
    try {
        Files.newDirectoryStream(File(path).toPath()).use { children ->
            val media = mutableListOf<FileItem>()
            val mimeTypes = MimeTypeMap.getSingleton()
            for (child in children) {
                ensureActive()
                val name = child.fileName.toString()
                if (name.startsWith('.')) continue
                val extension = name.substringAfterLast('.', "").lowercase()
                val type = mimeTypes.getMimeTypeFromExtension(extension)
                val isMedia = extension in FileCategory.IMAGES.extensions ||
                    extension in FileCategory.VIDEOS.extensions ||
                    type?.startsWith("image/") == true || type?.startsWith("video/") == true
                if (!isMedia || !Files.isRegularFile(child)) continue
                val file = child.toFile()
                media.add(FileItem(file.path, name, file.path, mimeType = type, lastModified = file.lastModified()))
                if (media.size == 4) break
            }
            media
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}
