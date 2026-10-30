package com.ymanager.app.data.provider

import com.ymanager.app.core.model.FileItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class OperationState(
    val title: String,
    val currentFileName: String,
    val progress: Float,
    val isIndeterminate: Boolean = false
)

enum class ConflictResolution {
    SKIP,
    REPLACE,
    KEEP_BOTH
}

data class UndoAction(
    val message: String,
    val action: suspend () -> Unit
)

class OperationQueue(
    private val scope: CoroutineScope,
    private val trashManager: TrashManager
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
        onComplete: (Boolean) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            try {
                val total = sources.size
                sources.forEachIndexed { index, item ->
                    _currentOperation.value = OperationState(
                        title = "Copying files...",
                        currentFileName = item.name,
                        progress = (index.toFloat() / total.toFloat())
                    )

                    val sourceFile = File(item.path)
                    var destFile = File(targetDir, item.name)

                    if (destFile.exists()) {
                        when (resolution) {
                            ConflictResolution.SKIP -> return@forEachIndexed
                            ConflictResolution.REPLACE -> {
                                if (destFile.isDirectory) destFile.deleteRecursively() else destFile.delete()
                            }
                            ConflictResolution.KEEP_BOTH -> {
                                val nameWithoutExt = sourceFile.nameWithoutExtension
                                val ext = if (sourceFile.extension.isNotEmpty()) ".${sourceFile.extension}" else ""
                                var count = 1
                                while (destFile.exists()) {
                                    destFile = File(targetDir, "${nameWithoutExt}_$count$ext")
                                    count++
                                }
                            }
                        }
                    }

                    if (sourceFile.isDirectory) {
                        sourceFile.copyRecursively(destFile, overwrite = true)
                    } else {
                        copyFileWithProgress(sourceFile, destFile)
                    }
                }
                _currentOperation.value = null
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    fun executeMove(
        sources: List<FileItem>,
        targetDir: File,
        resolution: ConflictResolution = ConflictResolution.KEEP_BOTH,
        onComplete: (Boolean) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            try {
                val total = sources.size
                val movedRecords = mutableListOf<Pair<File, File>>()

                sources.forEachIndexed { index, item ->
                    _currentOperation.value = OperationState(
                        title = "Moving files...",
                        currentFileName = item.name,
                        progress = (index.toFloat() / total.toFloat())
                    )

                    val sourceFile = File(item.path)
                    var destFile = File(targetDir, item.name)

                    if (destFile.exists()) {
                        when (resolution) {
                            ConflictResolution.SKIP -> return@forEachIndexed
                            ConflictResolution.REPLACE -> {
                                if (destFile.isDirectory) destFile.deleteRecursively() else destFile.delete()
                            }
                            ConflictResolution.KEEP_BOTH -> {
                                val nameWithoutExt = sourceFile.nameWithoutExtension
                                val ext = if (sourceFile.extension.isNotEmpty()) ".${sourceFile.extension}" else ""
                                var count = 1
                                while (destFile.exists()) {
                                    destFile = File(targetDir, "${nameWithoutExt}_$count$ext")
                                    count++
                                }
                            }
                        }
                    }

                    val moved = sourceFile.renameTo(destFile)
                    if (!moved) {
                        if (sourceFile.isDirectory) {
                            sourceFile.copyRecursively(destFile, overwrite = true)
                            sourceFile.deleteRecursively()
                        } else {
                            copyFileWithProgress(sourceFile, destFile)
                            sourceFile.delete()
                        }
                    }
                    movedRecords.add(destFile to sourceFile)
                }

                _currentOperation.value = null

                // Push Undo action!
                if (movedRecords.isNotEmpty()) {
                    _undoEvents.emit(
                        UndoAction(message = "Moved ${movedRecords.size} items") {
                            movedRecords.forEach { (current, original) ->
                                if (current.exists()) {
                                    current.renameTo(original)
                                }
                            }
                        }
                    )
                }

                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    fun executeDelete(
        sources: List<FileItem>,
        onComplete: (Boolean) -> Unit
    ) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            try {
                val trashedList = mutableListOf<TrashItem>()
                val total = sources.size

                sources.forEachIndexed { index, item ->
                    _currentOperation.value = OperationState(
                        title = "Moving to Trash...",
                        currentFileName = item.name,
                        progress = (index.toFloat() / total.toFloat())
                    )
                    trashManager.moveToTrash(item).onSuccess {
                        trashedList.add(it)
                    }
                }

                _currentOperation.value = null

                // Push Undo action for Trash!
                if (trashedList.isNotEmpty()) {
                    _undoEvents.emit(
                        UndoAction(message = "Deleted ${trashedList.size} items") {
                            trashedList.forEach { trashItem ->
                                trashManager.restore(trashItem)
                            }
                        }
                    )
                }

                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                _currentOperation.value = null
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    private fun copyFileWithProgress(src: File, dst: File) {
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output ->
                val buffer = ByteArray(64 * 1024)
                var bytes: Int
                while (input.read(buffer).also { bytes = it } > 0) {
                    output.write(buffer, 0, bytes)
                }
            }
        }
    }
}
