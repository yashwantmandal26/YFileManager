package com.ymanager.app.data.cleaner

import android.os.Environment
import com.ymanager.app.core.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class DuplicateGroup(
    val hash: String,
    val size: Long,
    val files: List<FileItem>
)

data class CleanScanResult(
    val largeFiles: List<FileItem>,
    val largeFilesTotalSize: Long,
    val whatsappJunkFiles: List<FileItem>,
    val whatsappJunkTotalSize: Long,
    val duplicateGroups: List<DuplicateGroup>,
    val duplicateWastedSize: Long,
    val emptyFolders: List<FileItem>,
    val oldDownloads: List<FileItem>,
    val oldDownloadsTotalSize: Long
)

class StorageCleanerEngine {

    suspend fun runFullScan(): CleanScanResult = withContext(Dispatchers.IO) {
        val root = Environment.getExternalStorageDirectory()

        val largeFiles = mutableListOf<FileItem>()
        val whatsappFiles = mutableListOf<FileItem>()
        val emptyFolders = mutableListOf<FileItem>()
        val oldDownloads = mutableListOf<FileItem>()
        val candidateFilesForDuplicates = mutableListOf<FileItem>()

        if (!root.exists() || !root.canRead()) {
            return@withContext CleanScanResult(
                largeFiles = emptyList(),
                largeFilesTotalSize = 0L,
                whatsappJunkFiles = emptyList(),
                whatsappJunkTotalSize = 0L,
                duplicateGroups = emptyList(),
                duplicateWastedSize = 0L,
                emptyFolders = emptyList(),
                oldDownloads = emptyList(),
                oldDownloadsTotalSize = 0L
            )
        }

        val ninetyDaysAgo = System.currentTimeMillis() - (90L * 24 * 60 * 60 * 1000)
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

        // 1. Scan WhatsApp paths safely
        try {
            val whatsappPaths = listOf(
                File(root, "Android/media/com.whatsapp/WhatsApp/Media"),
                File(root, "WhatsApp/Media")
            )

            for (waRoot in whatsappPaths) {
                if (waRoot.exists() && waRoot.isDirectory) {
                    val sentFolders = listOf(
                        File(waRoot, "WhatsApp Video/Sent"),
                        File(waRoot, "WhatsApp Images/Sent"),
                        File(waRoot, "WhatsApp Animated Gifs/Sent"),
                        File(waRoot, "WhatsApp Voice Notes")
                    )
                    for (folder in sentFolders) {
                        if (folder.exists() && folder.isDirectory) {
                            try {
                                folder.walkTopDown()
                                    .maxDepth(4)
                                    .forEach { f ->
                                        try {
                                            if (f.isFile && f.length() > 0) {
                                                whatsappFiles.add(
                                                    FileItem(
                                                        id = f.absolutePath,
                                                        name = f.name,
                                                        path = f.absolutePath,
                                                        size = f.length(),
                                                        lastModified = f.lastModified()
                                                    )
                                                )
                                            }
                                        } catch (_: Exception) {}
                                    }
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // 2. Scan external storage for Large Files, Old Downloads, and Empty Folders
        try {
            root.walkTopDown()
                .maxDepth(5)
                .onEnter { dir ->
                    try {
                        val name = dir.name
                        !name.startsWith(".") && name != "data" && name != "obb" && dir.canRead()
                    } catch (_: Exception) {
                        false
                    }
                }
                .forEach { f ->
                    try {
                        if (f.isDirectory) {
                            val children = f.list()
                            if (children != null && children.isEmpty() && f != root) {
                                emptyFolders.add(
                                    FileItem(
                                        id = f.absolutePath,
                                        name = f.name,
                                        path = f.absolutePath,
                                        isDirectory = true
                                    )
                                )
                            }
                        } else if (f.isFile) {
                            val length = f.length()

                            // Large file threshold: > 100 MB
                            if (length >= 100L * 1024 * 1024) {
                                largeFiles.add(
                                    FileItem(
                                        id = f.absolutePath,
                                        name = f.name,
                                        path = f.absolutePath,
                                        size = length,
                                        lastModified = f.lastModified()
                                    )
                                )
                            }

                            // Old downloads
                            if (f.startsWith(downloadDir) && f.lastModified() < ninetyDaysAgo && length > 0) {
                                oldDownloads.add(
                                    FileItem(
                                        id = f.absolutePath,
                                        name = f.name,
                                        path = f.absolutePath,
                                        size = length,
                                        lastModified = f.lastModified()
                                    )
                                )
                            }

                            // Candidate for duplicate detection
                            if (length in (1L * 1024 * 1024)..(200L * 1024 * 1024) && candidateFilesForDuplicates.size < 400) {
                                candidateFilesForDuplicates.add(
                                    FileItem(
                                        id = f.absolutePath,
                                        name = f.name,
                                        path = f.absolutePath,
                                        size = length,
                                        lastModified = f.lastModified()
                                    )
                                )
                            }
                        }
                    } catch (_: Exception) {}
                }
        } catch (_: Exception) {}

        // 3. Duplicate Detection
        val duplicates = findDuplicates(candidateFilesForDuplicates)

        val duplicateWasted = duplicates.sumOf { (it.files.size - 1) * it.size }
        val largeFilesTotal = largeFiles.sumOf { it.size }
        val waTotal = whatsappFiles.sumOf { it.size }
        val oldDownloadsTotal = oldDownloads.sumOf { it.size }

        CleanScanResult(
            largeFiles = largeFiles.sortedByDescending { it.size },
            largeFilesTotalSize = largeFilesTotal,
            whatsappJunkFiles = whatsappFiles.sortedByDescending { it.size },
            whatsappJunkTotalSize = waTotal,
            duplicateGroups = duplicates,
            duplicateWastedSize = duplicateWasted,
            emptyFolders = emptyFolders,
            oldDownloads = oldDownloads.sortedByDescending { it.size },
            oldDownloadsTotalSize = oldDownloadsTotal
        )
    }

    private fun findDuplicates(candidates: List<FileItem>): List<DuplicateGroup> {
        val sizeMap = candidates.groupBy { it.size }.filter { it.value.size > 1 }
        val result = mutableListOf<DuplicateGroup>()

        for ((size, filesWithSize) in sizeMap) {
            val hashMap = mutableMapOf<String, MutableList<FileItem>>()
            for (item in filesWithSize) {
                val hash = calculateQuickHash(File(item.path)) ?: continue
                hashMap.getOrPut(hash) { mutableListOf() }.add(item)
            }

            for ((hash, matchingFiles) in hashMap) {
                if (matchingFiles.size > 1) {
                    result.add(
                        DuplicateGroup(
                            hash = hash,
                            size = size,
                            files = matchingFiles.sortedBy { it.lastModified }
                        )
                    )
                }
            }
        }

        return result.sortedByDescending { (it.files.size - 1) * it.size }
    }

    private fun calculateQuickHash(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("MD5")
            FileInputStream(file).use { fis ->
                val buffer = ByteArray(64 * 1024)
                val bytesRead = fis.read(buffer)
                if (bytesRead > 0) {
                    digest.update(buffer, 0, bytesRead)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }
}
