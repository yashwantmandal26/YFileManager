package com.yfilemanager.app.data.provider

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.Immutable
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext

@Immutable
data class TrashItem(
    val id: String,
    val name: String,
    val originalPath: String,
    val trashPath: String,
    val size: Long,
    val deletionTime: Long,
    val isDirectory: Boolean
) {
    val formattedSize: String get() = StorageInfo.formatBytes(size)
    val formattedDeletionDate: String get() = FileItem.formatTimestamp(deletionTime)
}

class TrashManager(private val context: Context) {

    private val mutex = Mutex()

    private val trashDir: File
        get() {
            val root = Environment.getExternalStorageDirectory()
            val dir = if (root.canWrite()) {
                File(root, ".YFileManager_Trash")
            } else {
                File(context.filesDir, ".YFileManager_Trash")
            }
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

    private val manifestFile: File
        get() = File(trashDir, "manifest.json")

    suspend fun getTrashItems(): List<TrashItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            readAndPruneManifestLocked()
        }
    }

    suspend fun moveToTrash(item: FileItem): Result<TrashItem> = withContext(Dispatchers.IO) {
        val batch = moveBatchToTrash(listOf(item))
        val first = batch.firstOrNull()
        if (first != null) Result.success(first)
        else Result.failure(Exception("Failed to move ${item.name} to Trash"))
    }

    /**
     * Thread-safe batched move to Trash: moves all files and writes manifest.json ONCE.
     */
    suspend fun moveBatchToTrash(
        items: List<FileItem>,
        onItemProgress: (index: Int, total: Int, name: String) -> Unit = { _, _, _ -> }
    ): List<TrashItem> = withContext(Dispatchers.IO) {
        val movedItems = mutableListOf<TrashItem>()
        val total = items.size

        items.forEachIndexed { index, item ->
            coroutineContext.ensureActive()
            onItemProgress(index, total, item.name)
            try {
                val sourceFile = File(item.path)
                if (!sourceFile.exists()) return@forEachIndexed

                val id = UUID.randomUUID().toString()
                val destFile = File(trashDir, "${id}_${item.name}")
                val actualSize = if (sourceFile.isDirectory) computeDirSize(sourceFile) else sourceFile.length()

                val moved = sourceFile.renameTo(destFile)
                if (!moved) {
                    if (sourceFile.isDirectory) {
                        sourceFile.copyRecursively(destFile, overwrite = true)
                        sourceFile.deleteRecursively()
                    } else {
                        sourceFile.copyTo(destFile, overwrite = true)
                        sourceFile.delete()
                    }
                }

                movedItems.add(
                    TrashItem(
                        id = id,
                        name = item.name,
                        originalPath = item.path,
                        trashPath = destFile.absolutePath,
                        size = actualSize,
                        deletionTime = System.currentTimeMillis(),
                        isDirectory = item.isDirectory
                    )
                )
            } catch (_: Exception) {}
        }

        if (movedItems.isNotEmpty()) {
            mutex.withLock {
                val existing = readManifestRawLocked().toMutableList()
                existing.addAll(movedItems)
                saveManifestLocked(existing)
            }
        }

        movedItems
    }

    suspend fun restore(item: TrashItem): Result<FileItem> = withContext(Dispatchers.IO) {
        try {
            val restored = restoreFileOnly(item).getOrElse { return@withContext Result.failure(it) }
            mutex.withLock {
                val currentItems = readManifestRawLocked().filterNot { it.id == item.id }
                saveManifestLocked(currentItems)
            }
            Result.success(restored)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreBatch(items: List<TrashItem>): List<FileItem> = withContext(Dispatchers.IO) {
        val restored = mutableListOf<FileItem>()
        val restoredIds = HashSet<String>()

        for (item in items) {
            coroutineContext.ensureActive()
            restoreFileOnly(item).onSuccess {
                restored.add(it)
                restoredIds.add(item.id)
            }
        }

        if (restoredIds.isNotEmpty()) {
            mutex.withLock {
                val remaining = readManifestRawLocked().filterNot { restoredIds.contains(it.id) }
                saveManifestLocked(remaining)
            }
        }
        restored
    }

    private fun restoreFileOnly(item: TrashItem): Result<FileItem> {
        val trashFile = File(item.trashPath)
        if (!trashFile.exists()) {
            return Result.failure(Exception("Trash file not found on disk"))
        }

        var destFile = File(item.originalPath)
        val parent = destFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()

        if (destFile.exists()) {
            val nameWithoutExt = destFile.nameWithoutExtension
            val ext = if (destFile.extension.isNotEmpty()) ".${destFile.extension}" else ""
            var counter = 1
            destFile = File(parent, "${nameWithoutExt}_restored$ext")
            while (destFile.exists()) {
                destFile = File(parent, "${nameWithoutExt}_restored_$counter$ext")
                counter++
            }
        }

        val moved = trashFile.renameTo(destFile)
        if (!moved) {
            if (trashFile.isDirectory) {
                trashFile.copyRecursively(destFile, overwrite = true)
                trashFile.deleteRecursively()
            } else {
                trashFile.copyTo(destFile, overwrite = true)
                trashFile.delete()
            }
        }

        return Result.success(
            FileItem(
                id = destFile.absolutePath,
                name = destFile.name,
                path = destFile.absolutePath,
                size = if (destFile.isDirectory) 0L else destFile.length(),
                lastModified = destFile.lastModified(),
                isDirectory = destFile.isDirectory
            )
        )
    }

    suspend fun deletePermanently(item: TrashItem): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val file = File(item.trashPath)
            if (file.exists()) {
                if (file.isDirectory) file.deleteRecursively() else file.delete()
            }
            mutex.withLock {
                val currentItems = readManifestRawLocked().filterNot { it.id == item.id }
                saveManifestLocked(currentItems)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun emptyTrash(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            mutex.withLock {
                trashDir.listFiles()?.forEach {
                    if (it.isDirectory) it.deleteRecursively() else it.delete()
                }
                saveManifestLocked(emptyList())
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readAndPruneManifestLocked(): List<TrashItem> {
        val raw = readManifestRawLocked()
        if (raw.isEmpty()) return emptyList()

        val cutoff = System.currentTimeMillis() - RETENTION_MILLIS
        val active = mutableListOf<TrashItem>()
        var changed = false

        for (item in raw) {
            val file = File(item.trashPath)
            if (!file.exists()) {
                changed = true
                continue
            }
            if (item.deletionTime < cutoff) {
                if (file.isDirectory) file.deleteRecursively() else file.delete()
                changed = true
                continue
            }
            active.add(item)
        }

        if (changed) {
            saveManifestLocked(active)
        }
        return active.sortedByDescending { it.deletionTime }
    }

    private fun readManifestRawLocked(): List<TrashItem> {
        if (!manifestFile.exists()) return emptyList()
        return try {
            val content = manifestFile.readText()
            val jsonArray = JSONArray(content)
            val list = ArrayList<TrashItem>(jsonArray.length())
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    TrashItem(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        originalPath = obj.getString("originalPath"),
                        trashPath = obj.getString("trashPath"),
                        size = obj.getLong("size"),
                        deletionTime = obj.getLong("deletionTime"),
                        isDirectory = obj.optBoolean("isDirectory", false)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveManifestLocked(items: List<TrashItem>) {
        val array = JSONArray()
        items.forEach {
            val obj = JSONObject().apply {
                put("id", it.id)
                put("name", it.name)
                put("originalPath", it.originalPath)
                put("trashPath", it.trashPath)
                put("size", it.size)
                put("deletionTime", it.deletionTime)
                put("isDirectory", it.isDirectory)
            }
            array.put(obj)
        }
        val tmpFile = File(trashDir, "manifest.json.tmp")
        tmpFile.writeText(array.toString(2))
        if (!tmpFile.renameTo(manifestFile)) {
            manifestFile.writeText(array.toString(2))
            tmpFile.delete()
        }
    }

    private fun computeDirSize(dir: File): Long {
        var total = 0L
        dir.walkTopDown().onFail { _, _ -> }.forEach {
            if (it.isFile) total += it.length()
        }
        return total
    }

    companion object {
        private const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}
