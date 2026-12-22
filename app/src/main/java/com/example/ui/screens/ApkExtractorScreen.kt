package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import com.example.ui.components.CachedAppIcon
import com.example.ui.components.ExpressiveContainedLoadingIndicator
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphChip
import com.example.ui.components.ExpressiveMorphTonalButton
import com.example.ui.components.ExpressiveShapeLoadingIndicator
import com.example.ui.components.ScallopedCookieShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppStorageInfo
import com.example.domain.model.ExtractedApkInfo
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.components.ExpressiveSearchBar
import com.example.ui.components.ExpressiveSegmentedPillRow
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusViolet
import com.example.util.Formatters

private enum class ApkSortMode { NAME, SIZE }

@Composable
fun ApkExtractorScreen(
    state: MainUiState,
    onSearchChange: (String) -> Unit,
    onToggleSystemApps: (Boolean) -> Unit,
    onToggleSelectApp: (String) -> Unit,
    onSelectAllVisible: (List<String>, Boolean) -> Unit,
    onExtractSingle: (AppStorageInfo) -> Unit,
    onExtractSelected: () -> Unit,
    onRefreshExtracted: () -> Unit,
    onShareExtracted: (ExtractedApkInfo) -> Unit,
    onInstallExtracted: (ExtractedApkInfo) -> Unit,
    onDeleteExtracted: (ExtractedApkInfo) -> Unit,
    onOpenFolder: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var showExtractedList by remember { mutableStateOf(false) }
    var splitOnly by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(ApkSortMode.NAME) }
    var extractedQuery by remember { mutableStateOf("") }

    val filteredApps = remember(state.appControlItems, state.appSearchQuery, splitOnly, sortMode) {
        val q = state.appSearchQuery.trim().lowercase()
        val list = state.appControlItems.filter { app ->
            (!splitOnly || app.isSplitApk) &&
                (q.isEmpty() || app.appName.lowercase().contains(q) || app.packageName.lowercase().contains(q))
        }
        when (sortMode) {
            ApkSortMode.NAME -> list.sortedBy { it.appName.lowercase() }
            ApkSortMode.SIZE -> list.sortedByDescending { it.apkSizeBytes }
        }
    }
    val selectedApps = remember(state.appControlItems) {
        state.appControlItems.filter { it.isSelectedForExtract }
    }
    val filteredExtracted = remember(state.extractedApks, extractedQuery) {
        val q = extractedQuery.trim().lowercase()
        if (q.isEmpty()) state.extractedApks
        else state.extractedApks.filter { it.fileName.lowercase().contains(q) }
    }
    val totalExtractedBytes = remember(state.extractedApks) {
        state.extractedApks.sumOf { it.sizeBytes }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val isWide = maxWidth >= 780.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = if (isWide) 1120.dp else 720.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExpressiveSegmentedPillRow(
                    options = listOf(
                        false to "${strings.appsTab} (${filteredApps.size})",
                        true to "${strings.extractedTab} (${state.extractedApks.size})",
                    ),
                    selected = showExtractedList,
                    onSelect = { show ->
                        showExtractedList = show
                        if (show) onRefreshExtracted()
                    },
                    modifier = Modifier.testTag("apk_mode_toggle"),
                )

                if (state.apkExtracting) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExpressiveShapeLoadingIndicator(
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = state.apkExtractStatus.ifBlank {
                                    if (strings.isRussian) "Извлечение APK..." else "Extracting APK..."
                                },
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (!showExtractedList) {
                    ExpressiveSearchBar(
                        query = state.appSearchQuery,
                        placeholder = strings.searchAppsHint,
                        onQueryChange = onSearchChange,
                        testTag = "apk_extractor_search",
                        trailingAction = {
                            IconButton(onClick = onRefreshExtracted) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Refresh",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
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
                                selected = splitOnly,
                                label = "Split APK",
                                onClick = { splitOnly = !splitOnly },
                            )
                        }
                        item {
                            ExpressiveMorphChip(
                                selected = sortMode == ApkSortMode.NAME,
                                label = if (strings.isRussian) "По имени" else "By Name",
                                onClick = { sortMode = ApkSortMode.NAME },
                            )
                        }
                        item {
                            ExpressiveMorphChip(
                                selected = sortMode == ApkSortMode.SIZE,
                                label = if (strings.isRussian) "По размеру" else "By Size",
                                onClick = { sortMode = ApkSortMode.SIZE },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (strings.isRussian) "${selectedApps.size}/${filteredApps.size}" else "${selectedApps.size}/${filteredApps.size}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row {
                            TextButton(
                                onClick = { onSelectAllVisible(filteredApps.map { it.packageName }, true) },
                            ) { Text(strings.selectAll) }
                            TextButton(
                                onClick = { onSelectAllVisible(filteredApps.map { it.packageName }, false) },
                            ) { Text(strings.deselectAll) }
                        }
                    }

                    if (selectedApps.isNotEmpty()) {
                        ExpressiveMorphButton(
                            onClick = onExtractSelected,
                            enabled = !state.apkExtracting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("apk_extract_selected_btn"),
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${strings.extractSelected} (${selectedApps.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                } else {
                    ExpressiveSearchBar(
                        query = extractedQuery,
                        placeholder = if (strings.isRussian) "Поиск среди сохранённых APK…" else "Search saved APKs…",
                        onQueryChange = { extractedQuery = it },
                        testTag = "apk_extracted_search",
                        trailingAction = {
                            if (state.extractedApks.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.padding(end = 6.dp),
                                ) {
                                    Text(
                                        text = Formatters.formatBytes(totalExtractedBytes),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        },
                    )
                    ExpressiveMorphTonalButton(
                        onClick = onOpenFolder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("apk_open_folder_btn"),
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (strings.isRussian) "Открыть Downloads/SweepMaid_APKs" else "Open Downloads/SweepMaid_APKs",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (!showExtractedList) {
                if (state.appControlLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isWide) 8.dp else 2.5.dp),
                    ) {
                        if (isWide) {
                            val pairs = filteredApps.chunked(2)
                            items(pairs) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { app ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            ApkAppRowCard(
                                                app = app,
                                                shape = RoundedCornerShape(22.dp),
                                                apkExtracting = state.apkExtracting,
                                                exportApkLabel = strings.exportApk,
                                                onToggleSelect = { onToggleSelectApp(app.packageName) },
                                                onExtractSingle = { onExtractSingle(app) },
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            itemsIndexed(filteredApps, key = { _, app -> app.packageName }) { index, app ->
                                ApkAppRowCard(
                                    app = app,
                                    shape = expressiveGroupShape(index, filteredApps.size),
                                    apkExtracting = state.apkExtracting,
                                    exportApkLabel = strings.exportApk,
                                    onToggleSelect = { onToggleSelectApp(app.packageName) },
                                    onExtractSingle = { onExtractSingle(app) },
                                )
                            }
                        }
                    }
                }
            } else {
                if (filteredExtracted.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(ScallopedCookieShape(lobes = 8, amplitude = 0.085f))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Archive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = if (state.extractedApks.isNotEmpty()) {
                                    if (strings.isRussian) "Ничего не найдено по запросу." else "No saved APKs match your search."
                                } else if (strings.isRussian) {
                                    "Пока нет сохранённых APK.\nФайлы сохраняются в Downloads/SweepMaid_APKs."
                                } else {
                                    "No extracted APKs yet.\nFiles are saved to Downloads/SweepMaid_APKs."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isWide) 8.dp else 2.5.dp),
                    ) {
                        if (isWide) {
                            val pairs = filteredExtracted.chunked(2)
                            items(pairs) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { info ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            ExtractedApkRowCard(
                                                info = info,
                                                shape = RoundedCornerShape(22.dp),
                                                isRussian = strings.isRussian,
                                                deleteLabel = strings.delete,
                                                onInstall = { onInstallExtracted(info) },
                                                onShare = { onShareExtracted(info) },
                                                onDelete = { onDeleteExtracted(info) },
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            itemsIndexed(filteredExtracted, key = { _, info -> info.id }) { index, info ->
                                ExtractedApkRowCard(
                                    info = info,
                                    shape = expressiveGroupShape(index, filteredExtracted.size),
                                    isRussian = strings.isRussian,
                                    deleteLabel = strings.delete,
                                    onInstall = { onInstallExtracted(info) },
                                    onShare = { onShareExtracted(info) },
                                    onDelete = { onDeleteExtracted(info) },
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
private fun ApkAppRowCard(
    app: AppStorageInfo,
    shape: androidx.compose.ui.graphics.Shape,
    apkExtracting: Boolean,
    exportApkLabel: String,
    onToggleSelect: () -> Unit,
    onExtractSingle: () -> Unit,
) {
    Surface(
        onClick = onToggleSelect,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = app.isSelectedForExtract,
                onCheckedChange = { onToggleSelect() },
            )
            CachedAppIcon(packageName = app.packageName, modifier = Modifier.size(42.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "v${app.versionName} • ${Formatters.formatBytes(app.apkSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (app.isSplitApk) {
                    Spacer(Modifier.height(3.dp))
                    Surface(
                        shape = CircleShape,
                        color = StatusViolet.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "SPLIT • ${app.splitSourceDirs.size + 1} APKs (.apks)",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusViolet,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            IconButton(
                onClick = onExtractSingle,
                enabled = !apkExtracting,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = exportApkLabel,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ExtractedApkRowCard(
    info: ExtractedApkInfo,
    shape: androidx.compose.ui.graphics.Shape,
    isRussian: Boolean,
    deleteLabel: String,
    onInstall: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        (if (info.isBundle) StatusViolet else StatusAmber).copy(alpha = 0.16f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (info.isBundle) Icons.Outlined.FolderZip else Icons.Outlined.Archive,
                    contentDescription = null,
                    tint = if (info.isBundle) StatusViolet else StatusAmber,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info.fileName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${Formatters.formatBytes(info.sizeBytes)} • ${Formatters.formatShortDate(info.lastModified)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onInstall) {
                Icon(
                    imageVector = Icons.Outlined.InstallMobile,
                    contentDescription = if (isRussian) "Установить / открыть" else "Install / Open",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onShare) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = "Share",
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = deleteLabel,
                    tint = StatusCoral,
                )
            }
        }
    }
}
