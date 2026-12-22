package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Launch
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppStorageInfo
import com.example.i18n.LocalAppStrings
import com.example.ui.AppSortOrder
import com.example.ui.MainUiState
import com.example.ui.components.CachedAppIcon
import com.example.ui.components.ExpressiveContainedLoadingIndicator
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphChip
import com.example.ui.components.ExpressiveMorphTonalButton
import com.example.ui.components.ExpressiveSearchBar
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusSky
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppControlScreen(
    state: MainUiState,
    onSearchChange: (String) -> Unit,
    onSortChange: (AppSortOrder) -> Unit,
    onToggleSystemApps: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onLaunchApp: (String) -> Unit,
    onOpenInfo: (String) -> Unit,
    onExportApk: (AppStorageInfo) -> Unit,
    onUninstallApp: (String) -> Unit,
    onExcludeApp: (AppStorageInfo) -> Unit,
    onForceStopShizuku: (String) -> Unit,
    onClearCacheShizuku: (String) -> Unit,
    onClearDataShizuku: (String) -> Unit,
    onToggleEnabledShizuku: (String, Boolean) -> Unit,
) {
    val strings = LocalAppStrings.current
    var selectedApp by remember { mutableStateOf<AppStorageInfo?>(null) }
    val shizukuReady = state.permissionStatus.shizukuStatus.isPrivilegedReady

    val filteredApps = remember(state.appControlItems, state.appSearchQuery, state.appSortOrder) {
        val query = state.appSearchQuery.trim().lowercase()
        val matched = if (query.isEmpty()) {
            state.appControlItems
        } else {
            state.appControlItems.filter {
                it.appName.lowercase().contains(query) || it.packageName.lowercase().contains(query)
            }
        }
        when (state.appSortOrder) {
            AppSortOrder.SIZE_DESC -> matched.sortedByDescending { it.totalBytes }
            AppSortOrder.NAME_ASC -> matched.sortedBy { it.appName.lowercase() }
            AppSortOrder.UPDATED_DESC -> matched.sortedByDescending { it.updateTime }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val isWide = maxWidth >= 840.dp

        val shizukuStatus = state.permissionStatus.shizukuStatus
        val shizukuLabel = when {
            shizukuStatus.isRootMode -> "ROOT (su)"
            shizukuStatus.isSui && shizukuStatus.isReady -> "Sui"
            else -> "Shizuku"
        }

        if (!isWide) {
            selectedApp?.let { app ->
                ModalBottomSheet(onDismissRequest = { selectedApp = null }) {
                    AppDetailInspectorContent(
                        app = app,
                        shizukuReady = shizukuReady,
                        shizukuLabel = shizukuLabel,
                        onLaunchApp = { onLaunchApp(app.packageName); selectedApp = null },
                        onOpenInfo = { onOpenInfo(app.packageName); selectedApp = null },
                        onExportApk = { onExportApk(app); selectedApp = null },
                        onExcludeApp = { onExcludeApp(app); selectedApp = null },
                        onForceStopShizuku = { onForceStopShizuku(app.packageName); selectedApp = null },
                        onToggleEnabledShizuku = { onToggleEnabledShizuku(app.packageName, !app.isEnabled); selectedApp = null },
                        onClearCacheShizuku = { onClearCacheShizuku(app.packageName); selectedApp = null },
                        onClearDataShizuku = { onClearDataShizuku(app.packageName); selectedApp = null },
                        onUninstallApp = { onUninstallApp(app.packageName); selectedApp = null },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 28.dp),
                    )
                }
            }
        }

        val listPane: @Composable (Modifier) -> Unit = { colMod ->
            Column(modifier = colMod) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExpressiveSearchBar(
                        query = state.appSearchQuery,
                        placeholder = strings.searchAppsHint,
                        onQueryChange = onSearchChange,
                        testTag = "app_control_search",
                        trailingAction = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ) {
                                    Text(
                                        text = if (strings.isRussian) "${filteredApps.size} шт." else "${filteredApps.size}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                IconButton(onClick = onRefresh) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "Refresh",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                    )

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            ExpressiveMorphChip(
                                selected = state.preferences.includeSystemApps,
                                label = strings.showSystemApps,
                                onClick = { onToggleSystemApps(!state.preferences.includeSystemApps) },
                            )
                        }
                        item {
                            ExpressiveMorphChip(
                                selected = state.appSortOrder == AppSortOrder.SIZE_DESC,
                                label = if (strings.isRussian) "По размеру" else "By Size",
                                onClick = { onSortChange(AppSortOrder.SIZE_DESC) },
                            )
                        }
                        item {
                            ExpressiveMorphChip(
                                selected = state.appSortOrder == AppSortOrder.NAME_ASC,
                                label = if (strings.isRussian) "По имени" else "By Name",
                                onClick = { onSortChange(AppSortOrder.NAME_ASC) },
                            )
                        }
                        item {
                            ExpressiveMorphChip(
                                selected = state.appSortOrder == AppSortOrder.UPDATED_DESC,
                                label = if (strings.isRussian) "Недавние" else "Recent",
                                onClick = { onSortChange(AppSortOrder.UPDATED_DESC) },
                            )
                        }
                    }
                }

                if (state.appControlLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(2.5.dp),
                    ) {
                        itemsIndexed(filteredApps, key = { _, app -> app.packageName }) { index, app ->
                            val isSelected = isWide && selectedApp?.packageName == app.packageName
                            Surface(
                                onClick = { selectedApp = app },
                                shape = expressiveGroupShape(index, filteredApps.size),
                                color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CachedAppIcon(packageName = app.packageName, modifier = Modifier.size(44.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = if (app.isSystemApp) {
                                            StatusSky.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        },
                                    ) {
                                        Text(
                                            text = Formatters.formatBytes(app.totalBytes),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = if (app.isSystemApp) StatusSky else MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1240.dp)
                    .padding(end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                listPane(Modifier.weight(1f).fillMaxHeight())
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight()
                        .padding(vertical = 12.dp),
                ) {
                    val activeApp = selectedApp ?: filteredApps.firstOrNull()
                    if (activeApp == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (strings.isRussian) "Выберите приложение для просмотра" else "Select an app to inspect",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        AppDetailInspectorContent(
                            app = activeApp,
                            shizukuReady = shizukuReady,
                            shizukuLabel = shizukuLabel,
                            onLaunchApp = { onLaunchApp(activeApp.packageName) },
                            onOpenInfo = { onOpenInfo(activeApp.packageName) },
                            onExportApk = { onExportApk(activeApp) },
                            onExcludeApp = { onExcludeApp(activeApp) },
                            onForceStopShizuku = { onForceStopShizuku(activeApp.packageName) },
                            onToggleEnabledShizuku = { onToggleEnabledShizuku(activeApp.packageName, !activeApp.isEnabled) },
                            onClearCacheShizuku = { onClearCacheShizuku(activeApp.packageName) },
                            onClearDataShizuku = { onClearDataShizuku(activeApp.packageName) },
                            onUninstallApp = { onUninstallApp(activeApp.packageName) },
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp),
                        )
                    }
                }
            }
        } else {
            listPane(
                Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
            )
        }
    }
}

@Composable
private fun AppDetailInspectorContent(
    app: AppStorageInfo,
    shizukuReady: Boolean,
    shizukuLabel: String,
    onLaunchApp: () -> Unit,
    onOpenInfo: () -> Unit,
    onExportApk: () -> Unit,
    onExcludeApp: () -> Unit,
    onForceStopShizuku: () -> Unit,
    onToggleEnabledShizuku: () -> Unit,
    onClearCacheShizuku: () -> Unit,
    onClearDataShizuku: () -> Unit,
    onUninstallApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CachedAppIcon(packageName = app.packageName, modifier = Modifier.size(52.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!app.isEnabled) {
                Surface(shape = CircleShape, color = StatusAmber.copy(alpha = 0.2f)) {
                    Text(
                        text = if (strings.isRussian) "Откл." else "Frozen",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = StatusAmber,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DetailMetricRow(
                    if (strings.isRussian) "Версия" else "Version",
                    "${app.versionName} (${app.versionCode})",
                )
                DetailMetricRow("SDK", "min ${app.minSdk} • target ${app.targetSdk}")
                DetailMetricRow(
                    if (strings.isRussian) "Обновлён" else "Updated",
                    Formatters.formatShortDate(app.updateTime),
                )
                DetailMetricRow(
                    if (strings.isRussian) "Размер APK" else "APK Size",
                    Formatters.formatBytes(app.apkSizeBytes) + if (app.isSplitApk) " (SPLIT)" else "",
                )
                if (app.appBytes > 0L) {
                    DetailMetricRow(
                        if (strings.isRussian) "Данные / Кэш" else "Data / Cache",
                        "${Formatters.formatBytes(app.dataBytes)} / ${Formatters.formatBytes(app.cacheBytes)}",
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExpressiveMorphButton(
                onClick = onLaunchApp,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.launchApp, maxLines = 1)
            }
            ExpressiveMorphTonalButton(
                onClick = onOpenInfo,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.appInfo, maxLines = 1)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExpressiveMorphTonalButton(
                onClick = onExportApk,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.exportApk, maxLines = 1)
            }
            ExpressiveMorphTonalButton(
                onClick = onExcludeApp,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
            ) {
                Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.exclude, maxLines = 1)
            }
        }

        if (shizukuReady) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = StatusSky.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Terminal, contentDescription = null, tint = StatusSky, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${shizukuLabel.ifBlank { "Shizuku" }} Power Actions",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = StatusSky,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveMorphTonalButton(
                            onClick = onForceStopShizuku,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Outlined.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (strings.isRussian) "Стоп" else "Force Stop", maxLines = 1)
                        }
                        ExpressiveMorphTonalButton(
                            onClick = onToggleEnabledShizuku,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Outlined.AcUnit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (app.isEnabled) (if (strings.isRussian) "Заморозка" else "Freeze")
                                else (if (strings.isRussian) "Включить" else "Unfreeze"),
                                maxLines = 1,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveMorphTonalButton(
                            onClick = onClearCacheShizuku,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (strings.isRussian) "Кэш" else "Clear Cache", maxLines = 1)
                        }
                        ExpressiveMorphTonalButton(
                            onClick = onClearDataShizuku,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = StatusCoral.copy(alpha = 0.16f),
                                contentColor = StatusCoral,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text(if (strings.isRussian) "Сброс" else "Clear Data", maxLines = 1)
                        }
                    }
                }
            }
        }

        if (!app.isSystemApp) {
            ExpressiveMorphButton(
                onClick = onUninstallApp,
                colors = ButtonDefaults.buttonColors(containerColor = StatusCoral),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.uninstallApp)
            }
        }
    }
}

@Composable
private fun DetailMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}
