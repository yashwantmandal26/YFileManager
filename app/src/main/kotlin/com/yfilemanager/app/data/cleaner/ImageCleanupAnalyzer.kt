package com.yfilemanager.app.data.cleaner

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class ImageCleanupAnalysis(
    val duplicateGroups: List<DuplicateGroup>,
    val oldScreenshots: List<FileItem>,
    val indexedImages: List<FileItem>,
    val totalIndexedImages: Int
)

class ImageCleanupAnalyzer(private val context: Context) {

    suspend fun analyzeImages(
        screenshotAgeDays: Int = DEFAULT_SCREENSHOT_AGE_DAYS
    ): ImageCleanupAnalysis = withContext(Dispatchers.IO) {
        val indexedImages = queryAllImages()
        val duplicates = findExactDuplicateImages(indexedImages)
        val oldScreenshots = findOldScreenshots(indexedImages, screenshotAgeDays)

        ImageCleanupAnalysis(
            duplicateGroups = duplicates,
            oldScreenshots = oldScreenshots,
            indexedImages = indexedImages,
            totalIndexedImages = indexedImages.size
        )
    }

    private suspend fun queryAllImages(): List<FileItem> {
        val items = mutableListOf<FileItem>()
        val seenPaths = HashSet<String>()
        val resolver = context.contentResolver

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.MIME_TYPE
        )

        try {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val takenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrBlank() || !seenPaths.add(path)) continue

                    val file = File(path)
                    if (!file.exists() || !file.isFile) continue

                    val mediaId = if (idCol >= 0) cursor.getLong(idCol) else -1L
                    val uri = if (mediaId >= 0L) {
                        ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, mediaId)
                    } else null

                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: file.name else file.name
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).takeIf { it > 0L } ?: file.length() else file.length()
                    val dateTaken = if (takenCol >= 0) cursor.getLong(takenCol) else 0L
                    val dateMod = if (modCol >= 0) cursor.getLong(modCol) * 1000L else 0L
                    val timestamp = when {
                        dateTaken > 0L -> dateTaken
                        dateMod > 0L -> dateMod
                        else -> file.lastModified()
                    }
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                    items.add(
                        FileItem(
                            id = path,
                            name = name,
                            path = path,
                            uri = uri,
                            size = size,
                            lastModified = timestamp,
                            isDirectory = false,
                            mimeType = mime
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        // Filesystem fallback for Screenshot directories if MediaStore missed any
        val screenshotDirs = listOf(
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Screenshots"),
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Screenshots")
        )
        for (dir in screenshotDirs) {
            coroutineContext.ensureActive()
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) continue
            dir.listFiles()?.forEach { f ->
                coroutineContext.ensureActive()
                if (f.isFile && FileCategory.IMAGES.extensions.contains(f.extension.lowercase())) {
                    if (seenPaths.add(f.absolutePath)) {
                        items.add(
                            FileItem(
                                id = f.absolutePath,
                                name = f.name,
                                path = f.absolutePath,
                                size = f.length(),
                                lastModified = f.lastModified(),
                                isDirectory = false
                            )
                        )
                    }
                }
            }
        }

        return items
    }

    companion object {
        const val DEFAULT_SCREENSHOT_AGE_DAYS = 60

        fun isScreenshot(item: FileItem): Boolean {
            if (item.isDirectory) return false
            val lowerPath = item.path.replace('\\', '/').lowercase()
            val lowerName = item.name.lowercase()
            return lowerPath.contains("/screenshots/") ||
                lowerName.startsWith("screenshot") ||
                lowerName.startsWith("screen_shot")
        }

        fun findOldScreenshots(
            images: List<FileItem>,
            ageDays: Int = DEFAULT_SCREENSHOT_AGE_DAYS,
            nowMillis: Long = System.currentTimeMillis()
        ): List<FileItem> {
            val cutoff = nowMillis - (ageDays.toLong() * 24L * 60L * 60L * 1000L)
            return images
                .filter { isScreenshot(it) && it.size > 0L && it.lastModified in 1L until cutoff }
                .sortedBy { it.lastModified }
        }

        suspend fun findExactDuplicateImages(images: List<FileItem>): List<DuplicateGroup> {
            val sizeBuckets = images
                .filter { it.size > 0L }
                .groupBy { it.size }
                .filter { it.value.size > 1 }

            val result = mutableListOf<DuplicateGroup>()
            for ((size, sameSizeFiles) in sizeBuckets) {
                coroutineContext.ensureActive()
                val quickBuckets = mutableMapOf<String, MutableList<FileItem>>()
                for (item in sameSizeFiles) {
                    coroutineContext.ensureActive()
                    val sig = sampleSignature(File(item.path), size) ?: continue
                    quickBuckets.getOrPut(sig) { mutableListOf() }.add(item)
                }

                for ((_, bucket) in quickBuckets) {
                    if (bucket.size <= 1) continue
                    val fullBuckets = mutableMapOf<String, MutableList<FileItem>>()
                    for (item in bucket) {
                        coroutineContext.ensureActive()
                        val fullHash = fullMd5(File(item.path)) ?: continue
                        fullBuckets.getOrPut(fullHash) { mutableListOf() }.add(item)
                    }

                    for ((hash, matches) in fullBuckets) {
                        if (matches.size > 1) {
                            result.add(
                                DuplicateGroup(
                                    hash = hash,
                                    size = size,
                                    files = matches.sortedBy { it.lastModified }
                                )
                            )
                        }
                    }
                }
            }
            return result.sortedByDescending { (it.files.size - 1) * it.size }
        }

        private fun sampleSignature(file: File, size: Long): String? {
            return try {
                val digest = MessageDigest.getInstance("MD5")
                val chunkSize = 64 * 1024
                val buffer = ByteArray(chunkSize)
                RandomAccessFile(file, "r").use { raf ->
                    val head = raf.read(buffer)
                    if (head > 0) digest.update(buffer, 0, head)
                    if (size > chunkSize * 3L) {
                        raf.seek(size / 2L)
                        val mid = raf.read(buffer)
                        if (mid > 0) digest.update(buffer, 0, mid)
                        raf.seek((size - chunkSize).coerceAtLeast(0L))
                        val tail = raf.read(buffer)
                        if (tail > 0) digest.update(buffer, 0, tail)
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            } catch (_: Exception) {
                null
            }
        }

        private suspend fun fullMd5(file: File): String? {
            return try {
                val digest = MessageDigest.getInstance("MD5")
                val buffer = ByteArray(128 * 1024)
                BufferedInputStream(FileInputStream(file), 128 * 1024).use { bis ->
                    var read: Int
                    while (bis.read(buffer).also { read = it } > 0) {
                        coroutineContext.ensureActive()
                        digest.update(buffer, 0, read)
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            } catch (_: Exception) {
                null
            }
        }
    }
}
