package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.prefs.AcsSpeedProfile
import com.example.data.prefs.AppLanguage
import com.example.data.prefs.DuplicateKeepStrategy
import com.example.data.prefs.OsAutomationProfile
import com.example.data.prefs.ScanDepth
import com.example.data.prefs.ThemeMode
import com.example.i18n.AppStrings
import com.example.i18n.LocalAppStrings
import com.example.service.OsProfileResolver
import com.example.ui.MainUiState
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphChip
import com.example.ui.components.ExpressiveMorphTonalButton
import com.example.ui.components.ExpressiveSectionHeader
import com.example.ui.components.ExpressiveSegmentedPillRow
import com.example.ui.components.ExpressiveSlider
import com.example.ui.components.ExpressiveSwitch
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusCoral
import com.example.util.Formatters

enum class SettingsSection {
    HUB,
    GENERAL,
    CORPSE,
    SYSTEM,
    APP_CLEANER,
    DEDUP,
    SCHEDULER,
    ABOUT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    activeSection: SettingsSection,
    onSectionChange: (SettingsSection) -> Unit,
    onOpenSetup: () -> Unit,
    onRerunOnboarding: () -> Unit,
    onOpenMediaCompressor: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onOsProfileChange: (OsAutomationProfile) -> Unit,
    onScanDepthChange: (ScanDepth) -> Unit,
    onAcsSpeedProfileChange: (AcsSpeedProfile) -> Unit,
    onShowFilePreviewsChange: (Boolean) -> Unit,
    onOneTapCleanChange: (Boolean) -> Unit,
    onAutoShowSummaryChange: (Boolean) -> Unit,
    onDebugModeChange: (Boolean) -> Unit,
    onCorpseKeepWorthyChange: (Boolean) -> Unit,
    onCorpseCommonNamesChange: (Boolean) -> Unit,
    onIncludeSysInCleanerChange: (Boolean) -> Unit,
    onProtectSystemPackagesChange: (Boolean) -> Unit,
    onForceStopBeforeCleanChange: (Boolean) -> Unit,
    onMinAppCacheKbChange: (Int) -> Unit,
    onSkipHiddenChange: (Boolean) -> Unit,
    onMinDupSizeChange: (Int) -> Unit,
    onDeepHashVerificationChange: (Boolean) -> Unit,
    onDuplicateSimilarityModeChange: (Boolean) -> Unit,
    onSimilarityThresholdChange: (Int) -> Unit,
    onAllowDeleteAllDupChange: (Boolean) -> Unit,
    onDuplicateKeepStrategyChange: (DuplicateKeepStrategy) -> Unit,
    onConfirmDeleteChange: (Boolean) -> Unit,
    onShowOverlayChange: (Boolean) -> Unit,
    onPreferShizukuChange: (Boolean) -> Unit,
    onPreferRootChange: (Boolean) -> Unit,
    onSchedulerEnabledChange: (Boolean) -> Unit,
    onSchedulerIntervalChange: (Int) -> Unit,
    onSchedulerChargingChange: (Boolean) -> Unit,
    onSchedulerNotifyChange: (Boolean) -> Unit,
    onRunScheduledNow: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onToggleBuiltInFilter: (String, Boolean) -> Unit,
    onAddExclusion: (String, String) -> Unit,
    onRemoveExclusion: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onResetSettings: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var showExclusionsSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showAddExclusionDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = { Icon(Icons.Outlined.RestartAlt, contentDescription = null, tint = StatusCoral) },
            title = { Text(if (strings.isRussian) "Сбросить настройки?" else "Reset settings?") },
            text = {
                Text(
                    if (strings.isRussian) {
                        "Все параметры сканирования, фильтров и оформления вернутся к значениям по умолчанию. История и исключения сохранятся."
                    } else {
                        "All scan, filter, and appearance preferences will revert to defaults. History and exclusions are kept."
                    },
                )
            },
            confirmButton = {
                ExpressiveMorphButton(
                    onClick = {
                        showResetDialog = false
                        onResetSettings()
                    },
                ) { Text(if (strings.isRussian) "Сбросить" else "Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text(strings.cancel) }
            },
        )
    }

