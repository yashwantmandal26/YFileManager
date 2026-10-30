package com.ymanager.app.ui

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ymanager.app.core.designsystem.DockTab
import com.ymanager.app.core.model.FileCategory
import com.ymanager.app.core.model.FileItem
import com.ymanager.app.core.model.SortOption
import com.ymanager.app.core.model.StorageInfo
import com.ymanager.app.data.archive.ArchiveEngine
import com.ymanager.app.data.cleaner.CleanScanResult
import com.ymanager.app.data.cleaner.StorageCleanerEngine
import com.ymanager.app.data.network.WebShareServer
import com.ymanager.app.data.provider.ConflictResolution
import com.ymanager.app.data.provider.LocalFileProvider
import com.ymanager.app.data.provider.OperationQueue
import com.ymanager.app.data.provider.OperationState
import com.ymanager.app.data.provider.TrashItem
import com.ymanager.app.data.provider.TrashManager
import com.ymanager.app.data.provider.UndoAction
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class YManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val localProvider = LocalFileProvider(application)
    private val trashManager = TrashManager(application)
    private val operationQueue = OperationQueue(viewModelScope, trashManager)
    private val cleanerEngine = StorageCleanerEngine()
    private val archiveEngine = ArchiveEngine()
    private val webShareServer = WebShareServer(application)

    val rootPath: String = Environment.getExternalStorageDirectory().absolutePath

    private val _currentPath = MutableStateFlow(rootPath)
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    val files: StateFlow<List<FileItem>> = _files.asStateFlow()

    private val _recentFiles = MutableStateFlow<List<FileItem>>(emptyList())
    val recentFiles: StateFlow<List<FileItem>> = _recentFiles.asStateFlow()

    private val _storageInfo = MutableStateFlow(StorageInfo(0L, 0L))
    val storageInfo: StateFlow<StorageInfo> = _storageInfo.asStateFlow()

    private val _trashItems = MutableStateFlow<List<TrashItem>>(emptyList())
    val trashItems: StateFlow<List<TrashItem>> = _trashItems.asStateFlow()

    private val _isGridView = MutableStateFlow(false)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption())
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _showHiddenFiles = MutableStateFlow(false)
    val showHiddenFiles: StateFlow<Boolean> = _showHiddenFiles.asStateFlow()

    val currentOperation: StateFlow<OperationState?> = operationQueue.currentOperation
    val undoEvents: SharedFlow<UndoAction> = operationQueue.undoEvents

    // Clean & Storage Analyzer State
    private val _cleanScanResult = MutableStateFlow<CleanScanResult?>(null)
    val cleanScanResult: StateFlow<CleanScanResult?> = _cleanScanResult.asStateFlow()

    private val _isScanningClean = MutableStateFlow(false)
    val isScanningClean: StateFlow<Boolean> = _isScanningClean.asStateFlow()

    // Web Share Server State
    private val _isWebShareRunning = MutableStateFlow(false)
    val isWebShareRunning: StateFlow<Boolean> = _isWebShareRunning.asStateFlow()

    private val _webShareUrl = MutableStateFlow<String?>(null)
    val webShareUrl: StateFlow<String?> = _webShareUrl.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>()
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _navigateToTab = MutableSharedFlow<DockTab>()
    val navigateToTab: SharedFlow<DockTab> = _navigateToTab.asSharedFlow()

    fun requestTab(tab: DockTab) {
        viewModelScope.launch {
            _navigateToTab.emit(tab)
        }
    }

    init {
        refreshAll()
    }

    fun refreshAll() {
        loadStorageInfo()
        loadRecentFiles()
        loadCurrentFolder()
        loadTrash()
    }

    fun runCleanScan() {
        if (_isScanningClean.value) return
        val root = Environment.getExternalStorageDirectory()
        if (!root.exists() || !root.canRead()) return
        viewModelScope.launch {
            _isScanningClean.value = true
            try {
                _cleanScanResult.value = cleanerEngine.runFullScan()
            } catch (_: Exception) {}
            _isScanningClean.value = false
        }
    }

    fun loadStorageInfo() {
        viewModelScope.launch {
            _storageInfo.value = localProvider.getStorageInfo()
        }
    }

    fun loadRecentFiles() {
        viewModelScope.launch {
            _recentFiles.value = localProvider.queryRecentFiles()
        }
    }

    fun loadTrash() {
        viewModelScope.launch {
            _trashItems.value = trashManager.getTrashItems()
        }
    }

    fun navigateToFolder(path: String) {
        _currentPath.value = path
        loadCurrentFolder()
    }

    fun navigateUp(): Boolean {
        val current = _currentPath.value
        if (current == rootPath) return false
        val parent = File(current).parentFile?.absolutePath ?: return false
        if (parent.startsWith(rootPath)) {
            navigateToFolder(parent)
            return true
        }
        return false
    }

    fun loadCurrentFolder() {
        viewModelScope.launch {
            localProvider.listFiles(_currentPath.value).onSuccess { list ->
                _files.value = if (_showHiddenFiles.value) {
                    list
                } else {
                    list.filter { !it.name.startsWith(".") }
                }
            }.onFailure {
                _files.value = emptyList()
            }
        }
    }

    fun toggleShowHiddenFiles() {
        _showHiddenFiles.value = !_showHiddenFiles.value
        loadCurrentFolder()
    }

    fun loadCategory(category: FileCategory) {
        viewModelScope.launch {
            try {
                _files.value = localProvider.queryCategory(category)
            } catch (_: Exception) {
                _files.value = emptyList()
            }
        }
    }

    fun toggleGridView() {
        _isGridView.value = !_isGridView.value
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun deleteItems(items: Set<FileItem>) {
        operationQueue.executeDelete(items.toList()) { success ->
            if (success) {
                loadCurrentFolder()
                loadTrash()
                loadStorageInfo()
            }
        }
    }

    fun copyItems(items: Set<FileItem>, targetDir: File) {
        operationQueue.executeCopy(items.toList(), targetDir) { success ->
            if (success) {
                loadCurrentFolder()
                loadStorageInfo()
            }
        }
    }

    fun moveItems(items: Set<FileItem>, targetDir: File) {
        operationQueue.executeMove(items.toList(), targetDir) { success ->
            if (success) {
                loadCurrentFolder()
                loadStorageInfo()
            }
        }
    }

    fun renameItem(item: FileItem, newName: String) {
        viewModelScope.launch {
            localProvider.rename(item, newName).onSuccess {
                loadCurrentFolder()
                _toastMessage.emit("Renamed successfully")
            }.onFailure {
                _toastMessage.emit(it.message ?: "Failed to rename")
            }
        }
    }

    fun applyBatchRename(mappings: Map<FileItem, String>) {
        viewModelScope.launch {
            var count = 0
            mappings.forEach { (item, newName) ->
                if (item.name != newName) {
                    localProvider.rename(item, newName).onSuccess { count++ }
                }
            }
            loadCurrentFolder()
            _toastMessage.emit("Renamed $count items")
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            localProvider.createFolder(_currentPath.value, name).onSuccess {
                loadCurrentFolder()
                _toastMessage.emit("Folder created")
            }.onFailure {
                _toastMessage.emit(it.message ?: "Failed to create folder")
            }
        }
    }

    fun createZipArchive(items: List<FileItem>, zipName: String) {
        viewModelScope.launch {
            val destZip = File(_currentPath.value, if (zipName.endsWith(".zip")) zipName else "$zipName.zip")
            archiveEngine.createZip(items, destZip) { progress ->
                // Progress handled
            }.onSuccess {
                loadCurrentFolder()
                _toastMessage.emit("Archive created: ${destZip.name}")
            }.onFailure {
                _toastMessage.emit("Failed to create zip: ${it.message}")
            }
        }
    }

    fun extractZipArchive(zipFile: File) {
        viewModelScope.launch {
            val nameWithoutExt = zipFile.nameWithoutExtension
            val destDir = File(zipFile.parentFile, nameWithoutExt)
            archiveEngine.extractZip(zipFile, destDir) { progress ->
                // Progress
            }.onSuccess {
                loadCurrentFolder()
                _toastMessage.emit("Extracted to ${destDir.name}")
            }.onFailure {
                _toastMessage.emit("Extraction failed: ${it.message}")
            }
        }
    }

    fun toggleWebShare() {
        viewModelScope.launch {
            if (_isWebShareRunning.value) {
                webShareServer.stopServer()
                _isWebShareRunning.value = false
                _webShareUrl.value = null
            } else {
                webShareServer.startServer().onSuccess { url ->
                    _isWebShareRunning.value = true
                    _webShareUrl.value = url
                }.onFailure {
                    _toastMessage.emit("Failed to start server: ${it.message}")
                }
            }
        }
    }

    fun restoreTrash(item: TrashItem) {
        viewModelScope.launch {
            trashManager.restore(item).onSuccess {
                loadTrash()
                loadCurrentFolder()
                loadStorageInfo()
                _toastMessage.emit("Restored ${item.name}")
            }
        }
    }

    fun deleteTrashPermanently(item: TrashItem) {
        viewModelScope.launch {
            trashManager.deletePermanently(item).onSuccess {
                loadTrash()
                loadStorageInfo()
            }
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            trashManager.emptyTrash().onSuccess {
                loadTrash()
                loadStorageInfo()
                _toastMessage.emit("Recycle Bin emptied")
            }
        }
    }

    fun cancelActiveOperation() {
        operationQueue.cancelCurrentOperation()
    }

    override fun onCleared() {
        super.onCleared()
        webShareServer.stopServer()
    }
}
