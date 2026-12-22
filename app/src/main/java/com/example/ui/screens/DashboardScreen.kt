package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.StorageSummary
import com.example.domain.model.ToolId
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphIconButton
import com.example.ui.components.ExpressiveMorphTonalButton
import com.example.ui.components.ExpressiveSectionHeader
import com.example.ui.components.ExpressiveShapeLoadingIndicator
import com.example.ui.components.RoundedCloverShape
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.StorageGaugeRing
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusPositive
import com.example.util.Formatters

private enum class ToolTone { PRIMARY, SECONDARY, TERTIARY }

@Composable
fun DashboardScreen(
    state: MainUiState,
    onScanAll: () -> Unit,
    onCleanAll: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenTool: (ToolId) -> Unit,
    onQuickScanTool: (ToolId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    var showConfirmCleanAll by remember { mutableStateOf(false) }

    val totalCleanableItems = state.corpseItems.count { it.isSelected } +
        state.systemItems.count { it.isSelected } +
        state.appCleanerItems.count { it.isSelectedForClean && it.totalCacheBytes > 0 } +
        state.duplicateClusters.sumOf { cluster -> cluster.files.count { it.isSelected } }

    if (showConfirmCleanAll) {
        ConfirmDeleteDialog(
            itemCount = totalCleanableItems,
            bytes = state.totalReclaimableBytes,
            onConfirm = {
                showConfirmCleanAll = false
                onCleanAll()
            },
            onDismiss = { showConfirmCleanAll = false },
        )
    }

    val toolEntries = remember(
        strings,
        state.corpseItems,
        state.hasScannedCorpse,
        state.systemItems,
        state.hasScannedSystem,
        state.appCleanerItems,
        state.hasScannedAppCleaner,
        state.duplicateClusters,
        state.hasScannedDedup,
        state.appControlItems,
        state.extractedApks,
        state.storageSummary,
        state.mediaCompressCandidates,
        state.permissionStatus.hasUsageStatsAccess,
        state.scanProgress,
    ) {
        val isRu = strings.isRussian
        val corpseBytes = state.corpseItems.sumOf { it.sizeBytes }
        val sysBytes = state.systemItems.sumOf { it.sizeBytes }
        val cacheBytes = state.appCleanerItems.sumOf { it.totalCacheBytes }
        val dupBytes = state.duplicateClusters.sumOf { it.reclaimableBytes }

        fun formatScanMetric(scanned: Boolean, count: Int, bytes: Long): String? {
            if (!scanned) return null
            return when {
                bytes > 0L -> "$count • ${Formatters.formatBytes(bytes)}"
                count > 0 -> if (isRu) "$count эл." else "$count items"
                else -> if (isRu) "Чисто" else "Clean"
            }
        }

        val appCacheMetric = if (!state.hasScannedAppCleaner) {
            null
        } else when {
            cacheBytes > 0L -> "${state.appCleanerItems.count { it.totalCacheBytes > 0L }} • ${Formatters.formatBytes(cacheBytes)}"
            !state.permissionStatus.hasUsageStatsAccess -> if (isRu) "Нужен доступ" else "Needs access"
            state.appCleanerItems.isNotEmpty() -> if (isRu) "${state.appCleanerItems.size} прил." else "${state.appCleanerItems.size} apps"
            else -> if (isRu) "Чисто" else "Clean"
        }

        listOf(
            DashboardToolItem(
                id = ToolId.CORPSE_FINDER,
                title = strings.corpseTitle,
                subtitle = strings.corpseDesc,
                icon = Icons.Outlined.FolderDelete,
                tone = ToolTone.PRIMARY,
                metricText = formatScanMetric(state.hasScannedCorpse, state.corpseItems.size, corpseBytes),
                supportsQuickScan = true,
                isScanning = state.scanProgress.isRunning && state.scanProgress.currentTool == ToolId.CORPSE_FINDER,
                testTag = "tool_card_corpse",
            ),
            DashboardToolItem(
                id = ToolId.SYSTEM_CLEANER,
                title = strings.systemTitle,
                subtitle = strings.systemDesc,
                icon = Icons.Outlined.CleaningServices,
                tone = ToolTone.SECONDARY,
                metricText = formatScanMetric(state.hasScannedSystem, state.systemItems.size, sysBytes),
                supportsQuickScan = true,
                isScanning = state.scanProgress.isRunning && state.scanProgress.currentTool == ToolId.SYSTEM_CLEANER,
                testTag = "tool_card_system",
            ),
            DashboardToolItem(
                id = ToolId.APP_CLEANER,
                title = strings.appCleanerTitle,
                subtitle = strings.appCleanerDesc,
                icon = Icons.Outlined.AutoDelete,
                tone = ToolTone.TERTIARY,
                metricText = appCacheMetric,
                supportsQuickScan = true,
                isScanning = state.scanProgress.isRunning && state.scanProgress.currentTool == ToolId.APP_CLEANER,
                testTag = "tool_card_app_cleaner",
            ),
            DashboardToolItem(
                id = ToolId.DEDUPLICATOR,
                title = strings.dedupTitle,
                subtitle = strings.dedupDesc,
                icon = Icons.Outlined.ContentCopy,
                tone = ToolTone.PRIMARY,
                metricText = formatScanMetric(state.hasScannedDedup, state.duplicateClusters.size, dupBytes),
                supportsQuickScan = true,
                isScanning = state.scanProgress.isRunning && state.scanProgress.currentTool == ToolId.DEDUPLICATOR,
                testTag = "tool_card_dedup",
            ),
            DashboardToolItem(
                id = ToolId.APP_CONTROL,
                title = strings.appControlTitle,
                subtitle = strings.appControlDesc,
                icon = Icons.Outlined.Apps,
                tone = ToolTone.SECONDARY,
                metricText = if (state.appControlItems.isNotEmpty()) {
                    if (isRu) "${state.appControlItems.size} прил." else "${state.appControlItems.size} apps"
                } else null,
                supportsQuickScan = false,
                isScanning = false,
                testTag = "tool_card_app_control",
            ),
            DashboardToolItem(
                id = ToolId.APK_EXTRACTOR,
                title = strings.apkExtractorTitle,
                subtitle = strings.apkExtractorDesc,
                icon = Icons.Outlined.Archive,
                tone = ToolTone.TERTIARY,
                metricText = if (state.extractedApks.isNotEmpty()) {
                    if (isRu) "${state.extractedApks.size} сохр." else "${state.extractedApks.size} saved"
                } else "APK / APKS",
                supportsQuickScan = false,
                isScanning = false,
                testTag = "tool_card_apk_extractor",
            ),
            DashboardToolItem(
                id = ToolId.STORAGE_ANALYZER,
                title = strings.analyzerTitle,
                subtitle = strings.analyzerDesc,
                icon = Icons.Outlined.PieChart,
                tone = ToolTone.PRIMARY,
                metricText = state.storageSummary?.let { Formatters.formatBytes(it.usedBytes) },
                supportsQuickScan = false,
                isScanning = false,
                testTag = "tool_card_analyzer",
            ),
            DashboardToolItem(
                id = ToolId.MEDIA_COMPRESSOR,
                title = if (isRu) "Сжатие медиа" else "Media Compression",
                subtitle = if (isRu) "Уменьшение веса старых фото без заметной потери качества" else "Shrink older photos to save space safely",
                icon = Icons.Outlined.Compress,
                tone = ToolTone.SECONDARY,
                metricText = if (state.mediaCompressCandidates.isNotEmpty()) {
                    if (isRu) "${state.mediaCompressCandidates.size} фото" else "${state.mediaCompressCandidates.size} photos"
                } else null,
                supportsQuickScan = false,
                isScanning = false,
                testTag = "tool_card_media_compressor",
            ),
        )
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isWide = maxWidth >= 840.dp
        val perms = state.permissionStatus
        val shizukuStatus = perms.shizukuStatus
        val shizukuReady = shizukuStatus.isPrivilegedReady
        val privilegeBadgeLabel = when {
            shizukuStatus.isRootMode -> "ROOT ON"
            shizukuStatus.isReady && shizukuStatus.isSui -> "Sui ON"
            shizukuStatus.isReady -> "Shizuku ON"
            shizukuStatus.hasRootBinary -> "Root / Shizuku"
            else -> "Shizuku"
        }

        val heroStorageCard: @Composable () -> Unit = {
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring()),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f),
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.14f),
                                ),
                            ),
                        )
                        .padding(20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Verified,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "PRO FREE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (shizukuReady) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Terminal,
                                        contentDescription = null,
                                        tint = if (shizukuReady) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = privilegeBadgeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (shizukuReady) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = strings.storageTitle,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val summary = state.storageSummary
                                if (summary != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StorageStatPill(
                                            label = strings.usedLabel,
                                            value = Formatters.formatBytes(summary.usedBytes),
                                            dotColor = MaterialTheme.colorScheme.primary,
                                        )
                                        StorageStatPill(
                                            label = strings.freeLabel,
                                            value = Formatters.formatBytes(summary.freeBytes),
                                            dotColor = StatusPositive,
                                        )
                                        StorageStatPill(
                                            label = strings.totalLabel,
                                            value = Formatters.formatBytes(summary.totalBytes),
                                            dotColor = MaterialTheme.colorScheme.outline,
                                        )
                                    }
                                }
                            }
                            StorageGaugeRing(
                                summary = state.storageSummary,
                                reclaimableBytes = state.totalReclaimableBytes,
                            )
                        }

                        state.storageSummary?.let { summary ->
                            StorageBreakdownBar(
                                summary = summary,
                                isRussian = strings.isRussian,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val hasReclaimable = state.totalReclaimableBytes > 0L
                            ExpressiveMorphButton(
                                onClick = onScanAll,
                                enabled = !state.scanProgress.isRunning,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("dashboard_scan_all_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasReclaimable) strings.scanAllShort else strings.scanAll,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (hasReclaimable) {
                                ExpressiveMorphTonalButton(
                                    onClick = {
                                        if (state.preferences.confirmBeforeDelete) {
                                            showConfirmCleanAll = true
                                        } else {
                                            onCleanAll()
                                        }
                                    },
                                    enabled = !state.scanProgress.isRunning,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .testTag("dashboard_clean_all_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteSweep,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = Formatters.formatBytes(state.totalReclaimableBytes),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val accessSetupBanner: @Composable () -> Unit = {
            val grantedCount = listOf(
                perms.hasAllFilesAccess || perms.safTreeUris.isNotEmpty(),
                perms.hasOverlayAccess,
                perms.hasUsageStatsAccess,
                perms.hasAccessibilityEnabled,
                perms.shizukuStatus.isPrivilegedReady,
            ).count { it }
            val ready = grantedCount >= 4
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val corner by animateDpAsState(
                targetValue = if (isPressed) 14.dp else 24.dp,
                animationSpec = spring(stiffness = 420f, dampingRatio = 0.6f),
                label = "setup_banner_corner",
            )
            val scale by animateFloatAsState(
                targetValue = if (isPressed) 0.975f else 1f,
                animationSpec = spring(stiffness = 460f, dampingRatio = 0.6f),
                label = "setup_banner_scale",
            )
            val cardBg = if (ready) {
                MaterialTheme.colorScheme.surfaceContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
            }
            val iconBg = if (ready) StatusPositive.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer
            val iconTint = if (ready) StatusPositive else MaterialTheme.colorScheme.onPrimaryContainer

            Surface(
                onClick = onOpenSetup,
                shape = RoundedCornerShape(corner),
                color = cardBg,
                interactionSource = interactionSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .animateContentSize(spring())
                    .testTag("dashboard_setup_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCloverShape(amplitude = 0.13f))
                            .background(iconBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.setupBannerTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = strings.setupBannerSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = iconBg,
                    ) {
                        Text(
                            text = "$grantedCount/5",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = iconTint,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        val lifetimeStatsRow: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatMiniCard(
                    label = strings.lifetimeFreed,
                    value = Formatters.formatBytes(state.lifetimeBytesFreed),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                StatMiniCard(
                    label = strings.lifetimeFiles,
                    value = state.lifetimeItemsCleaned.toString(),
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1280.dp)
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "scan_banner_wide") {
                        ScanProgressBanner(progress = state.scanProgress)
                    }
                    item(key = "hero_wide") { heroStorageCard() }
                    item(key = "setup_wide") { accessSetupBanner() }
                    item(key = "lifetime_wide") { lifetimeStatsRow() }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "tools_header_wide") {
                        ExpressiveSectionHeader(
                            title = if (strings.isRussian) "Инструменты" else "Tools",
                        )
                    }
                    itemsIndexed(
                        items = toolEntries,
                        key = { _, tool -> tool.id.name },
                    ) { index, tool ->
                        val (containerColor, contentColor) = when (tool.tone) {
                            ToolTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                            ToolTone.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                            ToolTone.TERTIARY -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                        }
                        ToolDashboardRow(
                            item = tool,
                            containerColor = containerColor,
                            contentColor = contentColor,
                            shape = expressiveGroupShape(index, toolEntries.size),
                            onOpen = { onOpenTool(tool.id) },
                            onQuickScan = if (tool.supportsQuickScan) {
                                { onQuickScanTool(tool.id) }
                            } else null,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.Top,
            ) {
                item(key = "scan_banner") {
                    ScanProgressBanner(progress = state.scanProgress)
                    Spacer(Modifier.height(12.dp))
                }

                item {
                    heroStorageCard()
                    Spacer(Modifier.height(12.dp))
                }

                item {
                    accessSetupBanner()
                    Spacer(Modifier.height(12.dp))
                }

                item(key = "lifetime_stats") {
                    lifetimeStatsRow()
                    Spacer(Modifier.height(12.dp))
                }

                item(key = "tools_header") {
                    ExpressiveSectionHeader(
                        title = if (strings.isRussian) "Инструменты" else "Tools",
                    )
                    Spacer(Modifier.height(8.dp))
                }

                itemsIndexed(
                    items = toolEntries,
                    key = { _, tool -> tool.id.name },
                ) { index, tool ->
                    val (containerColor, contentColor) = when (tool.tone) {
                        ToolTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                        ToolTone.SECONDARY -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                        ToolTone.TERTIARY -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                    }
                    Box(modifier = Modifier.padding(bottom = if (index < toolEntries.lastIndex) 2.5.dp else 0.dp)) {
                        ToolDashboardRow(
                            item = tool,
                            containerColor = containerColor,
                            contentColor = contentColor,
                            shape = expressiveGroupShape(index, toolEntries.size),
                            onOpen = { onOpenTool(tool.id) },
                            onQuickScan = if (tool.supportsQuickScan) {
                                { onQuickScanTool(tool.id) }
                            } else null,
                        )
                    }
                }
            }
        }
    }
}

private data class DashboardToolItem(
    val id: ToolId,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tone: ToolTone,
    val metricText: String?,
    val supportsQuickScan: Boolean,
    val isScanning: Boolean,
    val testTag: String,
)

@Composable
private fun StorageBreakdownBar(
    summary: StorageSummary,
    isRussian: Boolean,
) {
    val total = summary.totalBytes.coerceAtLeast(1L).toFloat()
    val appFrac = (summary.appUsedBytes / total).coerceIn(0f, 1f)
    val mediaFrac = (summary.mediaUsedBytes / total).coerceIn(0f, 1f)
    val otherFrac = (summary.otherUsedBytes / total).coerceIn(0f, 1f)
    val freeFrac = (1f - appFrac - mediaFrac - otherFrac).coerceAtLeast(0.02f)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (appFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(appFrac)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            if (mediaFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(mediaFrac)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary),
                )
            }
            if (otherFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(otherFrac)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondary),
                )
            }
            Box(
                modifier = Modifier
                    .weight(freeFrac)
                    .fillMaxHeight()
                    .background(Color.Transparent),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LegendDot(if (isRussian) "Прилож." else "Apps", MaterialTheme.colorScheme.primary)
            LegendDot(if (isRussian) "Медиа" else "Media", MaterialTheme.colorScheme.tertiary)
            LegendDot(if (isRussian) "Другое" else "Other", MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun StorageStatPill(
    label: String,
    value: String,
    dotColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun StatMiniCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum",
                ),
                color = accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ToolDashboardRow(
    item: DashboardToolItem,
    containerColor: Color,
    contentColor: Color,
    shape: Shape,
    onOpen: () -> Unit,
    onQuickScan: (() -> Unit)?,
) {
    val strings = LocalAppStrings.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(stiffness = 460f, dampingRatio = 0.62f),
        label = "tool_row_scale",
    )

    Surface(
        onClick = onOpen,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag(item.testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = contentColor,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.metricText != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = containerColor.copy(alpha = 0.72f),
                    ) {
                        Text(
                            text = item.metricText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = contentColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (onQuickScan != null) {
                ExpressiveMorphIconButton(
                    onClick = onQuickScan,
                    enabled = !item.isScanning,
                    containerColor = containerColor,
                    contentColor = contentColor,
                    modifier = Modifier.size(48.dp),
                ) {
                    if (item.isScanning) {
                        ExpressiveShapeLoadingIndicator(
                            color = contentColor,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = strings.scan,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = strings.open,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(22.dp),
                )
            }
        }
    }
}
