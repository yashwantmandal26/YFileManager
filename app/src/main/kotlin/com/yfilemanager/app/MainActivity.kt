package com.yfilemanager.app

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.yfilemanager.app.core.designsystem.DockTab
import com.yfilemanager.app.core.designsystem.GlassDock
import com.yfilemanager.app.core.designsystem.GlassScaffold
import com.yfilemanager.app.core.designsystem.YFileManagerTheme
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.provider.UndoAction
import com.yfilemanager.app.data.share.ShareSaveEngine
import com.yfilemanager.app.ui.YFileManagerViewModel
import com.yfilemanager.app.ui.browse.BrowseScreen
import com.yfilemanager.app.ui.clean.CleanScreen
import com.yfilemanager.app.ui.home.HomeScreen
import com.yfilemanager.app.ui.network.WebShareDialog
import com.yfilemanager.app.ui.onboarding.PermissionOnboardingScreen
import com.yfilemanager.app.ui.operations.OperationProgressBanner
import com.yfilemanager.app.ui.operations.UndoSnackbar
import com.yfilemanager.app.ui.settings.SettingsScreen
import com.yfilemanager.app.ui.trash.TrashScreen
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: YFileManagerViewModel by viewModels()
    private val hasStoragePermissionState = mutableStateOf(false)
    private var lastResumeRefreshMs: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("YFileManager", "Uncaught exception on ${thread.name}", throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }

        hasStoragePermissionState.value = checkStoragePermission()
        handleIncomingShare(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()

            YFileManagerTheme(
                themeMode = themeMode,
                reduceTransparency = true
            ) {
                val hasStoragePermission by hasStoragePermissionState
                var currentTab by remember { mutableStateOf(DockTab.HOME) }
                val coroutineScope = rememberCoroutineScope()

                var activeUndoAction by remember { mutableStateOf<UndoAction?>(null) }
                var showWebShareDialog by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    viewModel.undoEvents.collect { undo ->
                        activeUndoAction = undo
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.toastMessage.collect { msg ->
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.navigateToTab.collect { tab ->
                        currentTab = tab
                    }
                }

                if (!hasStoragePermission) {
                    PermissionOnboardingScreen(
                        onPermissionsGranted = {
                            val granted = checkStoragePermission()
                            hasStoragePermissionState.value = granted
                            if (granted) {
                                viewModel.refreshAll()
                            }
                        }
                    )
                } else {
                    val currentOperation by viewModel.currentOperation.collectAsState()
                    val storageInfo by viewModel.storageInfo.collectAsState()
                    val recentFiles by viewModel.recentFiles.collectAsState()
                    val currentPath by viewModel.currentPath.collectAsState()
                    val browseMode by viewModel.browseMode.collectAsState()
                    val files by viewModel.files.collectAsState()
                    val isLoadingFiles by viewModel.isLoadingFiles.collectAsState()
                    val trashItems by viewModel.trashItems.collectAsState()
                    val isGridView by viewModel.isGridView.collectAsState()
                    val sortOption by viewModel.sortOption.collectAsState()

                    val clipboard by viewModel.clipboard.collectAsState()
                    val deepSearchResults by viewModel.deepSearchResults.collectAsState()
                    val isSearchingDeep by viewModel.isSearchingDeep.collectAsState()
                    val isDualPaneEnabled by viewModel.isDualPaneEnabled.collectAsState()
                    val secondaryPath by viewModel.secondaryPath.collectAsState()
                    val secondaryFiles by viewModel.secondaryFiles.collectAsState()
                    val isLoadingSecondary by viewModel.isLoadingSecondary.collectAsState()

                    val zipPreviewFile by viewModel.zipPreviewFile.collectAsState()
                    val zipPreviewEntries by viewModel.zipPreviewEntries.collectAsState()
                    val isLoadingZipPreview by viewModel.isLoadingZipPreview.collectAsState()
                    val activeChecksums by viewModel.activeChecksums.collectAsState()

                    val cleanScanResult by viewModel.cleanScanResult.collectAsState()
                    val cleanupScanState by viewModel.cleanupScanState.collectAsState()
                    val isScanningClean by viewModel.isScanningClean.collectAsState()
                    val compressorCandidates by viewModel.compressorCandidates.collectAsState()
                    val isScanningCompressor by viewModel.isScanningCompressor.collectAsState()
                    val dryRunResults by viewModel.dryRunResults.collectAsState()
                    val isMeasuringDryRun by viewModel.isMeasuringDryRun.collectAsState()
                    val compressionMode by viewModel.compressionMode.collectAsState()
                    val compressionQuality by viewModel.compressionQuality.collectAsState()
                    val showHiddenFiles by viewModel.showHiddenFiles.collectAsState()

                    val isWebShareRunning by viewModel.isWebShareRunning.collectAsState()
                    val webShareUrl by viewModel.webShareUrl.collectAsState()

                    var browseInitialSearch by remember { mutableStateOf(false) }

                    BackHandler(enabled = currentTab != DockTab.HOME) {
                        if (currentTab == DockTab.BROWSE) {
                            val handled = viewModel.navigateUp()
                            if (!handled) {
                                currentTab = DockTab.HOME
                            }
                        } else {
                            currentTab = DockTab.HOME
                        }
                    }

                    GlassScaffold(
                        topBar = {
                            OperationProgressBanner(
                                state = currentOperation,
                                onCancel = { viewModel.cancelActiveOperation() }
                            )
                        },
                        bottomBar = {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                UndoSnackbar(
                                    message = activeUndoAction?.message,
                                    onUndo = {
                                        val action = activeUndoAction
                                        activeUndoAction = null
                                        action?.let {
                                            coroutineScope.launch {
                                                it.action()
                                                viewModel.refreshAll()
                                            }
                                        }
                                    },
                                    onDismiss = { activeUndoAction = null },
                                    modifier = Modifier
                                        .navigationBarsPadding()
                                        .padding(bottom = 84.dp)
                                )

                                GlassDock(
                                    currentTab = currentTab,
                                    trashBadgeCount = trashItems.size,
                                    onTabSelected = { tab ->
                                        currentTab = tab
                                        when (tab) {
                                            DockTab.BROWSE -> if (files.isEmpty()) viewModel.reloadActiveBrowseContext()
                                            DockTab.TRASH -> if (trashItems.isEmpty()) viewModel.loadTrash()
                                            DockTab.CLEAN -> viewModel.runCleanScan(force = false)
                                            else -> {}
                                        }
                                    }
                                )
                            }
                        }
                    ) {
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                val isForward = targetState.ordinal > initialState.ordinal
                                (slideInHorizontally(
                                    animationSpec = tween(170),
                                    initialOffsetX = { fullWidth -> if (isForward) fullWidth / 14 else -fullWidth / 14 }
                                ) + fadeIn(animationSpec = tween(160))).togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(140),
                                        targetOffsetX = { fullWidth -> if (isForward) -fullWidth / 14 else fullWidth / 14 }
                                    ) + fadeOut(animationSpec = tween(120))
                                )
                            },
                            label = "TabAnimatedContent"
                        ) { tab ->
                            when (tab) {
                                DockTab.HOME -> {
                                    HomeScreen(
                                        storageInfo = storageInfo,
                                        recentFiles = recentFiles,
                                        onCategoryClick = { category ->
                                            viewModel.loadCategory(category)
                                            browseInitialSearch = false
                                            currentTab = DockTab.BROWSE
                                        },
                                        onFileClick = { file ->
                                            openFile(file)
                                        },
                                        onSearchClick = {
                                            browseInitialSearch = true
                                            currentTab = DockTab.BROWSE
                                        },
                                        onCleanClick = {
                                            currentTab = DockTab.CLEAN
                                            viewModel.runCleanScan()
                                        }
                                    )
                                }
                                DockTab.BROWSE -> {
                                    BrowseScreen(
                                        currentPath = currentPath,
                                        rootPath = viewModel.rootPath,
                                        browseMode = browseMode,
                                        files = files,
                                        isLoading = isLoadingFiles,
                                        isGridView = isGridView,
                                        onToggleGridView = { viewModel.toggleGridView() },
                                        sortOption = sortOption,
                                        onSelectSortField = { viewModel.selectSortField(it) },
                                        onToggleFoldersFirst = { viewModel.toggleFoldersFirst() },
                                        onNavigateToPath = { viewModel.navigateToFolder(it) },
                                        onFileClick = { file ->
                                            if (file.isDirectory) {
                                                viewModel.navigateToFolder(file.path)
                                            } else if (file.extension == "zip") {
                                                viewModel.inspectZipArchive(File(file.path))
                                            } else {
                                                openFile(file)
                                            }
                                        },
                                        onStageClipboard = { items, mode ->
                                            viewModel.stageClipboard(items, mode)
                                        },
                                        clipboard = clipboard,
                                        onPasteClipboard = { dir, res ->
                                            viewModel.pasteClipboard(dir, res)
                                        },
                                        onClearClipboard = { viewModel.clearClipboard() },
                                        onDeleteSelected = { items -> viewModel.deleteItems(items) },
                                        onRenameItem = { item, newName -> viewModel.renameItem(item, newName) },
                                        onBatchRename = { mappings -> viewModel.applyBatchRename(mappings) },
                                        onCompressSelected = { items ->
                                            viewModel.createZipArchive(items, "archive_${System.currentTimeMillis()}.zip")
                                        },
                                        onOpenWebShare = { showWebShareDialog = true },
                                        onCreateFolder = { name -> viewModel.createFolder(name) },
                                        onShareItems = { items -> shareFiles(items) },
                                        deepSearchResults = deepSearchResults,
                                        isSearchingDeep = isSearchingDeep,
                                        onRunDeepSearch = { viewModel.runDeepSearch(it) },
                                        onClearDeepSearch = { viewModel.clearDeepSearch() },
                                        isDualPaneEnabled = isDualPaneEnabled,
                                        onToggleDualPane = { viewModel.toggleDualPane() },
                                        secondaryPath = secondaryPath,
                                        secondaryFiles = secondaryFiles,
                                        isLoadingSecondary = isLoadingSecondary,
                                        onNavigateSecondaryPath = { viewModel.navigateSecondaryFolder(it) },
                                        onCopyToTargetFolder = { items, target -> viewModel.copyItems(items, target) },
                                        onMoveToTargetFolder = { items, target -> viewModel.moveItems(items, target) },
                                        zipPreviewFile = zipPreviewFile,
                                        zipPreviewEntries = zipPreviewEntries,
                                        isLoadingZipPreview = isLoadingZipPreview,
                                        onExtractZip = { zipFile, intoSubfolder ->
                                            viewModel.extractZipArchive(zipFile, intoSubfolder)
                                        },
                                        onDismissZipPreview = { viewModel.dismissZipPreview() },
                                        activeChecksums = activeChecksums,
                                        onComputeChecksums = { viewModel.computeChecksums(it) },
                                        onClearChecksums = { viewModel.clearChecksums() },
                                        initialSearchActive = browseInitialSearch,
                                        onConsumeInitialSearch = { browseInitialSearch = false }
                                    )
                                }
                                DockTab.CLEAN -> {
                                    CleanScreen(
                                        scanResult = cleanScanResult,
                                        cleanupScanState = cleanupScanState,
                                        isScanning = isScanningClean,
                                        onRefreshScan = { viewModel.runCleanScan(force = true) },
                                        onCleanFiles = { filesToClean ->
                                            viewModel.deleteItems(filesToClean.toSet())
                                        },
                                        compressorCandidates = compressorCandidates,
                                        isScanningCompressor = isScanningCompressor,
                                        dryRunResults = dryRunResults,
                                        isMeasuringDryRun = isMeasuringDryRun,
                                        compressionMode = compressionMode,
                                        compressionQuality = compressionQuality,
                                        onOpenCompressor = { viewModel.loadCompressorCandidates() },
                                        onMeasureDryRun = { viewModel.measureDryRun(it) },
                                        onCompressImages = { viewModel.compressSelectedImages(it) },
                                        onCompressionModeChange = { viewModel.setCompressionMode(it) },
                                        onCompressionQualityChange = { viewModel.setCompressionQuality(it) }
                                    )
                                }
                                DockTab.TRASH -> {
                                    TrashScreen(
                                        trashItems = trashItems,
                                        onRestoreItem = { viewModel.restoreTrash(it) },
                                        onDeletePermanently = { viewModel.deleteTrashPermanently(it) },
                                        onEmptyTrash = { viewModel.emptyTrash() }
                                    )
                                }
                                DockTab.SETTINGS -> {
                                    SettingsScreen(
                                        storageInfo = storageInfo,
                                        themeMode = themeMode,
                                        onThemeModeChange = { viewModel.setThemeMode(it) },
                                        showHiddenFiles = showHiddenFiles,
                                        onToggleShowHiddenFiles = { viewModel.toggleShowHiddenFiles() },
                                        isGridView = isGridView,
                                        onToggleGridView = { viewModel.toggleGridView() },
                                        foldersFirst = sortOption.foldersFirst,
                                        onToggleFoldersFirst = { viewModel.toggleFoldersFirst() },
                                        onOpenWebShare = { showWebShareDialog = true },
                                        onOpenCleaner = {
                                            currentTab = DockTab.CLEAN
                                            viewModel.runCleanScan()
                                        }
                                    )
                                }
                            }
                        }

                        if (showWebShareDialog) {
                            WebShareDialog(
                                isRunning = isWebShareRunning,
                                serverUrl = webShareUrl,
                                onToggleServer = { viewModel.toggleWebShare() },
                                onDismiss = { showWebShareDialog = false }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val wasGranted = hasStoragePermissionState.value
        val granted = checkStoragePermission()
        hasStoragePermissionState.value = granted
        val now = System.currentTimeMillis()
        if (granted && (!wasGranted || now - lastResumeRefreshMs > 5000L)) {
            lastResumeRefreshMs = now
            viewModel.refreshAll()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
    }

    private fun handleIncomingShare(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val uris = ShareSaveEngine.extractUrisFromIntent(intent)
        if (uris.isEmpty()) return

        lifecycleScope.launch {
            Toast.makeText(this@MainActivity, "Saving ${uris.size} file(s) to YFileManager...", Toast.LENGTH_SHORT).show()
            val result = ShareSaveEngine.saveSharedUris(applicationContext, uris)
            if (result.totalSaved > 0) {
                val folderNames = result.targetFolders.joinToString(", ")
                Toast.makeText(
                    this@MainActivity,
                    "Saved ${result.totalSaved} file(s) in YFileManager/$folderNames",
                    Toast.LENGTH_LONG
                ).show()

                viewModel.refreshAll()
                if (result.targetFolders.isNotEmpty()) {
                    val primaryFolder = result.targetFolders.first()
                    val targetDir = File(Environment.getExternalStorageDirectory(), "YFileManager/$primaryFolder")
                    if (targetDir.exists()) {
                        viewModel.navigateToFolder(targetDir.absolutePath)
                        viewModel.requestTab(DockTab.BROWSE)
                    }
                }
            } else {
                Toast.makeText(this@MainActivity, "Failed to save shared files", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun checkStoragePermission(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun openFile(fileItem: FileItem) {
        try {
            val file = File(fileItem.path)
            if (!file.exists()) {
                Toast.makeText(this, "File does not exist", Toast.LENGTH_SHORT).show()
                return
            }

            val uri = FileProvider.getUriForFile(
                this,
                "${applicationContext.packageName}.fileprovider",
                file
            )

            val isApk = fileItem.extension.lowercase() == "apk"
            if (isApk) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
                    Toast.makeText(this, "Enable unknown apps permission to install APKs", Toast.LENGTH_LONG).show()
                    val installSettings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(installSettings)
                    return
                }

                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(installIntent)
                return
            }

            val mime = fileItem.mimeType ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(Intent.createChooser(intent, "Open with"))
        } catch (_: Exception) {
            Toast.makeText(this, "No app available to open this file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareFiles(items: Set<FileItem>) {
        try {
            val uris = ArrayList<Uri>()
            items.forEach {
                val uri = FileProvider.getUriForFile(
                    this,
                    "${applicationContext.packageName}.fileprovider",
                    File(it.path)
                )
                uris.add(uri)
            }
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = items.first().mimeType ?: "*/*"
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            startActivity(Intent.createChooser(intent, "Share files"))
        } catch (_: Exception) {
            Toast.makeText(this, "Failed to share files", Toast.LENGTH_SHORT).show()
        }
    }
}
