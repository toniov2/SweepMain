package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clipToBounds
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ToolId
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.MainViewModel
import com.example.ui.UiEvent
import com.example.ui.components.CacheCleaningBlockingOverlay
import com.example.ui.components.ExpressiveMorphIconButton
import com.example.ui.components.PermissionsSetupSheet
import com.example.ui.screens.AppsHubScreen
import com.example.ui.screens.AppsSubTab
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MediaCompressorScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.PhotoSwipeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsSection
import com.example.ui.screens.StorageAnalyzerScreen
import com.example.ui.screens.cleaners.CleanerSubTab
import com.example.ui.screens.cleaners.CleanersHubScreen
import com.example.ui.theme.SweepMaidTheme

enum class AppNavDestination {
    DASHBOARD,
    CLEANERS,
    PHOTOS,
    APPS,
    ANALYZER,
    COMPRESSOR,
    SETTINGS,
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as SweepMaidApp
        MainViewModel.Factory(app, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val strings = remember(state.preferences.language) {
                stringsFor(state.preferences.language)
            }

            SweepMaidTheme(
                themeMode = state.preferences.themeMode,
                dynamicColor = state.preferences.dynamicColor,
            ) {
                CompositionLocalProvider(LocalAppStrings provides strings) {
                    SweepMaidRoot(viewModel = viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SweepMaidRoot(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val app = context.applicationContext as SweepMaidApp
    val permissionHelper = app.container.permissionHelper

    var currentDestination by rememberSaveable { mutableStateOf(AppNavDestination.DASHBOARD) }
    var subBackStack by rememberSaveable { mutableStateOf(listOf<AppNavDestination>()) }
    var navigatingForward by remember { mutableStateOf(true) }
    var settingsSection by rememberSaveable { mutableStateOf(SettingsSection.HUB) }
    var cleanerSubTab by rememberSaveable { mutableStateOf(CleanerSubTab.CORPSE_FINDER) }
    var appsSubTab by rememberSaveable { mutableStateOf(AppsSubTab.APP_CONTROL) }
    var showSetupSheet by remember { mutableStateOf(false) }
    var pendingPickSessionName by remember { mutableStateOf("Выбранные фото") }

    val openTab: (AppNavDestination) -> Unit = { target ->
        if (target == AppNavDestination.APPS) viewModel.ensureAppsLoaded()
        if (target == AppNavDestination.ANALYZER) viewModel.ensureAnalyzerLoaded()
        if (target != currentDestination || subBackStack.isNotEmpty()) {
            navigatingForward = target.ordinal >= currentDestination.ordinal
            subBackStack = emptyList()
            if (target != AppNavDestination.SETTINGS) settingsSection = SettingsSection.HUB
            currentDestination = target
        }
    }

    val pushSubScreen: (AppNavDestination) -> Unit = { target ->
        if (target != currentDestination) {
            navigatingForward = true
            subBackStack = (subBackStack.filterNot { it == target } + currentDestination).takeLast(6)
            currentDestination = target
        }
    }

    val popBack: () -> Unit = {
        when {
            currentDestination == AppNavDestination.SETTINGS && settingsSection != SettingsSection.HUB -> {
                settingsSection = SettingsSection.HUB
            }
            subBackStack.isNotEmpty() -> {
                navigatingForward = false
                val prev = subBackStack.last()
                subBackStack = subBackStack.dropLast(1)
                if (currentDestination == AppNavDestination.SETTINGS) {
                    settingsSection = SettingsSection.HUB
                }
                currentDestination = if (prev == currentDestination) AppNavDestination.DASHBOARD else prev
            }
            currentDestination != AppNavDestination.DASHBOARD -> {
                navigatingForward = false
                settingsSection = SettingsSection.HUB
                currentDestination = AppNavDestination.DASHBOARD
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            viewModel.handleSafTreeGranted(uri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 100),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.createPhotoSessionFromUris(pendingPickSessionName, uris)
        }
    }

    val photoDeleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.finishPhotoDeletionResult(result.resultCode == android.app.Activity.RESULT_OK)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importBackup(uri)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.setSchedulerNotify(granted)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndStorage(deepRefresh = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.LaunchIntent -> runCatching {
                    context.startActivity(event.intent)
                }
                is UiEvent.LaunchIntentSender -> runCatching {
                    photoDeleteRequestLauncher.launch(IntentSenderRequest.Builder(event.intentSender).build())
                }
            }
        }
    }

    // Wait briefly until DataStore loads onboarding flag to avoid flickering
    if (!state.preferencesLoaded) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    // First-Launch Welcome & Permissions Onboarding Wizard
    if (!state.preferences.onboardingCompleted) {
        OnboardingWizardScreen(
            status = state.permissionStatus,
            currentLanguage = state.preferences.language,
            onLanguageChange = viewModel::setLanguage,
            onGrantAllFiles = {
                runCatching { context.startActivity(permissionHelper.createAllFilesAccessIntent()) }
            },
            onGrantOverlay = {
                runCatching { context.startActivity(permissionHelper.createOverlaySettingsIntent()) }
            },
            onGrantUsageStats = {
                runCatching { context.startActivity(permissionHelper.createUsageAccessIntent()) }
            },
            onGrantAccessibility = {
                runCatching { context.startActivity(permissionHelper.createAccessibilitySettingsIntent()) }
            },
            onRequestShizuku = viewModel::requestShizukuPermission,
            onOpenShizukuApp = viewModel::openShizukuApp,
            onAddSafFolder = { safLauncher.launch(null) },
            onRemoveSafFolder = { uri -> viewModel.releaseSafTree(uri) },
            onFinish = viewModel::completeOnboarding,
        )
        return
    }

    BackHandler(enabled = currentDestination != AppNavDestination.DASHBOARD) {
        popBack()
    }

    if (showSetupSheet) {
        PermissionsSetupSheet(
            status = state.permissionStatus,
            onDismiss = { showSetupSheet = false },
            onGrantAllFiles = {
                runCatching { context.startActivity(permissionHelper.createAllFilesAccessIntent()) }
            },
            onGrantOverlay = {
                runCatching { context.startActivity(permissionHelper.createOverlaySettingsIntent()) }
            },
            onGrantUsageStats = {
                runCatching { context.startActivity(permissionHelper.createUsageAccessIntent()) }
            },
            onGrantAccessibility = {
                runCatching { context.startActivity(permissionHelper.createAccessibilitySettingsIntent()) }
            },
            onRequestShizuku = viewModel::requestShizukuPermission,
            onOpenShizukuApp = viewModel::openShizukuApp,
            onProbeRoot = viewModel::probeRootAccess,
            onTestShizuku = viewModel::testShizuku,
            shizukuTestOutput = state.shizukuTestOutput,
            shizukuTesting = state.shizukuTesting,
            onAddSafFolder = { safLauncher.launch(null) },
            onRemoveSafFolder = { uri -> viewModel.releaseSafTree(uri) },
        )
    }

    val navItems = listOf(
        NavItem(
            destination = AppNavDestination.DASHBOARD,
            label = strings.navDashboard,
            selectedIcon = Icons.Filled.Dashboard,
            unselectedIcon = Icons.Outlined.Dashboard,
            testTag = "nav_dashboard",
        ),
        NavItem(
            destination = AppNavDestination.CLEANERS,
            label = strings.navCleaners,
            selectedIcon = Icons.Filled.CleaningServices,
            unselectedIcon = Icons.Outlined.CleaningServices,
            testTag = "nav_cleaners",
        ),
        NavItem(
            destination = AppNavDestination.PHOTOS,
            label = strings.navPhotos,
            selectedIcon = Icons.Filled.Style,
            unselectedIcon = Icons.Outlined.Style,
            testTag = "nav_photos",
        ),
        NavItem(
            destination = AppNavDestination.APPS,
            label = strings.navApps,
            selectedIcon = Icons.Filled.Apps,
            unselectedIcon = Icons.Outlined.Apps,
            testTag = "nav_apps",
        ),
        NavItem(
            destination = AppNavDestination.ANALYZER,
            label = strings.navAnalyzer,
            selectedIcon = Icons.Filled.PieChart,
            unselectedIcon = Icons.Outlined.PieChart,
            testTag = "nav_analyzer",
        ),
    )

    val isInSettings = currentDestination == AppNavDestination.SETTINGS
    val isInSubScreen = isInSettings || currentDestination == AppNavDestination.COMPRESSOR

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        if (isInSubScreen) {
                            ExpressiveMorphIconButton(
                                onClick = popBack,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .testTag("topbar_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = strings.onboardingBack,
                                )
                            }
                        }
                    },
                    title = {
                        val titleText = when (currentDestination) {
                            AppNavDestination.DASHBOARD -> strings.appTitle
                            AppNavDestination.CLEANERS -> strings.navCleaners
                            AppNavDestination.PHOTOS -> strings.photoSwipeTitle
                            AppNavDestination.APPS -> strings.navApps
                            AppNavDestination.ANALYZER -> strings.analyzerTitle
                            AppNavDestination.COMPRESSOR -> if (strings.isRussian) "Сжатие медиа" else "Media Compression"
                            AppNavDestination.SETTINGS -> when (settingsSection) {
                                SettingsSection.HUB -> strings.settingsTitle
                                SettingsSection.GENERAL -> if (strings.isRussian) "Общее" else "General"
                                SettingsSection.CORPSE -> strings.corpseTitle
                                SettingsSection.SYSTEM -> strings.systemTitle
                                SettingsSection.APP_CLEANER -> strings.appCleanerTitle
                                SettingsSection.DEDUP -> strings.dedupTitle
                                SettingsSection.SCHEDULER -> if (strings.isRussian) "Планировщик" else "Scheduler"
                                SettingsSection.ABOUT -> if (strings.isRussian) "О программе" else "About"
                            }
                        }
                        val isBrand = currentDestination == AppNavDestination.DASHBOARD
                        Text(
                            text = titleText,
                            style = if (isBrand) {
                                MaterialTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.8).sp,
                                )
                            } else {
                                MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        ExpressiveMorphIconButton(
                            onClick = { showSetupSheet = true },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("topbar_setup_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = strings.setupTitle,
                            )
                        }
                        if (!isInSettings) {
                            Spacer(Modifier.width(8.dp))
                            ExpressiveMorphIconButton(
                                onClick = {
                                    settingsSection = SettingsSection.HUB
                                    pushSubScreen(AppNavDestination.SETTINGS)
                                },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .testTag("topbar_settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = strings.settingsTitle,
                                )
                            }
                        } else {
                            Spacer(Modifier.width(10.dp))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                if (!useRail && !isInSubScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp,
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination == item.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { openTab(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        fontSize = 10.5.sp,
                                        letterSpacing = (-0.15).sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            val selected = currentDestination == item.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { openTab(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = currentDestination,
                    transitionSpec = {
                        val isSubTransition =
                            targetState == AppNavDestination.SETTINGS ||
                                targetState == AppNavDestination.COMPRESSOR ||
                                initialState == AppNavDestination.SETTINGS ||
                                initialState == AppNavDestination.COMPRESSOR
                        val forward = navigatingForward
                        if (isSubTransition) {
                            val enter = slideInHorizontally(
                                tween(240, easing = FastOutSlowInEasing),
                            ) { w -> if (forward) w / 4 else -w / 4 } +
                                scaleIn(
                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                    initialScale = if (forward) 0.96f else 1.03f,
                                ) +
                                fadeIn(tween(200))
                            val exit = slideOutHorizontally(
                                tween(200, easing = FastOutSlowInEasing),
                            ) { w -> if (forward) -w / 6 else w / 4 } +
                                scaleOut(
                                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                                    targetScale = if (forward) 0.97f else 0.95f,
                                ) +
                                fadeOut(tween(150))
                            (enter togetherWith exit) using SizeTransform(clip = true)
                        } else {
                            val enter = slideInHorizontally(tween(210, easing = FastOutSlowInEasing)) { w ->
                                if (forward) w / 8 else -w / 8
                            } + fadeIn(tween(190))
                            val exit = slideOutHorizontally(tween(170, easing = FastOutSlowInEasing)) { w ->
                                if (forward) -w / 8 else w / 8
                            } + fadeOut(tween(140))
                            (enter togetherWith exit) using SizeTransform(clip = true)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds(),
                    label = "main_nav",
                ) { dest ->
                    when (dest) {
                        AppNavDestination.DASHBOARD -> DashboardScreen(
                            state = state,
                            onScanAll = viewModel::scanAll,
                            onCleanAll = viewModel::cleanAllScanned,
                            onOpenSetup = { showSetupSheet = true },
                            onOpenTool = { toolId ->
                                when (toolId) {
                                    ToolId.CORPSE_FINDER -> {
                                        cleanerSubTab = CleanerSubTab.CORPSE_FINDER
                                        openTab(AppNavDestination.CLEANERS)
                                    }
                                    ToolId.SYSTEM_CLEANER -> {
                                        cleanerSubTab = CleanerSubTab.SYSTEM_CLEANER
                                        openTab(AppNavDestination.CLEANERS)
                                    }
                                    ToolId.APP_CLEANER -> {
                                        cleanerSubTab = CleanerSubTab.APP_CLEANER
                                        openTab(AppNavDestination.CLEANERS)
                                    }
                                    ToolId.DEDUPLICATOR -> {
                                        cleanerSubTab = CleanerSubTab.DEDUPLICATOR
                                        openTab(AppNavDestination.CLEANERS)
                                    }
                                    ToolId.APP_CONTROL -> {
                                        appsSubTab = AppsSubTab.APP_CONTROL
                                        viewModel.ensureAppsLoaded()
                                        openTab(AppNavDestination.APPS)
                                    }
                                    ToolId.APK_EXTRACTOR -> {
                                        appsSubTab = AppsSubTab.APK_EXTRACTOR
                                        viewModel.ensureAppsLoaded()
                                        viewModel.loadExtractedApks()
                                        openTab(AppNavDestination.APPS)
                                    }
                                    ToolId.MEDIA_COMPRESSOR -> pushSubScreen(AppNavDestination.COMPRESSOR)
                                    ToolId.STORAGE_ANALYZER -> openTab(AppNavDestination.ANALYZER)
                                }
                            },
                            onQuickScanTool = { toolId ->
                                when (toolId) {
                                    ToolId.CORPSE_FINDER -> viewModel.scanCorpseFinder()
                                    ToolId.SYSTEM_CLEANER -> viewModel.scanSystemCleaner()
                                    ToolId.APP_CLEANER -> viewModel.scanAppCleaner()
                                    ToolId.DEDUPLICATOR -> viewModel.scanDeduplicator()
                                    else -> Unit
                                }
                            },
                        )

                        AppNavDestination.CLEANERS -> CleanersHubScreen(
                            selectedTab = cleanerSubTab,
                            onSelectTab = { cleanerSubTab = it },
                            state = state,
                            viewModel = viewModel,
                            onOpenSetup = { showSetupSheet = true },
                        )

                        AppNavDestination.PHOTOS -> PhotoSwipeScreen(
                            state = state,
                            onCreateSession = viewModel::createPhotoSession,
                            onPickPhotosForNewSession = { label ->
                                pendingPickSessionName = label
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            onOpenSession = viewModel::openPhotoSession,
                            onCloseSession = viewModel::closePhotoSession,
                            onSwipePhoto = viewModel::swipePhoto,
                            onUndoSwipe = viewModel::undoLastSwipe,
                            onSortModeChange = viewModel::setPhotoSortMode,
                            onToggleReviewMode = viewModel::setPhotoSwipeReviewMode,
                            onUnmarkDelete = viewModel::unmarkPhotoFromDelete,
                            onCommitDeletion = viewModel::commitPhotoSessionDeletion,
                            onDeleteSession = viewModel::deletePhotoSession,
                            onRefreshBuckets = viewModel::loadPhotoBuckets,
                        )

                        AppNavDestination.APPS -> AppsHubScreen(
                            selectedTab = appsSubTab,
                            onSelectTab = { appsSubTab = it },
                            state = state,
                            viewModel = viewModel,
                        )

                        AppNavDestination.ANALYZER -> StorageAnalyzerScreen(
                            state = state,
                            onNavigateRoot = viewModel::navigateAnalyzerRoot,
                            onOpenSafRoot = viewModel::openSafAnalyzerRoot,
                            onOpenMediaCategory = viewModel::openAnalyzerMediaCategory,
                            onOpenEntry = viewModel::openAnalyzerEntry,
                            onNavigateCrumb = { idx -> viewModel.navigateAnalyzerUp(idx) },
                            onNavigateUp = { viewModel.navigateAnalyzerUp(null) },
                            onDeleteEntry = viewModel::deleteAnalyzerEntry,
                            onAddSafFolder = { safLauncher.launch(null) },
                            onRemoveSafFolder = { uri -> viewModel.releaseSafTree(uri) },
                            onRefreshAnalyzer = viewModel::refreshPermissionsAndStorage,
                            onOpenSetup = { showSetupSheet = true },
                        )

                        AppNavDestination.COMPRESSOR -> MediaCompressorScreen(
                            candidates = state.mediaCompressCandidates,
                            isBusy = state.mediaCompressBusy,
                            statusText = state.mediaCompressStatus,
                            progressFraction = state.mediaCompressProgress,
                            preserveExif = state.preferences.preserveExifOnCompress,
                            previewResult = state.compressPreview,
                            onTogglePreserveExif = viewModel::setPreserveExifOnCompress,
                            onScan = { minAgeDays, includeVideos ->
                                viewModel.scanMediaForCompression(minAgeDays, includeVideos)
                            },
                            onToggleItem = viewModel::toggleMediaCompressCandidate,
                            onSelectAll = viewModel::setAllMediaCompressSelected,
                            onPreviewItem = viewModel::previewCompressCandidate,
                            onDismissPreview = viewModel::dismissCompressPreview,
                            onCompress = viewModel::compressSelectedMedia,
                        )

                        AppNavDestination.SETTINGS -> SettingsScreen(
                            state = state,
                            activeSection = settingsSection,
                            onSectionChange = { settingsSection = it },
                            onOpenSetup = { showSetupSheet = true },
                            onRerunOnboarding = viewModel::rerunOnboarding,
                            onOpenMediaCompressor = { pushSubScreen(AppNavDestination.COMPRESSOR) },
                            onThemeModeChange = viewModel::setThemeMode,
                            onDynamicColorChange = viewModel::setDynamicColor,
                            onLanguageChange = viewModel::setLanguage,
                            onOsProfileChange = viewModel::setOsProfile,
                            onScanDepthChange = viewModel::setScanDepth,
                            onAcsSpeedProfileChange = viewModel::setAcsSpeedProfile,
                            onShowFilePreviewsChange = viewModel::setShowFilePreviews,
                            onOneTapCleanChange = viewModel::setOneTapCleanMode,
                            onAutoShowSummaryChange = viewModel::setAutoShowSummary,
                            onDebugModeChange = viewModel::setDebugMode,
                            onCorpseKeepWorthyChange = viewModel::setCorpseKeepWorthy,
                            onCorpseCommonNamesChange = viewModel::setCorpseCommonNames,
                            onIncludeSysInCleanerChange = viewModel::setIncludeSysInCleaner,
                            onProtectSystemPackagesChange = viewModel::setProtectSystemPackages,
                            onForceStopBeforeCleanChange = viewModel::setForceStopBeforeClean,
                            onMinAppCacheKbChange = viewModel::setMinAppCacheKb,
                            onSkipHiddenChange = viewModel::setSkipHidden,
                            onMinDupSizeChange = viewModel::setMinDupSizeKb,
                            onDeepHashVerificationChange = viewModel::setDeepHashVerification,
                            onDuplicateSimilarityModeChange = viewModel::setDuplicateSimilarityMode,
                            onSimilarityThresholdChange = viewModel::setSimilarityThreshold,
                            onAllowDeleteAllDupChange = viewModel::setAllowDeleteAllDup,
                            onDuplicateKeepStrategyChange = viewModel::setDuplicateKeepStrategy,
                            onConfirmDeleteChange = viewModel::setConfirmBeforeDelete,
                            onShowOverlayChange = viewModel::setShowOverlay,
                            onPreferShizukuChange = viewModel::setPreferShizuku,
                            onPreferRootChange = viewModel::setPreferRoot,
                            onSchedulerEnabledChange = viewModel::setSchedulerEnabled,
                            onSchedulerIntervalChange = viewModel::setSchedulerIntervalHours,
                            onSchedulerChargingChange = viewModel::setSchedulerRequiresCharging,
                            onSchedulerNotifyChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= 33) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.setSchedulerNotify(true)
                                    } else {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    viewModel.setSchedulerNotify(enabled)
                                }
                            },
                            onRunScheduledNow = viewModel::runScheduledCleanNow,
                            onExportBackup = {
                                exportBackupLauncher.launch("sweepmaid-backup.json")
                            },
                            onImportBackup = {
                                importBackupLauncher.launch(arrayOf("application/json"))
                            },
                            onToggleBuiltInFilter = viewModel::toggleBuiltInFilter,
                            onAddExclusion = { pattern, type -> viewModel.addExclusion(pattern, type) },
                            onRemoveExclusion = viewModel::removeExclusion,
                            onClearHistory = viewModel::clearHistory,
                            onResetSettings = viewModel::resetSettingsToDefaults,
                        )
                    }
                }
            }
        }

        val isAcsActive = state.automationState.isActive
        val showBlockingLock = state.isCleaningAppCaches || isAcsActive
        AnimatedVisibility(
            visible = showBlockingLock,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
        ) {
            val badge = if (isAcsActive) {
                val acs = state.automationState
                "SweepMaid • ${acs.currentIndex + 1}/${acs.queue.size.coerceAtLeast(1)} (✓${acs.clearedClicks})"
            } else {
                state.cleaningOverlayBadge
            }
            val sub = if (isAcsActive) {
                val acs = state.automationState
                acs.lastLog.ifBlank { acs.currentPackage ?: "" }
            } else {
                state.cleaningOverlaySubtitle
            }
            val progressVal = if (isAcsActive) {
                val total = state.automationState.queue.size.coerceAtLeast(1)
                (state.automationState.currentIndex + 1).toFloat() / total.toFloat()
            } else {
                state.cleaningOverlayProgress
            }
            CacheCleaningBlockingOverlay(
                isRussian = strings.isRussian,
                badgeText = badge,
                subtitleText = sub,
                progress = progressVal,
                onCancel = viewModel::cancelCacheCleaning,
                onSkip = if (isAcsActive) viewModel::skipCurrentAcsApp else null,
            )
        }
    }
}

private data class NavItem(
    val destination: AppNavDestination,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)
