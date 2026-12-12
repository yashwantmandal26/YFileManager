package com.yfilemanager.app.ui.components

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun FileThumbnail(item: FileItem, targetSizePx: Int, iconSizeDp: Int) {
    if (item.isDirectory) {
        FolderThumbnail(item, targetSizePx, iconSizeDp)
        return
    }

    val context = LocalContext.current
    var imageFailed by remember(item.path, item.lastModified) { mutableStateOf(false) }
    val isImage = item.category == FileCategory.IMAGES || item.mimeType?.startsWith("image/") == true
    val isVideo = item.category == FileCategory.VIDEOS || item.mimeType?.startsWith("video/") == true

    if (isImage && !imageFailed) {
        val request = remember(context, item.path, item.lastModified, targetSizePx) {
            ImageRequest.Builder(context)
                .data(File(item.path))
                .size(targetSizePx)
                .memoryCacheKey("${item.path}_${item.lastModified}_$targetSizePx")
                .diskCacheKey("${item.path}_${item.lastModified}")
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { imageFailed = true },
            modifier = Modifier.fillMaxSize()
        )
    } else if (isVideo) {
        val key = "${item.path}_${item.lastModified}_$targetSizePx"
        val bitmap by produceState(videoThumbnails.get(key), key) {
            value = withContext(videoThumbnailDispatcher) {
                videoThumbnails.get(key) ?: createVideoThumbnail(item.path, targetSizePx)?.also {
                    videoThumbnails.put(key, it)
                }
            }
        }
        val frame = bitmap
        if (frame != null) {
            Image(
                bitmap = remember(frame) { frame.asImageBitmap() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(FileCategory.VIDEOS.icon, null, tint = FileCategory.VIDEOS.accentColor, modifier = Modifier.size(iconSizeDp.dp))
        }
    } else {
        Icon(
            imageVector = item.category.icon,
            contentDescription = null,
            tint = item.category.accentColor,
            modifier = Modifier.size(iconSizeDp.dp)
        )
    }
}

private val videoThumbnailDispatcher = Dispatchers.IO.limitedParallelism(2)
private val videoThumbnails = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
}

@Suppress("DEPRECATION")
private fun createVideoThumbnail(path: String, size: Int): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ThumbnailUtils.createVideoThumbnail(File(path), Size(size, size), null)
    } else {
        ThumbnailUtils.createVideoThumbnail(path, MediaStore.Video.Thumbnails.MINI_KIND)
    }
}.getOrNull()
