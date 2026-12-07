package com.yfilemanager.app.data.share

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.yfilemanager.app.core.model.FileCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ShareSaveResult(
    val totalSaved: Int,
    val savedFiles: List<File>,
    val targetFolders: Set<String>
)

object ShareSaveEngine {

    private const val ROOT_FOLDER_NAME = "YFileManager"
    private const val BUFFER_SIZE = 64 * 1024 // 64 KB optimized stream buffer

    /**
     * Extracts incoming Uris from an ACTION_SEND or ACTION_SEND_MULTIPLE intent.
     */
    fun extractUrisFromIntent(intent: Intent): List<Uri> {
        val uris = mutableListOf<Uri>()

        when (intent.action) {
            Intent.ACTION_SEND -> {
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }

                if (streamUri != null) {
                    uris.add(streamUri)
                } else intent.data?.let {
                    uris.add(it)
                }

                // Check clipData as backup
                intent.clipData?.let { clip ->
                    for (i in 0 until clip.itemCount) {
                        val itemUri = clip.getItemAt(i).uri
                        if (itemUri != null && !uris.contains(itemUri)) {
                            uris.add(itemUri)
                        }
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }

                if (!list.isNullOrEmpty()) {
                    uris.addAll(list)
                }

                // Also inspect clipData if list was empty
                intent.clipData?.let { clip ->
                    for (i in 0 until clip.itemCount) {
                        val itemUri = clip.getItemAt(i).uri
                        if (itemUri != null && !uris.contains(itemUri)) {
                            uris.add(itemUri)
                        }
                    }
                }
            }
        }

        return uris
    }

    /**
     * Ultra-fast save of shared files into organized category subfolders:
     * /storage/emulated/0/YFileManager/Images
     * /storage/emulated/0/YFileManager/Videos
     * /storage/emulated/0/YFileManager/Audio
     * /storage/emulated/0/YFileManager/APKs
     * /storage/emulated/0/YFileManager/Documents
     * /storage/emulated/0/YFileManager/Archives
     * /storage/emulated/0/YFileManager/Others
     */
    suspend fun saveSharedUris(
        context: Context,
        uris: List<Uri>
    ): ShareSaveResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rootDir = File(Environment.getExternalStorageDirectory(), ROOT_FOLDER_NAME)
        if (!rootDir.exists()) {
            rootDir.mkdirs()
        }

        val savedFiles = mutableListOf<File>()
        val targetFolders = mutableSetOf<String>()

        for (uri in uris) {
            try {
                val mimeType = resolver.getType(uri)
                val originalFileName = resolveFileName(resolver, uri, mimeType)
                val categoryName = determineCategoryFolder(originalFileName, mimeType)

                val categoryDir = File(rootDir, categoryName)
                if (!categoryDir.exists()) {
                    categoryDir.mkdirs()
                }

                val destinationFile = resolveUniqueFile(categoryDir, originalFileName)

                resolver.openInputStream(uri)?.use { inputStream ->
                    FileOutputStream(destinationFile).use { outputStream ->
                        inputStream.copyTo(outputStream, bufferSize = BUFFER_SIZE)
                    }
                }

                if (destinationFile.exists() && destinationFile.length() > 0) {
                    savedFiles.add(destinationFile)
                    targetFolders.add(categoryName)
                }
            } catch (_: Exception) {
                // Continue with remaining files even if one fails
            }
        }

        // Trigger Android MediaScanner so new files appear instantly in system galleries
        if (savedFiles.isNotEmpty()) {
            val paths = savedFiles.map { it.absolutePath }.toTypedArray()
            try {
                MediaScannerConnection.scanFile(context, paths, null, null)
            } catch (_: Exception) {}
        }

        ShareSaveResult(
            totalSaved = savedFiles.size,
            savedFiles = savedFiles,
            targetFolders = targetFolders
        )
    }

    private fun determineCategoryFolder(fileName: String, mimeType: String?): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = mimeType?.lowercase() ?: ""

        return when {
            // Images
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg", "dng") -> "Images"

            // Videos
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "flv", "ts", "m4v") -> "Videos"

            // Audio
            mime.startsWith("audio/") || ext in setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "wma", "amr") -> "Audio"

            // APKs
            mime == "application/vnd.android.package-archive" || ext in setOf("apk", "xapk", "apks", "apkm") -> "APKs"

            // Documents
            mime.startsWith("text/") || mime == "application/pdf" || ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml") -> "Documents"

            // Archives
            ext in setOf("zip", "7z", "rar", "tar", "gz", "bz2", "xz") -> "Archives"

            else -> "Others"
        }
    }

    private fun resolveFileName(resolver: ContentResolver, uri: Uri, mimeType: String?): String {
        var name: String? = null

        // Attempt 1: Query OpenableColumns.DISPLAY_NAME
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        name = cursor.getString(index)
                    }
                }
            }
        } catch (_: Exception) {}

        // Attempt 2: Use last path segment
        if (name.isNullOrBlank()) {
            name = uri.lastPathSegment?.substringAfterLast('/')
        }

        // Attempt 3: Generate timestamped file name with appropriate extension
        if (name.isNullOrBlank()) {
            val extension = if (!mimeType.isNullOrBlank()) {
                MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "bin"
            } else "bin"

            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            name = "SHARED_${timeStamp}.$extension"
        }

        // Clean up file name
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
    }

    private fun resolveUniqueFile(directory: File, fileName: String): File {
        var targetFile = File(directory, fileName)
        if (!targetFile.exists()) return targetFile

        val nameWithoutExt = fileName.substringBeforeLast('.', fileName)
        val ext = if (fileName.contains('.')) ".${fileName.substringAfterLast('.')}" else ""

        var counter = 1
        while (targetFile.exists()) {
            targetFile = File(directory, "${nameWithoutExt}_$counter$ext")
            counter++
        }
        return targetFile
    }
}
