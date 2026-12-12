package com.yfilemanager.app.data.provider

import androidx.compose.runtime.Immutable
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo
import com.yfilemanager.app.data.archive.ArchiveEngine
import com.yfilemanager.app.data.cleaner.ImageCompressionEngine
import com.yfilemanager.app.data.cleaner.CompressionMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

@Immutable
data class OperationState(
    val title: String,
    val currentFileName: String,
    val progress: Float,
    val detail: String = "",
    val isIndeterminate: Boolean = false
)

enum class ConflictResolution(val label: String) {
    KEEP_BOTH("Keep Both"),
    REPLACE("Replace"),
    SKIP("Skip")
}

data class UndoAction(
    val message: String,
    val action: suspend () -> Unit
)

data class OperationSummary(
    val success: Boolean,
    val affectedCount: Int = 0,
    val affectedPaths: List<String> = emptyList(),
    val errorMessage: String? = null,
    val savedBytes: Long = 0L
)

class OperationQueue(
    private val scope: CoroutineScope,
    private val trashManager: TrashManager,
    private val archiveEngine: ArchiveEngine = ArchiveEngine(),
    private val onPathMoved: (from: String, to: String, isDirectory: Boolean) -> Unit = { _, _, _ -> }
) {
    private val _currentOperation = MutableStateFlow<OperationState?>(null)
    val currentOperation: StateFlow<OperationState?> = _currentOperation.asStateFlow()

    private val _undoEvents = MutableSharedFlow<UndoAction>()
    val undoEvents: SharedFlow<UndoAction> = _undoEvents.asSharedFlow()

    private var activeJob: Job? = null

    fun cancelCurrentOperation() {
        activeJob?.cancel()
        _currentOperation.value = null
    }

    fun executeCopy(
        sources: List<FileItem>,
        targetDir: File,
        resolution: ConflictResolution = ConflictResolution.KEEP_BOTH,
        onComplete: (OperationSummary) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            val affectedPaths = mutableListOf<String>()
            var copiedCount = 0
            try {
                val totalBytes = sources.sumOf { computeTotalBytes(File(it.path)) }.coerceAtLeast(1L)
                var copiedBytes = 0L

                sources.forEachIndexed { index, item ->
                    currentCoroutineContext().ensureActive()
                    val sourceFile = File(item.path)
                    if (!sourceFile.exists()) return@forEachIndexed
                    if (isSelfOrSubdirectory(sourceFile, targetDir)) {
                        throw IllegalArgumentException("Cannot copy '${item.name}' into itself")
                    }

                    val destFile = resolveDestination(sourceFile, targetDir, resolution)
                        ?: return@forEachIndexed

                    val baseTitle = "Copying (${index + 1}/${sources.size})"
                    updateProgress(baseTitle, item.name, copiedBytes, totalBytes)

                    if (sourceFile.isDirectory) {
                        copyDirectoryWithProgress(sourceFile, destFile) { delta ->
                            copiedBytes += delta
                            updateProgress(baseTitle, item.name, copiedBytes, totalBytes)
                        }
                    } else {
                        copyFileWithProgress(sourceFile, destFile) { delta ->
                            copiedBytes += delta
                            updateProgress(baseTitle, item.name, copiedBytes, totalBytes)
                        }
                    }
                    copiedCount++
                    affectedPaths.add(destFile.absolutePath)
                }

                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = true, affectedCount = copiedCount, affectedPaths = affectedPaths))
                }
            } catch (_: CancellationException) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = false, affectedCount = copiedCount, affectedPaths = affectedPaths, errorMessage = "Cancelled"))
                }
            } catch (e: Exception) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = false, affectedCount = copiedCount, affectedPaths = affectedPaths, errorMessage = e.message))
                }
            }
        }
    }

    fun executeMove(
        sources: List<FileItem>,
        targetDir: File,
        resolution: ConflictResolution = ConflictResolution.KEEP_BOTH,
        onComplete: (OperationSummary) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            val movedRecords = mutableListOf<Pair<File, File>>()
            val affectedPaths = mutableListOf<String>()
            try {
                val totalBytes = sources.sumOf { computeTotalBytes(File(it.path)) }.coerceAtLeast(1L)
                var movedBytes = 0L

                sources.forEachIndexed { index, item ->
                    currentCoroutineContext().ensureActive()
                    val sourceFile = File(item.path)
                    if (!sourceFile.exists()) return@forEachIndexed
                    if (sourceFile.parentFile?.canonicalPath == targetDir.canonicalPath) {
                        return@forEachIndexed
                    }
                    if (isSelfOrSubdirectory(sourceFile, targetDir)) {
                        throw IllegalArgumentException("Cannot move '${item.name}' into itself")
                    }

                    val destFile = resolveDestination(sourceFile, targetDir, resolution)
                        ?: return@forEachIndexed

                    val baseTitle = "Moving (${index + 1}/${sources.size})"
                    val itemBytes = computeTotalBytes(sourceFile)
                    updateProgress(baseTitle, item.name, movedBytes, totalBytes)

                    val renamed = sourceFile.renameTo(destFile)
                    if (renamed) {
                        movedBytes += itemBytes
                        updateProgress(baseTitle, item.name, movedBytes, totalBytes)
                    } else {
                        if (sourceFile.isDirectory) {
                            copyDirectoryWithProgress(sourceFile, destFile) { delta ->
                                movedBytes += delta
                                updateProgress(baseTitle, item.name, movedBytes, totalBytes)
                            }
                            sourceFile.deleteRecursively()
                        } else {
                            copyFileWithProgress(sourceFile, destFile) { delta ->
                                movedBytes += delta
                                updateProgress(baseTitle, item.name, movedBytes, totalBytes)
                            }
                            sourceFile.delete()
                        }
                    }

                    if (!sourceFile.exists()) {
                        onPathMoved(sourceFile.absolutePath, destFile.absolutePath, destFile.isDirectory)
                    }
                    movedRecords.add(destFile to sourceFile)
                    affectedPaths.add(sourceFile.absolutePath)
                    affectedPaths.add(destFile.absolutePath)
                }

                _currentOperation.value = null

                if (movedRecords.isNotEmpty()) {
                    _undoEvents.emit(
                        UndoAction(message = "Moved ${movedRecords.size} items") {
                            withContext(Dispatchers.IO) {
                                movedRecords.forEach { (current, original) ->
                                    if (current.exists()) {
                                        original.parentFile?.mkdirs()
                                        if (!current.renameTo(original)) {
                                            if (current.isDirectory) {
                                                current.copyRecursively(original, overwrite = true)
                                                current.deleteRecursively()
                                            } else {
                                                current.copyTo(original, overwrite = true)
                                                current.delete()
                                            }
                                        }
                                        if (!current.exists()) {
                                            onPathMoved(current.absolutePath, original.absolutePath, original.isDirectory)
                                        }
                                    }
                                }
                            }
                        }
                    )
                }

                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = true, affectedCount = movedRecords.size, affectedPaths = affectedPaths))
                }
            } catch (_: CancellationException) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = false, affectedCount = movedRecords.size, affectedPaths = affectedPaths, errorMessage = "Cancelled"))
                }
            } catch (e: Exception) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = false, affectedCount = movedRecords.size, affectedPaths = affectedPaths, errorMessage = e.message))
                }
            }
        }
    }

    fun executeDelete(
        sources: List<FileItem>,
        onComplete: (OperationSummary) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            try {
                val trashedList = trashManager.moveBatchToTrash(sources) { index, total, name ->
                    _currentOperation.value = OperationState(
                        title = "Moving to Trash (${index + 1}/$total)",
                        currentFileName = name,
                        progress = if (total > 0) index.toFloat() / total.toFloat() else 0f,
                        detail = "${index + 1} of $total items"
                    )
                }

                _currentOperation.value = null

                if (trashedList.isNotEmpty()) {
                    _undoEvents.emit(
                        UndoAction(message = "Deleted ${trashedList.size} items") {
                            trashManager.restoreBatch(trashedList)
                        }
                    )
                }

                withContext(Dispatchers.Main) {
                    onComplete(
                        OperationSummary(
                            success = true,
                            affectedCount = trashedList.size,
                            affectedPaths = trashedList.map { it.originalPath }
                        )
                    )
                }
            } catch (_: CancellationException) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = false, errorMessage = "Cancelled"))
                }
            } catch (e: Exception) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = false, errorMessage = e.message))
                }
            }
        }
    }

    fun executeCreateZip(
        sources: List<FileItem>,
        destZip: File,
        onComplete: (OperationSummary) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            try {
                _currentOperation.value = OperationState(
                    title = "Creating Archive",
                    currentFileName = destZip.name,
                    progress = 0f,
                    detail = "${sources.size} items"
                )
                val result = archiveEngine.createZip(sources, destZip) { progress ->
                    _currentOperation.value = OperationState(
                        title = "Creating Archive",
                        currentFileName = destZip.name,
                        progress = progress,
                        detail = "${(progress * 100).toInt()}%"
                    )
                }
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    result.onSuccess {
                        onComplete(OperationSummary(success = true, affectedCount = sources.size, affectedPaths = listOf(it.absolutePath)))
                    }.onFailure {
                        onComplete(OperationSummary(success = false, errorMessage = it.message))
                    }
                }
            } catch (_: CancellationException) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = false, errorMessage = "Cancelled"))
                }
            }
        }
    }

    fun executeExtractZip(
        zipFile: File,
        destDir: File,
        onComplete: (OperationSummary) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            try {
                _currentOperation.value = OperationState(
                    title = "Extracting Archive",
                    currentFileName = zipFile.name,
                    progress = 0f,
                    detail = destDir.name
                )
                val result = archiveEngine.extractZip(zipFile, destDir) { progress ->
                    _currentOperation.value = OperationState(
                        title = "Extracting Archive",
                        currentFileName = zipFile.name,
                        progress = progress,
                        detail = "${(progress * 100).toInt()}% • ${destDir.name}"
                    )
                }
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    result.onSuccess {
                        onComplete(OperationSummary(success = true, affectedCount = 1, affectedPaths = listOf(it.absolutePath)))
                    }.onFailure {
                        onComplete(OperationSummary(success = false, errorMessage = it.message))
                    }
                }
            } catch (_: CancellationException) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(OperationSummary(success = false, errorMessage = "Cancelled"))
                }
            }
        }
    }

    fun executeCompressImages(
        items: List<FileItem>,
        compressionEngine: ImageCompressionEngine,
        mode: CompressionMode = CompressionMode.VISUALLY_LOSSLESS,
        quality: Int = ImageCompressionEngine.DEFAULT_VISUAL_QUALITY,
        onComplete: (OperationSummary) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            val optimizedPaths = mutableListOf<String>()
            var totalSaved = 0L
            try {
                val total = items.size
                items.forEachIndexed { index, item ->
                    currentCoroutineContext().ensureActive()
                    _currentOperation.value = OperationState(
                        title = "Optimizing Images (${index + 1}/$total)",
                        currentFileName = item.name,
                        progress = if (total > 0) index.toFloat() / total.toFloat() else 0f,
                        detail = if (totalSaved > 0L) "${StorageInfo.formatBytes(totalSaved)} saved" else ""
                    )
                    val outcome = compressionEngine.compressImage(
                        item = item,
                        mode = mode,
                        quality = quality,
                        trashManager = trashManager
                    )
                    if (outcome.success) {
                        optimizedPaths.add(item.path)
                        totalSaved += (outcome.originalSize - outcome.finalSize).coerceAtLeast(0L)
                    }
                }
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(
                        OperationSummary(
                            success = true,
                            affectedCount = optimizedPaths.size,
                            affectedPaths = optimizedPaths,
                            savedBytes = totalSaved
                        )
                    )
                }
            } catch (_: CancellationException) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(
                        OperationSummary(
                            success = false,
                            affectedCount = optimizedPaths.size,
                            affectedPaths = optimizedPaths,
                            errorMessage = "Compression cancelled",
                            savedBytes = totalSaved
                        )
                    )
                }
            } catch (e: Exception) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) {
                    onComplete(
                        OperationSummary(
                            success = false,
                            affectedCount = optimizedPaths.size,
                            affectedPaths = optimizedPaths,
                            errorMessage = e.message,
                            savedBytes = totalSaved
                        )
                    )
                }
            }
        }
    }

    private var lastUiUpdateMs = 0L

    private fun updateProgress(title: String, fileName: String, processed: Long, total: Long) {
        val now = System.currentTimeMillis()
        if (now - lastUiUpdateMs < 75L && processed < total) return
        lastUiUpdateMs = now
        val ratio = (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        _currentOperation.value = OperationState(
            title = title,
            currentFileName = fileName,
            progress = ratio,
            detail = "${StorageInfo.formatBytes(processed)} / ${StorageInfo.formatBytes(total)}"
        )
    }

    private fun resolveDestination(
        sourceFile: File,
        targetDir: File,
        resolution: ConflictResolution
    ): File? {
        if (!targetDir.exists()) targetDir.mkdirs()
        var destFile = File(targetDir, sourceFile.name)
        if (!destFile.exists()) return destFile

        return when (resolution) {
            ConflictResolution.SKIP -> null
            ConflictResolution.REPLACE -> {
                if (destFile.canonicalPath == sourceFile.canonicalPath) return null
                if (destFile.isDirectory) destFile.deleteRecursively() else destFile.delete()
                destFile
            }
            ConflictResolution.KEEP_BOTH -> {
                val nameWithoutExt = if (sourceFile.isDirectory) sourceFile.name else sourceFile.nameWithoutExtension
                val ext = if (!sourceFile.isDirectory && sourceFile.extension.isNotEmpty()) ".${sourceFile.extension}" else ""
                var count = 1
                while (destFile.exists()) {
                    destFile = File(targetDir, "${nameWithoutExt}_$count$ext")
                    count++
                }
                destFile
            }
        }
    }

    private fun isSelfOrSubdirectory(source: File, targetDir: File): Boolean {
        if (!source.isDirectory) return false
        val srcCanonical = source.canonicalPath
        val dstCanonical = targetDir.canonicalPath
        if (dstCanonical == srcCanonical) return true
        val prefix = if (srcCanonical.endsWith(File.separator)) srcCanonical else "$srcCanonical${File.separator}"
        return dstCanonical.startsWith(prefix)
    }

    private fun computeTotalBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.walkTopDown().onFail { _, _ -> }.forEach {
            if (it.isFile) total += it.length()
        }
        return total
    }

    private suspend fun copyDirectoryWithProgress(
        srcDir: File,
        dstDir: File,
        onBytesCopied: (Int) -> Unit
    ) {
        currentCoroutineContext().ensureActive()
        if (!dstDir.exists()) dstDir.mkdirs()
        val children = srcDir.listFiles() ?: return
        for (child in children) {
            currentCoroutineContext().ensureActive()
            val targetChild = File(dstDir, child.name)
            if (child.isDirectory) {
                copyDirectoryWithProgress(child, targetChild, onBytesCopied)
            } else {
                copyFileWithProgress(child, targetChild, onBytesCopied)
            }
        }
    }

    private suspend fun copyFileWithProgress(
        src: File,
        dst: File,
        onBytesCopied: (Int) -> Unit
    ) {
        dst.parentFile?.mkdirs()
        val buffer = ByteArray(IO_BUFFER_SIZE)
        BufferedInputStream(FileInputStream(src), IO_BUFFER_SIZE).use { input ->
            BufferedOutputStream(FileOutputStream(dst), IO_BUFFER_SIZE).use { output ->
                var bytes: Int
                while (input.read(buffer).also { bytes = it } > 0) {
                    currentCoroutineContext().ensureActive()
                    output.write(buffer, 0, bytes)
                    onBytesCopied(bytes)
                }
            }
        }
    }

    companion object {
        private const val IO_BUFFER_SIZE = 128 * 1024
    }
}
