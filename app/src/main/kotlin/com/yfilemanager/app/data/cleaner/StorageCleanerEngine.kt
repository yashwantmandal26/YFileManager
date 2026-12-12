package com.yfilemanager.app.data.cleaner

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.Immutable
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

enum class CleanupCategory(val title: String) {
    IMAGES("Images"),
    VIDEOS("Videos"),
    DOCUMENTS("Documents"),
    MISCELLANEOUS("Misc")
}

enum class ScanStatus {
    IDLE,
    SCANNING,
    PARTIAL,
    COMPLETED,
    CANCELLED,
    ERROR
}

@Immutable
data class ScanProgress(
    val fraction: Float = 0f,
    val stageLabel: String = "",
    val completedCategories: Int = 0,
    val totalCategories: Int = CleanupCategory.entries.size
)

@Immutable
data class CleanupBucket(
    val id: String,
    val title: String,
    val subtitle: String,
    val totalSize: Long,
    val items: List<FileItem>,
    val defaultSelected: Boolean = false,
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val similarGroups: List<SimilarImageGroup> = emptyList()
)

@Immutable
data class CategoryCleanupResult(
    val category: CleanupCategory,
    val buckets: List<CleanupBucket> = emptyList(),
    val totalReclaimableBytes: Long = 0L,
    val isScanning: Boolean = false
)

@Immutable
data class CleanupScanState(
    val status: ScanStatus = ScanStatus.IDLE,
    val progress: ScanProgress = ScanProgress(),
    val categories: Map<CleanupCategory, CategoryCleanupResult> = emptyMap(),
    val legacyResult: CleanScanResult? = null,
    val errorMessage: String? = null
) {
    val totalReclaimableBytes: Long
        get() = categories.values.sumOf { it.totalReclaimableBytes }
}

@Immutable
data class DuplicateGroup(
    val hash: String,
    val size: Long,
    val files: List<FileItem>
)

@Immutable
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

class StorageCleanerEngine(private val context: Context? = null) {

    /**
     * Legacy single-shot scan preserved for compatibility.
     */
    suspend fun runFullScan(): CleanScanResult = withContext(Dispatchers.IO) {
        var finalResult: CleanScanResult? = null
        scanCategorized().collect { state ->
            if (state.legacyResult != null) {
                finalResult = state.legacyResult
            }
        }
        finalResult ?: emptyLegacyResult()
    }

