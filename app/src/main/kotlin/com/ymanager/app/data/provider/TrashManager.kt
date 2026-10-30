package com.ymanager.app.data.provider

import android.content.Context
import android.os.Environment
import com.ymanager.app.core.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class TrashItem(
    val id: String,
    val name: String,
    val originalPath: String,
    val trashPath: String,
    val size: Long,
    val deletionTime: Long,
    val isDirectory: Boolean
)

class TrashManager(private val context: Context) {

    private val trashDir: File
        get() {
            val root = Environment.getExternalStorageDirectory()
            val dir = if (root.canWrite()) {
                File(root, ".YManager_Trash")
            } else {
                File(context.filesDir, ".YManager_Trash")
            }
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

    private val manifestFile: File
        get() = File(trashDir, "manifest.json")

    suspend fun getTrashItems(): List<TrashItem> = withContext(Dispatchers.IO) {
        if (!manifestFile.exists()) return@withContext emptyList()
        try {
            val content = manifestFile.readText()
            val jsonArray = JSONArray(content)
            val list = mutableListOf<TrashItem>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val trashFile = File(obj.getString("trashPath"))
                if (trashFile.exists()) {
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
            }
            list.sortedByDescending { it.deletionTime }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun moveToTrash(item: FileItem): Result<TrashItem> = withContext(Dispatchers.IO) {
        try {
            val sourceFile = File(item.path)
            if (!sourceFile.exists()) {
                return@withContext Result.failure(Exception("File does not exist: ${item.path}"))
            }

            val id = UUID.randomUUID().toString()
            val destFile = File(trashDir, "${id}_${item.name}")

            val moved = sourceFile.renameTo(destFile)
            if (!moved) {
                // Fallback to copy and delete if cross-filesystem move
                if (sourceFile.isDirectory) {
                    sourceFile.copyRecursively(destFile, overwrite = true)
                    sourceFile.deleteRecursively()
                } else {
                    sourceFile.copyTo(destFile, overwrite = true)
                    sourceFile.delete()
                }
            }

            val trashItem = TrashItem(
                id = id,
                name = item.name,
                originalPath = item.path,
                trashPath = destFile.absolutePath,
                size = item.size,
                deletionTime = System.currentTimeMillis(),
                isDirectory = item.isDirectory
            )

            val currentItems = getTrashItems().toMutableList()
            currentItems.add(trashItem)
            saveManifest(currentItems)

            Result.success(trashItem)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restore(item: TrashItem): Result<FileItem> = withContext(Dispatchers.IO) {
        try {
            val trashFile = File(item.trashPath)
            if (!trashFile.exists()) {
                return@withContext Result.failure(Exception("Trash file not found on disk"))
            }

            var destFile = File(item.originalPath)
            val parent = destFile.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()

            // Avoid collision on restore
            if (destFile.exists()) {
                val nameWithoutExt = destFile.nameWithoutExtension
                val ext = if (destFile.extension.isNotEmpty()) ".${destFile.extension}" else ""
                destFile = File(parent, "${nameWithoutExt}_restored$ext")
            }

            val restored = trashFile.renameTo(destFile)
            if (!restored) {
                if (trashFile.isDirectory) {
                    trashFile.copyRecursively(destFile, overwrite = true)
                    trashFile.deleteRecursively()
                } else {
                    trashFile.copyTo(destFile, overwrite = true)
                    trashFile.delete()
                }
            }

            val currentItems = getTrashItems().filterNot { it.id == item.id }
            saveManifest(currentItems)

            Result.success(
                FileItem(
                    id = destFile.absolutePath,
                    name = destFile.name,
                    path = destFile.absolutePath,
                    size = destFile.length(),
                    lastModified = destFile.lastModified(),
                    isDirectory = destFile.isDirectory
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePermanently(item: TrashItem): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val file = File(item.trashPath)
            if (file.isDirectory) file.deleteRecursively() else file.delete()
            val currentItems = getTrashItems().filterNot { it.id == item.id }
            saveManifest(currentItems)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun emptyTrash(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            trashDir.listFiles()?.forEach {
                if (it.isDirectory) it.deleteRecursively() else it.delete()
            }
            saveManifest(emptyList())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun saveManifest(items: List<TrashItem>) {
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
        manifestFile.writeText(array.toString(2))
    }
}
