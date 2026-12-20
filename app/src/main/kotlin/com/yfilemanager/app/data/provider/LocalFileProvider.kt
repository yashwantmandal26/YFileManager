package com.yfilemanager.app.data.provider

import android.content.ContentResolver
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.system.ErrnoException
import android.system.Os
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Immutable
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

@Immutable
data class FileChecksums(
    val md5: String,
    val sha256: String
)

class LocalFileProvider(
    private val context: Context
) : FileProvider {

    override val providerId: String = "local"
    override val displayName: String = "Internal Storage"

    override suspend fun listFiles(pathOrUri: String, includeHidden: Boolean): Result<List<FileItem>> = withContext(Dispatchers.IO) {
        try {
            val dir = File(pathOrUri)
            if (!dir.exists() || !dir.isDirectory) {
                return@withContext Result.failure(Exception("Path is not a valid directory: $pathOrUri"))
            }

            val files = dir.listFiles() ?: emptyArray()
            val items = ArrayList<FileItem>(files.size)
            val mimeMap = MimeTypeMap.getSingleton()
            val countSubdirs = files.size <= 60

            for (file in files) {
                coroutineContext.ensureActive()
                if (!includeHidden && file.name.startsWith('.')) continue
                val attributes = try {
                    Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
                } catch (_: IOException) {
                    null
                }
                val isDir = attributes?.isDirectory ?: file.isDirectory
                val mime = if (!isDir) {
                    val ext = file.extension.lowercase()
                    if (ext.isNotEmpty()) mimeMap.getMimeTypeFromExtension(ext) else null
                } else null

                val count = if (isDir && countSubdirs) countDirectChildrenCapped(file, cap = 99) else null

                items.add(
                    FileItem(
                        id = file.absolutePath,
                        name = file.name,
                        path = file.absolutePath,
                        size = if (isDir) 0L else attributes?.size() ?: file.length(),
                        lastModified = attributes?.lastModifiedTime()?.toMillis() ?: file.lastModified(),
                        isDirectory = isDir,
                        mimeType = mime,
                        childCount = count
                    )
                )
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun countDirectChildrenCapped(dir: File, cap: Int = 999): Int? {
        return try {
            Files.newDirectoryStream(dir.toPath()).use { stream ->
                var count = 0
                val iterator = stream.iterator()
                while (iterator.hasNext() && count < cap) {
                    iterator.next()
                    count++
                }
                count
            }
        } catch (_: Exception) {
            dir.list()?.size
        }
    }

    suspend fun searchFiles(
        query: String,
        rootPath: String,
        includeHidden: Boolean = false,
        maxResults: Int = 250
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val rootDir = File(rootPath)
        if (!rootDir.exists() || !rootDir.isDirectory) return@withContext emptyList()

        val results = mutableListOf<FileItem>()
        val mimeMap = MimeTypeMap.getSingleton()
        val queue = ArrayDeque<File>()
        queue.add(rootDir)

        while (queue.isNotEmpty() && results.size < maxResults) {
            coroutineContext.ensureActive()
            val dir = queue.removeFirst()
            val children = dir.listFiles() ?: continue

            for (file in children) {
                coroutineContext.ensureActive()
                val name = file.name
                if (!includeHidden && name.startsWith(".")) continue

                val isDir = file.isDirectory
                if (name.contains(trimmed, ignoreCase = true)) {
                    val mime = if (!isDir) {
                        val ext = file.extension.lowercase()
                        if (ext.isNotEmpty()) mimeMap.getMimeTypeFromExtension(ext) else null
                    } else null

                    results.add(
                        FileItem(
                            id = file.absolutePath,
                            name = name,
                            path = file.absolutePath,
                            size = if (isDir) 0L else file.length(),
                            lastModified = file.lastModified(),
                            isDirectory = isDir,
                            mimeType = mime,
                            childCount = if (isDir) countDirectChildrenCapped(file) else null
                        )
                    )
                    if (results.size >= maxResults) break
                }

                if (isDir && file.canRead() && !isProtectedAndroidSubdir(file)) {
                    queue.addLast(file)
                }
            }
        }

        // Prioritize prefix matches, then folders, then shorter names
        results.sortedWith(
            compareByDescending<FileItem> { it.name.startsWith(trimmed, ignoreCase = true) }
                .thenByDescending { it.isDirectory }
                .thenBy { it.name.length }
        )
    }

    private fun isProtectedAndroidSubdir(dir: File): Boolean {
        val parentName = dir.parentFile?.name
        val name = dir.name
        return parentName == "Android" && (name == "data" || name == "obb")
    }

    suspend fun computeChecksums(path: String): Result<FileChecksums> = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (!file.exists() || !file.isFile) {
                return@withContext Result.failure(Exception("Not a readable file"))
            }
            val md5 = MessageDigest.getInstance("MD5")
            val sha256 = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(128 * 1024)

            BufferedInputStream(FileInputStream(file), 128 * 1024).use { bis ->
                var read: Int
                while (bis.read(buffer).also { read = it } > 0) {
                    coroutineContext.ensureActive()
                    md5.update(buffer, 0, read)
                    sha256.update(buffer, 0, read)
                }
            }

            Result.success(
                FileChecksums(
                    md5 = md5.digest().joinToString("") { "%02x".format(it) },
                    sha256 = sha256.digest().joinToString("") { "%02x".format(it) }
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun notifyMediaChanged(paths: List<String>) {
        if (paths.isEmpty()) return
        try {
            MediaScannerConnection.scanFile(context, paths.toTypedArray(), null, null)
        } catch (_: Exception) {}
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
            notifyMediaChanged(listOf(dst.absolutePath))
            Result.success(
                FileItem(
                    id = dst.absolutePath,
                    name = dst.name,
                    path = dst.absolutePath,
                    size = if (dst.isDirectory) 0L else dst.length(),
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
            notifyMediaChanged(listOf(src.absolutePath, dst.absolutePath))
            Result.success(
                FileItem(
                    id = dst.absolutePath,
                    name = dst.name,
                    path = dst.absolutePath,
                    size = if (dst.isDirectory) 0L else dst.length(),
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
            notifyMediaChanged(listOf(item.path))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun rename(item: FileItem, newName: String): Result<FileItem> = withContext(Dispatchers.IO) {
        try {
            val cleanName = newName.trim()
            if (cleanName.isEmpty() || cleanName.contains('/') || cleanName.contains('\\')) {
                return@withContext Result.failure(Exception("Invalid file name"))
            }
            val src = File(item.path)
            val dst = File(src.parentFile, cleanName)
            if (dst.exists()) {
                return@withContext Result.failure(Exception("File with name $cleanName already exists"))
            }
            val renamed = src.renameTo(dst)
            if (!renamed) {
                return@withContext Result.failure(Exception("Failed to rename file"))
            }
            notifyMediaChanged(listOf(src.absolutePath, dst.absolutePath))
            Result.success(
                FileItem(
                    id = dst.absolutePath,
                    name = dst.name,
                    path = dst.absolutePath,
                    size = if (dst.isDirectory) 0L else dst.length(),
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
            val cleanName = name.trim()
            if (cleanName.isEmpty() || cleanName.contains('/') || cleanName.contains('\\')) {
                return@withContext Result.failure(Exception("Invalid folder name"))
            }
            val newDir = File(parentPath, cleanName)
            if (newDir.exists()) {
                return@withContext Result.failure(Exception("Folder $cleanName already exists"))
            }
            val created = newDir.mkdirs()
            if (!created) {
                return@withContext Result.failure(Exception("Failed to create folder $cleanName"))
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
        } catch (_: Exception) {
            StorageInfo(totalBytes = 0L, freeBytes = 0L)
        }
    }

    override suspend fun queryCategory(category: FileCategory): List<FileItem> = withContext(Dispatchers.IO) {
        if (category == FileCategory.RECENT) return@withContext queryRecentFiles()
        val resolver = context.contentResolver
        val items = mutableListOf<FileItem>()

        try {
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
                    try {
                        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        if (downloadDir.exists() && downloadDir.canRead()) {
                            listFiles(downloadDir.absolutePath).getOrNull()?.let { items.addAll(it) }
                        }
                    } catch (_: Exception) {}
                }
                else -> {
                    queryFilesByExtensions(resolver, category.extensions, items)
                }
            }
        } catch (_: Exception) {}

        items
    }

    override suspend fun queryRecentFiles(limit: Int?, includeHidden: Boolean): List<FileItem> =
        withContext(Dispatchers.IO) {
            if (limit != null && limit <= 0) return@withContext emptyList()
            val roots = context.sharedStorageRoots().map { it.toPath() }
            val requestContext = coroutineContext
            val onVisit = { requestContext.ensureActive() }
            val indexedDates = queryIndexedAdditionDates(roots, onVisit)
            val mimeTypes = MimeTypeMap.getSingleton()

            scanRecentFiles(roots, limit, includeHidden, indexedDates, ::statusChangeTime, onVisit)
                .map { item ->
                    onVisit()
                    item.copy(mimeType = mimeTypes.getMimeTypeFromExtension(item.extension))
                }
        }

    private fun statusChangeTime(path: Path): Long = try {
        val stat = Os.lstat(path.toString())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            stat.st_ctim.tv_sec * 1000L + stat.st_ctim.tv_nsec / 1_000_000L
        } else {
            stat.st_ctime * 1000L
        }
    } catch (_: ErrnoException) {
        0L
    } catch (_: SecurityException) {
        0L
    }

    private fun queryIndexedAdditionDates(
        roots: List<Path>,
        onVisit: () -> Unit
    ): Map<String, Long> {
        val pathColumn = MediaStore.Files.FileColumns.DATA
        val addedColumn = MediaStore.Files.FileColumns.DATE_ADDED
        val rootPrefixes = roots.map { it.toString() + File.separator }
        val results = HashMap<String, Long>()

        try {
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(pathColumn, addedColumn),
                "$addedColumn > 0",
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    onVisit()
                    val path = cursor.getString(0) ?: continue
                    if (rootPrefixes.none { path.startsWith(it) }) continue
                    val added = cursor.getLong(1) * 1000L
                    results[path] = maxOf(results[path] ?: 0L, added)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            // The directory scan also works when MediaStore is unavailable.
        }
        return results
    }

    private suspend fun queryMediaStore(
        resolver: ContentResolver,
        contentUri: Uri,
        outList: MutableList<FileItem>
    ) {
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
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)

                while (cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrEmpty()) continue
                    val file = File(path)
                    if (!file.exists()) continue

                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: file.name else file.name
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else file.length()
                    val date = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else file.lastModified()
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                    outList.add(
                        FileItem(
                            id = path,
                            name = name,
                            path = path,
                            size = size,
                            lastModified = date,
                            isDirectory = false,
                            mimeType = mime
                        )
                    )
                }
            }
        } catch (_: Exception) {}
    }

    private suspend fun queryFilesByExtensions(
        resolver: ContentResolver,
        extensions: Set<String>,
        outList: MutableList<FileItem>
    ) {
        if (extensions.isEmpty()) return
        val seenPaths = HashSet<String>()

        try {
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED,
                MediaStore.Files.FileColumns.MIME_TYPE
            )

            val selectionParts = extensions.map { "LOWER(${MediaStore.Files.FileColumns.DATA}) LIKE ?" }
            val selection = selectionParts.joinToString(" OR ")
            val selectionArgs = extensions.map { "%.${it.lowercase()}" }.toTypedArray()

            resolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)

                while (cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrEmpty() || !seenPaths.add(path)) continue
                    val file = File(path)
                    if (!file.exists() || file.isDirectory) continue

                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: file.name else file.name
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else file.length()
                    val date = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else file.lastModified()
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                    outList.add(
                        FileItem(
                            id = path,
                            name = name,
                            path = path,
                            size = size,
                            lastModified = date,
                            isDirectory = false,
                            mimeType = mime
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        if (outList.isEmpty()) {
            try {
                val root = Environment.getExternalStorageDirectory()
                val searchFolders = listOf(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                    File(root, "Documents"),
                    File(root, "Download")
                )

                for (folder in searchFolders) {
                    coroutineContext.ensureActive()
                    try {
                        if (folder.exists() && folder.isDirectory && folder.canRead()) {
                            folder.walkTopDown()
                                .maxDepth(3)
                                .onFail { _, _ -> }
                                .filter { it.isFile && extensions.contains(it.extension.lowercase()) }
                                .forEach { f ->
                                    coroutineContext.ensureActive()
                                    if (seenPaths.add(f.absolutePath)) {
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
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }
    }
}
