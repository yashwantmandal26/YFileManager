package com.ymanager.app.data.archive

import com.ymanager.app.core.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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
                    val entry = entries.nextElement()
                    list.add(
                        ArchiveEntry(
                            name = entry.name,
                            size = entry.size,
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
            val totalFiles = sources.size
            ZipOutputStream(FileOutputStream(destZipFile)).use { zos ->
                sources.forEachIndexed { index, item ->
                    val file = File(item.path)
                    addFileToZip(file, "", zos)
                    onProgress((index + 1).toFloat() / totalFiles.toFloat())
                }
            }
            Result.success(destZipFile)
        } catch (e: Exception) {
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

            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val newFile = File(destDir, entry.name)
                    // Security guard against Zip Slip vulnerability
                    if (!newFile.canonicalPath.startsWith(destDir.canonicalPath)) {
                        throw SecurityException("Zip entry is outside of the target dir: ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        newFile.mkdirs()
                    } else {
                        newFile.parentFile?.mkdirs()
                        FileOutputStream(newFile).use { fos ->
                            val buffer = ByteArray(32 * 1024)
                            var len: Int
                            while (zis.read(buffer).also { len = it } > 0) {
                                fos.write(buffer, 0, len)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            Result.success(destDir)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun addFileToZip(file: File, parentPath: String, zos: ZipOutputStream) {
        val entryName = if (parentPath.isEmpty()) file.name else "$parentPath/${file.name}"
        if (file.isDirectory) {
            val dirEntry = ZipEntry("$entryName/")
            zos.putNextEntry(dirEntry)
            zos.closeEntry()
            file.listFiles()?.forEach { child ->
                addFileToZip(child, entryName, zos)
            }
        } else {
            val zipEntry = ZipEntry(entryName)
            zos.putNextEntry(zipEntry)
            FileInputStream(file).use { fis ->
                val buffer = ByteArray(32 * 1024)
                var len: Int
                while (fis.read(buffer).also { len = it } > 0) {
                    zos.write(buffer, 0, len)
                }
            }
            zos.closeEntry()
        }
    }
}
