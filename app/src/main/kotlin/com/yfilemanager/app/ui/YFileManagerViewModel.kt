package com.yfilemanager.app.ui

import android.app.Application
import android.os.Environment
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yfilemanager.app.core.designsystem.DockTab
import com.yfilemanager.app.core.designsystem.GlassThemeMode
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.SortDirection
import com.yfilemanager.app.core.model.SortField
import com.yfilemanager.app.core.model.SortOption
import com.yfilemanager.app.core.model.StorageInfo
import com.yfilemanager.app.data.archive.ArchiveEngine
import com.yfilemanager.app.data.archive.ArchiveEntry
import com.yfilemanager.app.data.cleaner.CleanScanResult
import com.yfilemanager.app.data.cleaner.CleanupScanState
import com.yfilemanager.app.data.cleaner.CompressionMode
import com.yfilemanager.app.data.cleaner.CompressibleImageCandidate
import com.yfilemanager.app.data.cleaner.DryRunResult
import com.yfilemanager.app.data.cleaner.ImageCompressionEngine
import com.yfilemanager.app.data.cleaner.ScanStatus
import com.yfilemanager.app.data.cleaner.StorageCleanerEngine
import com.yfilemanager.app.data.network.WebShareServer
import com.yfilemanager.app.data.share.ShareArchive
import com.yfilemanager.app.data.prefs.UserPreferences
import com.yfilemanager.app.data.provider.ConflictResolution
import com.yfilemanager.app.data.provider.FileChecksums
import com.yfilemanager.app.data.provider.LocalFileProvider
import com.yfilemanager.app.data.provider.OperationQueue
import com.yfilemanager.app.data.provider.OperationState
import com.yfilemanager.app.data.provider.TrashItem
import com.yfilemanager.app.data.provider.TrashManager
import com.yfilemanager.app.data.provider.UndoAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class ClipboardMode {
    COPY,
    MOVE
}

@Immutable
data class ClipboardState(
    val items: List<FileItem>,
    val mode: ClipboardMode,
    val sourcePath: String
)

@Immutable
sealed interface BrowseMode {
    data class Folder(val path: String) : BrowseMode
    data class Category(val category: FileCategory) : BrowseMode
}

class YFileManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = UserPreferences(application)
    private val localProvider = LocalFileProvider(application)
    private val trashManager = TrashManager(application)
    private val archiveEngine = ArchiveEngine()
    private val operationQueue = OperationQueue(viewModelScope, trashManager, archiveEngine, prefs::moveFileOpeners)
    private val cleanerEngine = StorageCleanerEngine(application)
    private val imageCompressionEngine = ImageCompressionEngine(application)
    private val webShareServer = WebShareServer(application)

    val rootPath: String = Environment.getExternalStorageDirectory().absolutePath

    private val _themeMode = MutableStateFlow(prefs.getThemeMode())
    val themeMode: StateFlow<GlassThemeMode> = _themeMode.asStateFlow()

    private val _browseMode = MutableStateFlow<BrowseMode>(BrowseMode.Folder(rootPath))
    val browseMode: StateFlow<BrowseMode> = _browseMode.asStateFlow()

    private val _currentPath = MutableStateFlow(rootPath)
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    val files: StateFlow<List<FileItem>> = _files.asStateFlow()

    private val _isLoadingFiles = MutableStateFlow(false)
    val isLoadingFiles: StateFlow<Boolean> = _isLoadingFiles.asStateFlow()

    // Secondary Dual-Pane State
    private val _isDualPaneEnabled = MutableStateFlow(false)
    val isDualPaneEnabled: StateFlow<Boolean> = _isDualPaneEnabled.asStateFlow()

    private val _secondaryPath = MutableStateFlow(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
            .takeIf { File(it).exists() } ?: rootPath
    )
    val secondaryPath: StateFlow<String> = _secondaryPath.asStateFlow()

    private val _secondaryFiles = MutableStateFlow<List<FileItem>>(emptyList())
    val secondaryFiles: StateFlow<List<FileItem>> = _secondaryFiles.asStateFlow()

    private val _isLoadingSecondary = MutableStateFlow(false)
    val isLoadingSecondary: StateFlow<Boolean> = _isLoadingSecondary.asStateFlow()

    // Clipboard State (real multi-folder Copy / Cut -> Paste)
    private val _clipboard = MutableStateFlow<ClipboardState?>(null)
    val clipboard: StateFlow<ClipboardState?> = _clipboard.asStateFlow()

    private val _recentFiles = MutableStateFlow<List<FileItem>?>(null)
    val recentFiles: StateFlow<List<FileItem>?> = _recentFiles.asStateFlow()

    private val _recentPreview = MutableStateFlow<List<FileItem>?>(null)
    val recentPreview: StateFlow<List<FileItem>?> = _recentPreview.asStateFlow()

    private val _isRefreshingRecents = MutableStateFlow(false)
    val isRefreshingRecents: StateFlow<Boolean> = _isRefreshingRecents.asStateFlow()

    private val _storageInfo = MutableStateFlow(StorageInfo(0L, 0L))
    val storageInfo: StateFlow<StorageInfo> = _storageInfo.asStateFlow()

    private val _trashItems = MutableStateFlow<List<TrashItem>>(emptyList())
    val trashItems: StateFlow<List<TrashItem>> = _trashItems.asStateFlow()

    private val _isGridView = MutableStateFlow(prefs.isGridView())
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _sortOption = MutableStateFlow(prefs.getSortOption())
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _recentSortOption = MutableStateFlow(SortOption(SortField.DATE, SortDirection.DESCENDING))
    val recentSortOption: StateFlow<SortOption> = _recentSortOption.asStateFlow()

    private val _showHiddenFiles = MutableStateFlow(prefs.showHiddenFiles())
    val showHiddenFiles: StateFlow<Boolean> = _showHiddenFiles.asStateFlow()

    val currentOperation: StateFlow<OperationState?> = operationQueue.currentOperation
    val undoEvents: SharedFlow<UndoAction> = operationQueue.undoEvents

    // Deep Search Results (when user runs recursive search)
    private val _deepSearchResults = MutableStateFlow<List<FileItem>?>(null)
    val deepSearchResults: StateFlow<List<FileItem>?> = _deepSearchResults.asStateFlow()

    private val _isSearchingDeep = MutableStateFlow(false)
    val isSearchingDeep: StateFlow<Boolean> = _isSearchingDeep.asStateFlow()

    // Archive Inspector State
    private val _zipPreviewFile = MutableStateFlow<File?>(null)
    val zipPreviewFile: StateFlow<File?> = _zipPreviewFile.asStateFlow()

    private val _zipPreviewEntries = MutableStateFlow<List<ArchiveEntry>>(emptyList())
    val zipPreviewEntries: StateFlow<List<ArchiveEntry>> = _zipPreviewEntries.asStateFlow()

    private val _isLoadingZipPreview = MutableStateFlow(false)
    val isLoadingZipPreview: StateFlow<Boolean> = _isLoadingZipPreview.asStateFlow()

    // File Checksums State
    private val _activeChecksums = MutableStateFlow<Pair<String, FileChecksums?>?>(null)
    val activeChecksums: StateFlow<Pair<String, FileChecksums?>?> = _activeChecksums.asStateFlow()

    // Clean & Storage Analyzer State
    private val _cleanupScanState = MutableStateFlow(CleanupScanState())
    val cleanupScanState: StateFlow<CleanupScanState> = _cleanupScanState.asStateFlow()

    private val _cleanScanResult = MutableStateFlow<CleanScanResult?>(null)
    val cleanScanResult: StateFlow<CleanScanResult?> = _cleanScanResult.asStateFlow()

    private val _isScanningClean = MutableStateFlow(false)
    val isScanningClean: StateFlow<Boolean> = _isScanningClean.asStateFlow()

    // Image Compressor State
    private val _compressorCandidates = MutableStateFlow<List<CompressibleImageCandidate>>(emptyList())
    val compressorCandidates: StateFlow<List<CompressibleImageCandidate>> = _compressorCandidates.asStateFlow()

    private val _isScanningCompressor = MutableStateFlow(false)
    val isScanningCompressor: StateFlow<Boolean> = _isScanningCompressor.asStateFlow()

    private val _dryRunResults = MutableStateFlow<Map<String, DryRunResult>>(emptyMap())
    val dryRunResults: StateFlow<Map<String, DryRunResult>> = _dryRunResults.asStateFlow()

    private val _isMeasuringDryRun = MutableStateFlow(false)
    val isMeasuringDryRun: StateFlow<Boolean> = _isMeasuringDryRun.asStateFlow()

    private val _compressionMode = MutableStateFlow(CompressionMode.VISUALLY_LOSSLESS)
    val compressionMode: StateFlow<CompressionMode> = _compressionMode.asStateFlow()

    private val _compressionQuality = MutableStateFlow(ImageCompressionEngine.DEFAULT_VISUAL_QUALITY)
    val compressionQuality: StateFlow<Int> = _compressionQuality.asStateFlow()

    // Web Share Server State
    private val _isWebShareRunning = MutableStateFlow(false)
    val isWebShareRunning: StateFlow<Boolean> = _isWebShareRunning.asStateFlow()

    private val _webShareUrl = MutableStateFlow<String?>(null)
    val webShareUrl: StateFlow<String?> = _webShareUrl.asStateFlow()
    private val _webShareFileName = MutableStateFlow<String?>(null)
    val webShareFileName: StateFlow<String?> = _webShareFileName.asStateFlow()
    private val _isPreparingWebShare = MutableStateFlow(false)
    val isPreparingWebShare: StateFlow<Boolean> = _isPreparingWebShare.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>()
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _navigateToTab = MutableSharedFlow<DockTab>()
    val navigateToTab: SharedFlow<DockTab> = _navigateToTab.asSharedFlow()

    private var primaryLoadJob: Job? = null
    private var recentLoadJob: Job? = null
    private var secondaryLoadJob: Job? = null
    private var deepSearchJob: Job? = null
    private var checksumJob: Job? = null
    private var cleanScanJob: Job? = null
    private var compressorScanJob: Job? = null
    private var dryRunJob: Job? = null

    fun requestTab(tab: DockTab) {
        viewModelScope.launch {
            _navigateToTab.emit(tab)
        }
    }

    fun setThemeMode(mode: GlassThemeMode) {
        _themeMode.value = mode
        prefs.setThemeMode(mode)
    }

    fun refreshAll() {
        loadStorageInfo()
        loadRecentFiles()
        reloadActiveBrowseContext()
        loadTrash()
        if (_isDualPaneEnabled.value) {
            loadSecondaryFolder()
        }
    }

    fun reloadActiveBrowseContext() {
        when (val mode = _browseMode.value) {
            is BrowseMode.Folder -> loadCurrentFolder()
            is BrowseMode.Category -> if (mode.category != FileCategory.RECENT) loadCategory(mode.category)
        }
    }

    fun runCleanScan(force: Boolean = false) {
        if (!force && (_isScanningClean.value || _cleanupScanState.value.status == ScanStatus.COMPLETED)) return
        if (_isScanningClean.value) return
        val root = Environment.getExternalStorageDirectory()
        if (!root.exists() || !root.canRead()) return
        cleanScanJob?.cancel()
        cleanScanJob = viewModelScope.launch {
            _isScanningClean.value = true
            try {
                cleanerEngine.scanCategorized().collect { state ->
                    _cleanupScanState.value = state
                    state.legacyResult?.let { _cleanScanResult.value = it }
                    if (state.status == ScanStatus.COMPLETED || state.status == ScanStatus.ERROR) {
                        _isScanningClean.value = false
                    }
                }
            } catch (_: Exception) {
                _isScanningClean.value = false
            }
            _isScanningClean.value = false
        }
    }

    fun loadStorageInfo() {
        viewModelScope.launch {
            _storageInfo.value = localProvider.getStorageInfo()
        }
    }

    fun loadRecentFiles() {
        recentLoadJob?.cancel()
        recentLoadJob = viewModelScope.launch {
            val recentMode = BrowseMode.Category(FileCategory.RECENT)
            val loadFullList = _browseMode.value == recentMode
            val previewCount = 12
            _isRefreshingRecents.value = true
            try {
                val results = localProvider.queryRecentFiles(
                    limit = if (loadFullList) null else previewCount,
                    includeHidden = _showHiddenFiles.value
                )
                if (loadFullList && _browseMode.value == recentMode) _recentFiles.value = results
                _recentPreview.value = results.take(previewCount)
            } finally {
                if (isActive) _isRefreshingRecents.value = false
            }
        }
    }

    fun loadTrash() {
        viewModelScope.launch {
            _trashItems.value = trashManager.getTrashItems()
        }
    }

    fun navigateToFolder(path: String) {
        val mode = BrowseMode.Folder(path)
        if (_browseMode.value != mode) {
            clearDeepSearch()
            _files.value = emptyList()
        }
        _currentPath.value = path
        loadCurrentFolder()
    }

    fun navigateUp(): Boolean {
        if (_browseMode.value is BrowseMode.Category) {
            navigateToFolder(_currentPath.value)
            return true
        }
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
        primaryLoadJob?.cancel()
        val path = _currentPath.value
        _browseMode.value = BrowseMode.Folder(path)
        _recentFiles.value = null
        _isLoadingFiles.value = true
        primaryLoadJob = viewModelScope.launch {
            _files.value = localProvider.listFiles(path, includeHidden = _showHiddenFiles.value).getOrDefault(emptyList())
            _isLoadingFiles.value = false
        }
    }

    fun toggleDualPane() {
        setDualPaneEnabled(!_isDualPaneEnabled.value)
    }

    fun setDualPaneEnabled(enabled: Boolean) {
        if (enabled == _isDualPaneEnabled.value) return
        _isDualPaneEnabled.value = enabled
        if (enabled) loadSecondaryFolder()
    }

    fun navigateSecondaryFolder(path: String) {
        if (_secondaryPath.value != path) _secondaryFiles.value = emptyList()
        _secondaryPath.value = path
        loadSecondaryFolder()
    }

    fun navigateSecondaryUp(): Boolean {
        val current = _secondaryPath.value
        if (current == rootPath) return false
        val parent = File(current).parentFile?.absolutePath ?: return false
        if (parent.startsWith(rootPath)) {
            navigateSecondaryFolder(parent)
            return true
        }
        return false
    }

    fun loadSecondaryFolder() {
        secondaryLoadJob?.cancel()
        val path = _secondaryPath.value
        _isLoadingSecondary.value = true
        secondaryLoadJob = viewModelScope.launch {
            _secondaryFiles.value = localProvider.listFiles(path, includeHidden = _showHiddenFiles.value).getOrDefault(emptyList())
            _isLoadingSecondary.value = false
        }
    }

    fun toggleShowHiddenFiles() {
        val next = !_showHiddenFiles.value
        _showHiddenFiles.value = next
        prefs.setShowHiddenFiles(next)
        reloadActiveBrowseContext()
        _recentFiles.value = null
        _recentPreview.value = null
        loadRecentFiles()
        if (_isDualPaneEnabled.value) loadSecondaryFolder()
    }

    fun loadCategory(category: FileCategory) {
        primaryLoadJob?.cancel()
        val mode = BrowseMode.Category(category)
        if (_browseMode.value != mode) {
            clearDeepSearch()
            _files.value = emptyList()
        }
        _browseMode.value = mode
        if (category == FileCategory.RECENT) {
            _isLoadingFiles.value = false
            loadRecentFiles()
            return
        }
        _recentFiles.value = null
        _isLoadingFiles.value = true
        primaryLoadJob = viewModelScope.launch {
            try {
                _files.value = localProvider.queryCategory(category)
            } catch (_: Exception) {
                _files.value = emptyList()
            }
            _isLoadingFiles.value = false
        }
    }

    fun runDeepSearch(query: String) {
        deepSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _deepSearchResults.value = null
            _isSearchingDeep.value = false
            return
        }
        val basePath = if (_browseMode.value is BrowseMode.Folder) _currentPath.value else rootPath
        deepSearchJob = viewModelScope.launch {
            _isSearchingDeep.value = true
            try {
                _deepSearchResults.value = localProvider.searchFiles(
                    query = trimmed,
                    rootPath = basePath,
                    includeHidden = _showHiddenFiles.value
                )
            } catch (_: Exception) {}
            _isSearchingDeep.value = false
        }
    }

    fun clearDeepSearch() {
        deepSearchJob?.cancel()
        _deepSearchResults.value = null
        _isSearchingDeep.value = false
    }

    fun toggleGridView() {
        val next = !_isGridView.value
        _isGridView.value = next
        prefs.setGridView(next)
    }

    fun selectSortField(field: SortField) {
        val current = activeSortOption()
        val next = if (current.field == field) {
            current.copy(
                direction = if (current.direction == SortDirection.ASCENDING) {
                    SortDirection.DESCENDING
                } else {
                    SortDirection.ASCENDING
                }
            )
        } else {
            val defaultDir = when (field) {
                SortField.DATE, SortField.SIZE -> SortDirection.DESCENDING
                SortField.NAME, SortField.TYPE -> SortDirection.ASCENDING
            }
            current.copy(field = field, direction = defaultDir)
        }
        setActiveSortOption(next)
    }

    fun toggleFoldersFirst() {
        val current = _sortOption.value
        setSortOption(current.copy(foldersFirst = !current.foldersFirst))
    }

    private fun activeSortOption(): SortOption =
        if (_browseMode.value == BrowseMode.Category(FileCategory.RECENT)) _recentSortOption.value else _sortOption.value

    private fun setActiveSortOption(option: SortOption) {
        if (_browseMode.value == BrowseMode.Category(FileCategory.RECENT)) {
            _recentSortOption.value = option
        } else {
            setSortOption(option)
        }
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
        prefs.setSortOption(option)
    }

    fun stageClipboard(items: Set<FileItem>, mode: ClipboardMode) {
        if (items.isEmpty()) return
        _clipboard.value = ClipboardState(
            items = items.toList(),
            mode = mode,
            sourcePath = _currentPath.value
        )
        viewModelScope.launch {
            val verb = if (mode == ClipboardMode.COPY) "Copied" else "Cut"
            _toastMessage.emit("$verb ${items.size} item(s) — navigate to destination and tap Paste")
        }
    }

    fun clearClipboard() {
        _clipboard.value = null
    }

    fun pasteClipboard(
        targetDir: File = File(_currentPath.value),
        resolution: ConflictResolution = ConflictResolution.KEEP_BOTH
    ) {
        val clip = _clipboard.value ?: return
        when (clip.mode) {
            ClipboardMode.COPY -> {
                operationQueue.executeCopy(clip.items, targetDir, resolution) { summary ->
                    handleOperationCompletion(summary, "Copied ${summary.affectedCount} item(s)")
                    if (summary.success) _clipboard.value = null
                }
            }
            ClipboardMode.MOVE -> {
                operationQueue.executeMove(clip.items, targetDir, resolution) { summary ->
                    handleOperationCompletion(summary, "Moved ${summary.affectedCount} item(s)")
                    if (summary.success) _clipboard.value = null
                }
            }
        }
    }

    fun deleteItems(items: Set<FileItem>) {
        if (items.isEmpty()) return
        operationQueue.executeDelete(items.toList()) { summary ->
            handleOperationCompletion(summary, "Moved ${summary.affectedCount} item(s) to Recycle Bin")
            loadTrash()
            if (summary.success && _cleanupScanState.value.status != ScanStatus.IDLE) {
                runCleanScan(force = true)
            }
        }
    }

    fun copyItems(items: Set<FileItem>, targetDir: File, resolution: ConflictResolution = ConflictResolution.KEEP_BOTH) {
        operationQueue.executeCopy(items.toList(), targetDir, resolution) { summary ->
            handleOperationCompletion(summary, "Copied ${summary.affectedCount} item(s)")
        }
    }

    fun moveItems(items: Set<FileItem>, targetDir: File, resolution: ConflictResolution = ConflictResolution.KEEP_BOTH) {
        operationQueue.executeMove(items.toList(), targetDir, resolution) { summary ->
            handleOperationCompletion(summary, "Moved ${summary.affectedCount} item(s)")
        }
    }

    private fun handleOperationCompletion(summary: com.yfilemanager.app.data.provider.OperationSummary, successMsg: String) {
        if (summary.affectedPaths.isNotEmpty()) {
            localProvider.notifyMediaChanged(summary.affectedPaths)
        }
        reloadActiveBrowseContext()
        if (_isDualPaneEnabled.value) loadSecondaryFolder()
        loadStorageInfo()
        loadRecentFiles()
        viewModelScope.launch {
            if (summary.success) {
                if (summary.affectedCount > 0) _toastMessage.emit(successMsg)
            } else if (!summary.errorMessage.isNullOrBlank()) {
                _toastMessage.emit(summary.errorMessage)
            }
        }
    }

    fun renameItem(item: FileItem, newName: String) {
        viewModelScope.launch {
            localProvider.rename(item, newName).onSuccess { renamed ->
                prefs.moveFileOpeners(item.path, renamed.path, item.isDirectory)
                reloadActiveBrowseContext()
                if (_isDualPaneEnabled.value) loadSecondaryFolder()
                loadRecentFiles()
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
                    localProvider.rename(item, newName).onSuccess { renamed ->
                        prefs.moveFileOpeners(item.path, renamed.path, item.isDirectory)
                        count++
                    }
                }
            }
            reloadActiveBrowseContext()
            if (_isDualPaneEnabled.value) loadSecondaryFolder()
            loadRecentFiles()
            _toastMessage.emit("Renamed $count item(s)")
        }
    }

    fun createFolder(name: String, targetPath: String = _currentPath.value) {
        viewModelScope.launch {
            localProvider.createFolder(targetPath, name).onSuccess {
                reloadActiveBrowseContext()
                if (_isDualPaneEnabled.value) loadSecondaryFolder()
                _toastMessage.emit("Folder created")
            }.onFailure {
                _toastMessage.emit(it.message ?: "Failed to create folder")
            }
        }
    }

    fun createZipArchive(items: List<FileItem>, zipName: String) {
        val destZip = File(_currentPath.value, if (zipName.endsWith(".zip")) zipName else "$zipName.zip")
        operationQueue.executeCreateZip(items, destZip) { summary ->
            handleOperationCompletion(summary, "Archive created: ${destZip.name}")
        }
    }

    fun inspectZipArchive(zipFile: File) {
        _zipPreviewFile.value = zipFile
        _zipPreviewEntries.value = emptyList()
        viewModelScope.launch {
            _isLoadingZipPreview.value = true
            archiveEngine.listZipEntries(zipFile).onSuccess { entries ->
                _zipPreviewEntries.value = entries
            }.onFailure {
                _toastMessage.emit("Unable to read archive: ${it.message}")
                _zipPreviewFile.value = null
            }
            _isLoadingZipPreview.value = false
        }
    }

    fun dismissZipPreview() {
        _zipPreviewFile.value = null
        _zipPreviewEntries.value = emptyList()
    }

    fun extractZipArchive(zipFile: File, extractIntoSubfolder: Boolean = true) {
        _zipPreviewFile.value = null
        val baseDir = zipFile.parentFile ?: File(_currentPath.value)
        val destDir = if (extractIntoSubfolder) {
            File(baseDir, zipFile.nameWithoutExtension)
        } else {
            baseDir
        }
        operationQueue.executeExtractZip(zipFile, destDir) { summary ->
            handleOperationCompletion(summary, "Extracted to ${destDir.name}")
        }
    }

    fun computeChecksums(file: FileItem) {
        checksumJob?.cancel()
        _activeChecksums.value = file.path to null
        checksumJob = viewModelScope.launch {
            localProvider.computeChecksums(file.path).onSuccess { sums ->
                _activeChecksums.value = file.path to sums
            }.onFailure {
                _activeChecksums.value = null
                _toastMessage.emit("Unable to compute checksum")
            }
        }
    }

    fun clearChecksums() {
        checksumJob?.cancel()
        _activeChecksums.value = null
    }

    fun toggleWebShare() {
        if (_isPreparingWebShare.value) return
        _isPreparingWebShare.value = true
        viewModelScope.launch {
            try {
                if (_isWebShareRunning.value) {
                    webShareServer.stopServer()
                    _isWebShareRunning.value = false
                    _webShareUrl.value = null
                    _webShareFileName.value = null
                } else {
                    startWebShare(null)
                }
            } finally {
                _isPreparingWebShare.value = false
            }
        }
    }

    fun startSelectedWebShare(items: Set<FileItem>) {
        if (items.isEmpty() || _isPreparingWebShare.value) return
        _isPreparingWebShare.value = true
        viewModelScope.launch {
            try {
                val file = items.singleOrNull()?.takeUnless { it.isDirectory }?.let { File(it.path) }
                    ?: ShareArchive.create(getApplication<Application>().cacheDir, items)
                startWebShare(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastMessage.emit("Couldn't share the selection: ${e.message.orEmpty()}")
            } finally {
                _isPreparingWebShare.value = false
            }
        }
    }

    private suspend fun startWebShare(file: File?) {
        webShareServer.startServer(file).onSuccess { url ->
            _webShareFileName.value = file?.name
            _webShareUrl.value = url
            _isWebShareRunning.value = true
        }.onFailure {
            _toastMessage.emit("Couldn't start PC sharing: ${it.message.orEmpty()}")
        }
    }

    fun restoreTrash(item: TrashItem) {
        viewModelScope.launch {
            trashManager.restore(item).onSuccess { restored ->
                localProvider.notifyMediaChanged(listOf(restored.path))
                loadTrash()
                reloadActiveBrowseContext()
                if (_isDualPaneEnabled.value) loadSecondaryFolder()
                loadRecentFiles()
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

    fun loadCompressorCandidates() {
        compressorScanJob?.cancel()
        dryRunJob?.cancel()
        _isMeasuringDryRun.value = false
        _isScanningCompressor.value = true
        _dryRunResults.value = emptyMap()
        compressorScanJob = viewModelScope.launch {
            try {
                val images = localProvider.queryCategory(FileCategory.IMAGES)
                _compressorCandidates.value = imageCompressionEngine.scanCandidates(
                    images = images,
                    mode = _compressionMode.value,
                    quality = _compressionQuality.value
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _compressorCandidates.value = emptyList()
            } finally {
                if (isActive) _isScanningCompressor.value = false
            }
        }
    }

    fun setCompressionMode(mode: CompressionMode) {
        if (_compressionMode.value == mode) return
        _compressionMode.value = mode
        loadCompressorCandidates()
    }

    fun setCompressionQuality(quality: Int) {
        val safeQuality = quality.coerceIn(
            ImageCompressionEngine.MIN_VISUAL_QUALITY,
            ImageCompressionEngine.MAX_VISUAL_QUALITY
        )
        if (_compressionQuality.value == safeQuality) return
        _compressionQuality.value = safeQuality
        if (_compressionMode.value == CompressionMode.VISUALLY_LOSSLESS) {
            loadCompressorCandidates()
        }
    }

    fun measureDryRun(candidates: List<CompressibleImageCandidate>) {
        if (_isScanningCompressor.value || _isMeasuringDryRun.value) return
        val pending = candidates.filter {
            it.compressionMode == _compressionMode.value &&
                it.quality == _compressionQuality.value &&
                it.file.path !in _dryRunResults.value
        }
        if (pending.isEmpty()) return
        _isMeasuringDryRun.value = true
        dryRunJob = viewModelScope.launch {
            try {
                for (candidate in pending) {
                    val result = imageCompressionEngine.dryRunMeasure(candidate)
                    _dryRunResults.value = _dryRunResults.value + (candidate.file.path to result)
                }
            } finally {
                if (isActive) _isMeasuringDryRun.value = false
            }
        }
    }

    fun compressSelectedImages(items: List<FileItem>) {
        if (items.isEmpty() || _isScanningCompressor.value || _isMeasuringDryRun.value ||
            items.any { _dryRunResults.value[it.path]?.isWorthwhile != true }
        ) return
        operationQueue.executeCompressImages(
            items = items,
            compressionEngine = imageCompressionEngine,
            mode = _compressionMode.value,
            quality = _compressionQuality.value
        ) { summary ->
            val msg = if (summary.affectedCount > 0) {
                "Optimized ${summary.affectedCount} image(s) • Saved ${StorageInfo.formatBytes(summary.savedBytes)}"
            } else {
                summary.errorMessage ?: "No images optimized"
            }
            handleOperationCompletion(summary, msg)
            loadTrash()
            loadCompressorCandidates()
            if (_cleanupScanState.value.status != ScanStatus.IDLE) {
                runCleanScan(force = true)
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
