package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import android.content.IntentSender
import com.example.data.db.CleanHistoryEntity
import com.example.data.db.CustomFilterEntity
import com.example.data.db.ExclusionEntity
import com.example.data.db.PhotoSwipeDecisionEntity
import com.example.data.db.PhotoSwipeSessionEntity
import com.example.data.prefs.AcsSpeedProfile
import com.example.data.prefs.AppLanguage
import com.example.data.prefs.DuplicateKeepStrategy
import com.example.data.prefs.OsAutomationProfile
import com.example.data.prefs.ScanDepth
import com.example.data.prefs.SettingsBackupHelper
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UserPreferences
import com.example.domain.engine.CompressPreviewResult
import com.example.domain.engine.MediaCompressCandidate
import com.example.domain.engine.PhotoSortMode
import com.example.domain.engine.PhotoSwipeEngine
import com.example.domain.model.AppStorageInfo
import com.example.domain.model.BuiltInFilterSpec
import com.example.domain.model.CorpseItem
import com.example.domain.model.DuplicateCluster
import com.example.domain.model.ExtractedApkInfo
import com.example.domain.model.MediaCategoryStat
import com.example.domain.model.PermissionStatus
import com.example.domain.model.PhotoBatchDeleteResult
import com.example.domain.model.PhotoBucketInfo
import com.example.domain.model.PhotoDecisionType
import com.example.domain.model.PhotoSwipeItem
import com.example.domain.model.ScanProgress
import com.example.domain.model.StorageEntry
import com.example.domain.model.StorageSummary
import com.example.domain.model.SystemCleanItem
import com.example.domain.model.ToolId
import com.example.i18n.stringsFor
import com.example.service.CacheAutomationController
import com.example.service.CacheAutomationState
import com.example.service.SchedulerHelper
import com.example.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class AppSortOrder { SIZE_DESC, NAME_ASC, UPDATED_DESC }

data class AnalyzerBreadcrumb(
    val title: String,
    val fileDir: File? = null,
    val safTreeUri: Uri? = null,
    val safDocId: String? = null,
    val mediaCategoryId: String? = null,
)

data class MainUiState(
    val preferencesLoaded: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val permissionStatus: PermissionStatus = PermissionStatus(false, false, false, false),
    val storageSummary: StorageSummary? = null,
    val mediaCategories: List<MediaCategoryStat> = emptyList(),
    val scanProgress: ScanProgress = ScanProgress(),
    val hasScannedCorpse: Boolean = false,
    val corpseItems: List<CorpseItem> = emptyList(),
    val hasScannedSystem: Boolean = false,
    val systemItems: List<SystemCleanItem> = emptyList(),
    val builtInFilters: List<BuiltInFilterSpec> = emptyList(),
    val customFilters: List<CustomFilterEntity> = emptyList(),
    val hasScannedAppCleaner: Boolean = false,
    val appCleanerItems: List<AppStorageInfo> = emptyList(),
    val isCleaningAppCaches: Boolean = false,
    val cleaningOverlayBadge: String = "",
    val cleaningOverlaySubtitle: String = "",
    val cleaningOverlayProgress: Float = 0f,
    val automationState: CacheAutomationState = CacheAutomationState(),
    val hasScannedDedup: Boolean = false,
    val duplicateClusters: List<DuplicateCluster> = emptyList(),
    val appControlItems: List<AppStorageInfo> = emptyList(),
    val appControlLoading: Boolean = false,
    val appSearchQuery: String = "",
    val appSortOrder: AppSortOrder = AppSortOrder.SIZE_DESC,
    val extractedApks: List<ExtractedApkInfo> = emptyList(),
    val apkExtracting: Boolean = false,
    val apkExtractStatus: String = "",
    val analyzerBreadcrumbs: List<AnalyzerBreadcrumb> = emptyList(),
    val analyzerEntries: List<StorageEntry> = emptyList(),
    val analyzerLargestFiles: List<StorageEntry> = emptyList(),
    val analyzerLoading: Boolean = false,
    val exclusions: List<ExclusionEntity> = emptyList(),
    val cleanHistory: List<CleanHistoryEntity> = emptyList(),
    val lifetimeBytesFreed: Long = 0L,
    val lifetimeItemsCleaned: Int = 0,
    val shizukuTestOutput: String = "",
    val shizukuTesting: Boolean = false,
    // Media Compression
    val mediaCompressCandidates: List<MediaCompressCandidate> = emptyList(),
    val mediaCompressBusy: Boolean = false,
    val mediaCompressStatus: String = "",
    val mediaCompressProgress: Float = 0f,
    val compressPreview: CompressPreviewResult? = null,
    // Photo Swipe sessions
    val photoBuckets: List<PhotoBucketInfo> = emptyList(),
    val photoSwipeSessions: List<PhotoSwipeSessionEntity> = emptyList(),
    val activePhotoSession: PhotoSwipeSessionEntity? = null,
    val activePhotoQueue: List<PhotoSwipeItem> = emptyList(),
    val activePhotoDecisions: List<PhotoSwipeDecisionEntity> = emptyList(),
    val activePhotoLastSwiped: PhotoSwipeItem? = null,
    val photoSwipeLoading: Boolean = false,
    val photoSwipeReviewMode: Boolean = false,
    val photoSortMode: PhotoSortMode = PhotoSortMode.NEWEST,
) {
    val totalReclaimableBytes: Long
        get() = corpseItems.filter { it.isSelected }.sumOf { it.sizeBytes } +
            systemItems.filter { it.isSelected }.sumOf { it.sizeBytes } +
            appCleanerItems.filter { it.isSelectedForClean }.sumOf { it.totalCacheBytes } +
            duplicateClusters.sumOf { it.reclaimableBytes }

    val queuedDeletePhotos: List<PhotoSwipeDecisionEntity>
        get() = activePhotoDecisions.filter { it.decision == PhotoDecisionType.DELETE.name }

    val queuedDeleteBytes: Long
        get() = queuedDeletePhotos.sumOf { it.sizeBytes }
}

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class LaunchIntent(val intent: Intent) : UiEvent
    data class LaunchIntentSender(val intentSender: IntentSender) : UiEvent
}

