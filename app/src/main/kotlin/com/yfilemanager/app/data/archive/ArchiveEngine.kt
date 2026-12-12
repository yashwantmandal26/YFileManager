package com.yfilemanager.app.data.archive

import androidx.compose.runtime.Immutable
import com.yfilemanager.app.core.model.FileItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

@Immutable
data class ArchiveEntry(
    val name: String,
    val size: Long,
    val isDirectory: Boolean
)

class ArchiveEngine {

    suspend fun listZipEntries(zipFile: File): Result<List<ArchiveEntry>> = withContext(Dispatchers.IO) {
        try {
            val list = mutableListOf<ArchiveEntry>()
            ZipFile(zipFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    coroutineContext.ensureActive()
                    val entry = entries.nextElement()
                    list.add(
                        ArchiveEntry(
                            name = entry.name,
                            size = entry.size.coerceAtLeast(0L),
                            isDirectory = entry.isDirectory
                        )
                    )
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createZip(
        sources: List<FileItem>,
        destZipFile: File,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val sourceFiles = sources.map { File(it.path) }
            val rootNames = mutableSetOf<String>()
            val totalBytes = sourceFiles.sumOf { computeTotalBytes(it) }.coerceAtLeast(1L)
            var processedBytes = 0L
            var lastEmit = 0L

            ZipOutputStream(BufferedOutputStream(FileOutputStream(destZipFile), IO_BUFFER_SIZE)).use { zos ->
                for (file in sourceFiles) {
                    coroutineContext.ensureActive()
                    val entryName = uniqueEntryName(file, rootNames)
                    addFileToZip(file, entryName, zos) { chunkBytes ->
                        processedBytes += chunkBytes
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 75L) {
                            lastEmit = now
                            onProgress((processedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            onProgress(1f)
            Result.success(destZipFile)
        } catch (e: CancellationException) {
            destZipFile.delete()
            throw e
        } catch (e: Exception) {
            if (destZipFile.exists()) destZipFile.delete()
            Result.failure(e)
        }
    }

    suspend fun extractZip(
        zipFile: File,
        destDir: File,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            if (!destDir.exists()) destDir.mkdirs()
            val destCanonical = destDir.canonicalPath
            val destPrefix = if (destCanonical.endsWith(File.separator)) destCanonical else "$destCanonical${File.separator}"

            val totalUncompressed = runCatching {
                ZipFile(zipFile).use { zf ->
                    var sum = 0L
                    val entries = zf.entries()
                    while (entries.hasMoreElements()) {
                        val s = entries.nextElement().size
                        if (s > 0L) sum += s
                    }
                    sum
                }
            }.getOrDefault(zipFile.length()).coerceAtLeast(1L)

            var extractedBytes = 0L
            var lastEmit = 0L
            val buffer = ByteArray(IO_BUFFER_SIZE)

            ZipInputStream(BufferedInputStream(FileInputStream(zipFile), IO_BUFFER_SIZE)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    coroutineContext.ensureActive()
                    val newFile = File(destDir, entry.name)
                    val targetCanonical = newFile.canonicalPath
                    if (targetCanonical != destCanonical && !targetCanonical.startsWith(destPrefix)) {
                        throw SecurityException("Zip entry is outside of the target dir: ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        newFile.mkdirs()
                    } else {
                        newFile.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(newFile), IO_BUFFER_SIZE).use { bos ->
                            var len: Int
                            while (zis.read(buffer).also { len = it } > 0) {
                                coroutineContext.ensureActive()
                                bos.write(buffer, 0, len)
                                extractedBytes += len
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 75L) {
                                    lastEmit = now
                                    onProgress((extractedBytes.toFloat() / totalUncompressed.toFloat()).coerceIn(0f, 0.99f))
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            onProgress(1f)
            Result.success(destDir)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun addFileToZip(
        file: File,
        entryName: String,
        zos: ZipOutputStream,
        onBytesWritten: (Int) -> Unit
    ) {
        coroutineContext.ensureActive()
        if (Files.isSymbolicLink(file.toPath())) return
        if (file.isDirectory) {
            val dirEntry = ZipEntry("$entryName/")
            zos.putNextEntry(dirEntry)
            zos.closeEntry()
            val childNames = mutableSetOf<String>()
            file.listFiles()?.forEach { child ->
                addFileToZip(child, "$entryName/${uniqueEntryName(child, childNames)}", zos, onBytesWritten)
            }
        } else {
            val zipEntry = ZipEntry(entryName)
            zos.putNextEntry(zipEntry)
            BufferedInputStream(FileInputStream(file), IO_BUFFER_SIZE).use { bis ->
                val buffer = ByteArray(IO_BUFFER_SIZE)
                var len: Int
                while (bis.read(buffer).also { len = it } > 0) {
                    coroutineContext.ensureActive()
                    zos.write(buffer, 0, len)
                    onBytesWritten(len)
                }
            }
            zos.closeEntry()
        }
    }

    private fun uniqueEntryName(file: File, usedNames: MutableSet<String>): String {
        val name = file.name.replace('\\', '_')
        val ext = if (file.isDirectory || '.' !in name) "" else "." + name.substringAfterLast('.')
        val base = name.removeSuffix(ext)
        var candidate = name
        var index = 2
        while (!usedNames.add(candidate.lowercase())) {
            candidate = "${base}_${index++}$ext"
        }
        return candidate
    }

    private fun computeTotalBytes(file: File): Long {
        if (file.isFile) return file.length()
        var total = 0L
        file.walkTopDown().onEnter { !Files.isSymbolicLink(it.toPath()) }.forEach {
            if (it.isFile && !Files.isSymbolicLink(it.toPath())) total += it.length()
        }
        return total
    }

    companion object {
        private const val IO_BUFFER_SIZE = 128 * 1024
    }
}
