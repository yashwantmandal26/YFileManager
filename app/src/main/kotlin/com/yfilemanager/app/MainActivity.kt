package com.yfilemanager.app

import android.content.Intent
import android.content.ClipData
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.yfilemanager.app.core.designsystem.DockTab
import com.yfilemanager.app.core.designsystem.GlassDock
import com.yfilemanager.app.core.designsystem.GlassScaffold
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.core.designsystem.YFileManagerTheme
import com.yfilemanager.app.core.model.FileCategory
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.provider.FileOpener
import com.yfilemanager.app.data.provider.OpenWithRequest
import com.yfilemanager.app.data.provider.UndoAction
import com.yfilemanager.app.data.share.ShareSaveEngine
import com.yfilemanager.app.data.share.IncomingShare
import com.yfilemanager.app.data.share.ShareArchive
import com.yfilemanager.app.ui.BrowseMode
import com.yfilemanager.app.ui.YFileManagerViewModel
import com.yfilemanager.app.ui.browse.BrowseScreen
import com.yfilemanager.app.ui.clean.CleanScreen
import com.yfilemanager.app.ui.components.FileRemovalDialog
import com.yfilemanager.app.ui.components.OpenWithDialog
import com.yfilemanager.app.ui.home.HomeScreen
import com.yfilemanager.app.ui.network.WebShareDialog
import com.yfilemanager.app.ui.onboarding.PermissionOnboardingScreen
import com.yfilemanager.app.ui.operations.OperationProgressBanner
import com.yfilemanager.app.ui.operations.UndoSnackbar
import com.yfilemanager.app.ui.settings.SettingsScreen
import com.yfilemanager.app.ui.trash.TrashScreen
import com.yfilemanager.app.ui.update.AppUpdateController
import com.yfilemanager.app.ui.update.UpdateBanner
import com.yfilemanager.app.ui.update.UpdateDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileNotFoundException
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private data class TrashConfirmation(val items: Set<FileItem>, val onConfirmed: () -> Unit)

    private val viewModel: YFileManagerViewModel by viewModels()
    private val appUpdates = AppUpdateController(this)
    private val fileOpener by lazy { FileOpener(this) }
    private var openWithRequest by mutableStateOf<OpenWithRequest?>(null)
    private var openFileJob: Job? = null
    private var incomingShareJob: Job? = null
    private var outgoingShareJob: Job? = null
    private val pendingShares = ArrayDeque<IncomingShare>()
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
        if (savedInstanceState == null) handleIncomingShare(intent, initialLaunch = true)
        appUpdates.check(manual = false)

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

            YFileManagerTheme(
                themeMode = themeMode,
                reduceTransparency = true
            ) {
                val hasStoragePermission by hasStoragePermissionState
                val pagerState = rememberPagerState { DockTab.entries.size }
                val coroutineScope = rememberCoroutineScope()
                val navigateToTab: (DockTab) -> Unit = remember(pagerState, coroutineScope) {
                    { tab ->
                        coroutineScope.launch {
                            val index = tab.ordinal
                            if (pagerState.settledPage == index && !pagerState.isScrollInProgress) return@launch
                            if (abs(pagerState.currentPage - index) <= 1) {
                                pagerState.animateScrollToPage(index, animationSpec = tween(MotionTokens.Enter))
                            } else {
                                pagerState.scrollToPage(index)
                            }
                        }
                    }
                }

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
                        navigateToTab(tab)
                    }
                }

                if (!hasStoragePermission) {
                    PermissionOnboardingScreen(
                        onPermissionsGranted = {
                            val granted = checkStoragePermission()
                            hasStoragePermissionState.value = granted
                            if (granted) {
                                viewModel.refreshAll()
                                processIncomingShares()
                            }
                        }
                    )
                } else {
                    var browseInitialSearch by rememberSaveable { mutableStateOf(false) }
                    var trashConfirmation by remember { mutableStateOf<TrashConfirmation?>(null) }
                    val settledTab = DockTab.entries[pagerState.settledPage]
                    val focusManager = LocalFocusManager.current
                    val shareWithPc: (Set<FileItem>) -> Unit = {
                        viewModel.startSelectedWebShare(it)
                        showWebShareDialog = true
                    }
                    val openArchive: (FileItem) -> Unit = { file ->
                        if (pagerState.settledPage == DockTab.HOME.ordinal) {
                            viewModel.loadCategory(FileCategory.RECENT)
                            browseInitialSearch = false
                            navigateToTab(DockTab.BROWSE)
                        }
                        viewModel.inspectZipArchive(File(file.path))
                    }

                    LaunchedEffect(settledTab) {
                        if (settledTab != DockTab.BROWSE) focusManager.clearFocus()
                        if (settledTab == DockTab.CLEAN) viewModel.runCleanScan()
                    }

                    BackHandler(enabled = settledTab != DockTab.HOME) {
                        if (settledTab != DockTab.BROWSE || !viewModel.navigateUp()) {
                            navigateToTab(DockTab.HOME)
                        }
                    }

                    GlassScaffold(
                        topBar = {
                            val currentOperation by viewModel.currentOperation.collectAsStateWithLifecycle()
                            if (currentOperation == null) UpdateBanner(appUpdates)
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

                                val trashItems by viewModel.trashItems.collectAsStateWithLifecycle()
                                GlassDock(
                                    currentTab = DockTab.entries[pagerState.currentPage],
                                    tabPosition = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                                    trashBadgeCount = trashItems.size,
                                    onTabSelected = navigateToTab
                                )
                            }
                        }
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize().preferredFrameRate(FrameRateCategory.High),
                            beyondViewportPageCount = 1,
                            key = { DockTab.entries[it].name },
                            flingBehavior = PagerDefaults.flingBehavior(
                                state = pagerState,
                                snapAnimationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        ) { page ->
                            when (DockTab.entries[page]) {
                                DockTab.HOME -> {
                                    val storageInfo by viewModel.storageInfo.collectAsStateWithLifecycle()
                                    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
                                    HomeScreen(
                                        storageInfo = storageInfo,
                                        recentFiles = recentFiles,
                                        onCategoryClick = { category ->
                                            viewModel.loadCategory(category)
                                            browseInitialSearch = false
                                            navigateToTab(DockTab.BROWSE)
                                        },
                                        onFileClick = { openFile(it, openArchive = openArchive) },
                                        onOpenWith = { openFile(it, chooseApp = true, openArchive = openArchive) },
                                        onRenameFile = viewModel::renameItem,
                                        onShareFiles = ::shareFiles,
                                        onShareWithPc = shareWithPc,
                                        onTrashFiles = { items, onConfirmed ->
                                            trashConfirmation = TrashConfirmation(items, onConfirmed)
                                        },
                                        isActive = pagerState.settledPage == page,
                                        onSearchClick = {
                                            viewModel.navigateToFolder(viewModel.rootPath)
                                            browseInitialSearch = true
                                            navigateToTab(DockTab.BROWSE)
                                        },
                                        onStorageClick = {
                                            viewModel.navigateToFolder(viewModel.rootPath)
                                            navigateToTab(DockTab.BROWSE)
                                        },
                                        onSplitClick = {
                                            if (viewModel.browseMode.value is BrowseMode.Category) {
                                                viewModel.navigateToFolder(viewModel.currentPath.value)
                                            }
                                            viewModel.setDualPaneEnabled(true)
                                            navigateToTab(DockTab.BROWSE)
                                        },
                                        onCleanClick = {
                                            navigateToTab(DockTab.CLEAN)
                                        },
                                        onTrashClick = {
                                            navigateToTab(DockTab.TRASH)
                                        }
                                    )
                                }
                                DockTab.BROWSE -> {
                                    val currentPath by viewModel.currentPath.collectAsStateWithLifecycle()
                                    val browseMode by viewModel.browseMode.collectAsStateWithLifecycle()
                                    val isRecent = browseMode == BrowseMode.Category(FileCategory.RECENT)
                                    val files by viewModel.files.collectAsStateWithLifecycle()
                                    val isLoadingFiles by viewModel.isLoadingFiles.collectAsStateWithLifecycle()
                                    val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
                                    val isGridView by viewModel.isGridView.collectAsStateWithLifecycle()
                                    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
                                    val recentSortOption by viewModel.recentSortOption.collectAsStateWithLifecycle()
                                    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
                                    val deepSearchResults by viewModel.deepSearchResults.collectAsStateWithLifecycle()
                                    val isSearchingDeep by viewModel.isSearchingDeep.collectAsStateWithLifecycle()
                                    val isDualPaneEnabled by viewModel.isDualPaneEnabled.collectAsStateWithLifecycle()
                                    val secondaryPath by viewModel.secondaryPath.collectAsStateWithLifecycle()
                                    val secondaryFiles by viewModel.secondaryFiles.collectAsStateWithLifecycle()
                                    val isLoadingSecondary by viewModel.isLoadingSecondary.collectAsStateWithLifecycle()
                                    val zipPreviewFile by viewModel.zipPreviewFile.collectAsStateWithLifecycle()
                                    val zipPreviewEntries by viewModel.zipPreviewEntries.collectAsStateWithLifecycle()
                                    val isLoadingZipPreview by viewModel.isLoadingZipPreview.collectAsStateWithLifecycle()
                                    val activeChecksums by viewModel.activeChecksums.collectAsStateWithLifecycle()

                                    BrowseScreen(
                                        isActive = pagerState.settledPage == page,
                                        currentPath = currentPath,
                                        rootPath = viewModel.rootPath,
                                        browseMode = browseMode,
                                        files = if (isRecent) recentFiles.orEmpty() else files,
                                        isLoading = if (isRecent) recentFiles == null else isLoadingFiles,
                                        isGridView = isGridView,
                                        onToggleGridView = { viewModel.toggleGridView() },
                                        sortOption = if (isRecent) recentSortOption else sortOption,
                                        secondarySortOption = sortOption,
                                        onSelectSortField = { viewModel.selectSortField(it) },
                                        onToggleFoldersFirst = { viewModel.toggleFoldersFirst() },
                                        onNavigateToPath = { viewModel.navigateToFolder(it) },
                                        onFileClick = { file ->
                                            if (file.isDirectory) {
                                                viewModel.navigateToFolder(file.path)
                                            } else {
                                                openFile(file, openArchive = openArchive)
                                            }
                                        },
                                        onOpenWith = { openFile(it, chooseApp = true, openArchive = openArchive) },
                                        onStageClipboard = { items, mode ->
                                            viewModel.stageClipboard(items, mode)
                                        },
                                        clipboard = clipboard,
                                        onPasteClipboard = { dir, res ->
                                            viewModel.pasteClipboard(dir, res)
                                        },
                                        onClearClipboard = { viewModel.clearClipboard() },
                                        onDeleteSelected = { items, onConfirmed ->
                                            trashConfirmation = TrashConfirmation(items, onConfirmed)
                                        },
                                        onRenameItem = { item, newName -> viewModel.renameItem(item, newName) },
                                        onBatchRename = { mappings -> viewModel.applyBatchRename(mappings) },
                                        onCompressSelected = { items ->
                                            viewModel.createZipArchive(items, "archive_${System.currentTimeMillis()}.zip")
                                        },
                                        onOpenWebShare = { showWebShareDialog = true },
                                        onCreateFolder = { name -> viewModel.createFolder(name) },
                                        onShareItems = { items -> shareFiles(items) },
                                        onShareWithPc = shareWithPc,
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
                                    val cleanScanResult by viewModel.cleanScanResult.collectAsStateWithLifecycle()
                                    val cleanupScanState by viewModel.cleanupScanState.collectAsStateWithLifecycle()
                                    val isScanningClean by viewModel.isScanningClean.collectAsStateWithLifecycle()
                                    val compressorCandidates by viewModel.compressorCandidates.collectAsStateWithLifecycle()
                                    val isScanningCompressor by viewModel.isScanningCompressor.collectAsStateWithLifecycle()
                                    val dryRunResults by viewModel.dryRunResults.collectAsStateWithLifecycle()
                                    val isMeasuringDryRun by viewModel.isMeasuringDryRun.collectAsStateWithLifecycle()
                                    val compressionMode by viewModel.compressionMode.collectAsStateWithLifecycle()
                                    val compressionQuality by viewModel.compressionQuality.collectAsStateWithLifecycle()

                                    CleanScreen(
                                        scanResult = cleanScanResult,
                                        cleanupScanState = cleanupScanState,
                                        isScanning = isScanningClean,
                                        onRefreshScan = { viewModel.runCleanScan(force = true) },
                                        onCleanFiles = { files, onConfirmed ->
                                            trashConfirmation = TrashConfirmation(files.toSet(), onConfirmed)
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
                                    val trashItems by viewModel.trashItems.collectAsStateWithLifecycle()
                                    TrashScreen(
                                        trashItems = trashItems,
                                        onRestoreItem = { viewModel.restoreTrash(it) },
                                        onDeletePermanently = { viewModel.deleteTrashPermanently(it) },
                                        onEmptyTrash = { viewModel.emptyTrash() }
                                    )
                                }
                                DockTab.SETTINGS -> {
                                    val storageInfo by viewModel.storageInfo.collectAsStateWithLifecycle()
                                    val showHiddenFiles by viewModel.showHiddenFiles.collectAsStateWithLifecycle()
                                    val isGridView by viewModel.isGridView.collectAsStateWithLifecycle()
                                    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()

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
                                        onCheckForUpdates = { appUpdates.check(manual = true) },
                                        onOpenCleaner = {
                                            navigateToTab(DockTab.CLEAN)
                                        }
                                    )
                                }
                            }
                        }

                        openWithRequest?.let { request ->
                            OpenWithDialog(
                                request = request,
                                onChoose = { viewer ->
                                    openWithRequest = null
                                    if (!fileOpener.open(request, viewer, openArchive)) {
                                        Toast.makeText(this@MainActivity, "Couldn't open this file", Toast.LENGTH_SHORT).show()
                                        openFile(request.file, chooseApp = true, openArchive = openArchive)
                                    }
                                },
                                onDismiss = { openWithRequest = null }
                            )
                        }

                        trashConfirmation?.let { confirmation ->
                            val item = confirmation.items.singleOrNull()
                            FileRemovalDialog(
                                title = "Move to Recycle Bin?",
                                message = if (item != null) {
                                    "Move \"${item.name}\" to the Recycle Bin?"
                                } else {
                                    "Move ${confirmation.items.size} selected items to the Recycle Bin?"
                                },
                                action = "Move to Recycle Bin",
                                onConfirm = {
                                    trashConfirmation = null
                                    confirmation.onConfirmed()
                                    viewModel.deleteItems(confirmation.items)
                                },
                                onDismiss = { trashConfirmation = null }
                            )
                        }

                        if (showWebShareDialog) {
                            val isWebShareRunning by viewModel.isWebShareRunning.collectAsStateWithLifecycle()
                            val webShareUrl by viewModel.webShareUrl.collectAsStateWithLifecycle()
                            val webShareFileName by viewModel.webShareFileName.collectAsStateWithLifecycle()
                            val isPreparingWebShare by viewModel.isPreparingWebShare.collectAsStateWithLifecycle()
                            WebShareDialog(
                                isRunning = isWebShareRunning,
                                serverUrl = webShareUrl,
                                fileName = webShareFileName,
                                isPreparing = isPreparingWebShare,
                                onToggleServer = { viewModel.toggleWebShare() },
                                onDismiss = { showWebShareDialog = false }
                            )
                        }
                        UpdateDetails(appUpdates)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        requestHighRefreshRate()
        val wasGranted = hasStoragePermissionState.value
        val granted = checkStoragePermission()
        hasStoragePermissionState.value = granted
        if (granted) processIncomingShares()
        val now = System.currentTimeMillis()
        if (granted && (!wasGranted || now - lastResumeRefreshMs > 5000L)) {
            lastResumeRefreshMs = now
            viewModel.refreshAll()
        } else if (granted) {
            viewModel.loadRecentFiles()
        }
    }

    @Suppress("DEPRECATION")
    private fun requestHighRefreshRate() {
        val screen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            windowManager.defaultDisplay
        } ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && screen.hasArrSupport()) return

        val currentMode = screen.mode
        val preferredMode = screen.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight && it.refreshRate > 60.5f
            }
            .minByOrNull { abs(it.refreshRate - 120f) }
        val modeId = preferredMode?.modeId ?: 0
        val attributes = window.attributes
        if (attributes.preferredDisplayModeId != modeId) {
            attributes.preferredDisplayModeId = modeId
            window.attributes = attributes
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
    }

    private fun handleIncomingShare(intent: Intent?, initialLaunch: Boolean = false) {
        if (intent?.action !in setOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) return
        val caller = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && initialLaunch -> initialCaller.getPackage()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM -> currentCaller.getPackage()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && initialLaunch -> launchedFromPackage
            else -> null
        }
        val referringPackage = referrer?.takeIf { it.scheme == "android-app" }?.host
        val sender = ShareSaveEngine.firstSourcePackage(caller, callingPackage, referringPackage)
        val share = runCatching { ShareSaveEngine.readShare(requireNotNull(intent), sender) }.getOrNull() ?: return
        pendingShares.addLast(share)
        processIncomingShares()
    }

    private fun processIncomingShares() {
        if (!hasStoragePermissionState.value || pendingShares.isEmpty() || incomingShareJob?.isActive == true) return
        incomingShareJob = lifecycleScope.launch {
            while (pendingShares.isNotEmpty()) {
                Toast.makeText(this@MainActivity, "Saving shared files…", Toast.LENGTH_SHORT).show()
                val result = ShareSaveEngine.save(applicationContext, pendingShares.removeFirst())
                val saved = result.savedFiles
                if (saved.isNotEmpty()) {
                    val target = result.destination
                    val count = if (saved.size == 1) "1 file" else "${saved.size} files"
                    val status = if (result.failedCount == 0) "" else " • ${result.failedCount} couldn't be saved"
                    Toast.makeText(this@MainActivity, "Saved $count to Downloads • ${target.name}$status", Toast.LENGTH_LONG).show()
                    viewModel.refreshAll()
                    viewModel.navigateToFolder(target.absolutePath)
                    viewModel.requestTab(DockTab.BROWSE)
                } else {
                    Toast.makeText(this@MainActivity, "Couldn't save the shared files", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun checkStoragePermission(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun openFile(file: FileItem, chooseApp: Boolean = false, openArchive: (FileItem) -> Unit) {
        openFileJob?.cancel()
        openWithRequest = null
        openFileJob = lifecycleScope.launch {
            try {
                val request = fileOpener.prepare(file)
                val savedViewer = request.viewers.firstOrNull { it.id == request.savedViewerId }
                if (chooseApp || savedViewer == null || !fileOpener.open(request, savedViewer, openArchive)) {
                    openWithRequest = request
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: FileNotFoundException) {
                Toast.makeText(this@MainActivity, "File does not exist", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, "Couldn't open this file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun shareFiles(items: Set<FileItem>) {
        if (items.isEmpty() || outgoingShareJob?.isActive == true) return
        outgoingShareJob = lifecycleScope.launch {
            try {
                val archive = if (items.any { it.isDirectory }) {
                    Toast.makeText(this@MainActivity, "Preparing ZIP for sharing…", Toast.LENGTH_SHORT).show()
                    ShareArchive.create(cacheDir, items)
                } else null
                val files = archive?.let { listOf(it) } ?: items.map { File(it.path) }
                val uris = ArrayList<Uri>(files.size)
                files.forEach { file ->
                    uris.add(FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", file))
                }
                val types = if (archive != null) listOf("application/zip") else items.map {
                    it.mimeType ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.extension) ?: "*/*"
                }.distinct()
                val mime = types.singleOrNull()
                    ?: types.map { it.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" }
                    ?: "*/*"
                val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mime
                    if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first())
                    else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    clipData = ClipData.newUri(contentResolver, "Shared files", uris.first()).apply {
                        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                    }
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intent, "Share files"))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, "Couldn't share the selected items", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
