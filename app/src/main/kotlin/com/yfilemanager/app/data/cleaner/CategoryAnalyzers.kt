package com.yfilemanager.app.data.cleaner

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.yfilemanager.app.core.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

data class VideoCleanupExtras(
    val duplicateGroups: List<DuplicateGroup>,
    val oldScreenRecordings: List<FileItem>
)

data class DocumentCleanupExtras(
    val emptyDocuments: List<FileItem>,
    val heavyDocuments: List<FileItem>
)

data class MiscCleanupExtras(
    val redundantApks: List<FileItem>,
    val extractedArchives: List<FileItem>,
    val residualJunk: List<FileItem>
)

class CategoryAnalyzers(private val context: Context? = null) {

    suspend fun analyzeVideos(screenRecAgeDays: Int = 60): VideoCleanupExtras = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext VideoCleanupExtras(emptyList(), emptyList())
        val videos = queryIndexedVideos(ctx)
        val duplicates = ImageCleanupAnalyzer.findExactDuplicateImages(videos)
        val cutoff = System.currentTimeMillis() - (screenRecAgeDays.toLong() * 24L * 60L * 60L * 1000L)
        val oldScreenRecs = videos.filter { item ->
            val lowerPath = item.path.replace('\\', '/').lowercase()
            val lowerName = item.name.lowercase()
            val isScreenRec = lowerPath.contains("/screenrecords/") ||
                lowerPath.contains("/screenrecorder/") ||
                lowerName.startsWith("screen_recording") ||
                lowerName.startsWith("screenrecord")
            isScreenRec && item.lastModified in 1L until cutoff
        }.sortedBy { it.lastModified }

        VideoCleanupExtras(
            duplicateGroups = duplicates,
            oldScreenRecordings = oldScreenRecs
        )
    }

    private suspend fun queryIndexedVideos(ctx: Context): List<FileItem> {
        val items = mutableListOf<FileItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE
        )
        try {
            ctx.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrBlank()) continue
                    val file = File(path)
                    if (!file.exists() || !file.isFile) continue

                    val mediaId = if (idCol >= 0) cursor.getLong(idCol) else -1L
                    val uri = if (mediaId >= 0L) {
                        ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, mediaId)
                    } else null
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: file.name else file.name
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).takeIf { it > 0L } ?: file.length() else file.length()
                    val date = if (modCol >= 0) cursor.getLong(modCol) * 1000L else file.lastModified()
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                    items.add(
                        FileItem(
                            id = path,
                            name = name,
                            path = path,
                            uri = uri,
                            size = size,
                            lastModified = date,
                            isDirectory = false,
                            mimeType = mime
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return items
    }

    companion object {
        private val DOC_EXTENSIONS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv")
        private val JUNK_EXTENSIONS = setOf("tmp", "temp", "log", "bak", "old")
        private const val HEAVY_DOC_THRESHOLD = 25L * 1024L * 1024L

        fun analyzeDocumentFiles(files: List<FileItem>): DocumentCleanupExtras {
            val emptyDocs = mutableListOf<FileItem>()
            val heavyDocs = mutableListOf<FileItem>()
            for (item in files) {
                if (item.isDirectory) continue
                if (!DOC_EXTENSIONS.contains(item.extension.lowercase())) continue
                when {
                    item.size == 0L -> emptyDocs.add(item)
                    item.size >= HEAVY_DOC_THRESHOLD -> heavyDocs.add(item)
                }
            }
            return DocumentCleanupExtras(
                emptyDocuments = emptyDocs,
                heavyDocuments = heavyDocs.sortedByDescending { it.size }
            )
        }

        fun analyzeMiscFiles(
            files: List<FileItem>,
            context: Context? = null
        ): MiscCleanupExtras {
            val redundantApks = mutableListOf<FileItem>()
            val extractedArchives = mutableListOf<FileItem>()
            val residualJunk = mutableListOf<FileItem>()

            for (item in files) {
                if (item.isDirectory) continue
                val ext = item.extension.lowercase()
                when {
                    ext == "apk" && context != null && isApkAlreadyInstalled(context, item.path) -> {
                        redundantApks.add(item)
                    }
                    ext == "zip" && hasExtractedSiblingFolder(File(item.path)) -> {
                        extractedArchives.add(item)
                    }
                    JUNK_EXTENSIONS.contains(ext) -> {
                        residualJunk.add(item)
                    }
                }
            }

            return MiscCleanupExtras(
                redundantApks = redundantApks.sortedByDescending { it.size },
                extractedArchives = extractedArchives.sortedByDescending { it.size },
                residualJunk = residualJunk.sortedByDescending { it.size }
            )
        }

        fun hasExtractedSiblingFolder(zipFile: File): Boolean {
            val parent = zipFile.parentFile ?: return false
            val siblingDir = File(parent, zipFile.nameWithoutExtension)
            return siblingDir.exists() && siblingDir.isDirectory && (siblingDir.list()?.isNotEmpty() == true)
        }

        @Suppress("DEPRECATION")
        private fun isApkAlreadyInstalled(context: Context, apkPath: String): Boolean {
            return try {
                val pm = context.packageManager
                val pkgInfo = pm.getPackageArchiveInfo(apkPath, 0) ?: return false
                val installed = pm.getPackageInfo(pkgInfo.packageName, 0)
                val apkVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode
                } else {
                    pkgInfo.versionCode.toLong()
                }
                val installedVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    installed.longVersionCode
                } else {
                    installed.versionCode.toLong()
                }
                installedVersion >= apkVersion
            } catch (_: PackageManager.NameNotFoundException) {
                false
            } catch (_: Exception) {
                false
            }
        }

        fun collectAllScannableFiles(root: File = Environment.getExternalStorageDirectory()): List<FileItem> {
            if (!root.exists() || !root.canRead()) return emptyList()
            val list = mutableListOf<FileItem>()
            try {
                root.walkTopDown()
                    .maxDepth(5)
                    .onFail { _, _ -> }
                    .onEnter { dir ->
                        val name = dir.name
                        !name.startsWith(".") && name != "data" && name != "obb" && dir.canRead()
                    }
                    .forEach { f ->
                        if (f.isFile) {
                            list.add(
                                FileItem(
                                    id = f.absolutePath,
                                    name = f.name,
                                    path = f.absolutePath,
                                    size = f.length(),
                                    lastModified = f.lastModified()
                                )
                            )
                        }
                    }
            } catch (_: Exception) {}
            return list
        }
    }
}