class MainViewModel(
    private val application: Application,
    private val container: AppContainer,
) : ViewModel() {

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private val _internal = MutableStateFlow(
        MainUiState(builtInFilters = container.systemCleanerEngine.builtInFilters),
    )

    private var pendingPhotoDeleteItems: List<Pair<String, Long>> = emptyList()
    private var activeCacheCleanJob: Job? = null

    val uiState: StateFlow<MainUiState> = combine(
        _internal,
        container.preferencesRepository.preferences,
        container.repository.exclusions,
        container.repository.recentHistory,
        combine(
            container.repository.totalBytesFreed,
            container.repository.totalItemsCleaned,
            container.repository.customFilters,
            CacheAutomationController.state,
            combine(
                container.shizukuHelper.status,
                container.repository.photoSwipeSessions,
            ) { shizuku, sessions -> shizuku to sessions },
        ) { freed, count, filters, auto, pair ->
            Penta(freed, count, filters, auto, pair)
        },
    ) { base, prefs, exclusions, history, penta ->
        container.shizukuHelper.preferRootWhenAvailable = prefs.preferRootWhenAvailable
        container.shizukuHelper.preferShizukuWhenAvailable = prefs.preferShizukuWhenAvailable
        base.copy(
            preferencesLoaded = true,
            preferences = prefs,
            permissionStatus = base.permissionStatus.copy(shizukuStatus = penta.fifth.first),
            exclusions = exclusions,
            cleanHistory = history,
            lifetimeBytesFreed = penta.first,
            lifetimeItemsCleaned = penta.second,
            customFilters = penta.third,
            automationState = penta.fourth,
            photoSwipeSessions = penta.fifth.second,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(builtInFilters = container.systemCleanerEngine.builtInFilters),
    )

    private var appsInitialized = false
    private var analyzerInitialized = false
    private var lastProgressEmitMs = 0L
    private var lastProgressStage = ""

    init {
        refreshPermissionsAndStorage(deepRefresh = true)
        viewModelScope.launch {
            runCatching { container.shizukuHelper.probeRootAccess() }
        }
    }

    private fun updateScanProgressThrottled(
        tool: ToolId,
        path: String,
        fraction: Float,
    ) {
        val now = android.os.SystemClock.elapsedRealtime()
        val stagePrefix = path.take(3)
        if (stagePrefix != lastProgressStage || now - lastProgressEmitMs >= 140L) {
            lastProgressEmitMs = now
            lastProgressStage = stagePrefix
            _internal.update {
                it.copy(scanProgress = ScanProgress(true, tool, path, fraction))
            }
        }
    }

    fun ensureAppsLoaded() {
        if (!appsInitialized && !_internal.value.appControlLoading) {
            appsInitialized = true
            loadAppControlApps()
            loadExtractedApks()
        }
    }

    fun ensureAnalyzerLoaded() {
        if (!analyzerInitialized) {
            analyzerInitialized = true
            navigateAnalyzerRoot()
        }
    }

    fun refreshPermissionsAndStorage(deepRefresh: Boolean = true) {
        viewModelScope.launch {
            val perms = container.permissionHelper.getStatus()
            val knownAppsBytes = _internal.value.appControlItems.sumOf { it.totalBytes }
            val summary = container.storageAnalyzerEngine.getStorageSummary(knownAppsBytes)
            val categories = if (deepRefresh || _internal.value.mediaCategories.isEmpty()) {
                container.storageAnalyzerEngine.getMediaCategories()
            } else {
                _internal.value.mediaCategories
            }
            val largest = if (deepRefresh || _internal.value.analyzerLargestFiles.isEmpty()) {
                runCatching { container.storageAnalyzerEngine.getLargestFiles(20) }.getOrDefault(emptyList())
            } else {
                _internal.value.analyzerLargestFiles
            }
            _internal.update {
                it.copy(
                    permissionStatus = perms,
                    storageSummary = summary,
                    mediaCategories = categories,
                    analyzerLargestFiles = largest,
                )
            }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.preferencesRepository.setOnboardingCompleted(true)
            refreshPermissionsAndStorage()
        }
    }

    fun rerunOnboarding() {
        viewModelScope.launch {
            container.preferencesRepository.setOnboardingCompleted(false)
        }
    }

    fun requestShizukuPermission() {
        val requested = container.shizukuHelper.requestPermission()
        if (!requested) {
            viewModelScope.launch {
                val isRu = stringsFor(uiState.value.preferences.language).isRussian
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isRu) "Сначала запустите службу Shizuku" else "Please start the Shizuku service first",
                    ),
                )
            }
        }
    }

    fun openShizukuApp() {
        viewModelScope.launch {
            _events.emit(UiEvent.LaunchIntent(container.shizukuHelper.createOpenShizukuOrStoreIntent()))
        }
    }

    fun testShizuku() {
        viewModelScope.launch {
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _internal.update { it.copy(shizukuTesting = true, shizukuTestOutput = "") }
            val result = container.shizukuHelper.runDiagnostic()
            val text = if (result.isSuccess) {
                (if (isRu) "Shizuku / Root работает ✓\n" else "Shizuku / Root works ✓\n") + result.stdout
            } else {
                (if (isRu) "Ошибка Shizuku: " else "Shizuku error: ") + result.summary
            }
            _internal.update { it.copy(shizukuTesting = false, shizukuTestOutput = text) }
            _events.emit(UiEvent.ShowMessage(text.lineSequence().firstOrNull() ?: text))
        }
    }

    fun probeRootAccess() {
        viewModelScope.launch {
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            val granted = runCatching { container.shizukuHelper.probeRootAccess() }.getOrDefault(false)
            refreshPermissionsAndStorage(deepRefresh = false)
            _events.emit(
                UiEvent.ShowMessage(
                    if (granted) {
                        if (isRu) "Root-доступ (su) подтверждён ✓" else "Root (su) access granted ✓"
                    } else {
                        if (isRu) "Root-доступ не найден или отклонён" else "Root (su) unavailable or denied"
                    },
                ),
            )
        }
    }

    fun handleSafTreeGranted(uri: Uri) {
        container.permissionHelper.takePersistableSafPermission(uri)
        refreshPermissionsAndStorage()
        navigateAnalyzerRoot()
    }

    fun releaseSafTree(uri: Uri) {
        container.permissionHelper.releaseSafPermission(uri)
        refreshPermissionsAndStorage()
        navigateAnalyzerRoot()
    }

    fun scanAll() {
        if (_internal.value.scanProgress.isRunning) return
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            val isRu = stringsFor(prefs.language).isRussian
            val exclusions = container.repository.getExclusionsSync()
            val customFilters = container.repository.getCustomFiltersSync()

            _internal.update {
                it.copy(
                    corpseItems = emptyList(),
                    systemItems = emptyList(),
                    appCleanerItems = emptyList(),
                    duplicateClusters = emptyList(),
                    scanProgress = ScanProgress(true, ToolId.CORPSE_FINDER, "", 0.08f),
                )
            }
            val corpses = runCatching {
                container.corpseFinderEngine.scan(
                    exclusions = exclusions,
                    preferShizuku = prefs.preferShizukuWhenAvailable,
                    scanDepth = prefs.scanDepth,
                    includeKeepWorthy = prefs.corpseIncludeKeepWorthy,
                    includeCommonNames = prefs.corpseIncludeCommonNames,
                ) { path ->
                    updateScanProgressThrottled(ToolId.CORPSE_FINDER, path, 0.2f)
                }
            }.getOrDefault(emptyList())

            _internal.update {
                it.copy(
                    hasScannedCorpse = true,
                    corpseItems = corpses,
                    scanProgress = ScanProgress(true, ToolId.SYSTEM_CLEANER, "", 0.32f),
                )
            }
            val sysItems = runCatching {
                container.systemCleanerEngine.scan(
                    enabledBuiltInIds = prefs.enabledBuiltInFilterIds,
                    customFilters = customFilters,
                    exclusions = exclusions,
                    isRussian = isRu,
                    scanDepth = prefs.scanDepth,
                ) { path ->
                    updateScanProgressThrottled(ToolId.SYSTEM_CLEANER, path, 0.48f)
                }
            }.getOrDefault(emptyList())

            _internal.update {
                it.copy(
                    hasScannedSystem = true,
                    systemItems = sysItems,
                    scanProgress = ScanProgress(true, ToolId.APP_CLEANER, "", 0.60f),
                )
            }
            val appItems = runCatching {
                container.appCleanerEngine.scan(
                    includeSystemApps = prefs.includeSystemAppsInCleaner || prefs.includeSystemApps,
                    protectSystemPackages = prefs.protectSystemPackages,
                    exclusions = exclusions,
                ) { name ->
                    updateScanProgressThrottled(ToolId.APP_CLEANER, name, 0.74f)
                }
            }.getOrDefault(emptyList())

            _internal.update {
                it.copy(
                    hasScannedAppCleaner = true,
                    appCleanerItems = appItems,
                    scanProgress = ScanProgress(true, ToolId.DEDUPLICATOR, "", 0.80f),
                )
            }
            val dups = runCatching {
                if (prefs.duplicateSimilarityMode) {
                    container.deduplicatorEngine.scanSimilarPhotos(
                        minSizeBytes = prefs.minDuplicateSizeKb * 1024L,
                        skipHidden = prefs.skipHiddenInDeduplicator,
                        exclusions = exclusions,
                        scanDepth = prefs.scanDepth,
                        keepStrategy = prefs.duplicateKeepStrategy,
                        hammingThreshold = prefs.similarityThreshold,
                    ) { path ->
                        val frac = if (path.startsWith("2/2")) 0.94f else 0.84f
                        updateScanProgressThrottled(ToolId.DEDUPLICATOR, path, frac)
                    }
                } else {
                    container.deduplicatorEngine.scan(
                        minSizeBytes = prefs.minDuplicateSizeKb * 1024L,
                        skipHidden = prefs.skipHiddenInDeduplicator,
                        exclusions = exclusions,
                        scanDepth = prefs.scanDepth,
                        keepStrategy = prefs.duplicateKeepStrategy,
                        deepHashVerification = prefs.deepHashVerification,
                    ) { path ->
                        val frac = when {
                            path.startsWith("3/3") -> 0.96f
                            path.startsWith("2/3") -> 0.90f
                            else -> 0.84f
                        }
                        updateScanProgressThrottled(ToolId.DEDUPLICATOR, path, frac)
                    }
                }
            }.getOrDefault(emptyList())

            _internal.update {
                it.copy(
                    hasScannedDedup = true,
                    duplicateClusters = dups,
                    scanProgress = ScanProgress(false, null, "", 1f),
                )
            }
            refreshPermissionsAndStorage()
            val foundTotal = corpses.size + sysItems.size + dups.sumOf { it.files.size - 1 }
            val cacheTotal = appItems.sumOf { it.totalCacheBytes }
            val bytesTotal = corpses.sumOf { it.sizeBytes } + sysItems.sumOf { it.sizeBytes } +
                dups.sumOf { it.reclaimableBytes } + cacheTotal
            val msg = if (isRu) {
                if (bytesTotal > 0L || foundTotal > 0) {
                    "Сканирование готово: найдено $foundTotal объектов (${Formatters.formatBytes(bytesTotal)})"
                } else {
                    "Ничего не найдено • Проверьте разрешения в Центре доступа"
                }
            } else {
                if (bytesTotal > 0L || foundTotal > 0) {
                    "Scan complete: $foundTotal items (${Formatters.formatBytes(bytesTotal)})"
                } else {
                    "Nothing found • Check permissions in Access & Shizuku Hub"
                }
            }
            _events.emit(UiEvent.ShowMessage(msg))
        }
    }

    fun cleanAllScanned() {
        if (_internal.value.scanProgress.isRunning || _internal.value.isCleaningAppCaches) return
        val job = viewModelScope.launch {
            val state = uiState.value
            val isRu = stringsFor(state.preferences.language).isRussian
            _internal.update { it.copy(scanProgress = ScanProgress(true, null, "", 0.3f)) }

            try {
                val corpseRes = container.corpseFinderEngine.clean(state.corpseItems)
                if (corpseRes.itemsDeleted > 0) {
                    container.repository.recordClean("CORPSE_FINDER", corpseRes.itemsDeleted, corpseRes.bytesFreed)
                }

                val sysRes = container.systemCleanerEngine.clean(state.systemItems)
                if (sysRes.itemsDeleted > 0) {
                    container.repository.recordClean("SYSTEM_CLEANER", sysRes.itemsDeleted, sysRes.bytesFreed)
                }

                val selectedApps = state.appCleanerItems.filter { it.isSelectedForClean }
                val usedShizuku = (state.preferences.preferShizukuWhenAvailable || state.preferences.preferRootWhenAvailable) &&
                    state.permissionStatus.shizukuStatus.isPrivilegedReady
                val appRes = if (selectedApps.isNotEmpty()) {
                    _internal.update {
                        it.copy(
                            isCleaningAppCaches = true,
                            cleaningOverlayBadge = if (isRu) "ОЧИСТКА КЭША • 0/${selectedApps.size}" else "CACHE CLEANING • 0/${selectedApps.size}",
                            cleaningOverlaySubtitle = if (isRu) "Подготовка модулей очистки…" else "Preparing cache cleaner…",
                            cleaningOverlayProgress = 0.08f,
                        )
                    }
                    val onProgress: (Int, Int, String) -> Unit = { cur, tot, label ->
                        val frac = if (tot > 0) cur.toFloat() / tot.toFloat() else 0.25f
                        _internal.update {
                            it.copy(
                                cleaningOverlayBadge = if (isRu) "ОЧИСТКА КЭША • $cur/$tot" else "CACHE CLEANING • $cur/$tot",
                                cleaningOverlaySubtitle = label,
                                cleaningOverlayProgress = frac.coerceIn(0.05f, 1f),
                            )
                        }
                    }
                    if (usedShizuku) {
                        container.appCleanerEngine.clearCachesViaShizuku(selectedApps, onProgress)
                    } else {
                        container.appCleanerEngine.clearDirectlyAccessibleCaches(selectedApps, onProgress)
                    }
                } else {
                    com.example.domain.model.CleanResult(0, 0L)
                }
                _internal.update { it.copy(isCleaningAppCaches = false, cleaningOverlayProgress = 0f) }

                if (appRes.itemsDeleted > 0) {
                    container.repository.recordClean("APP_CLEANER", appRes.itemsDeleted, appRes.bytesFreed)
                }

                val dupRes = container.deduplicatorEngine.clean(state.duplicateClusters)
                if (dupRes.itemsDeleted > 0) {
                    container.repository.recordClean("DEDUPLICATOR", dupRes.itemsDeleted, dupRes.bytesFreed)
                }

                val totalItems = corpseRes.itemsDeleted + sysRes.itemsDeleted + appRes.itemsDeleted + dupRes.itemsDeleted
                val totalFreed = corpseRes.bytesFreed + sysRes.bytesFreed + appRes.bytesFreed + dupRes.bytesFreed

                val refreshedApps = if (usedShizuku || appRes.itemsDeleted > 0) {
                    runCatching {
                        container.appCleanerEngine.scan(
                            includeSystemApps = state.preferences.includeSystemAppsInCleaner || state.preferences.includeSystemApps,
                            protectSystemPackages = state.preferences.protectSystemPackages,
                            exclusions = container.repository.getExclusionsSync(),
                        )
                    }.getOrDefault(emptyList())
                } else {
                    // Keep only remaining non-cleared items accurate without stale totals
                    state.appCleanerItems.map { it.copy(isSelectedForClean = false) }
                }

                _internal.update {
                    it.copy(
                        corpseItems = emptyList(),
                        systemItems = emptyList(),
                        appCleanerItems = refreshedApps,
                        duplicateClusters = emptyList(),
                        scanProgress = ScanProgress(false),
                    )
                }
                refreshPermissionsAndStorage()
                val needsAcsHint = !usedShizuku && selectedApps.any { it.totalCacheBytes > 0L }
                val msg = if (isRu) {
                    if (needsAcsHint) {
                        "Очищено: $totalItems (${Formatters.formatBytes(totalFreed)}) • Для системного кэша запустите автоочистку в «Кэш»"
                    } else {
                        "Очищено объектов: $totalItems (${Formatters.formatBytes(totalFreed)})"
                    }
                } else {
                    if (needsAcsHint) {
                        "Cleaned $totalItems (${Formatters.formatBytes(totalFreed)}) • Use Auto-Clear (ACS) for other apps' caches"
                    } else {
                        "Cleaned $totalItems items (${Formatters.formatBytes(totalFreed)})"
                    }
                }
                _events.emit(UiEvent.ShowMessage(msg))
            } catch (_: CancellationException) {
                _internal.update {
                    it.copy(
                        isCleaningAppCaches = false,
                        cleaningOverlayProgress = 0f,
                        scanProgress = ScanProgress(false),
                    )
                }
            } finally {
                _internal.update {
                    it.copy(
                        isCleaningAppCaches = false,
                        scanProgress = ScanProgress(false),
                    )
                }
                activeCacheCleanJob = null
            }
        }
        activeCacheCleanJob = job
    }

    // CorpseFinder
    fun scanCorpseFinder() {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            val exclusions = container.repository.getExclusionsSync()
            _internal.update { it.copy(scanProgress = ScanProgress(true, ToolId.CORPSE_FINDER, "", 0.3f)) }
            val items = container.corpseFinderEngine.scan(
                exclusions = exclusions,
                preferShizuku = prefs.preferShizukuWhenAvailable,
                scanDepth = prefs.scanDepth,
                includeKeepWorthy = prefs.corpseIncludeKeepWorthy,
                includeCommonNames = prefs.corpseIncludeCommonNames,
            ) { path ->
                val frac = when {
                    path.startsWith("3/3") -> 0.85f
                    path.startsWith("2/3") -> 0.58f
                    else -> 0.30f
                }
                updateScanProgressThrottled(ToolId.CORPSE_FINDER, path, frac)
            }
            _internal.update {
                it.copy(hasScannedCorpse = true, corpseItems = items, scanProgress = ScanProgress(false))
            }
            val s = stringsFor(prefs.language)
            emitScanToast(s.corpseTitle, items.size, items.sumOf { it.sizeBytes })
        }
    }

    fun toggleCorpseSelection(id: String) {
        _internal.update { state ->
            state.copy(
                corpseItems = state.corpseItems.map {
                    if (it.id == id) it.copy(isSelected = !it.isSelected) else it
                },
            )
        }
    }

    fun setAllCorpseSelected(selected: Boolean) {
        _internal.update { state ->
            state.copy(corpseItems = state.corpseItems.map { it.copy(isSelected = selected) })
        }
    }

    fun cleanCorpseFinder() {
        viewModelScope.launch {
            val items = _internal.value.corpseItems
            val res = container.corpseFinderEngine.clean(items)
            container.repository.recordClean("CORPSE_FINDER", res.itemsDeleted, res.bytesFreed)
            _internal.update { it.copy(corpseItems = items.filterNot { item -> item.isSelected }) }
            refreshPermissionsAndStorage()
            emitCleanToast(res.itemsDeleted, res.bytesFreed)
        }
    }

    // SystemCleaner
    fun scanSystemCleaner() {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            val isRu = stringsFor(prefs.language).isRussian
            val exclusions = container.repository.getExclusionsSync()
            val customFilters = container.repository.getCustomFiltersSync()
            _internal.update { it.copy(scanProgress = ScanProgress(true, ToolId.SYSTEM_CLEANER, "", 0.25f)) }
            val items = container.systemCleanerEngine.scan(
                enabledBuiltInIds = prefs.enabledBuiltInFilterIds,
                customFilters = customFilters,
                exclusions = exclusions,
                isRussian = isRu,
                scanDepth = prefs.scanDepth,
            ) { path ->
                val frac = when {
                    path.startsWith("4/4") -> 0.88f
                    path.startsWith("3/4") -> 0.68f
                    path.startsWith("2/4") -> 0.48f
                    else -> 0.28f
                }
                updateScanProgressThrottled(ToolId.SYSTEM_CLEANER, path, frac)
            }
            _internal.update {
                it.copy(hasScannedSystem = true, systemItems = items, scanProgress = ScanProgress(false))
            }
            val s = stringsFor(prefs.language)
            emitScanToast(s.systemTitle, items.size, items.sumOf { it.sizeBytes })
        }
    }

    fun toggleSystemItem(id: String) {
        _internal.update { state ->
            state.copy(
                systemItems = state.systemItems.map {
                    if (it.id == id) it.copy(isSelected = !it.isSelected) else it
                },
            )
        }
    }

    fun setAllSystemSelected(selected: Boolean) {
        _internal.update { state ->
            state.copy(systemItems = state.systemItems.map { it.copy(isSelected = selected) })
        }
    }

    fun cleanSystemCleaner() {
        viewModelScope.launch {
            val items = _internal.value.systemItems
            val res = container.systemCleanerEngine.clean(items)
            container.repository.recordClean("SYSTEM_CLEANER", res.itemsDeleted, res.bytesFreed)
            _internal.update { it.copy(systemItems = items.filterNot { item -> item.isSelected }) }
            refreshPermissionsAndStorage()
            emitCleanToast(res.itemsDeleted, res.bytesFreed)
        }
    }

    fun toggleBuiltInFilter(filterId: String, enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.toggleBuiltInFilter(filterId, enabled) }
    }

    fun addCustomFilter(name: String, extensionsCsv: String, pathContains: String) {
        viewModelScope.launch { container.repository.addCustomFilter(name, extensionsCsv, pathContains) }
    }

    fun setCustomFilterEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { container.repository.setCustomFilterEnabled(id, enabled) }
    }

    fun deleteCustomFilter(id: Long) {
        viewModelScope.launch { container.repository.removeCustomFilter(id) }
    }

    // AppCleaner
    fun scanAppCleaner() {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            val exclusions = container.repository.getExclusionsSync()
            _internal.update { it.copy(scanProgress = ScanProgress(true, ToolId.APP_CLEANER, "", 0.2f)) }
            val minCacheBytes = prefs.minAppCacheKb.toLong() * 1024L
            val items = container.appCleanerEngine.scan(
                includeSystemApps = prefs.includeSystemAppsInCleaner || prefs.includeSystemApps,
                protectSystemPackages = prefs.protectSystemPackages,
                exclusions = exclusions,
            ) { app ->
                updateScanProgressThrottled(ToolId.APP_CLEANER, app, 0.7f)
            }.filter { it.totalCacheBytes == 0L || it.totalCacheBytes >= minCacheBytes }
            _internal.update {
                it.copy(hasScannedAppCleaner = true, appCleanerItems = items, scanProgress = ScanProgress(false))
            }
            val s = stringsFor(prefs.language)
            emitScanToast(s.appCleanerTitle, items.size, items.sumOf { it.totalCacheBytes })
        }
    }

    fun toggleAppCleanerSelection(packageName: String) {
        val protect = uiState.value.preferences.protectSystemPackages
        _internal.update { state ->
            state.copy(
                appCleanerItems = state.appCleanerItems.map {
                    if (it.packageName == packageName && !(protect && it.isProtectedSystemApp)) {
                        it.copy(isSelectedForClean = !it.isSelectedForClean)
                    } else {
                        it
                    }
                },
            )
        }
    }

    fun setAllAppCleanerSelected(selected: Boolean) {
        val protect = uiState.value.preferences.protectSystemPackages
        _internal.update { state ->
            state.copy(
                appCleanerItems = state.appCleanerItems.map {
                    val allowSelect = selected && !(protect && it.isProtectedSystemApp)
                    it.copy(isSelectedForClean = allowSelect)
                },
            )
        }
    }

    fun cleanAppCachesDirectly() {
        val selected = _internal.value.appCleanerItems.filter { it.isSelectedForClean }
        if (selected.isEmpty() || _internal.value.isCleaningAppCaches) return
        val isRu = stringsFor(uiState.value.preferences.language).isRussian
        val job = viewModelScope.launch {
            _internal.update {
                it.copy(
                    isCleaningAppCaches = true,
                    cleaningOverlayBadge = if (isRu) "ОЧИСТКА КЭША • 0/${selected.size}" else "CACHE CLEANING • 0/${selected.size}",
                    cleaningOverlaySubtitle = if (isRu) "Подготовка доступного кэша…" else "Preparing accessible caches…",
                    cleaningOverlayProgress = 0.08f,
                )
            }
            try {
                val res = container.appCleanerEngine.clearDirectlyAccessibleCaches(selected) { cur, tot, label ->
                    val frac = if (tot > 0) cur.toFloat() / tot.toFloat() else 0.3f
                    _internal.update {
                        it.copy(
                            cleaningOverlayBadge = if (isRu) "ОЧИСТКА КЭША • $cur/$tot" else "CACHE CLEANING • $cur/$tot",
                            cleaningOverlaySubtitle = label,
                            cleaningOverlayProgress = frac.coerceIn(0.05f, 1f),
                        )
                    }
                }
                if (res.itemsDeleted > 0) {
                    container.repository.recordClean("APP_CLEANER", res.itemsDeleted, res.bytesFreed)
                }
                _internal.update { it.copy(isCleaningAppCaches = false, cleaningOverlayProgress = 0f) }
                scanAppCleaner()
                refreshPermissionsAndStorage()
                emitCleanToast(res.itemsDeleted, res.bytesFreed)
            } catch (_: CancellationException) {
                _internal.update { it.copy(isCleaningAppCaches = false, cleaningOverlayProgress = 0f) }
            } finally {
                _internal.update { it.copy(isCleaningAppCaches = false) }
                activeCacheCleanJob = null
            }
        }
        activeCacheCleanJob = job
    }

    fun cleanAppCachesViaShizuku() {
        val selected = _internal.value.appCleanerItems.filter { it.isSelectedForClean }
        if (selected.isEmpty() || _internal.value.isCleaningAppCaches) return
        val isRu = stringsFor(uiState.value.preferences.language).isRussian
        val job = viewModelScope.launch {
            _internal.update {
                it.copy(
                    isCleaningAppCaches = true,
                    cleaningOverlayBadge = if (isRu) "SHIZUKU • 0/${selected.size}" else "SHIZUKU • 0/${selected.size}",
                    cleaningOverlaySubtitle = if (isRu) "Выполняется очистка кэша через Shizuku…" else "Clearing app caches via Shizuku…",
                    cleaningOverlayProgress = 0.08f,
                )
            }
            try {
                val res = container.appCleanerEngine.clearCachesViaShizuku(selected) { cur, tot, label ->
                    val frac = if (tot > 0) cur.toFloat() / tot.toFloat() else 0.3f
                    _internal.update {
                        it.copy(
                            cleaningOverlayBadge = if (isRu) "SHIZUKU • $cur/$tot" else "SHIZUKU • $cur/$tot",
                            cleaningOverlaySubtitle = label,
                            cleaningOverlayProgress = frac.coerceIn(0.05f, 1f),
                        )
                    }
                }
                if (res.itemsDeleted > 0) {
                    container.repository.recordClean("APP_CLEANER_SHIZUKU", res.itemsDeleted, res.bytesFreed)
                }
                _internal.update { it.copy(isCleaningAppCaches = false, cleaningOverlayProgress = 0f) }
                scanAppCleaner()
                refreshPermissionsAndStorage()
                emitCleanToast(res.itemsDeleted, res.bytesFreed)
            } catch (_: CancellationException) {
                _internal.update { it.copy(isCleaningAppCaches = false, cleaningOverlayProgress = 0f) }
            } finally {
                _internal.update { it.copy(isCleaningAppCaches = false) }
                activeCacheCleanJob = null
            }
        }
        activeCacheCleanJob = job
    }

    fun startAccessibilityCacheClean() {
        val prefs = uiState.value.preferences
        val isRu = stringsFor(prefs.language).isRussian
        val selected = _internal.value.appCleanerItems
            .filter { it.isSelectedForClean && !(prefs.protectSystemPackages && it.isProtectedSystemApp) }
            .map { it.packageName }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            if (prefs.forceStopBeforeClean && container.shizukuHelper.refreshStatus().isPrivilegedReady) {
                selected.forEach { pkg -> container.shizukuHelper.forceStopApp(pkg) }
            }
            CacheAutomationController.startQueue(
                context = application,
                packages = selected,
                useOverlay = prefs.showOverlayDuringAutomation,
                osProfile = prefs.osProfile,
                speedProfile = prefs.acsSpeedProfile,
                forceStopFirst = prefs.forceStopBeforeClean,
                protectSystemPackages = prefs.protectSystemPackages,
                isRussian = isRu,
            )
        }
    }

    fun stopAccessibilityCacheClean() {
        cancelCacheCleaning()
    }

    fun skipCurrentAcsApp() {
        CacheAutomationController.advanceToNext(application, clicked = false)
    }

    fun cancelCacheCleaning() {
        val wasRunning = _internal.value.isCleaningAppCaches || CacheAutomationController.state.value.isActive
        activeCacheCleanJob?.cancel()
        activeCacheCleanJob = null
        CacheAutomationController.stop()
        _internal.update {
            it.copy(
                isCleaningAppCaches = false,
                cleaningOverlayProgress = 0f,
                scanProgress = if (it.scanProgress.isRunning && it.scanProgress.currentTool == null) ScanProgress(false) else it.scanProgress,
            )
        }
        if (wasRunning) {
            viewModelScope.launch {
                val isRu = stringsFor(uiState.value.preferences.language).isRussian
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isRu) "Очистка кэша отменена" else "Cache cleaning cancelled",
                    ),
                )
            }
        }
    }

    // Deduplicator
    fun scanDeduplicator() {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            val exclusions = container.repository.getExclusionsSync()
            _internal.update { it.copy(scanProgress = ScanProgress(true, ToolId.DEDUPLICATOR, "", 0.2f)) }
            val clusters = if (prefs.duplicateSimilarityMode) {
                container.deduplicatorEngine.scanSimilarPhotos(
                    minSizeBytes = prefs.minDuplicateSizeKb * 1024L,
                    skipHidden = prefs.skipHiddenInDeduplicator,
                    exclusions = exclusions,
                    scanDepth = prefs.scanDepth,
                    keepStrategy = prefs.duplicateKeepStrategy,
                    hammingThreshold = prefs.similarityThreshold,
                ) { path ->
                    val frac = if (path.startsWith("2/2")) 0.85f else 0.30f
                    updateScanProgressThrottled(ToolId.DEDUPLICATOR, path, frac)
                }
            } else {
                container.deduplicatorEngine.scan(
                    minSizeBytes = prefs.minDuplicateSizeKb * 1024L,
                    skipHidden = prefs.skipHiddenInDeduplicator,
                    exclusions = exclusions,
                    scanDepth = prefs.scanDepth,
                    keepStrategy = prefs.duplicateKeepStrategy,
                    deepHashVerification = prefs.deepHashVerification,
                ) { path ->
                    val frac = when {
                        path.startsWith("3/3") -> 0.88f
                        path.startsWith("2/3") -> 0.58f
                        else -> 0.25f
                    }
                    updateScanProgressThrottled(ToolId.DEDUPLICATOR, path, frac)
                }
            }
            _internal.update {
                it.copy(hasScannedDedup = true, duplicateClusters = clusters, scanProgress = ScanProgress(false))
            }
            val s = stringsFor(prefs.language)
            emitScanToast(s.dedupTitle, clusters.size, clusters.sumOf { it.reclaimableBytes })
        }
    }

    fun toggleDuplicateFile(clusterHash: String, fileId: String) {
        _internal.update { state ->
            state.copy(
                duplicateClusters = state.duplicateClusters.map { cluster ->
                    if (cluster.hash != clusterHash) {
                        cluster
                    } else {
                        cluster.copy(
                            files = cluster.files.map { file ->
                                if (file.id == fileId) file.copy(isSelected = !file.isSelected) else file
                            },
                        )
                    }
                },
            )
        }
    }

    fun applyDuplicateSelectionRule(strategy: DuplicateKeepStrategy) {
        _internal.update { state ->
            state.copy(
                duplicateClusters = state.duplicateClusters.map { cluster ->
                    val sorted = when (strategy) {
                        DuplicateKeepStrategy.OLDEST -> cluster.files.sortedBy { it.lastModified }
                        DuplicateKeepStrategy.NEWEST -> cluster.files.sortedByDescending { it.lastModified }
                        DuplicateKeepStrategy.SHORTEST_PATH -> cluster.files.sortedBy { it.target.displayPath.length }
                    }
                    cluster.copy(
                        files = sorted.mapIndexed { idx, f -> f.copy(isSelected = idx > 0) },
                    )
                },
            )
        }
    }

    fun selectAllDuplicatesInClusters() {
        _internal.update { state ->
            state.copy(
                duplicateClusters = state.duplicateClusters.map { cluster ->
                    cluster.copy(files = cluster.files.map { it.copy(isSelected = true) })
                },
            )
        }
    }

    fun cleanDuplicates() {
        viewModelScope.launch {
            val clusters = _internal.value.duplicateClusters
            val res = container.deduplicatorEngine.clean(clusters)
            container.repository.recordClean("DEDUPLICATOR", res.itemsDeleted, res.bytesFreed)
            val remaining = clusters.mapNotNull { cluster ->
                val kept = cluster.files.filterNot { it.isSelected }
                if (kept.size >= 2) cluster.copy(files = kept) else null
            }
            _internal.update { it.copy(duplicateClusters = remaining) }
            refreshPermissionsAndStorage()
            emitCleanToast(res.itemsDeleted, res.bytesFreed)
        }
    }

    // AppControl + Shizuku Actions
    fun loadAppControlApps() {
        appsInitialized = true
        viewModelScope.launch {
            _internal.update { it.copy(appControlLoading = true) }
            val includeSystem = uiState.value.preferences.includeSystemApps
            val apps = container.appControlEngine.loadInstalledApps(includeSystem)
            _internal.update { it.copy(appControlItems = apps, appControlLoading = false) }
        }
    }

    fun setAppSearchQuery(query: String) {
        _internal.update { it.copy(appSearchQuery = query) }
    }

    fun setAppSortOrder(order: AppSortOrder) {
        _internal.update { it.copy(appSortOrder = order) }
    }

    fun launchApp(packageName: String) {
        if (!container.appControlEngine.launchApp(packageName)) {
            viewModelScope.launch {
                val isRu = stringsFor(uiState.value.preferences.language).isRussian
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isRu) "У этого приложения нет главного экрана" else "This app has no launchable activity",
                    ),
                )
            }
        }
    }

    fun openAppInfo(packageName: String) = container.appControlEngine.openAppInfo(packageName)

    fun uninstallApp(packageName: String) {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            if ((prefs.preferShizukuWhenAvailable || prefs.preferRootWhenAvailable) &&
                uiState.value.permissionStatus.shizukuStatus.isPrivilegedReady
            ) {
                val ok = container.appControlEngine.uninstallViaShizuku(packageName)
                if (ok) {
                    loadAppControlApps()
                    val isRu = stringsFor(prefs.language).isRussian
                    _events.emit(UiEvent.ShowMessage(if (isRu) "Удалено через Shizuku / Root" else "Uninstalled via Shizuku / Root"))
                    return@launch
                }
            }
            _events.emit(UiEvent.LaunchIntent(container.appControlEngine.createUninstallIntent(packageName)))
        }
    }

    fun forceStopAppViaShizuku(packageName: String) {
        viewModelScope.launch {
            val ok = container.appControlEngine.forceStopViaShizuku(packageName)
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _events.emit(
                UiEvent.ShowMessage(
                    if (ok) (if (isRu) "Остановлено: $packageName" else "Force stopped $packageName")
                    else (if (isRu) "Ошибка Shizuku" else "Shizuku action failed"),
                ),
            )
        }
    }

    fun clearAppCacheViaShizuku(packageName: String) {
        viewModelScope.launch {
            val ok = container.appControlEngine.clearCacheViaShizuku(packageName)
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _events.emit(
                UiEvent.ShowMessage(
                    if (ok) (if (isRu) "Кэш очищен: $packageName" else "Cache cleared: $packageName")
                    else (if (isRu) "Ошибка Shizuku" else "Shizuku action failed"),
                ),
            )
        }
    }

    fun clearAppDataViaShizuku(packageName: String) {
        viewModelScope.launch {
            val ok = container.appControlEngine.clearDataViaShizuku(packageName)
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _events.emit(
                UiEvent.ShowMessage(
                    if (ok) (if (isRu) "Данные очищены: $packageName" else "Data cleared: $packageName")
                    else (if (isRu) "Ошибка Shizuku" else "Shizuku action failed"),
                ),
            )
        }
    }

    fun toggleAppEnabledViaShizuku(packageName: String, enabled: Boolean) {
        viewModelScope.launch {
            val ok = container.appControlEngine.setAppEnabledViaShizuku(packageName, enabled)
            if (ok) loadAppControlApps()
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _events.emit(
                UiEvent.ShowMessage(
                    if (ok) {
                        if (enabled) (if (isRu) "Включено: $packageName" else "Enabled $packageName")
                        else (if (isRu) "Заморожено: $packageName" else "Frozen $packageName")
                    } else {
                        if (isRu) "Ошибка Shizuku" else "Shizuku action failed"
                    },
                ),
            )
        }
    }

    // APK Extractor
    fun toggleAppForExtract(packageName: String) {
        _internal.update { state ->
            state.copy(
                appControlItems = state.appControlItems.map {
                    if (it.packageName == packageName) it.copy(isSelectedForExtract = !it.isSelectedForExtract) else it
                },
            )
        }
    }

    fun setAllExtractSelected(packageNames: List<String>, selected: Boolean) {
        val pkgSet = packageNames.toSet()
        _internal.update { state ->
            state.copy(
                appControlItems = state.appControlItems.map {
                    if (it.packageName in pkgSet) it.copy(isSelectedForExtract = selected) else it
                },
            )
        }
    }

    fun extractSingleApk(app: AppStorageInfo) {
        viewModelScope.launch {
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _internal.update { it.copy(apkExtracting = true, apkExtractStatus = app.appName) }
            val result = container.apkExtractorEngine.extractApp(app)
            _internal.update { it.copy(apkExtracting = false, apkExtractStatus = "") }
            loadExtractedApks()
            if (result != null) {
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isRu) "Сохранено: ${result.displayPath}" else "Saved: ${result.displayPath}",
                    ),
                )
            } else {
                _events.emit(
                    UiEvent.ShowMessage(
                        if (isRu) "Не удалось извлечь APK" else "Failed to extract APK",
                    ),
                )
            }
        }
    }

    fun extractSelectedApks() {
        viewModelScope.launch {
            val selected = _internal.value.appControlItems.filter { it.isSelectedForExtract }
            if (selected.isEmpty()) return@launch
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            var okCount = 0
            selected.forEachIndexed { idx, app ->
                _internal.update {
                    it.copy(
                        apkExtracting = true,
                        apkExtractStatus = "${idx + 1}/${selected.size} • ${app.appName}",
                    )
                }
                if (container.apkExtractorEngine.extractApp(app) != null) okCount++
            }
            _internal.update { state ->
                state.copy(
                    apkExtracting = false,
                    apkExtractStatus = "",
                    appControlItems = state.appControlItems.map { it.copy(isSelectedForExtract = false) },
                )
            }
            loadExtractedApks()
            _events.emit(
                UiEvent.ShowMessage(
                    if (isRu) "Извлечено APK: $okCount/${selected.size} в Downloads/SweepMaid_APKs"
                    else "Extracted $okCount/${selected.size} APKs to Downloads/SweepMaid_APKs",
                ),
            )
        }
    }

    fun loadExtractedApks() {
        viewModelScope.launch {
            val list = container.apkExtractorEngine.listExtractedApks()
            _internal.update { it.copy(extractedApks = list) }
        }
    }

    fun shareExtractedApk(info: ExtractedApkInfo) {
        val intent = container.apkExtractorEngine.createShareIntent(info) ?: return
        viewModelScope.launch {
            _events.emit(UiEvent.LaunchIntent(Intent.createChooser(intent, info.fileName)))
        }
    }

    fun installExtractedApk(info: ExtractedApkInfo) {
        val intent = container.apkExtractorEngine.createInstallIntent(info) ?: return
        viewModelScope.launch {
            _events.emit(UiEvent.LaunchIntent(intent))
        }
    }

    fun deleteExtractedApk(info: ExtractedApkInfo) {
        viewModelScope.launch {
            if (container.apkExtractorEngine.deleteExtractedApk(info)) {
                loadExtractedApks()
            }
        }
    }

    fun openExtractedApksFolder() {
        viewModelScope.launch {
            _events.emit(UiEvent.LaunchIntent(container.apkExtractorEngine.createOpenDownloadsIntent()))
        }
    }

    // StorageAnalyzer
    fun navigateAnalyzerRoot() {
        analyzerInitialized = true
        val rootFile = Environment.getExternalStorageDirectory()
        val crumb = AnalyzerBreadcrumb(title = "Internal", fileDir = rootFile)
        openAnalyzerCrumb(listOf(crumb))
    }

    fun openSafAnalyzerRoot(uri: Uri, label: String) {
        val crumb = AnalyzerBreadcrumb(title = label, safTreeUri = uri, safDocId = null)
        openAnalyzerCrumb(listOf(crumb))
    }

    fun openAnalyzerMediaCategory(categoryId: String, title: String) {
        val crumb = AnalyzerBreadcrumb(title = title, mediaCategoryId = categoryId)
        openAnalyzerCrumb(listOf(AnalyzerBreadcrumb(title = "Internal", fileDir = Environment.getExternalStorageDirectory()), crumb))
    }

    fun openAnalyzerEntry(entry: StorageEntry) {
        if (!entry.isDirectory) return
        val currentStack = _internal.value.analyzerBreadcrumbs
        val last = currentStack.lastOrNull()
        val nextCrumb = if (entry.target.filePath != null) {
            AnalyzerBreadcrumb(title = entry.name, fileDir = File(entry.target.filePath))
        } else if (last?.safTreeUri != null && entry.target.contentUri != null) {
            AnalyzerBreadcrumb(
                title = entry.name,
                safTreeUri = last.safTreeUri,
                safDocId = container.storageAnalyzerEngine.getSafDocId(entry.target.contentUri),
            )
        } else {
            return
        }
        openAnalyzerCrumb(currentStack + nextCrumb)
    }

    fun navigateAnalyzerUp(index: Int? = null) {
        val stack = _internal.value.analyzerBreadcrumbs
        if (stack.size <= 1) return
        val targetStack = if (index != null) stack.take(index + 1) else stack.dropLast(1)
        openAnalyzerCrumb(targetStack)
    }

    fun deleteAnalyzerEntry(entry: StorageEntry) {
        viewModelScope.launch {
            val deleted = if (entry.target.requiresShizuku && entry.target.filePath != null) {
                container.shizukuHelper.removePath(entry.target.filePath)
            } else {
                container.storageAccessHelper.deleteTarget(entry.target) ||
                    (entry.target.filePath != null && container.shizukuHelper.refreshStatus().isPrivilegedReady && container.shizukuHelper.removePath(entry.target.filePath))
            }
            if (deleted) {
                container.repository.recordClean("STORAGE_ANALYZER", 1, entry.sizeBytes)
                openAnalyzerCrumb(_internal.value.analyzerBreadcrumbs)
                refreshPermissionsAndStorage()
                emitCleanToast(1, entry.sizeBytes)
            }
        }
    }

    private fun openAnalyzerCrumb(stack: List<AnalyzerBreadcrumb>) {
        val active = stack.lastOrNull() ?: return
        viewModelScope.launch {
            _internal.update { it.copy(analyzerBreadcrumbs = stack, analyzerLoading = true) }
            val entries = if (active.mediaCategoryId != null) {
                container.storageAnalyzerEngine.listMediaCategory(active.mediaCategoryId)
            } else {
                container.storageAnalyzerEngine.listDirectory(
                    directoryFile = active.fileDir,
                    safTreeUri = active.safTreeUri,
                    safDocId = active.safDocId,
                )
            }
            _internal.update { it.copy(analyzerEntries = entries, analyzerLoading = false) }
        }
    }

    // Exclusions & History & Settings
    fun addExclusion(pattern: String, type: String, note: String = "") {
        viewModelScope.launch { container.repository.addExclusion(pattern, type, note) }
    }

    fun removeExclusion(id: Long) {
        viewModelScope.launch { container.repository.removeExclusion(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { container.repository.clearHistory() }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setDynamicColor(enabled) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { container.preferencesRepository.setLanguage(language) }
    }

    fun setSkipHidden(skip: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setSkipHiddenInDeduplicator(skip) }
    }

    fun setMinDupSizeKb(kb: Int) {
        viewModelScope.launch { container.preferencesRepository.setMinDuplicateSizeKb(kb) }
    }

    fun setIncludeSystemApps(include: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setIncludeSystemApps(include)
            loadAppControlApps()
        }
    }

    fun setConfirmBeforeDelete(confirm: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setConfirmBeforeDelete(confirm) }
    }

    fun setShowOverlay(show: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setShowOverlayDuringAutomation(show) }
    }

    fun setPreferShizuku(prefer: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setPreferShizukuWhenAvailable(prefer) }
    }

    fun setOsProfile(profile: OsAutomationProfile) {
        viewModelScope.launch { container.preferencesRepository.setOsProfile(profile) }
    }

    fun setShowFilePreviews(show: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setShowFilePreviews(show) }
    }

    fun setOneTapCleanMode(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setOneTapCleanMode(enabled) }
    }

    fun setAutoShowSummary(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAutoShowSummary(enabled) }
    }

    fun setDebugMode(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setDebugMode(enabled) }
    }

    fun setCorpseKeepWorthy(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setCorpseIncludeKeepWorthy(enabled) }
    }

    fun setCorpseCommonNames(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setCorpseIncludeCommonNames(enabled) }
    }

    fun setIncludeSysInCleaner(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setIncludeSystemAppsInCleaner(enabled) }
    }

    fun setForceStopBeforeClean(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setForceStopBeforeClean(enabled) }
    }

    fun setMinAppCacheKb(kb: Int) {
        viewModelScope.launch { container.preferencesRepository.setMinAppCacheKb(kb) }
    }

    fun setAllowDeleteAllDup(allow: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAllowDeleteAllDuplicates(allow) }
    }

    fun setDuplicateKeepStrategy(strategy: DuplicateKeepStrategy) {
        viewModelScope.launch { container.preferencesRepository.setDuplicateKeepStrategy(strategy) }
    }

    fun setScanDepth(depth: ScanDepth) {
        viewModelScope.launch { container.preferencesRepository.setScanDepth(depth) }
    }

    fun setAcsSpeedProfile(profile: AcsSpeedProfile) {
        viewModelScope.launch { container.preferencesRepository.setAcsSpeedProfile(profile) }
    }

    fun setProtectSystemPackages(protect: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setProtectSystemPackages(protect) }
    }

    fun setDeepHashVerification(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setDeepHashVerification(enabled) }
    }

    fun setPreferRoot(prefer: Boolean) {
        container.shizukuHelper.preferRootWhenAvailable = prefer
        viewModelScope.launch {
            container.preferencesRepository.setPreferRootWhenAvailable(prefer)
            if (prefer) container.shizukuHelper.probeRootAccess()
        }
    }

    fun setDuplicateSimilarityMode(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setDuplicateSimilarityMode(enabled) }
    }

    fun setSimilarityThreshold(threshold: Int) {
        viewModelScope.launch { container.preferencesRepository.setSimilarityThreshold(threshold) }
    }

    fun setPreserveExifOnCompress(preserve: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setPreserveExifOnCompress(preserve) }
    }

    fun setSchedulerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setSchedulerEnabled(enabled)
            val prefs = uiState.value.preferences
            SchedulerHelper.syncSchedule(
                context = application,
                enabled = enabled,
                intervalHours = prefs.schedulerIntervalHours,
                requiresCharging = prefs.schedulerRequiresCharging,
            )
        }
    }

    fun setSchedulerIntervalHours(hours: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setSchedulerIntervalHours(hours)
            val prefs = uiState.value.preferences
            if (prefs.schedulerEnabled) {
                SchedulerHelper.syncSchedule(
                    context = application,
                    enabled = true,
                    intervalHours = hours,
                    requiresCharging = prefs.schedulerRequiresCharging,
                )
            }
        }
    }

    fun setSchedulerRequiresCharging(requiresCharging: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setSchedulerRequiresCharging(requiresCharging)
            val prefs = uiState.value.preferences
            if (prefs.schedulerEnabled) {
                SchedulerHelper.syncSchedule(
                    context = application,
                    enabled = true,
                    intervalHours = prefs.schedulerIntervalHours,
                    requiresCharging = requiresCharging,
                )
            }
        }
    }

    fun setSchedulerNotify(notify: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setSchedulerNotify(notify) }
    }

    fun runScheduledCleanNow() {
        SchedulerHelper.runOnceNow(application)
        viewModelScope.launch {
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _events.emit(
                UiEvent.ShowMessage(
                    if (isRu) "Фоновая очистка запущена" else "Scheduled clean started in background",
                ),
            )
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            val prefs = uiState.value.preferences
            val exclusions = container.repository.getExclusionsSync()
            val filters = container.repository.getCustomFiltersSync()
            val ok = SettingsBackupHelper.exportToUri(application, uri, prefs, exclusions, filters)
            _events.emit(
                UiEvent.ShowMessage(
                    if (ok) (if (isRu) "Настройки экспортированы в JSON ✓" else "Backup exported to JSON ✓")
                    else (if (isRu) "Не удалось экспортировать настройки" else "Failed to export backup"),
                ),
            )
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            val summary = SettingsBackupHelper.importFromUri(
                context = application,
                uri = uri,
                prefsRepo = container.preferencesRepository,
                repository = container.repository,
            )
            _events.emit(
                UiEvent.ShowMessage(
                    if (summary != null) {
                        if (isRu) {
                            "Импорт готов ✓ (исключений: +${summary.importedExclusions}, фильтров: +${summary.importedFilters})"
                        } else {
                            "Imported ✓ (+${summary.importedExclusions} exclusions, +${summary.importedFilters} filters)"
                        }
                    } else {
                        if (isRu) "Ошибка чтения файла резервной копии" else "Invalid backup JSON file"
                    },
                ),
            )
        }
    }

    fun resetSettingsToDefaults() {
        viewModelScope.launch {
            container.preferencesRepository.resetToDefaults()
            SchedulerHelper.syncSchedule(application, enabled = false, intervalHours = 24, requiresCharging = true)
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _events.emit(
                UiEvent.ShowMessage(
                    if (isRu) "Настройки сброшены по умолчанию" else "Settings reset to defaults",
                ),
            )
        }
    }

    // Media Compression
    fun scanMediaForCompression(minAgeDays: Int, includeVideos: Boolean = true) {
        viewModelScope.launch {
            val isRu = stringsFor(uiState.value.preferences.language).isRussian
            _internal.update {
                it.copy(
                    mediaCompressBusy = true,
                    mediaCompressProgress = 0.2f,
                    mediaCompressStatus = if (isRu) "Поиск фото и видео…" else "Scanning photos & videos…",
                )
            }
            val found = runCatching {
                container.mediaCompressorEngine.scanMedia(
                    includeImages = true,
                    includeVideos = includeVideos,
                    minAgeDays = minAgeDays,
                )
            }.getOrDefault(emptyList())
            _internal.update {
                it.copy(
                    mediaCompressCandidates = found,
                    mediaCompressBusy = false,
                    mediaCompressProgress = 1f,
                    mediaCompressStatus = if (isRu) {
                        "Найдено медиа: ${found.size} (${Formatters.formatBytes(found.sumOf { f -> f.sizeBytes })})"
                    } else {
                        "Found ${found.size} media files (${Formatters.formatBytes(found.sumOf { f -> f.sizeBytes })})"
                    },
                )
            }
        }
    }

    fun previewCompressCandidate(item: MediaCompressCandidate, quality: Int, maxDim: Int) {
        viewModelScope.launch {
            val preview = container.mediaCompressorEngine.generateBeforeAfterPreview(item, quality, maxDim)
            if (preview != null) {
                _internal.update { it.copy(compressPreview = preview) }
            }
        }
    }

    fun dismissCompressPreview() {
        _internal.update { it.copy(compressPreview = null) }
    }

    fun toggleMediaCompressCandidate(id: String) {
        _internal.update { s ->
            s.copy(
                mediaCompressCandidates = s.mediaCompressCandidates.map {
                    if (it.id == id) it.copy(isSelected = !it.isSelected) else it
                },
            )
        }
    }

    fun setAllMediaCompressSelected(selected: Boolean) {
        _internal.update { s ->
            s.copy(mediaCompressCandidates = s.mediaCompressCandidates.map { it.copy(isSelected = selected) })
        }
    }

    fun compressSelectedMedia(quality: Int, maxDim: Int) {
        viewModelScope.launch {
            val selected = _internal.value.mediaCompressCandidates.filter { it.isSelected }
            if (selected.isEmpty()) return@launch
            val prefs = uiState.value.preferences
            val isRu = stringsFor(prefs.language).isRussian
            _internal.update { it.copy(mediaCompressBusy = true, mediaCompressProgress = 0.05f) }
            val result = container.mediaCompressorEngine.compressSelected(
                items = selected,
                quality = quality,
                maxDimension = maxDim,
                preserveExif = prefs.preserveExifOnCompress,
            ) { idx, total, name ->
                _internal.update {
                    it.copy(
                        mediaCompressProgress = idx.toFloat() / total.coerceAtLeast(1),
                        mediaCompressStatus = "$idx/$total • $name",
                    )
                }
            }
            if (result.bytesSaved > 0L) {
                container.repository.recordClean("MEDIA_COMPRESS", result.compressedCount, result.bytesSaved)
            }
            val msg = if (isRu) {
                "Сжато: ${result.compressedCount}, сэкономлено ${Formatters.formatBytes(result.bytesSaved)}"
            } else {
                "Compressed ${result.compressedCount}, saved ${Formatters.formatBytes(result.bytesSaved)}"
            }
            _internal.update {
                it.copy(mediaCompressBusy = false, mediaCompressStatus = msg, mediaCompressProgress = 1f)
            }
            _events.emit(UiEvent.ShowMessage(msg))
            refreshPermissionsAndStorage()
        }
    }

    private suspend fun emitCleanToast(items: Int, bytes: Long) {
        val isRu = stringsFor(uiState.value.preferences.language).isRussian
        val msg = if (isRu) {
            "Удалено объектов: $items (${Formatters.formatBytes(bytes)})"
        } else {
            "Removed $items items (${Formatters.formatBytes(bytes)})"
        }
        _events.emit(UiEvent.ShowMessage(msg))
    }

    private suspend fun emitScanToast(toolName: String, count: Int, bytes: Long) {
        val isRu = stringsFor(uiState.value.preferences.language).isRussian
        val msg = if (isRu) {
            "$toolName: найдено $count (${Formatters.formatBytes(bytes)})"
        } else {
            "$toolName: found $count (${Formatters.formatBytes(bytes)})"
        }
        _events.emit(UiEvent.ShowMessage(msg))
    }

    // Photo Swipe Sessions (Tinder-style photo cleaner — deletes only at end of session!)
    fun loadPhotoBuckets() {
        viewModelScope.launch {
            val buckets = runCatching { container.photoSwipeEngine.loadBuckets() }.getOrDefault(emptyList())
            _internal.update { it.copy(photoBuckets = buckets) }
        }
    }

    fun setPhotoSortMode(mode: PhotoSortMode) {
        _internal.update { it.copy(photoSortMode = mode) }
        val currentQueue = _internal.value.activePhotoQueue
        if (currentQueue.size > 1) {
            viewModelScope.launch {
                val sorted = container.photoSwipeEngine.sortPhotos(currentQueue, mode)
                _internal.update { it.copy(activePhotoQueue = sorted) }
            }
        }
    }

    fun createPhotoSession(name: String, folderFilter: String) {
        viewModelScope.launch {
            _internal.update { it.copy(photoSwipeLoading = true) }
            val rawPhotos = runCatching {
                container.photoSwipeEngine.loadPhotos(folderFilter = folderFilter, customUrisCsv = "")
            }.getOrDefault(emptyList())
            val photos = container.photoSwipeEngine.sortPhotos(rawPhotos, _internal.value.photoSortMode)
            val sessionId = container.repository.createPhotoSession(
                name = name,
                folderFilter = folderFilter,
                totalPhotos = photos.size,
            )
            val session = container.repository.getPhotoSession(sessionId)
            _internal.update {
                it.copy(
                    photoSwipeLoading = false,
                    activePhotoSession = session,
                    activePhotoQueue = photos,
                    activePhotoDecisions = emptyList(),
                    activePhotoLastSwiped = null,
                    photoSwipeReviewMode = false,
                )
            }
        }
    }

    fun createPhotoSessionFromUris(name: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _internal.update { it.copy(photoSwipeLoading = true) }
            val uriStrings = uris.map { it.toString() }
            val rawPhotos = runCatching {
                container.photoSwipeEngine.resolvePickedUris(uriStrings)
            }.getOrDefault(emptyList())
            val photos = container.photoSwipeEngine.sortPhotos(rawPhotos, _internal.value.photoSortMode)
            val sessionId = container.repository.createPhotoSession(
                name = name,
                folderFilter = PhotoSwipeEngine.PICKED_FILTER,
                totalPhotos = photos.size,
                customUrisCsv = uriStrings.joinToString("\n"),
            )
            val session = container.repository.getPhotoSession(sessionId)
            _internal.update {
                it.copy(
                    photoSwipeLoading = false,
                    activePhotoSession = session,
                    activePhotoQueue = photos,
                    activePhotoDecisions = emptyList(),
                    activePhotoLastSwiped = null,
                    photoSwipeReviewMode = false,
                )
            }
        }
    }

    fun openPhotoSession(sessionId: Long) {
        viewModelScope.launch {
            _internal.update { it.copy(photoSwipeLoading = true) }
            val session = container.repository.getPhotoSession(sessionId)
            if (session == null) {
                _internal.update { it.copy(photoSwipeLoading = false) }
                return@launch
            }
            val decisions = container.repository.getPhotoDecisions(sessionId)
            val decidedUris = decisions.map { it.mediaUri }.toSet()
            val allPhotos = runCatching {
                container.photoSwipeEngine.loadPhotos(session.folderFilter, session.customUrisCsv)
            }.getOrDefault(emptyList())
            val remaining = container.photoSwipeEngine.sortPhotos(
                allPhotos.filterNot { it.uriString in decidedUris },
                _internal.value.photoSortMode,
            )
            val totalCount = maxOf(allPhotos.size, decisions.size)
            val deleteList = decisions.filter { it.decision == PhotoDecisionType.DELETE.name }
            val keepList = decisions.filter { it.decision == PhotoDecisionType.KEEP.name }
            val status = when {
                session.status == "COMPLETED" -> "COMPLETED"
                remaining.isEmpty() && deleteList.isNotEmpty() -> "REVIEW"
                else -> "ACTIVE"
            }
            container.repository.updatePhotoSessionStats(
                sessionId = sessionId,
                totalPhotos = totalCount,
                reviewedCount = decisions.size,
                markedDeleteCount = deleteList.size,
                markedKeepCount = keepList.size,
                estimatedBytesToFree = deleteList.sumOf { it.sizeBytes },
                status = status,
            )
            val updated = container.repository.getPhotoSession(sessionId)
            _internal.update {
                it.copy(
                    photoSwipeLoading = false,
                    activePhotoSession = updated,
                    activePhotoQueue = remaining,
                    activePhotoDecisions = decisions,
                    activePhotoLastSwiped = null,
                    photoSwipeReviewMode = remaining.isEmpty() && deleteList.isNotEmpty(),
                )
            }
        }
    }

    fun closePhotoSession() {
        _internal.update {
            it.copy(
                activePhotoSession = null,
                activePhotoQueue = emptyList(),
                activePhotoDecisions = emptyList(),
                activePhotoLastSwiped = null,
                photoSwipeReviewMode = false,
            )
        }
        loadPhotoBuckets()
    }

    fun setPhotoSwipeReviewMode(enabled: Boolean) {
        _internal.update { it.copy(photoSwipeReviewMode = enabled) }
    }

    fun swipePhoto(item: PhotoSwipeItem, decision: PhotoDecisionType) {
        val session = _internal.value.activePhotoSession ?: return
        viewModelScope.launch {
            container.repository.recordPhotoDecision(
                sessionId = session.id,
                mediaUri = item.uriString,
                displayName = item.displayName,
                sizeBytes = item.sizeBytes,
                dateModified = item.dateModifiedSeconds,
                bucketName = item.bucketName,
                decision = decision.name,
            )
            val newDecisions = container.repository.getPhotoDecisions(session.id)
            val newQueue = _internal.value.activePhotoQueue.filterNot { it.uriString == item.uriString }
            val deleteList = newDecisions.filter { it.decision == PhotoDecisionType.DELETE.name }
            val keepList = newDecisions.filter { it.decision == PhotoDecisionType.KEEP.name }
            val totalPhotos = maxOf(session.totalPhotos, newDecisions.size + newQueue.size)
            val newStatus = if (newQueue.isEmpty() && deleteList.isNotEmpty()) "REVIEW" else "ACTIVE"
            container.repository.updatePhotoSessionStats(
                sessionId = session.id,
                totalPhotos = totalPhotos,
                reviewedCount = newDecisions.size,
                markedDeleteCount = deleteList.size,
                markedKeepCount = keepList.size,
                estimatedBytesToFree = deleteList.sumOf { it.sizeBytes },
                status = newStatus,
            )
            val updatedSession = container.repository.getPhotoSession(session.id)
            _internal.update {
                it.copy(
                    activePhotoSession = updatedSession,
                    activePhotoQueue = newQueue,
                    activePhotoDecisions = newDecisions,
                    activePhotoLastSwiped = item,
                    photoSwipeReviewMode = newQueue.isEmpty() && deleteList.isNotEmpty(),
                )
            }
        }
    }

    fun undoLastSwipe() {
        val session = _internal.value.activePhotoSession ?: return
        val last = _internal.value.activePhotoLastSwiped ?: return
        viewModelScope.launch {
            container.repository.deletePhotoDecision(session.id, last.uriString)
            val newDecisions = container.repository.getPhotoDecisions(session.id)
            val newQueue = listOf(last) + _internal.value.activePhotoQueue.filterNot { it.uriString == last.uriString }
            val deleteList = newDecisions.filter { it.decision == PhotoDecisionType.DELETE.name }
            val keepList = newDecisions.filter { it.decision == PhotoDecisionType.KEEP.name }
            container.repository.updatePhotoSessionStats(
                sessionId = session.id,
                totalPhotos = maxOf(session.totalPhotos, newDecisions.size + newQueue.size),
                reviewedCount = newDecisions.size,
                markedDeleteCount = deleteList.size,
                markedKeepCount = keepList.size,
                estimatedBytesToFree = deleteList.sumOf { it.sizeBytes },
                status = "ACTIVE",
            )
            val updatedSession = container.repository.getPhotoSession(session.id)
            _internal.update {
                it.copy(
                    activePhotoSession = updatedSession,
                    activePhotoQueue = newQueue,
                    activePhotoDecisions = newDecisions,
                    activePhotoLastSwiped = null,
                    photoSwipeReviewMode = false,
                )
            }
        }
    }

    fun unmarkPhotoFromDelete(decision: PhotoSwipeDecisionEntity) {
        val session = _internal.value.activePhotoSession ?: return
        viewModelScope.launch {
            container.repository.recordPhotoDecision(
                sessionId = session.id,
                mediaUri = decision.mediaUri,
                displayName = decision.displayName,
                sizeBytes = decision.sizeBytes,
                dateModified = decision.dateModified,
                bucketName = decision.bucketName,
                decision = PhotoDecisionType.KEEP.name,
            )
            val newDecisions = container.repository.getPhotoDecisions(session.id)
            val deleteList = newDecisions.filter { it.decision == PhotoDecisionType.DELETE.name }
            val keepList = newDecisions.filter { it.decision == PhotoDecisionType.KEEP.name }
            container.repository.updatePhotoSessionStats(
                sessionId = session.id,
                totalPhotos = session.totalPhotos,
                reviewedCount = newDecisions.size,
                markedDeleteCount = deleteList.size,
                markedKeepCount = keepList.size,
                estimatedBytesToFree = deleteList.sumOf { it.sizeBytes },
                status = if (deleteList.isEmpty() && _internal.value.activePhotoQueue.isEmpty()) "COMPLETED" else session.status,
            )
            val updatedSession = container.repository.getPhotoSession(session.id)
            _internal.update {
                it.copy(
                    activePhotoSession = updatedSession,
                    activePhotoDecisions = newDecisions,
                )
            }
        }
    }

    fun commitPhotoSessionDeletion() {
        val session = _internal.value.activePhotoSession ?: return
        val toDelete = _internal.value.activePhotoDecisions
            .filter { it.decision == PhotoDecisionType.DELETE.name }
        if (toDelete.isEmpty()) {
            closePhotoSession()
            return
        }
        viewModelScope.launch {
            val payload = toDelete.map { it.mediaUri to it.sizeBytes }
            pendingPhotoDeleteItems = payload
            when (val res = container.photoSwipeEngine.prepareOrExecuteBatchDelete(payload)) {
                is PhotoBatchDeleteResult.NeedsConfirmation -> {
                    _events.emit(UiEvent.LaunchIntentSender(res.intentSender))
                }
                is PhotoBatchDeleteResult.Completed -> {
                    finalizePhotoSessionDeletion(session.id, res.deletedCount, res.freedBytes)
                }
                is PhotoBatchDeleteResult.Error -> {
                    pendingPhotoDeleteItems = emptyList()
                    _events.emit(UiEvent.ShowMessage(res.message))
                }
            }
        }
    }

    fun finishPhotoDeletionResult(approved: Boolean) {
        val session = _internal.value.activePhotoSession
        val items = pendingPhotoDeleteItems
        pendingPhotoDeleteItems = emptyList()
        if (!approved || session == null) return
        viewModelScope.launch {
            finalizePhotoSessionDeletion(session.id, items.size, items.sumOf { it.second })
        }
    }

    private suspend fun finalizePhotoSessionDeletion(sessionId: Long, count: Int, freedBytes: Long) {
        if (count > 0) {
            container.repository.recordClean("PHOTO_SWIPE", count, freedBytes)
        }
        val decisions = container.repository.getPhotoDecisions(sessionId)
        for (d in decisions.filter { it.decision == PhotoDecisionType.DELETE.name }) {
            container.repository.deletePhotoDecision(sessionId, d.mediaUri)
        }
        val remainingDecisions = container.repository.getPhotoDecisions(sessionId)
        val newStatus = if (_internal.value.activePhotoQueue.isEmpty()) "COMPLETED" else "ACTIVE"
        container.repository.updatePhotoSessionStats(
            sessionId = sessionId,
            totalPhotos = remainingDecisions.size + _internal.value.activePhotoQueue.size,
            reviewedCount = remainingDecisions.size,
            markedDeleteCount = 0,
            markedKeepCount = remainingDecisions.size,
            estimatedBytesToFree = 0L,
            status = newStatus,
        )
        refreshPermissionsAndStorage()
        loadPhotoBuckets()
        emitCleanToast(count, freedBytes)
        val updatedSession = container.repository.getPhotoSession(sessionId)
        _internal.update {
            it.copy(
                activePhotoSession = if (newStatus == "COMPLETED") null else updatedSession,
                activePhotoDecisions = remainingDecisions,
                photoSwipeReviewMode = false,
            )
        }
    }

    fun deletePhotoSession(sessionId: Long) {
        viewModelScope.launch {
            container.repository.deletePhotoSession(sessionId)
            if (_internal.value.activePhotoSession?.id == sessionId) {
                closePhotoSession()
            }
        }
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(application, container) as T
        }
    }
}

private data class Penta<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E,
)
