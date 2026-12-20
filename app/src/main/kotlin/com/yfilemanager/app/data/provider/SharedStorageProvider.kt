package com.yfilemanager.app.data.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

internal fun Context.sharedStorageRoots(): List<File> {
    val primary = Environment.getExternalStorageDirectory()
    val secondary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        getSystemService(StorageManager::class.java)?.storageVolumes.orEmpty()
            .filterNot { it.isPrimary }
            .mapNotNull { it.directory }
    } else {
        // Before StorageVolume.directory, derive the mount point from the app's files directory.
        val suffix = "/Android/data/$packageName/files"
        getExternalFilesDirs(null).mapNotNull { dir ->
            dir?.absolutePath?.takeIf { it.endsWith(suffix) }?.removeSuffix(suffix)
                ?.takeIf { it.isNotEmpty() }?.let(::File)
        }
    }
    return (listOf(primary) + secondary).map { root ->
        try {
            root.canonicalFile
        } catch (_: IOException) {
            root.absoluteFile
        }
    }.distinct()
}

internal fun sharedFileUri(context: Context, file: File): Uri = try {
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
} catch (_: IllegalArgumentException) {
    val canonical = file.canonicalFile
    requireMountedFile(context, canonical)
    Uri.Builder()
        .scheme("content")
        .authority("${context.packageName}.sharedstorage")
        .appendPath(canonical.path)
        .build()
}

private fun requireMountedFile(context: Context, file: File) {
    val path = file.toPath()
    if (context.sharedStorageRoots().none { isRecentPath(it.toPath(), path, includeHidden = true) } ||
        !file.isFile || !file.canRead()
    ) {
        throw FileNotFoundException(file.name)
    }
}

/** Read-only URI grants for mounted volumes outside the AndroidX FileProvider roots. */
class SharedStorageProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    private fun resolve(uri: Uri): File {
        val path = uri.pathSegments.singleOrNull() ?: throw FileNotFoundException()
        val file = File(path).canonicalFile
        if (file.path != path) throw FileNotFoundException()
        requireMountedFile(requireNotNull(context), file)
        return file
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Read-only URI")
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String {
        val file = resolve(uri)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
            ?: "application/octet-stream"
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val file = resolve(uri)
        val supported = listOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val columns = projection?.filter { it in supported } ?: supported
        return MatrixCursor(columns.toTypedArray(), 1).apply {
            addRow(columns.map { if (it == OpenableColumns.DISPLAY_NAME) file.name else file.length() })
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
}
