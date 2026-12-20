package com.yfilemanager.app.data.provider

import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo

/**
 * Unified interface for file management across Local Storage,
 * SAF (Storage Access Framework), and future Cloud/Network providers.
 */
interface FileProvider {
    val providerId: String
    val displayName: String

    suspend fun listFiles(pathOrUri: String, includeHidden: Boolean = true): Result<List<FileItem>>
    suspend fun copy(source: FileItem, targetDirectory: String, onProgress: (Float) -> Unit): Result<FileItem>
    suspend fun move(source: FileItem, targetDirectory: String, onProgress: (Float) -> Unit): Result<FileItem>
    suspend fun delete(item: FileItem): Result<Unit>
    suspend fun rename(item: FileItem, newName: String): Result<FileItem>
    suspend fun createFolder(parentPath: String, name: String): Result<FileItem>
    suspend fun getStorageInfo(): StorageInfo
    suspend fun queryCategory(category: FileCategory): List<FileItem>
    suspend fun queryRecentFiles(limit: Int? = null, includeHidden: Boolean = false): List<FileItem>
}
