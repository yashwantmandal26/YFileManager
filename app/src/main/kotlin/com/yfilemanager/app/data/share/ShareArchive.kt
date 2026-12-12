package com.yfilemanager.app.data.share

import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.archive.ArchiveEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files

internal object ShareArchive {
    suspend fun create(cacheDir: File, items: Set<FileItem>): File = withContext(Dispatchers.IO) {
        require(items.isNotEmpty())
        val root = File(cacheDir, "shared_zips")
        if (!root.isDirectory && !root.mkdirs()) throw IOException("Could not prepare a ZIP")
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        root.listFiles()?.filter { it.name.startsWith("share-") && it.lastModified() < cutoff }
            ?.forEach { it.deleteRecursively() }
        val directory = Files.createTempDirectory(root.toPath(), "share-").toFile()
        val base = items.singleOrNull()?.let { File(it.path).name } ?: "YFileManager selection"
        val name = if (base.toByteArray().size <= 240) base else base.take(72)
        val destination = File(directory, "$name.zip")
        try {
            ArchiveEngine().createZip(items.toList(), destination) {}.getOrThrow()
        } finally {
            if (!destination.isFile) directory.delete()
        }
    }
}
