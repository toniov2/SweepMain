package com.example.ui.screens.cleaners

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppStorageInfo
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.components.CachedAppIcon
import com.example.ui.components.CleanEmptyStateCard
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphChip
import com.example.ui.components.ExpressiveMorphTonalButton
import com.example.ui.components.RoundedHexagonShape
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.expressiveGroupShape
import com.example.util.Formatters

private enum class AppCleanerFilter {
    ALL,
    USER_ONLY,
    SYSTEM_ONLY,
    WITH_CACHE,
}

@Composable
fun AppCleanerTab(
    state: MainUiState,
    onScan: () -> Unit,
    onToggleApp: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onCleanDirect: () -> Unit,
    onCleanViaShizuku: () -> Unit,
    onStartAutoClean: () -> Unit,
    onStopAutoClean: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenAppInfo: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var activeFilter by remember { mutableStateOf(AppCleanerFilter.ALL) }
    val protectSystem = state.preferences.protectSystemPackages

    val filteredApps = remember(state.appCleanerItems, activeFilter) {
        when (activeFilter) {
            AppCleanerFilter.ALL -> state.appCleanerItems
            AppCleanerFilter.USER_ONLY -> state.appCleanerItems.filter { !it.isSystemApp }
            AppCleanerFilter.SYSTEM_ONLY -> state.appCleanerItems.filter { it.isSystemApp }
            AppCleanerFilter.WITH_CACHE -> state.appCleanerItems.filter { it.totalCacheBytes > 0L }
        }
    }
    val userCount = remember(state.appCleanerItems) { state.appCleanerItems.count { !it.isSystemApp } }
    val systemCount = remember(state.appCleanerItems) { state.appCleanerItems.count { it.isSystemApp } }
    val withCacheCount = remember(state.appCleanerItems) { state.appCleanerItems.count { it.totalCacheBytes > 0L } }
    val protectedCount = remember(state.appCleanerItems) { state.appCleanerItems.count { it.isProtectedSystemApp } }

    val selectedApps = remember(state.appCleanerItems, protectSystem) {
        state.appCleanerItems.filter {
            it.isSelectedForClean && !(protectSystem && it.isProtectedSystemApp)
        }
    }
    val selectedCacheBytes = remember(selectedApps) { selectedApps.sumOf { it.totalCacheBytes } }
    val shizukuReady = state.permissionStatus.shizukuStatus.isPrivilegedReady
    var showAcsHistory by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val isWide = maxWidth >= 780.dp
        val containerMaxWidth = if (isWide) 1040.dp else 720.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = containerMaxWidth),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            item(key = "scan_banner") {
                ScanProgressBanner(progress = state.scanProgress)
                Spacer(Modifier.height(10.dp))
            }

            if (!state.permissionStatus.hasUsageStatsAccess) {
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = if (strings.isRussian) {
                                    "Нужен доступ «Статистика использования», чтобы видеть реальный кэш обычных и системных приложений."
                                } else {
                                    "Grant Usage Access to read exact system cache sizes for normal and system apps."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            ExpressiveMorphTonalButton(
                                onClick = onOpenSetup,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("app_cleaner_grant_usage_button"),
                            ) {
                                Text(
                                    text = if (strings.isRussian) "Выдать доступ" else "Grant access",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (state.automationState.isActive || state.automationState.lastLog.isNotBlank() || state.automationState.logHistory.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (state.automationState.isActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(spring()),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (state.automationState.isActive) {
                                            "ACS ${state.automationState.currentIndex + 1}/${state.automationState.queue.size} (✓${state.automationState.clearedClicks} • ↷${state.automationState.skippedCount})"
                                        } else {
                                            if (strings.isRussian) {
                                                "Последний запуск ACS (✓${state.automationState.clearedClicks} • ↷${state.automationState.skippedCount})"
                                            } else {
                                                "Last ACS run (✓${state.automationState.clearedClicks} • ↷${state.automationState.skippedCount})"
                                            }
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = state.automationState.lastLog.ifBlank { state.automationState.currentPackage ?: "" },
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (state.automationState.logHistory.isNotEmpty()) {
                                        TextButton(
                                            onClick = { showAcsHistory = !showAcsHistory },
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Text(
                                                text = if (showAcsHistory) {
                                                    if (strings.isRussian) "Скрыть" else "Hide"
                                                } else {
                                                    if (strings.isRussian) "Лог (${state.automationState.logHistory.size})" else "Logs (${state.automationState.logHistory.size})"
                                                },
                                            )
                                        }
                                    }
                                    if (state.automationState.isActive) {
                                        ExpressiveMorphTonalButton(
                                            onClick = onStopAutoClean,
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("app_cleaner_cancel_button"),
                                        ) {
                                            Icon(Icons.Outlined.Stop, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (strings.isRussian) "Отменить" else "Cancel")
                                        }
                                    }
                                }
                            }
                            if (showAcsHistory && state.automationState.logHistory.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    state.automationState.logHistory.takeLast(10).reversed().forEach { line ->
                                        Text(
                                            text = "• $line",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ExpressiveMorphButton(
                            onClick = onScan,
                            enabled = !state.scanProgress.isRunning,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("app_cleaner_scan_button"),
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.scan,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        if (selectedApps.isNotEmpty()) {
                            ExpressiveMorphTonalButton(
                                onClick = onCleanDirect,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("app_cleaner_direct_button"),
                            ) {
                                Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.clearAccessibleCaches, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (selectedApps.isNotEmpty()) {
                        if (shizukuReady) {
                            ExpressiveMorphButton(
                                onClick = onCleanViaShizuku,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("app_cleaner_shizuku_button"),
                            ) {
                                Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${strings.shizukuCleanCache} (${Formatters.formatBytes(selectedCacheBytes)})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        ExpressiveMorphButton(
                            onClick = {
                                if (state.permissionStatus.hasAccessibilityEnabled) {
                                    onStartAutoClean()
                                } else {
                                    onOpenSetup()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("app_cleaner_acs_button"),
                        ) {
                            Icon(Icons.Outlined.AutoDelete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.permissionStatus.hasAccessibilityEnabled) {
                                    "${strings.autoClearCaches} (${selectedApps.size} • ${Formatters.formatBytes(selectedCacheBytes)})"
                                } else {
                                    if (strings.isRussian) {
                                        "Включить автоочистку кэша (ACS)"
                                    } else {
                                        "Enable Accessibility Auto-Cache Clean"
                                    }
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (state.appCleanerItems.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                ExpressiveMorphChip(
                                    selected = activeFilter == AppCleanerFilter.ALL,
                                    label = (if (strings.isRussian) "Все" else "All") + " (${state.appCleanerItems.size})",
                                    onClick = { activeFilter = AppCleanerFilter.ALL },
                                )
                            }
                            item {
                                ExpressiveMorphChip(
                                    selected = activeFilter == AppCleanerFilter.USER_ONLY,
                                    label = (if (strings.isRussian) "Обычные" else "User") + " ($userCount)",
                                    onClick = { activeFilter = AppCleanerFilter.USER_ONLY },
                                )
                            }
                            item {
                                ExpressiveMorphChip(
                                    selected = activeFilter == AppCleanerFilter.SYSTEM_ONLY,
                                    label = (if (strings.isRussian) "Системные" else "System") + " ($systemCount)",
                                    onClick = { activeFilter = AppCleanerFilter.SYSTEM_ONLY },
                                )
                            }
                            item {
                                ExpressiveMorphChip(
                                    selected = activeFilter == AppCleanerFilter.WITH_CACHE,
                                    label = (if (strings.isRussian) "С кэшем" else "With cache") + " ($withCacheCount)",
                                    onClick = { activeFilter = AppCleanerFilter.WITH_CACHE },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "${selectedApps.size} / ${state.appCleanerItems.size}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (protectedCount > 0 && protectSystem) {
                                    Text(
                                        text = if (strings.isRussian) {
                                            "Защищено от очистки: $protectedCount"
                                        } else {
                                            "Protected system apps: $protectedCount"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row {
                                TextButton(onClick = { onSelectAll(true) }) {
                                    Text(if (strings.isRussian) "Выбрать все" else "Select all")
                                }
                                TextButton(onClick = { onSelectAll(false) }) {
                                    Text(if (strings.isRussian) "Сбросить" else "None")
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (filteredApps.isEmpty() && !state.scanProgress.isRunning) {
                item(key = "empty") {
                    CleanEmptyStateCard(
                        title = strings.appCleanerTitle,
                        hint = if (state.appCleanerItems.isNotEmpty()) {
                            if (strings.isRussian) "Нет приложений в этой категории." else "No apps match this filter."
                        } else {
                            strings.appCleanerDesc
                        },
                        actionLabel = strings.scan,
                        onAction = onScan,
                        icon = Icons.Outlined.AutoDelete,
                        showActionButton = false,
                        badgeShape = RoundedHexagonShape(),
                    )
                }
            } else if (isWide) {
                val rows = filteredApps.chunked(2)
                itemsIndexed(
                    items = rows,
                    key = { idx, pair -> "${idx}_${pair.first().packageName}" },
                ) { rowIdx, pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (rowIdx < rows.lastIndex) 8.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { app ->
                            val isLocked = protectSystem && app.isProtectedSystemApp
                            Box(modifier = Modifier.weight(1f)) {
                                AppCleanerRow(
                                    app = app,
                                    isLocked = isLocked,
                                    isRussian = strings.isRussian,
                                    shape = RoundedCornerShape(20.dp),
                                    onToggle = { if (!isLocked) onToggleApp(app.packageName) },
                                    onOpenInfo = { onOpenAppInfo(app.packageName) },
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredApps,
                    key = { _, app -> app.packageName },
                ) { index, app ->
                    val isLocked = protectSystem && app.isProtectedSystemApp
                    Box(modifier = Modifier.padding(bottom = if (index < filteredApps.lastIndex) 2.5.dp else 0.dp)) {
                        AppCleanerRow(
                            app = app,
                            isLocked = isLocked,
                            isRussian = strings.isRussian,
                            shape = expressiveGroupShape(index, filteredApps.size),
                            onToggle = { if (!isLocked) onToggleApp(app.packageName) },
                            onOpenInfo = { onOpenAppInfo(app.packageName) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCleanerRow(
    app: AppStorageInfo,
    isLocked: Boolean,
    isRussian: Boolean,
    shape: Shape,
    onToggle: () -> Unit,
    onOpenInfo: () -> Unit,
) {
    Surface(
        onClick = onToggle,
        enabled = !isLocked,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLocked) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = if (isRussian) "Защищено" else "Protected",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Checkbox(
                    checked = app.isSelectedForClean,
                    onCheckedChange = { onToggle() },
                )
            }
            CachedAppIcon(
                packageName = app.packageName,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isLocked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (app.totalCacheBytes > 0L) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ) {
                        Text(
                            text = if (app.totalCacheBytes > 0L) {
                                (if (isRussian) "Кэш: " else "Cache: ") + Formatters.formatBytes(app.totalCacheBytes)
                            } else {
                                if (isRussian) "Кэш: 0 B" else "Cache: 0 B"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (app.totalCacheBytes > 0L) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (app.isProtectedSystemApp) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = if (isRussian) "Защищено" else "Protected",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    } else if (app.isSystemApp) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = if (isRussian) "Системное" else "System",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            IconButton(onClick = onOpenInfo) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = "App Info",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