    /**
     * Incremental category-aware scan emitting partial results as each stage completes.
     */
    fun scanCategorized(): Flow<CleanupScanState> = flow {
        val root = Environment.getExternalStorageDirectory()
        val initialCategories = CleanupCategory.entries.associateWith {
            CategoryCleanupResult(category = it, isScanning = true)
        }

        emit(
            CleanupScanState(
                status = ScanStatus.SCANNING,
                progress = ScanProgress(fraction = 0.05f, stageLabel = "Initializing storage scan..."),
                categories = initialCategories
            )
        )

        if (!root.exists() || !root.canRead()) {
            val emptyLegacy = emptyLegacyResult()
            emit(
                CleanupScanState(
                    status = ScanStatus.COMPLETED,
                    progress = ScanProgress(fraction = 1f, stageLabel = "Scan complete", completedCategories = 4),
                    categories = CleanupCategory.entries.associateWith { CategoryCleanupResult(it, isScanning = false) },
                    legacyResult = emptyLegacy
                )
            )
            return@flow
        }

        try {
            val whatsappFiles = mutableListOf<FileItem>()
            val waImages = mutableListOf<FileItem>()
            val waVideos = mutableListOf<FileItem>()
            val waVoiceAndMisc = mutableListOf<FileItem>()

            // Stage 1: WhatsApp sent media
            emit(
                CleanupScanState(
                    status = ScanStatus.SCANNING,
                    progress = ScanProgress(fraction = 0.15f, stageLabel = "Scanning WhatsApp sent media..."),
                    categories = initialCategories
                )
            )

            scanWhatsAppSentMedia(root, whatsappFiles, waImages, waVideos, waVoiceAndMisc)

            // Stage 2: Traverse external storage for Large Files, Old Downloads, Empty Folders & Duplicate candidates
            emit(
                CleanupScanState(
                    status = ScanStatus.SCANNING,
                    progress = ScanProgress(fraction = 0.35f, stageLabel = "Analyzing files, downloads & folders..."),
                    categories = initialCategories
                )
            )

            val largeFiles = mutableListOf<FileItem>()
            val emptyFolders = mutableListOf<FileItem>()
            val oldDownloads = mutableListOf<FileItem>()
            val candidateFilesForDuplicates = mutableListOf<FileItem>()
            val scannableFiles = mutableListOf<FileItem>()

            scanStorageTree(
                root = root,
                largeFiles = largeFiles,
                emptyFolders = emptyFolders,
                oldDownloads = oldDownloads,
                candidateFilesForDuplicates = candidateFilesForDuplicates,
                allFilesOut = scannableFiles
            )

            // Stage 3: Duplicate verification
            emit(
                CleanupScanState(
                    status = ScanStatus.SCANNING,
                    progress = ScanProgress(fraction = 0.62f, stageLabel = "Verifying duplicate files..."),
                    categories = initialCategories
                )
            )

            val duplicates = findDuplicates(candidateFilesForDuplicates)

            val legacyResult = CleanScanResult(
                largeFiles = largeFiles.sortedByDescending { it.size },
                largeFilesTotalSize = largeFiles.sumOf { it.size },
                whatsappJunkFiles = whatsappFiles.sortedByDescending { it.size },
                whatsappJunkTotalSize = whatsappFiles.sumOf { it.size },
                duplicateGroups = duplicates,
                duplicateWastedSize = duplicates.sumOf { (it.files.size - 1) * it.size },
                emptyFolders = emptyFolders,
                oldDownloads = oldDownloads.sortedByDescending { it.size },
                oldDownloadsTotalSize = oldDownloads.sumOf { it.size }
            )

            // Stage 4: Analyze indexed images (exact duplicates & old screenshots) + build categories
            emit(
                CleanupScanState(
                    status = ScanStatus.SCANNING,
                    progress = ScanProgress(fraction = 0.70f, stageLabel = "Analyzing image duplicates & screenshots..."),
                    categories = initialCategories,
                    legacyResult = legacyResult
                )
            )

            val imageAnalysis = context?.let { ImageCleanupAnalyzer(it).analyzeImages() }
            val similarImageGroups = if (context != null && imageAnalysis != null) {
                ImageSimilarityEngine(context).findSimilarImages(
                    images = imageAnalysis.indexedImages,
                    sensitivity = SimilaritySensitivity.BALANCED
                )
            } else emptyList()

            val videoExtras = context?.let { CategoryAnalyzers(it).analyzeVideos() }
            val docExtras = CategoryAnalyzers.analyzeDocumentFiles(scannableFiles)
            val miscExtras = CategoryAnalyzers.analyzeMiscFiles(scannableFiles, context)

            val currentMap = initialCategories.toMutableMap()

            val imagesResult = buildCategoryResult(
                category = CleanupCategory.IMAGES,
                waItems = waImages,
                largeFiles = legacyResult.largeFiles,
                oldDownloads = legacyResult.oldDownloads,
                duplicateGroups = imageAnalysis?.duplicateGroups ?: legacyResult.duplicateGroups,
                emptyFolders = emptyList(),
                extraBuckets = buildList {
                    if (similarImageGroups.isNotEmpty()) {
                        val simFiles = similarImageGroups.flatMap { it.files }
                        val groupCount = similarImageGroups.size
                        val groupLabel = if (groupCount == 1) "group" else "groups"
                        add(
                            CleanupBucket(
                                id = "IMAGES_similar",
                                title = "Similar Images",
                                subtitle = "$groupCount $groupLabel • Review matches",
                                totalSize = simFiles.sumOf { it.size },
                                items = simFiles,
                                defaultSelected = false,
                                similarGroups = similarImageGroups
                            )
                        )
                    }
                    if (imageAnalysis != null && imageAnalysis.oldScreenshots.isNotEmpty()) {
                        add(
                            CleanupBucket(
                                id = "IMAGES_old_screenshots",
                                title = "Old Screenshots (>${ImageCleanupAnalyzer.DEFAULT_SCREENSHOT_AGE_DAYS} days)",
                                subtitle = "${imageAnalysis.oldScreenshots.size} aged screenshot(s)",
                                totalSize = imageAnalysis.oldScreenshots.sumOf { it.size },
                                items = imageAnalysis.oldScreenshots,
                                defaultSelected = true
                            )
                        )
                    }
                }
            )
            currentMap[CleanupCategory.IMAGES] = imagesResult
            emit(
                CleanupScanState(
                    status = ScanStatus.PARTIAL,
                    progress = ScanProgress(fraction = 0.78f, stageLabel = "Images analyzed", completedCategories = 1),
                    categories = currentMap.toMap(),
                    legacyResult = legacyResult
                )
            )

            val videosResult = buildCategoryResult(
                category = CleanupCategory.VIDEOS,
                waItems = waVideos,
                largeFiles = legacyResult.largeFiles,
                oldDownloads = legacyResult.oldDownloads,
                duplicateGroups = videoExtras?.duplicateGroups ?: legacyResult.duplicateGroups,
                emptyFolders = emptyList(),
                extraBuckets = buildList {
                    if (videoExtras != null && videoExtras.oldScreenRecordings.isNotEmpty()) {
                        add(
                            CleanupBucket(
                                id = "VIDEOS_screen_recordings",
                                title = "Old Screen Recordings (>60 days)",
                                subtitle = "${videoExtras.oldScreenRecordings.size} aged recording(s)",
                                totalSize = videoExtras.oldScreenRecordings.sumOf { it.size },
                                items = videoExtras.oldScreenRecordings,
                                defaultSelected = false
                            )
                        )
                    }
                }
            )
            currentMap[CleanupCategory.VIDEOS] = videosResult
            emit(
                CleanupScanState(
                    status = ScanStatus.PARTIAL,
                    progress = ScanProgress(fraction = 0.86f, stageLabel = "Videos analyzed", completedCategories = 2),
                    categories = currentMap.toMap(),
                    legacyResult = legacyResult
                )
            )

            val docsResult = buildCategoryResult(
                category = CleanupCategory.DOCUMENTS,
                waItems = emptyList(),
                largeFiles = legacyResult.largeFiles,
                oldDownloads = legacyResult.oldDownloads,
                duplicateGroups = legacyResult.duplicateGroups,
                emptyFolders = emptyList(),
                extraBuckets = buildList {
                    if (docExtras.emptyDocuments.isNotEmpty()) {
                        add(
                            CleanupBucket(
                                id = "DOCS_empty",
                                title = "Empty Documents (0 B)",
                                subtitle = "${docExtras.emptyDocuments.size} zero-byte file(s)",
                                totalSize = 0L,
                                items = docExtras.emptyDocuments,
                                defaultSelected = true
                            )
                        )
                    }
                    if (docExtras.heavyDocuments.isNotEmpty()) {
                        add(
                            CleanupBucket(
                                id = "DOCS_heavy",
                                title = "Heavy Documents (>25 MB)",
                                subtitle = "${docExtras.heavyDocuments.size} large document(s)",
                                totalSize = docExtras.heavyDocuments.sumOf { it.size },
                                items = docExtras.heavyDocuments,
                                defaultSelected = false
                            )
                        )
                    }
                }
            )
            currentMap[CleanupCategory.DOCUMENTS] = docsResult
            emit(
                CleanupScanState(
                    status = ScanStatus.PARTIAL,
                    progress = ScanProgress(fraction = 0.93f, stageLabel = "Documents analyzed", completedCategories = 3),
                    categories = currentMap.toMap(),
                    legacyResult = legacyResult
                )
            )

            val miscResult = buildCategoryResult(
                category = CleanupCategory.MISCELLANEOUS,
                waItems = waVoiceAndMisc,
                largeFiles = legacyResult.largeFiles,
                oldDownloads = legacyResult.oldDownloads,
                duplicateGroups = legacyResult.duplicateGroups,
                emptyFolders = legacyResult.emptyFolders,
                extraBuckets = buildList {
                    if (miscExtras.redundantApks.isNotEmpty()) {
                        add(
                            CleanupBucket(
                                id = "MISC_redundant_apks",
                                title = "Already-Installed APKs",
                                subtitle = "${miscExtras.redundantApks.size} installer(s) already installed",
                                totalSize = miscExtras.redundantApks.sumOf { it.size },
                                items = miscExtras.redundantApks,
                                defaultSelected = true
                            )
                        )
                    }
                    if (miscExtras.extractedArchives.isNotEmpty()) {
                        add(
                            CleanupBucket(
                                id = "MISC_extracted_zips",
                                title = "Already-Extracted Archives",
                                subtitle = "${miscExtras.extractedArchives.size} archive(s) with extracted folders",
                                totalSize = miscExtras.extractedArchives.sumOf { it.size },
                                items = miscExtras.extractedArchives,
                                defaultSelected = false
                            )
                        )
                    }
                    if (miscExtras.residualJunk.isNotEmpty()) {
                        add(
                            CleanupBucket(
                                id = "MISC_residual_junk",
                                title = "Temp & Log Residuals",
                                subtitle = "${miscExtras.residualJunk.size} .tmp/.log/.bak file(s)",
                                totalSize = miscExtras.residualJunk.sumOf { it.size },
                                items = miscExtras.residualJunk,
                                defaultSelected = true
                            )
                        )
                    }
                }
            )
            currentMap[CleanupCategory.MISCELLANEOUS] = miscResult

            emit(
                CleanupScanState(
                    status = ScanStatus.COMPLETED,
                    progress = ScanProgress(fraction = 1f, stageLabel = "Scan complete", completedCategories = 4),
                    categories = currentMap.toMap(),
                    legacyResult = legacyResult
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(
                CleanupScanState(
                    status = ScanStatus.ERROR,
                    progress = ScanProgress(fraction = 0f, stageLabel = "Scan failed"),
                    errorMessage = e.message ?: "Scan failed"
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun scanWhatsAppSentMedia(
        root: File,
        allOut: MutableList<FileItem>,
        imagesOut: MutableList<FileItem>,
        videosOut: MutableList<FileItem>,
        miscOut: MutableList<FileItem>
    ) {
        try {
            val whatsappPaths = listOf(
                File(root, "Android/media/com.whatsapp/WhatsApp/Media"),
                File(root, "WhatsApp/Media")
            )

            for (waRoot in whatsappPaths) {
                coroutineContext.ensureActive()
                if (!waRoot.exists() || !waRoot.isDirectory) continue

                val sentFolders = listOf(
                    File(waRoot, "WhatsApp Video/Sent") to CleanupCategory.VIDEOS,
                    File(waRoot, "WhatsApp Images/Sent") to CleanupCategory.IMAGES,
                    File(waRoot, "WhatsApp Animated Gifs/Sent") to CleanupCategory.IMAGES,
                    File(waRoot, "WhatsApp Voice Notes") to CleanupCategory.MISCELLANEOUS
                )

                for ((folder, targetCategory) in sentFolders) {
                    coroutineContext.ensureActive()
                    if (!folder.exists() || !folder.isDirectory) continue
                    try {
                        folder.walkTopDown()
                            .maxDepth(4)
                            .onFail { _, _ -> }
                            .forEach { f ->
                                coroutineContext.ensureActive()
                                try {
                                    if (f.isFile && f.length() > 0) {
                                        val item = FileItem(
                                            id = f.absolutePath,
                                            name = f.name,
                                            path = f.absolutePath,
                                            size = f.length(),
                                            lastModified = f.lastModified()
                                        )
                                        allOut.add(item)
                                        when (targetCategory) {
                                            CleanupCategory.IMAGES -> imagesOut.add(item)
                                            CleanupCategory.VIDEOS -> videosOut.add(item)
                                            else -> miscOut.add(item)
                                        }
                                    }
                                } catch (_: Exception) {}
                            }
                    } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
    }

    private suspend fun scanStorageTree(
        root: File,
        largeFiles: MutableList<FileItem>,
        emptyFolders: MutableList<FileItem>,
        oldDownloads: MutableList<FileItem>,
        candidateFilesForDuplicates: MutableList<FileItem>,
        allFilesOut: MutableList<FileItem>
    ) {
        val ninetyDaysAgo = System.currentTimeMillis() - (90L * 24 * 60 * 60 * 1000)
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

        try {
            root.walkTopDown()
                .maxDepth(5)
                .onFail { _, _ -> }
                .onEnter { dir ->
                    try {
                        val name = dir.name
                        !name.startsWith(".") && name != "data" && name != "obb" && dir.canRead()
                    } catch (_: Exception) {
                        false
                    }
                }
                .forEach { f ->
                    coroutineContext.ensureActive()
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
                            val mtime = f.lastModified()
                            val item = FileItem(
                                id = f.absolutePath,
                                name = f.name,
                                path = f.absolutePath,
                                size = length,
                                lastModified = mtime
                            )
                            allFilesOut.add(item)

                            if (length >= 100L * 1024 * 1024) {
                                largeFiles.add(item)
                            }

                            if (f.startsWith(downloadDir) && mtime < ninetyDaysAgo && length > 0) {
                                oldDownloads.add(item)
                            }

                            if (length in (1L * 1024 * 1024)..(200L * 1024 * 1024) && candidateFilesForDuplicates.size < 500) {
                                candidateFilesForDuplicates.add(item)
                            }
                        }
                    } catch (_: Exception) {}
                }
        } catch (_: Exception) {}
    }

    private suspend fun findDuplicates(candidates: List<FileItem>): List<DuplicateGroup> {
        val sizeMap = candidates.groupBy { it.size }.filter { it.value.size > 1 }
        val result = mutableListOf<DuplicateGroup>()

        for ((size, filesWithSize) in sizeMap) {
            coroutineContext.ensureActive()
            val quickBuckets = mutableMapOf<String, MutableList<FileItem>>()
            for (item in filesWithSize) {
                coroutineContext.ensureActive()
                val quickHash = calculateSampleSignature(File(item.path), size) ?: continue
                quickBuckets.getOrPut(quickHash) { mutableListOf() }.add(item)
            }

            for ((_, bucket) in quickBuckets) {
                if (bucket.size <= 1) continue
                val fullHashBuckets = mutableMapOf<String, MutableList<FileItem>>()
                for (item in bucket) {
                    coroutineContext.ensureActive()
                    val fullHash = calculateFullMd5(File(item.path)) ?: continue
                    fullHashBuckets.getOrPut(fullHash) { mutableListOf() }.add(item)
                }

                for ((fullHash, matchingFiles) in fullHashBuckets) {
                    if (matchingFiles.size > 1) {
                        result.add(
                            DuplicateGroup(
                                hash = fullHash,
                                size = size,
                                files = matchingFiles.sortedBy { it.lastModified }
                            )
                        )
                    }
                }
            }
        }

        return result.sortedByDescending { (it.files.size - 1) * it.size }
    }

    private fun calculateSampleSignature(file: File, size: Long): String? {
        return try {
            val digest = MessageDigest.getInstance("MD5")
            val chunkSize = 64 * 1024
            val buffer = ByteArray(chunkSize)

            RandomAccessFile(file, "r").use { raf ->
                val headRead = raf.read(buffer)
                if (headRead > 0) digest.update(buffer, 0, headRead)

                if (size > chunkSize * 3L) {
                    raf.seek(size / 2L)
                    val midRead = raf.read(buffer)
                    if (midRead > 0) digest.update(buffer, 0, midRead)

                    raf.seek((size - chunkSize).coerceAtLeast(0L))
                    val tailRead = raf.read(buffer)
                    if (tailRead > 0) digest.update(buffer, 0, tailRead)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun calculateFullMd5(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("MD5")
            val buffer = ByteArray(128 * 1024)
            BufferedInputStream(FileInputStream(file), 128 * 1024).use { bis ->
                var bytesRead: Int
                while (bis.read(buffer).also { bytesRead = it } > 0) {
                    coroutineContext.ensureActive()
                    digest.update(buffer, 0, bytesRead)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun emptyLegacyResult() = CleanScanResult(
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

    companion object {
        fun mapItemToCleanupCategory(item: FileItem): CleanupCategory {
            if (item.isDirectory) return CleanupCategory.MISCELLANEOUS
            val ext = item.extension.lowercase()
            return when {
                FileCategory.IMAGES.extensions.contains(ext) -> CleanupCategory.IMAGES
                FileCategory.VIDEOS.extensions.contains(ext) -> CleanupCategory.VIDEOS
                FileCategory.DOCUMENTS.extensions.contains(ext) -> CleanupCategory.DOCUMENTS
                else -> CleanupCategory.MISCELLANEOUS
            }
        }

        fun buildCategoryResult(
            category: CleanupCategory,
            waItems: List<FileItem>,
            largeFiles: List<FileItem>,
            oldDownloads: List<FileItem>,
            duplicateGroups: List<DuplicateGroup>,
            emptyFolders: List<FileItem>,
            extraBuckets: List<CleanupBucket> = emptyList()
        ): CategoryCleanupResult {
            val buckets = mutableListOf<CleanupBucket>()

            val catDuplicates = duplicateGroups.filter { group ->
                group.files.firstOrNull()?.let { mapItemToCleanupCategory(it) == category } == true
            }
            if (catDuplicates.isNotEmpty()) {
                val dupFiles = catDuplicates.flatMap { it.files }
                val wasted = catDuplicates.sumOf { (it.files.size - 1) * it.size }
                val groupLabel = if (catDuplicates.size == 1) "group" else "groups"
                buckets.add(
                    CleanupBucket(
                        id = "${category.name}_duplicates",
                        title = "Duplicate ${category.title}",
                        subtitle = "${catDuplicates.size} identical $groupLabel",
                        totalSize = wasted,
                        items = dupFiles,
                        defaultSelected = true,
                        duplicateGroups = catDuplicates
                    )
                )
            }

            if (waItems.isNotEmpty()) {
                val sortedWa = waItems.sortedByDescending { it.size }
                val waTitle = when (category) {
                    CleanupCategory.IMAGES -> "WhatsApp Sent Images & GIFs"
                    CleanupCategory.VIDEOS -> "WhatsApp Sent Videos"
                    else -> "WhatsApp Voice Notes"
                }
                buckets.add(
                    CleanupBucket(
                        id = "${category.name}_whatsapp",
                        title = waTitle,
                        subtitle = "${sortedWa.size} forwarded item(s)",
                        totalSize = sortedWa.sumOf { it.size },
                        items = sortedWa,
                        defaultSelected = true
                    )
                )
            }

            val catOldDownloads = oldDownloads.filter { mapItemToCleanupCategory(it) == category }
            if (catOldDownloads.isNotEmpty()) {
                buckets.add(
                    CleanupBucket(
                        id = "${category.name}_old_downloads",
                        title = "Old ${category.title} (>90 days)",
                        subtitle = "${catOldDownloads.size} aged download(s)",
                        totalSize = catOldDownloads.sumOf { it.size },
                        items = catOldDownloads,
                        defaultSelected = true
                    )
                )
            }

            val catLargeFiles = largeFiles.filter { mapItemToCleanupCategory(it) == category }
            if (catLargeFiles.isNotEmpty()) {
                buckets.add(
                    CleanupBucket(
                        id = "${category.name}_large",
                        title = "Large ${category.title} (>100 MB)",
                        subtitle = "${catLargeFiles.size} heavy file(s)",
                        totalSize = catLargeFiles.sumOf { it.size },
                        items = catLargeFiles,
                        defaultSelected = false
                    )
                )
            }

            if (category == CleanupCategory.MISCELLANEOUS && emptyFolders.isNotEmpty()) {
                buckets.add(
                    CleanupBucket(
                        id = "misc_empty_folders",
                        title = "Empty Folders",
                        subtitle = "${emptyFolders.size} empty director(ies)",
                        totalSize = 0L,
                        items = emptyFolders,
                        defaultSelected = true
                    )
                )
            }

            buckets.addAll(extraBuckets)

            val reclaimable = buckets
                .filter { it.defaultSelected }
                .sumOf { it.totalSize }

            return CategoryCleanupResult(
                category = category,
                buckets = buckets,
                totalReclaimableBytes = reclaimable,
                isScanning = false
            )
        }
    }
}