    if (showExclusionsSheet) {
        ModalBottomSheet(onDismissRequest = { showExclusionsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.exclusionsTitle, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    ExpressiveMorphTonalButton(
                        onClick = { showAddExclusionDialog = true },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (strings.isRussian) "Добавить" else "Add")
                    }
                }
                if (state.exclusions.isEmpty()) {
                    Text(
                        text = if (strings.isRussian) "Список исключений пуст." else "No exclusions added yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(2.5.dp),
                    ) {
                        itemsIndexed(state.exclusions, key = { _, ex -> ex.id }) { idx, ex ->
                            Surface(
                                shape = expressiveGroupShape(idx, state.exclusions.size, 22.dp, 6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ex.pattern, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text(
                                            "${ex.type} • ${Formatters.formatShortDate(ex.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { onRemoveExclusion(ex.id) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = strings.delete, tint = StatusCoral)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddExclusionDialog) {
        var pattern by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("PATH") }
        AlertDialog(
            onDismissRequest = { showAddExclusionDialog = false },
            title = { Text(strings.exclusionsTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PATH", "PACKAGE", "EXTENSION").forEach { t ->
                            ExpressiveMorphChip(selected = type == t, label = t, onClick = { type = t })
                        }
                    }
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text(if (strings.isRussian) "Шаблон / путь / пакет" else "Pattern / path / package") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                ExpressiveMorphButton(
                    onClick = {
                        if (pattern.isNotBlank()) {
                            onAddExclusion(pattern, type)
                            showAddExclusionDialog = false
                        }
                    },
                ) { Text(if (strings.isRussian) "Сохранить" else "Save") }
            },
            dismissButton = { TextButton(onClick = { showAddExclusionDialog = false }) { Text(strings.cancel) } },
        )
    }

    if (showHistorySheet) {
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.historyTitle, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    if (state.cleanHistory.isNotEmpty()) {
                        TextButton(onClick = onClearHistory) {
                            Text(if (strings.isRussian) "Очистить" else "Clear", color = StatusCoral)
                        }
                    }
                }
                if (state.cleanHistory.isEmpty()) {
                    Text(
                        text = if (strings.isRussian) "История очисток пока пуста." else "No cleaning history yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    CleanHistoryBarChart(
                        history = state.cleanHistory,
                        isRussian = strings.isRussian,
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(2.5.dp),
                    ) {
                        itemsIndexed(state.cleanHistory, key = { _, entry -> entry.id }) { idx, entry ->
                            Surface(
                                shape = expressiveGroupShape(idx, state.cleanHistory.size, 22.dp, 6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(entry.toolId, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text(
                                            Formatters.formatDate(entry.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            Formatters.formatBytes(entry.bytesFreed),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            if (strings.isRussian) "${entry.itemsCleaned} шт." else "${entry.itemsCleaned} items",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val isWide = maxWidth >= 840.dp
        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1220.dp),
            ) {
                HubContent(
                    state = state,
                    strings = strings,
                    onSectionChange = onSectionChange,
                    onOpenSetup = onOpenSetup,
                    onRerunOnboarding = onRerunOnboarding,
                    onOpenMediaCompressor = onOpenMediaCompressor,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    showExclusionsSheet = { showExclusionsSheet = true },
                    showHistorySheet = { showHistorySheet = true },
                    showResetDialog = { showResetDialog = true },
                    modifier = Modifier
                        .width(370.dp)
                        .fillMaxHeight(),
                )
                Box(
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                )
                val detailTarget = if (activeSection == SettingsSection.HUB) SettingsSection.GENERAL else activeSection
                AnimatedContent(
                    targetState = detailTarget,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { w -> w / 10 }) togetherWith
                            (fadeOut(tween(160)) + slideOutHorizontally(tween(180)) { w -> -w / 12 }) using
                            SizeTransform(clip = true)
                    },
                    label = "settings_detail_wide",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds(),
                ) { section ->
                    SectionDetailContent(
                        section = section,
                        showBack = false,
                        state = state,
                        strings = strings,
                        onSectionChange = onSectionChange,
                        onThemeModeChange = onThemeModeChange,
                        onDynamicColorChange = onDynamicColorChange,
                        onLanguageChange = onLanguageChange,
                        onOsProfileChange = onOsProfileChange,
                        onScanDepthChange = onScanDepthChange,
                        onAcsSpeedProfileChange = onAcsSpeedProfileChange,
                        onShowFilePreviewsChange = onShowFilePreviewsChange,
                        onOneTapCleanChange = onOneTapCleanChange,
                        onAutoShowSummaryChange = onAutoShowSummaryChange,
                        onConfirmDeleteChange = onConfirmDeleteChange,
                        onPreferShizukuChange = onPreferShizukuChange,
                        onPreferRootChange = onPreferRootChange,
                        onDebugModeChange = onDebugModeChange,
                        onCorpseKeepWorthyChange = onCorpseKeepWorthyChange,
                        onCorpseCommonNamesChange = onCorpseCommonNamesChange,
                        onIncludeSysInCleanerChange = onIncludeSysInCleanerChange,
                        onProtectSystemPackagesChange = onProtectSystemPackagesChange,
                        onForceStopBeforeCleanChange = onForceStopBeforeCleanChange,
                        onMinAppCacheKbChange = onMinAppCacheKbChange,
                        onSkipHiddenChange = onSkipHiddenChange,
                        onMinDupSizeChange = onMinDupSizeChange,
                        onDeepHashVerificationChange = onDeepHashVerificationChange,
                        onDuplicateSimilarityModeChange = onDuplicateSimilarityModeChange,
                        onSimilarityThresholdChange = onSimilarityThresholdChange,
                        onAllowDeleteAllDupChange = onAllowDeleteAllDupChange,
                        onDuplicateKeepStrategyChange = onDuplicateKeepStrategyChange,
                        onShowOverlayChange = onShowOverlayChange,
                        onSchedulerEnabledChange = onSchedulerEnabledChange,
                        onSchedulerIntervalChange = onSchedulerIntervalChange,
                        onSchedulerChargingChange = onSchedulerChargingChange,
                        onSchedulerNotifyChange = onSchedulerNotifyChange,
                        onRunScheduledNow = onRunScheduledNow,
                        onToggleBuiltInFilter = onToggleBuiltInFilter,
                    )
                }
            }
        } else {
            AnimatedContent(
                targetState = activeSection,
                transitionSpec = {
                    val enteringSubPage = targetState != SettingsSection.HUB
                    val enterSlide = slideInHorizontally(tween(260)) { w -> if (enteringSubPage) w / 4 else -w / 4 }
                    val exitSlide = slideOutHorizontally(tween(220)) { w -> if (enteringSubPage) -w / 5 else w / 5 }
                    (enterSlide + fadeIn(tween(230))) togetherWith (exitSlide + fadeOut(tween(170))) using
                        SizeTransform(clip = true)
                },
                label = "settings_section",
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .clipToBounds(),
            ) { section ->
                if (section == SettingsSection.HUB) {
                    HubContent(
                        state = state,
                        strings = strings,
                        onSectionChange = onSectionChange,
                        onOpenSetup = onOpenSetup,
                        onRerunOnboarding = onRerunOnboarding,
                        onOpenMediaCompressor = onOpenMediaCompressor,
                        onExportBackup = onExportBackup,
                        onImportBackup = onImportBackup,
                        showExclusionsSheet = { showExclusionsSheet = true },
                        showHistorySheet = { showHistorySheet = true },
                        showResetDialog = { showResetDialog = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    SectionDetailContent(
                        section = section,
                        showBack = true,
                        state = state,
                        strings = strings,
                        onSectionChange = onSectionChange,
                        onThemeModeChange = onThemeModeChange,
                        onDynamicColorChange = onDynamicColorChange,
                        onLanguageChange = onLanguageChange,
                        onOsProfileChange = onOsProfileChange,
                        onScanDepthChange = onScanDepthChange,
                        onAcsSpeedProfileChange = onAcsSpeedProfileChange,
                        onShowFilePreviewsChange = onShowFilePreviewsChange,
                        onOneTapCleanChange = onOneTapCleanChange,
                        onAutoShowSummaryChange = onAutoShowSummaryChange,
                        onConfirmDeleteChange = onConfirmDeleteChange,
                        onPreferShizukuChange = onPreferShizukuChange,
                        onPreferRootChange = onPreferRootChange,
                        onDebugModeChange = onDebugModeChange,
                        onCorpseKeepWorthyChange = onCorpseKeepWorthyChange,
                        onCorpseCommonNamesChange = onCorpseCommonNamesChange,
                        onIncludeSysInCleanerChange = onIncludeSysInCleanerChange,
                        onProtectSystemPackagesChange = onProtectSystemPackagesChange,
                        onForceStopBeforeCleanChange = onForceStopBeforeCleanChange,
                        onMinAppCacheKbChange = onMinAppCacheKbChange,
                        onSkipHiddenChange = onSkipHiddenChange,
                        onMinDupSizeChange = onMinDupSizeChange,
                        onDeepHashVerificationChange = onDeepHashVerificationChange,
                        onDuplicateSimilarityModeChange = onDuplicateSimilarityModeChange,
                        onSimilarityThresholdChange = onSimilarityThresholdChange,
                        onAllowDeleteAllDupChange = onAllowDeleteAllDupChange,
                        onDuplicateKeepStrategyChange = onDuplicateKeepStrategyChange,
                        onShowOverlayChange = onShowOverlayChange,
                        onSchedulerEnabledChange = onSchedulerEnabledChange,
                        onSchedulerIntervalChange = onSchedulerIntervalChange,
                        onSchedulerChargingChange = onSchedulerChargingChange,
                        onSchedulerNotifyChange = onSchedulerNotifyChange,
                        onRunScheduledNow = onRunScheduledNow,
                        onToggleBuiltInFilter = onToggleBuiltInFilter,
                    )
                }
            }
        }
    }
}

@Composable
private fun HubContent(
    state: MainUiState,
    strings: AppStrings,
    onSectionChange: (SettingsSection) -> Unit,
    onOpenSetup: () -> Unit,
    onRerunOnboarding: () -> Unit,
    onOpenMediaCompressor: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    showExclusionsSheet: () -> Unit,
    showHistorySheet: () -> Unit,
    showResetDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SettingsMetricTile(
                    title = strings.exclusionsTitle,
                    count = state.exclusions.size.toString(),
                    icon = Icons.Outlined.Block,
                    onClick = showExclusionsSheet,
                    testTag = "settings_exclusions_card",
                    modifier = Modifier.weight(1f),
                )
                SettingsMetricTile(
                    title = strings.historyShort,
                    count = state.cleanHistory.size.toString(),
                    icon = Icons.Outlined.History,
                    onClick = showHistorySheet,
                    testTag = "settings_history_card",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item { ExpressiveSectionHeader(if (strings.isRussian) "Инструменты" else "Tools") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsActionRow(
                    title = strings.corpseTitle,
                    subtitle = if (strings.isRussian) "Уровень риска и поиск остатков" else "Risk level & orphan scanning",
                    icon = Icons.Outlined.FolderDelete,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = expressiveGroupShape(0, 5),
                    onClick = { onSectionChange(SettingsSection.CORPSE) },
                    testTag = "settings_corpse_row",
                )
                SettingsActionRow(
                    title = strings.systemTitle,
                    subtitle = if (strings.isRussian) "Реклама, корзины, LOST.DIR, ОС-мусор, логи" else "Ads, trash, LOST.DIR, OS junk, logs",
                    icon = Icons.Outlined.CleaningServices,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = expressiveGroupShape(1, 5),
                    onClick = { onSectionChange(SettingsSection.SYSTEM) },
                    testTag = "settings_system_row",
                )
                SettingsActionRow(
                    title = strings.appCleanerTitle,
                    subtitle = if (strings.isRussian) "Защита системы, скорость ACS, One UI / MIUI" else "System guard, ACS speed, One UI / MIUI",
                    icon = Icons.Outlined.AutoDelete,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = expressiveGroupShape(2, 5),
                    onClick = { onSectionChange(SettingsSection.APP_CLEANER) },
                    testTag = "settings_app_cleaner_row",
                )
                SettingsActionRow(
                    title = strings.dedupTitle,
                    subtitle = if (strings.isRussian) "SHA-256 + похожие фото (dHash), стратегия" else "SHA-256 + similar photos (dHash), strategy",
                    icon = Icons.Outlined.ContentCopy,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = expressiveGroupShape(3, 5),
                    onClick = { onSectionChange(SettingsSection.DEDUP) },
                    testTag = "settings_dedup_row",
                )
                SettingsActionRow(
                    title = if (strings.isRussian) "Сжатие медиа" else "Media Compression",
                    subtitle = if (strings.isRussian) "Уменьшение фото и видео (Media3) с EXIF" else "Shrink photos & videos (Media3) with EXIF",
                    icon = Icons.Outlined.Compress,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = expressiveGroupShape(4, 5),
                    onClick = onOpenMediaCompressor,
                    testTag = "settings_compressor_row",
                )
            }
        }

        item { ExpressiveSectionHeader(if (strings.isRussian) "Автоматизация и бэкап" else "Automation & Backup") }
        item {
            val schedulerStatus = if (state.preferences.schedulerEnabled) {
                if (strings.isRussian) "Вкл. • каждые ${state.preferences.schedulerIntervalHours} ч" else "Enabled • every ${state.preferences.schedulerIntervalHours}h"
            } else {
                if (strings.isRussian) "Выключен • фоновая уборка по расписанию" else "Off • periodic WorkManager cleanup"
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsActionRow(
                    title = if (strings.isRussian) "Планировщик автоочистки" else "Auto-Clean Scheduler",
                    subtitle = schedulerStatus,
                    icon = Icons.Outlined.Schedule,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = expressiveGroupShape(0, 3),
                    onClick = { onSectionChange(SettingsSection.SCHEDULER) },
                    testTag = "settings_scheduler_row",
                )
                SettingsActionRow(
                    title = if (strings.isRussian) "Экспорт настроек (JSON)" else "Export JSON Backup",
                    subtitle = if (strings.isRussian) "Сохранить фильтры, исключения и параметры" else "Save filters, exclusions & preferences",
                    icon = Icons.Outlined.CloudUpload,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = expressiveGroupShape(1, 3),
                    onClick = onExportBackup,
                    testTag = "settings_export_backup_row",
                )
                SettingsActionRow(
                    title = if (strings.isRussian) "Импорт настроек (JSON)" else "Import JSON Backup",
                    subtitle = if (strings.isRussian) "Восстановить профиль из резервной копии" else "Restore preferences & filters from JSON",
                    icon = Icons.Outlined.CloudDownload,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = expressiveGroupShape(2, 3),
                    onClick = onImportBackup,
                    testTag = "settings_import_backup_row",
                )
            }
        }

        item { ExpressiveSectionHeader(if (strings.isRussian) "Устройство и оформление" else "Device & Appearance") }
        item {
            val resolvedOs = OsProfileResolver.resolve(state.preferences.osProfile)
            val depthText = when (state.preferences.scanDepth) {
                ScanDepth.FAST -> if (strings.isRussian) "Быстрое" else "Fast"
                ScanDepth.STANDARD -> if (strings.isRussian) "Стандарт" else "Standard"
                ScanDepth.DEEP -> if (strings.isRussian) "Глубокое" else "Deep"
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsActionRow(
                    title = if (strings.isRussian) "Общее и сканирование" else "General & Scanning",
                    subtitle = if (strings.isRussian) {
                        "Глубина: $depthText • ОС: ${osProfileLabel(state.preferences.osProfile, resolvedOs, true)}"
                    } else {
                        "Depth: $depthText • OS: ${osProfileLabel(state.preferences.osProfile, resolvedOs, false)}"
                    },
                    icon = Icons.Outlined.Tune,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = expressiveGroupShape(0, 5),
                    onClick = { onSectionChange(SettingsSection.GENERAL) },
                    testTag = "settings_general_row",
                )
                SettingsActionRow(
                    title = strings.setupTitle,
                    subtitle = strings.setupBannerSubtitle,
                    icon = Icons.Outlined.Security,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = expressiveGroupShape(1, 5),
                    onClick = onOpenSetup,
                    testTag = "settings_setup_card",
                )
                SettingsActionRow(
                    title = strings.rerunSetupWizard,
                    subtitle = if (strings.isRussian) "Повторная пошаговая настройка разрешений" else "Walk through setup wizard again",
                    icon = Icons.Outlined.AutoAwesome,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = expressiveGroupShape(2, 5),
                    onClick = onRerunOnboarding,
                    testTag = "settings_rerun_wizard_btn",
                )
                SettingsActionRow(
                    title = if (strings.isRussian) "Сбросить настройки" else "Reset settings",
                    subtitle = if (strings.isRussian) "Вернуть параметры к значениям по умолчанию" else "Restore default preferences",
                    icon = Icons.Outlined.RestartAlt,
                    containerColor = StatusCoral.copy(alpha = 0.16f),
                    contentColor = StatusCoral,
                    shape = expressiveGroupShape(3, 5),
                    onClick = showResetDialog,
                    testTag = "settings_reset_row",
                )
                SettingsActionRow(
                    title = if (strings.isRussian) "О программе SweepMaid" else "About SweepMaid",
                    subtitle = "v1.1.0-beta • Material 3 Expressive • Pro Free",
                    icon = Icons.Outlined.Info,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = expressiveGroupShape(4, 5),
                    onClick = { onSectionChange(SettingsSection.ABOUT) },
                    testTag = "settings_about_row",
                )
            }
        }
    }
}

@Composable
private fun SectionDetailContent(
    section: SettingsSection,
    showBack: Boolean,
    state: MainUiState,
    strings: AppStrings,
    onSectionChange: (SettingsSection) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onOsProfileChange: (OsAutomationProfile) -> Unit,
    onScanDepthChange: (ScanDepth) -> Unit,
    onAcsSpeedProfileChange: (AcsSpeedProfile) -> Unit,
    onShowFilePreviewsChange: (Boolean) -> Unit,
    onOneTapCleanChange: (Boolean) -> Unit,
    onAutoShowSummaryChange: (Boolean) -> Unit,
    onConfirmDeleteChange: (Boolean) -> Unit,
    onPreferShizukuChange: (Boolean) -> Unit,
    onPreferRootChange: (Boolean) -> Unit,
    onDebugModeChange: (Boolean) -> Unit,
    onCorpseKeepWorthyChange: (Boolean) -> Unit,
    onCorpseCommonNamesChange: (Boolean) -> Unit,
    onIncludeSysInCleanerChange: (Boolean) -> Unit,
    onProtectSystemPackagesChange: (Boolean) -> Unit,
    onForceStopBeforeCleanChange: (Boolean) -> Unit,
    onMinAppCacheKbChange: (Int) -> Unit,
    onSkipHiddenChange: (Boolean) -> Unit,
    onMinDupSizeChange: (Int) -> Unit,
    onDeepHashVerificationChange: (Boolean) -> Unit,
    onDuplicateSimilarityModeChange: (Boolean) -> Unit,
    onSimilarityThresholdChange: (Int) -> Unit,
    onAllowDeleteAllDupChange: (Boolean) -> Unit,
    onDuplicateKeepStrategyChange: (DuplicateKeepStrategy) -> Unit,
    onShowOverlayChange: (Boolean) -> Unit,
    onSchedulerEnabledChange: (Boolean) -> Unit,
    onSchedulerIntervalChange: (Int) -> Unit,
    onSchedulerChargingChange: (Boolean) -> Unit,
    onSchedulerNotifyChange: (Boolean) -> Unit,
    onRunScheduledNow: () -> Unit,
    onToggleBuiltInFilter: (String, Boolean) -> Unit,
) {
    when (section) {
        SettingsSection.HUB, SettingsSection.GENERAL -> SettingsSubPage(
            title = if (strings.isRussian) "Общее и интерфейс" else "General & Interface",
            showBack = showBack,
            onBack = { onSectionChange(SettingsSection.HUB) },
        ) {
            Surface(shape = expressiveGroupShape(0, 3), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(strings.themeMode, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    }
                    ExpressiveSegmentedPillRow(
                        options = listOf(
                            ThemeMode.SYSTEM to (if (strings.isRussian) "Система" else "System"),
                            ThemeMode.DARK to (if (strings.isRussian) "Тёмная" else "Dark"),
                            ThemeMode.LIGHT to (if (strings.isRussian) "Светлая" else "Light"),
                        ),
                        selected = state.preferences.themeMode,
                        onSelect = onThemeModeChange,
                    )
                }
            }
            SettingsSwitchRow(
                title = strings.dynamicColors,
                subtitle = if (strings.isRussian) "Палитра обоев системы Material You" else "Match wallpaper colors automatically",
                checked = state.preferences.dynamicColor,
                onCheckedChange = onDynamicColorChange,
                shape = expressiveGroupShape(1, 3),
            )
            Surface(shape = expressiveGroupShape(2, 3), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    }
                    ExpressiveSegmentedPillRow(
                        options = listOf(
                            AppLanguage.AUTO to "Auto",
                            AppLanguage.RU to "Русский",
                            AppLanguage.EN to "English",
                        ),
                        selected = state.preferences.language,
                        onSelect = onLanguageChange,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Глубина сканирования" else "Scan Depth")
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (strings.isRussian) {
                            "«Глубокое» тщательно проверяет вложенные папки, MediaStore и хэши дубликатов (дольше, но точнее)."
                        } else {
                            "Deep mode thoroughly inspects nested folders, MediaStore, and duplicate hashes (slower but more thorough)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ExpressiveSegmentedPillRow(
                        options = listOf(
                            ScanDepth.FAST to (if (strings.isRussian) "Быстро" else "Fast"),
                            ScanDepth.STANDARD to (if (strings.isRussian) "Обычно" else "Standard"),
                            ScanDepth.DEEP to (if (strings.isRussian) "Глубоко" else "Deep"),
                        ),
                        selected = state.preferences.scanDepth,
                        onSelect = onScanDepthChange,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Определение ОС (Автоматизация)" else "OS Detection (Automation)")
            val resolvedOs = OsProfileResolver.resolve(state.preferences.osProfile)
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Column {
                            Text(
                                text = if (strings.isRussian) "Оболочка для очистки кэша" else "Cache Cleaner ROM Profile",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = if (strings.isRussian) {
                                    "Активный профиль: ${resolvedOs.name}. Выберите вручную, если автоочистка ошибается на One UI или MIUI."
                                } else {
                                    "Active profile: ${resolvedOs.name}. Override manually if automation struggles on One UI or MIUI."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OsAutomationProfile.entries.forEach { profile ->
                            item {
                                ExpressiveMorphChip(
                                    selected = state.preferences.osProfile == profile,
                                    label = when (profile) {
                                        OsAutomationProfile.AUTO -> if (strings.isRussian) "Авто" else "Auto"
                                        OsAutomationProfile.AOSP -> "Pixel / AOSP"
                                        OsAutomationProfile.ONE_UI -> "One UI"
                                        OsAutomationProfile.MIUI -> "MIUI / HyperOS"
                                        OsAutomationProfile.COLOR_OS -> "ColorOS / Oxygen"
                                        OsAutomationProfile.EMUI -> "EMUI / MagicOS"
                                    },
                                    onClick = { onOsProfileChange(profile) },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Поведение приложения" else "App Behavior")
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Предпросмотр файлов" else "File Previews",
                    subtitle = if (strings.isRussian) "Показывать эскизы фото и видео в инструментах" else "Show thumbnails across cleaners",
                    checked = state.preferences.showFilePreviews,
                    onCheckedChange = onShowFilePreviewsChange,
                    shape = expressiveGroupShape(0, 7),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Режим одного нажатия" else "One-Tap Clean Mode",
                    subtitle = if (strings.isRussian) "Запускать очистку сразу без лишних вопросов" else "Run scan + clean with fewer prompts",
                    checked = state.preferences.oneTapCleanMode,
                    onCheckedChange = onOneTapCleanChange,
                    shape = expressiveGroupShape(1, 7),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Показывать сводку автоматически" else "Auto-Show Summary",
                    subtitle = if (strings.isRussian) "Отображать итог после сканирования и очистки" else "Show result snackbar after actions",
                    checked = state.preferences.autoShowSummary,
                    onCheckedChange = onAutoShowSummaryChange,
                    shape = expressiveGroupShape(2, 7),
                )
                SettingsSwitchRow(
                    title = strings.confirmDeleteSetting,
                    subtitle = if (strings.isRussian) "Запрашивать подтверждение перед удалением файлов" else "Confirm before deleting files",
                    checked = state.preferences.confirmBeforeDelete,
                    onCheckedChange = onConfirmDeleteChange,
                    shape = expressiveGroupShape(3, 7),
                )
                SettingsSwitchRow(
                    title = strings.preferShizukuSetting,
                    subtitle = if (strings.isRussian) "Автоматически применять shell-привилегии при активном Shizuku / Sui" else "Use Shizuku / Sui shell automatically when running",
                    checked = state.preferences.preferShizukuWhenAvailable,
                    onCheckedChange = onPreferShizukuChange,
                    shape = expressiveGroupShape(4, 7),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Предпочитать Root (su)" else "Prefer Root (su) Access",
                    subtitle = if (state.permissionStatus.shizukuStatus.hasRootBinary) {
                        if (strings.isRussian) "su найден (${state.permissionStatus.shizukuStatus.suPath ?: "su"}): использовать для очистки кэша и системных задач" else "su found (${state.permissionStatus.shizukuStatus.suPath ?: "su"}): prioritize for elevated operations"
                    } else {
                        if (strings.isRussian) "Использовать прямой su, если устройство получит Root-доступ" else "Use direct su shell automatically when rooted"
                    },
                    checked = state.preferences.preferRootWhenAvailable,
                    onCheckedChange = onPreferRootChange,
                    shape = expressiveGroupShape(5, 7),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Режим отладки" else "Debug Mode",
                    subtitle = if (strings.isRussian) "Подробный журнал шагов автоматизации" else "Verbose logs for troubleshooting",
                    checked = state.preferences.debugMode,
                    onCheckedChange = onDebugModeChange,
                    shape = expressiveGroupShape(6, 7),
                )
            }
        }
        SettingsSection.CORPSE -> SettingsSubPage(
            title = strings.corpseTitle,
            showBack = showBack,
            onBack = { onSectionChange(SettingsSection.HUB) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Включать желаемые остатки" else "Include keep-worthy items",
                    subtitle = if (strings.isRussian) "Фотографии и резервные копии удалённых приложений" else "User photos or backups left by uninstalled apps",
                    checked = state.preferences.corpseIncludeKeepWorthy,
                    onCheckedChange = onCorpseKeepWorthyChange,
                    shape = expressiveGroupShape(0, 2),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Общие имена папок" else "Common folder names",
                    subtitle = if (strings.isRussian) "Искать папки с общими именами в корне хранилища" else "Scan shared folder names in storage root",
                    checked = state.preferences.corpseIncludeCommonNames,
                    onCheckedChange = onCorpseCommonNamesChange,
                    shape = expressiveGroupShape(1, 2),
                )
            }
        }
        SettingsSection.SYSTEM -> SettingsSubPage(
            title = strings.systemTitle,
            showBack = showBack,
            onBack = { onSectionChange(SettingsSection.HUB) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Системные файлы и логи" else "System files & logs",
                    subtitle = if (strings.isRussian) "Сканировать системные дампы, temp и анонимные логи" else "Include system dumps, temp files & crash logs",
                    checked = state.preferences.includeSystemAppsInCleaner,
                    onCheckedChange = onIncludeSysInCleanerChange,
                    shape = expressiveGroupShape(0, 1),
                )
            }
            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Встроенные фильтры" else "Built-in Filters")
            val filterSpecs = state.builtInFilters
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                filterSpecs.forEachIndexed { idx, spec ->
                    val isEnabled = spec.id in state.preferences.enabledBuiltInFilterIds
                    SettingsSwitchRow(
                        title = if (strings.isRussian) spec.titleRu else spec.titleEn,
                        subtitle = if (strings.isRussian) spec.descRu else spec.descEn,
                        checked = isEnabled,
                        onCheckedChange = { checked -> onToggleBuiltInFilter(spec.id, checked) },
                        shape = expressiveGroupShape(idx, filterSpecs.size.coerceAtLeast(1)),
                    )
                }
            }
        }
        SettingsSection.APP_CLEANER -> SettingsSubPage(
            title = strings.appCleanerTitle,
            showBack = showBack,
            onBack = { onSectionChange(SettingsSection.HUB) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Защита системных пакетов" else "Protect System Packages",
                    subtitle = if (strings.isRussian) "Не позволять очищать кэш критических системных приложений" else "Prevent clearing critical system package caches",
                    checked = state.preferences.protectSystemPackages,
                    onCheckedChange = onProtectSystemPackagesChange,
                    shape = expressiveGroupShape(0, 3),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Принудительная остановка" else "Force Stop Before Clean",
                    subtitle = if (strings.isRussian) "Принудительно останавливать приложение перед очисткой кэша" else "Force stop apps via Shizuku / Root before clearing",
                    checked = state.preferences.forceStopBeforeClean,
                    onCheckedChange = onForceStopBeforeCleanChange,
                    shape = expressiveGroupShape(1, 3),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Полноэкранный индикатор очистки" else "Show Cleaning Overlay",
                    subtitle = if (strings.isRussian) "Блокирующий экран с прогрессом и кнопкой отмены во время ACS" else "Show progress lock overlay with Cancel during ACS",
                    checked = state.preferences.showOverlayDuringAutomation,
                    onCheckedChange = onShowOverlayChange,
                    shape = expressiveGroupShape(2, 3),
                )
            }

            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Скорость автоматизации (ACS)" else "Automation Speed (ACS)")
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (strings.isRussian) {
                            "Задержка между действиями Accessibility / Shizuku имитации нажатий в системных настройках."
                        } else {
                            "Delay between Accessibility / Shizuku click simulations in system settings."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ExpressiveSegmentedPillRow(
                        options = listOf(
                            AcsSpeedProfile.FAST to (if (strings.isRussian) "Быстро" else "Fast"),
                            AcsSpeedProfile.BALANCED to (if (strings.isRussian) "Баланс" else "Balanced"),
                            AcsSpeedProfile.RELIABLE to (if (strings.isRussian) "Плавный" else "Reliable"),
                        ),
                        selected = state.preferences.acsSpeedProfile,
                        onSelect = onAcsSpeedProfileChange,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Минимальный кэш приложения" else "Min App Cache Size")
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val kb = state.preferences.minAppCacheKb
                    val displayKbText = if (kb >= 1024) "${kb / 1024} MB" else "$kb KB"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (strings.isRussian) "Мин. размер для очистки" else "Min size threshold",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = displayKbText,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    var sliderVal by remember(kb) { mutableFloatStateOf(kb.toFloat()) }
                    ExpressiveSlider(
                        value = sliderVal,
                        onValueChange = {
                            sliderVal = it
                            onMinAppCacheKbChange(it.toInt())
                        },
                        valueRange = 0f..10240f,
                    )
                }
            }
        }
        SettingsSection.DEDUP -> SettingsSubPage(
            title = strings.dedupTitle,
            showBack = showBack,
            onBack = { onSectionChange(SettingsSection.HUB) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Глубокая проверка SHA-256" else "Deep SHA-256 Verification",
                    subtitle = if (strings.isRussian) "Побитовое сравнение SHA-256 для точного поиска дубликатов" else "Byte-level SHA-256 validation for duplicates",
                    checked = state.preferences.deepHashVerification,
                    onCheckedChange = onDeepHashVerificationChange,
                    shape = expressiveGroupShape(0, 4),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Пропускать скрытые папки" else "Skip Hidden Folders",
                    subtitle = if (strings.isRussian) "Не сканировать каталоги, начинающиеся с точки" else "Skip dot-prefixed hidden directories",
                    checked = state.preferences.skipHiddenInDeduplicator,
                    onCheckedChange = onSkipHiddenChange,
                    shape = expressiveGroupShape(1, 4),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Поиск похожих фото (dHash)" else "Similar Photos (dHash)",
                    subtitle = if (strings.isRussian) "Группировать визуально похожие кадры и скриншоты" else "Group visually similar shots & screenshots",
                    checked = state.preferences.duplicateSimilarityMode,
                    onCheckedChange = onDuplicateSimilarityModeChange,
                    shape = expressiveGroupShape(2, 4),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Разрешить удаление всех копий" else "Allow Delete All Copies",
                    subtitle = if (strings.isRussian) "Не оставлять оригинал при выборе всех элементов в группе" else "Do not force keeping one copy per group",
                    checked = state.preferences.allowDeleteAllDuplicates,
                    onCheckedChange = onAllowDeleteAllDupChange,
                    shape = expressiveGroupShape(3, 4),
                )
            }

            if (state.preferences.duplicateSimilarityMode) {
                Spacer(Modifier.height(6.dp))
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val threshold = state.preferences.similarityThreshold
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (strings.isRussian) "Порог схожести (dHash)" else "Similarity threshold (dHash)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "$threshold",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        var threshSlider by remember(threshold) { mutableFloatStateOf(threshold.toFloat()) }
                        ExpressiveSlider(
                            value = threshSlider,
                            onValueChange = {
                                threshSlider = it
                                onSimilarityThresholdChange(it.toInt())
                            },
                            valueRange = 0f..10f,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Стратегия сохранения" else "Keep Strategy")
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DuplicateKeepStrategy.entries.forEach { strat ->
                        val label = when (strat) {
                            DuplicateKeepStrategy.OLDEST -> if (strings.isRussian) "Сохранять самую старую копию" else "Keep oldest copy"
                            DuplicateKeepStrategy.NEWEST -> if (strings.isRussian) "Сохранять самую новую копию" else "Keep newest copy"
                            DuplicateKeepStrategy.SHORTEST_PATH -> if (strings.isRussian) "Сохранять по короткому пути" else "Keep shortest path"
                        }
                        ExpressiveMorphChip(
                            selected = state.preferences.duplicateKeepStrategy == strat,
                            label = label,
                            onClick = { onDuplicateKeepStrategyChange(strat) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Минимальный размер дубликата" else "Min Duplicate Size")
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val minKb = state.preferences.minDuplicateSizeKb
                    val sizeMb = minKb / 1024
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (strings.isRussian) "Мин. размер файла" else "Min file size",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = if (sizeMb >= 1) "$sizeMb MB" else "$minKb KB",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    var sizeSlider by remember(minKb) { mutableFloatStateOf((minKb / 1024).toFloat()) }
                    ExpressiveSlider(
                        value = sizeSlider,
                        onValueChange = {
                            sizeSlider = it
                            onMinDupSizeChange((it.toInt() * 1024).coerceAtLeast(100))
                        },
                        valueRange = 0f..50f,
                    )
                }
            }
        }
        SettingsSection.SCHEDULER -> SettingsSubPage(
            title = if (strings.isRussian) "Планировщик автоочистки" else "Auto-Clean Scheduler",
            showBack = showBack,
            onBack = { onSectionChange(SettingsSection.HUB) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Включить фоновый планировщик" else "Enable Periodic Scheduler",
                    subtitle = if (strings.isRussian) "Автоматически очищать мусор и кэш в фоне через WorkManager" else "Run background cleaning tasks periodically via WorkManager",
                    checked = state.preferences.schedulerEnabled,
                    onCheckedChange = onSchedulerEnabledChange,
                    shape = expressiveGroupShape(0, 3),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Только при зарядке" else "Charging Only",
                    subtitle = if (strings.isRussian) "Запускать фоновую уборку только когда устройство заряжается" else "Run tasks only when connected to power",
                    checked = state.preferences.schedulerRequiresCharging,
                    onCheckedChange = onSchedulerChargingChange,
                    shape = expressiveGroupShape(1, 3),
                )
                SettingsSwitchRow(
                    title = if (strings.isRussian) "Уведомлять о результате" else "Show Completion Notification",
                    subtitle = if (strings.isRussian) "Уведомление с объёмом освобождённой памяти" else "Post a summary notification when background clean finishes",
                    checked = state.preferences.schedulerNotify,
                    onCheckedChange = onSchedulerNotifyChange,
                    shape = expressiveGroupShape(2, 3),
                )
            }

            Spacer(Modifier.height(6.dp))
            ExpressiveSectionHeader(if (strings.isRussian) "Интервал автоочистки" else "Cleanup Interval")
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressiveSegmentedPillRow(
                        options = listOf(
                            12 to (if (strings.isRussian) "12 ч" else "12h"),
                            24 to (if (strings.isRussian) "24 ч" else "24h"),
                            72 to (if (strings.isRussian) "3 дн" else "3d"),
                            168 to (if (strings.isRussian) "7 дн" else "7d"),
                        ),
                        selected = state.preferences.schedulerIntervalHours,
                        onSelect = onSchedulerIntervalChange,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (strings.isRussian) "Последний фоновый запуск" else "Last Background Run",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = if (state.preferences.lastScheduledCleanAt > 0L) {
                            val whenStr = Formatters.formatDate(state.preferences.lastScheduledCleanAt)
                            val sizeStr = Formatters.formatBytes(state.preferences.lastScheduledBytesFreed)
                            if (strings.isRussian) "$whenStr • освобождено $sizeStr" else "$whenStr • freed $sizeStr"
                        } else {
                            if (strings.isRussian) "Ещё не выполнялся" else "Not run yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ExpressiveMorphButton(
                        onClick = onRunScheduledNow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_scheduler_run_now"),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (strings.isRussian) "Запустить фоновую очистку сейчас" else "Run Scheduled Clean Now",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
        SettingsSection.ABOUT -> SettingsSubPage(
            title = if (strings.isRussian) "О программе SweepMaid" else "About SweepMaid",
            showBack = showBack,
            onBack = { onSectionChange(SettingsSection.HUB) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(72.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.CleaningServices,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                        Text(
                            text = "SweepMaid",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = "v1.1.0-beta (Build 2) • com.sweepmaid.app",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                        Text(
                            text = if (strings.isRussian) {
                                "Профессиональный очиститель памяти, поисковик дубликатов, APK-экстрактор и менеджер приложений с интерфейсом Material 3 Expressive (Android 17)."
                            } else {
                                "Professional device cleaner, duplicate finder, APK extractor, and app manager built with Material 3 Expressive (Android 17 aesthetic)."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (strings.isRussian) "Что нового в версии 1.1.0-beta" else "What's New in v1.1.0-beta",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        val changelogItems = if (strings.isRussian) {
                            listOf(
                                "Полноэкранный блокирующий экран Material 3 Expressive с кнопкой «Отменить» при очистке кэша приложений.",
                                "Улучшена автоочистка кэша (ACS) и поддержка OEM-профилей (One UI, MIUI/HyperOS, ColorOS, AOSP).",
                                "Интегрирована автоматическая сборка релизных и отладочных APK через GitHub Actions CI/CD.",
                                "Обновлены Room, Jetpack Compose Material 3 1.5.0-alpha15 Expressive API и устранены все предупреждения.",
                                "Чистый идентификатор пакета приложения (com.sweepmaid.app) и обновленный раздел «О программе» в настройках.",
                            )
                        } else {
                            listOf(
                                "Full-screen Material 3 Expressive lock overlay with Cancel button during app cache cleaning operations.",
                                "Enhanced Auto-Cache Clean (ACS) and robust multi-OEM automation profiles (One UI, MIUI, ColorOS, AOSP).",
                                "Automated GitHub Actions CI pipeline for unit tests, lint checks, and Debug/Release APK builds.",
                                "Upgraded Room persistence, Jetpack Compose Material 3 1.5.0-alpha15 Expressive APIs, and zero warnings.",
                                "Clean application package ID (com.sweepmaid.app) and professional About & Changelog settings page.",
                            )
                        }
                        changelogItems.forEach { item ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text("•", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Text(
                                    text = item,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanHistoryBarChart(
    history: List<com.example.data.db.CleanHistoryEntity>,
    isRussian: Boolean,
) {
    val recent = remember(history) { history.take(10).reversed() }
    val maxBytes = remember(recent) { recent.maxOfOrNull { it.bytesFreed }?.coerceAtLeast(1L) ?: 1L }
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isRussian) "Последние ${recent.size} уборок" else "Last ${recent.size} cleans",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (isRussian) "Макс: ${Formatters.formatBytes(maxBytes)}" else "Peak: ${Formatters.formatBytes(maxBytes)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
            ) {
                val count = recent.size.coerceAtLeast(1)
                val gap = 8.dp.toPx()
                val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(6f)
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                recent.forEachIndexed { idx, item ->
                    val x = idx * (barW + gap)
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(x, 0f),
                        size = Size(barW, size.height),
                        cornerRadius = radius,
                    )
                    val frac = (item.bytesFreed.toFloat() / maxBytes.toFloat()).coerceIn(0.08f, 1f)
                    val h = size.height * frac
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = radius,
                    )
                }
            }
        }
    }
}

private fun osProfileLabel(selected: OsAutomationProfile, resolved: OsAutomationProfile, isRu: Boolean): String =
    when (selected) {
        OsAutomationProfile.AUTO -> if (isRu) "Авто (${resolved.name})" else "Auto (${resolved.name})"
        OsAutomationProfile.AOSP -> "Pixel / AOSP"
        OsAutomationProfile.ONE_UI -> "Samsung One UI"
        OsAutomationProfile.MIUI -> "MIUI / HyperOS"
        OsAutomationProfile.COLOR_OS -> "ColorOS / Oxygen"
        OsAutomationProfile.EMUI -> "EMUI / MagicOS"
    }

@Composable
private fun SettingsSubPage(
    title: String,
    showBack: Boolean = true,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 4.dp),
            ) {
                if (showBack) {
                    Surface(
                        onClick = onBack,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                )
            }
        }
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.animateContentSize(spring()),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    shape: Shape,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(stiffness = 460f, dampingRatio = 0.62f),
        label = "settings_row_scale",
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun SettingsMetricTile(
    title: String,
    count: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (isPressed) 14.dp else 24.dp,
        animationSpec = spring(stiffness = 420f, dampingRatio = 0.6f),
        label = "metric_tile_corner",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(stiffness = 460f, dampingRatio = 0.6f),
        label = "metric_tile_scale",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surfaceContainer,
        interactionSource = interactionSource,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = count,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
