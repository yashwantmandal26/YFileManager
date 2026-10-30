package com.ymanager.app.data.provider

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.ymanager.app.core.model.FileCategory
import com.ymanager.app.core.model.FileItem
import com.ymanager.app.core.model.StorageInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class LocalFileProvider(
    private val context: Context
) : FileProvider {

    override val providerId: String = "local"
    override val displayName: String = "Internal Storage"

    override suspend fun listFiles(pathOrUri: String): Result<List<FileItem>> = withContext(Dispatchers.IO) {
        try {
            val dir = File(pathOrUri)
            if (!dir.exists() || !dir.isDirectory) {
                return@withContext Result.failure(Exception("Path is not a valid directory: $pathOrUri"))
            }

            val files = dir.listFiles() ?: emptyArray()
            val items = files.map { file ->
                val mime = if (!file.isDirectory) {
                    val ext = file.extension.lowercase()
                    MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                } else null

                FileItem(
                    id = file.absolutePath,
                    name = file.name,
                    path = file.absolutePath,
                    size = if (file.isDirectory) 0L else file.length(),
                    lastModified = file.lastModified(),
                    isDirectory = file.isDirectory,
                    mimeType = mime,
                    childCount = if (file.isDirectory) file.list()?.size else null
                )
            }
            Result.success(items)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun copy(source: FileItem, targetDirectory: String, onProgress: (Float) -> Unit): Result<FileItem> = withContext(Dispatchers.IO) {
        try {
            val src = File(source.path)
            val dst = File(targetDirectory, source.name)
            if (src.isDirectory) {
                src.copyRecursively(dst, overwrite = true)
            } else {
                src.copyTo(dst, overwrite = true)
            }
            Result.success(
                FileItem(
                    id = dst.absolutePath,
                    name = dst.name,
                    path = dst.absolutePath,
                    size = dst.length(),
                    lastModified = dst.lastModified(),
                    isDirectory = dst.isDirectory
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun move(source: FileItem, targetDirectory: String, onProgress: (Float) -> Unit): Result<FileItem> = withContext(Dispatchers.IO) {
        try {
            val src = File(source.path)
            val dst = File(targetDirectory, source.name)
            val renamed = src.renameTo(dst)
            if (!renamed) {
                if (src.isDirectory) {
                    src.copyRecursively(dst, overwrite = true)
                    src.deleteRecursively()
                } else {
                    src.copyTo(dst, overwrite = true)
                    src.delete()
                }
            }
            Result.success(
                FileItem(
                    id = dst.absolutePath,
                    name = dst.name,
                    path = dst.absolutePath,
                    size = dst.length(),
                    lastModified = dst.lastModified(),
                    isDirectory = dst.isDirectory
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun delete(item: FileItem): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val file = File(item.path)
            if (file.isDirectory) file.deleteRecursively() else file.delete()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun rename(item: FileItem, newName: String): Result<FileItem> = withContext(Dispatchers.IO) {
        try {
            val src = File(item.path)
            val dst = File(src.parentFile, newName)
            if (dst.exists()) {
                return@withContext Result.failure(Exception("File with name $newName already exists"))
            }
            val renamed = src.renameTo(dst)
            if (!renamed) {
                return@withContext Result.failure(Exception("Failed to rename file"))
            }
            Result.success(
                FileItem(
                    id = dst.absolutePath,
                    name = dst.name,
                    path = dst.absolutePath,
                    size = dst.length(),
                    lastModified = dst.lastModified(),
                    isDirectory = dst.isDirectory
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createFolder(parentPath: String, name: String): Result<FileItem> = withContext(Dispatchers.IO) {
        try {
            val newDir = File(parentPath, name)
            if (newDir.exists()) {
                return@withContext Result.failure(Exception("Folder $name already exists"))
            }
            val created = newDir.mkdirs()
            if (!created) {
                return@withContext Result.failure(Exception("Failed to create folder $name"))
            }
            Result.success(
                FileItem(
                    id = newDir.absolutePath,
                    name = newDir.name,
                    path = newDir.absolutePath,
                    isDirectory = true,
                    lastModified = newDir.lastModified(),
                    childCount = 0
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getStorageInfo(): StorageInfo = withContext(Dispatchers.IO) {
        try {
            val root = Environment.getExternalStorageDirectory()
            val stat = StatFs(root.path)
            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val availableBlocks = stat.availableBlocksLong

            val total = totalBlocks * blockSize
            val free = availableBlocks * blockSize

            StorageInfo(totalBytes = total, freeBytes = free)
        } catch (e: Exception) {
            StorageInfo(totalBytes = 64L * 1024 * 1024 * 1024, freeBytes = 32L * 1024 * 1024 * 1024)
        }
    }

    override suspend fun queryCategory(category: FileCategory): List<FileItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val items = mutableListOf<FileItem>()

        when (category) {
            FileCategory.IMAGES -> queryMediaStore(
                resolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                items
            )
            FileCategory.VIDEOS -> queryMediaStore(
                resolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                items
            )
            FileCategory.AUDIO -> queryMediaStore(
                resolver,
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                items
            )
            FileCategory.DOWNLOADS -> {
                val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (downloadDir.exists()) {
                    listFiles(downloadDir.absolutePath).getOrNull()?.let { items.addAll(it) }
                }
            }
            else -> {
                // Fallback / generalized queries for Docs, APKs, Archives
                queryFilesByExtensions(category.extensions, items)
            }
        }

        items
    }

    override suspend fun queryRecentFiles(limit: Int): List<FileItem> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val items = mutableListOf<FileItem>()

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE
        )

        val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC LIMIT $limit"

        try {
            resolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: continue
                    val path = cursor.getString(dataCol) ?: continue
                    val file = File(path)
                    if (!file.exists() || file.isDirectory) continue

                    items.add(
                        FileItem(
                            id = path,
                            name = name,
                            path = path,
                            size = cursor.getLong(sizeCol),
                            lastModified = cursor.getLong(dateCol) * 1000L,
                            isDirectory = false,
                            mimeType = cursor.getString(mimeCol)
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        items
    }

    private fun queryMediaStore(resolver: ContentResolver, contentUri: Uri, outList: MutableList<FileItem>) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.MIME_TYPE
        )
        try {
            resolver.query(contentUri, projection, null, null, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val path = cursor.getString(dataCol) ?: continue
                    val name = cursor.getString(nameCol) ?: continue
                    val file = File(path)
                    if (!file.exists()) continue

                    outList.add(
                        FileItem(
                            id = path,
                            name = name,
                            path = path,
                            size = cursor.getLong(sizeCol),
                            lastModified = cursor.getLong(dateCol) * 1000L,
                            isDirectory = false,
                            mimeType = cursor.getString(mimeCol)
                        )
                    )
                }
            }
        } catch (_: Exception) {}
    }

    private fun queryFilesByExtensions(extensions: Set<String>, outList: MutableList<FileItem>) {
        if (extensions.isEmpty()) return
        val root = Environment.getExternalStorageDirectory()
        // Scan common user directories rather than crawling whole system to avoid lag
        val searchFolders = listOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            File(root, "Documents"),
            File(root, "Download")
        )

        for (folder in searchFolders) {
            if (folder.exists() && folder.isDirectory) {
                folder.walkTopDown().maxDepth(3).forEach { f ->
                    if (f.isFile && extensions.contains(f.extension.lowercase())) {
                        outList.add(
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
    }
}
