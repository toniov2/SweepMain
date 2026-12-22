package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.MediaCategoryStat
import com.example.domain.model.StorageEntry
import com.example.domain.model.StorageSummary
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ExpressiveContainedLoadingIndicator
import com.example.ui.components.ExpressiveMorphChip
import com.example.ui.components.ExpressiveMorphIconButton
import com.example.ui.components.ExpressiveMorphTonalButton
import com.example.ui.components.ExpressivePillBar
import com.example.ui.components.ExpressiveSectionHeader
import com.example.ui.components.ExpressiveSegmentedPillRow
import com.example.ui.components.MissingPermissionActionCard
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusPositive
import com.example.ui.theme.StatusSky
import com.example.ui.theme.StatusViolet
import com.example.util.Formatters

private enum class AnalyzerMode { OVERVIEW, EXPLORER }
private enum class ExplorerSort { SIZE, NAME, DATE }

private val PROTECTED_ROOT_FOLDERS = setOf(
    "android", "dcim", "documents", "download", "movies", "music", "pictures",
    "ringtones", "notifications", "alarms", "podcasts", "audiobooks", "recordings",
)

@Composable
fun StorageAnalyzerScreen(
    state: MainUiState,
    onNavigateRoot: () -> Unit,
    onOpenSafRoot: (Uri, String) -> Unit,
    onOpenMediaCategory: (String, String) -> Unit,
    onOpenEntry: (StorageEntry) -> Unit,
    onNavigateCrumb: (Int) -> Unit,
    onNavigateUp: () -> Unit,
    onDeleteEntry: (StorageEntry) -> Unit,
    onAddSafFolder: () -> Unit,
    onRemoveSafFolder: (Uri) -> Unit,
    onRefreshAnalyzer: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var mode by remember { mutableStateOf(AnalyzerMode.OVERVIEW) }
    var sort by remember { mutableStateOf(ExplorerSort.SIZE) }
    var pendingDelete by remember { mutableStateOf<StorageEntry?>(null) }

    // If user drills into a category or subfolder, jump straight to Explorer view
    val inSubdirectory = state.analyzerBreadcrumbs.size > 1
    val activeMode = if (inSubdirectory) AnalyzerMode.EXPLORER else mode

    BackHandler(enabled = inSubdirectory || mode == AnalyzerMode.EXPLORER) {
        if (inSubdirectory) onNavigateUp() else mode = AnalyzerMode.OVERVIEW
    }

    pendingDelete?.let { entry ->
        ConfirmDeleteDialog(
            itemCount = 1,
            bytes = entry.sizeBytes,
            onConfirm = {
                pendingDelete = null
                onDeleteEntry(entry)
            },
            onDismiss = { pendingDelete = null },
        )
    }

    val sortedEntries = remember(state.analyzerEntries, sort) {
        when (sort) {
            ExplorerSort.SIZE -> state.analyzerEntries.sortedByDescending { it.sizeBytes }
            ExplorerSort.NAME -> state.analyzerEntries.sortedWith(
                compareByDescending<StorageEntry> { it.isDirectory }.thenBy { it.name.lowercase() },
            )
            ExplorerSort.DATE -> state.analyzerEntries.sortedByDescending { it.lastModified }
        }
    }

    val isAtInternalRoot = state.analyzerBreadcrumbs.size <= 1
    val allZeroSizes = state.analyzerEntries.isNotEmpty() && state.analyzerEntries.all { it.sizeBytes == 0L }

    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val isWide = maxWidth >= 840.dp

        if (isWide) {
            var wideRightShowLargest by remember { mutableStateOf(false) }
            val maxCatBytes = remember(state.mediaCategories) {
                state.mediaCategories.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
            }
            val categoryRows = remember(state.mediaCategories) {
                state.mediaCategories.chunked(2)
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1260.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Left pane: Storage breakdown + Categories + Access notice
                LazyColumn(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.Top,
                ) {
                    item(key = "wide_hero") {
                        StorageBreakdownHeroCard(
                            summary = state.storageSummary,
                            isRussian = strings.isRussian,
                            onRefresh = onRefreshAnalyzer,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    if (state.mediaCategories.isNotEmpty()) {
                        item(key = "wide_cat_hdr") {
                            ExpressiveSectionHeader(
                                title = if (strings.isRussian) "Категории файлов" else "File Categories",
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        item(key = "wide_cat_grid") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                categoryRows.forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        pair.forEach { cat ->
                                            CategoryTile(
                                                cat = cat,
                                                maxBytes = maxCatBytes,
                                                isRussian = strings.isRussian,
                                                onClick = {
                                                    val label = if (strings.isRussian) cat.titleRu else cat.titleEn
                                                    wideRightShowLargest = false
                                                    onOpenMediaCategory(cat.id, label)
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    if (!state.permissionStatus.hasAllFilesAccess) {
                        item(key = "wide_perm") {
                            MissingPermissionActionCard(
                                title = if (strings.isRussian) "Точный анализ папок" else "Full folder analysis",
                                body = if (strings.isRussian) {
                                    "Выдайте «Доступ ко всем файлам» или Shizuku, чтобы сканировать скрытые каталоги и все тяжёлые файлы."
                                } else {
                                    "Grant All Files access or Shizuku to analyze hidden folders and all large files."
                                },
                                actionLabel = if (strings.isRussian) "Открыть" else "Setup",
                                onAction = onOpenSetup,
                            )
                        }
                    }
                }

                // Right pane: Explorer / Largest Files
                LazyColumn(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.Top,
                ) {
                    item(key = "wide_right_toggle") {
                        ExpressiveSegmentedPillRow(
                            options = listOf(
                                false to (if (strings.isRussian) "Проводник" else "Explorer"),
                                true to (if (strings.isRussian) "Самые большие" else "Largest Files"),
                            ),
                            selected = wideRightShowLargest && !inSubdirectory,
                            onSelect = { showLargest ->
                                wideRightShowLargest = showLargest
                                if (showLargest && inSubdirectory) onNavigateRoot()
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    if (wideRightShowLargest && !inSubdirectory) {
                        if (state.analyzerLoading && state.analyzerLargestFiles.isEmpty()) {
                            item(key = "wide_lg_loading") {
                                Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                    ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                                }
                            }
                        } else if (state.analyzerLargestFiles.isEmpty()) {
                            item(key = "wide_lg_empty") {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = if (strings.isRussian) "Крупные файлы не найдены" else "No large files found",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        )
                                        Text(
                                            text = if (strings.isRussian) {
                                                "Нажмите «Обновить» или выдайте доступ к файлам."
                                            } else {
                                                "Tap Refresh or grant All Files access."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(state.analyzerLargestFiles, key = { _, e -> "w_lg_${e.target.id}" }) { idx, entry ->
                                Box(modifier = Modifier.padding(bottom = if (idx < state.analyzerLargestFiles.lastIndex) 2.5.dp else 0.dp)) {
                                    StorageEntryRow(
                                        entry = entry,
                                        isProtected = false,
                                        shape = expressiveGroupShape(idx, state.analyzerLargestFiles.size),
                                        barAccent = StatusCoral,
                                        showPathSubtitle = true,
                                        onOpen = {},
                                        onDelete = {
                                            if (state.preferences.confirmBeforeDelete) pendingDelete = entry
                                            else onDeleteEntry(entry)
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "wide_explorer_controls") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    item {
                                        ExpressiveMorphTonalButton(
                                            onClick = onNavigateRoot,
                                            modifier = Modifier.height(48.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                        ) {
                                            Icon(Icons.Outlined.Smartphone, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (strings.isRussian) "Память" else "Internal", maxLines = 1)
                                        }
                                    }
                                    items(state.permissionStatus.safTreeUris) { uri ->
                                        val label = uri.lastPathSegment?.substringAfterLast(':') ?: "SAF"
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(start = 14.dp),
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    maxLines = 1,
                                                    modifier = Modifier
                                                        .clickable { onOpenSafRoot(uri, label) }
                                                        .padding(vertical = 12.dp, horizontal = 2.dp),
                                                )
                                                IconButton(
                                                    onClick = { onRemoveSafFolder(uri) },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Close,
                                                        contentDescription = strings.delete,
                                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    item {
                                        ExpressiveMorphTonalButton(
                                            onClick = onAddSafFolder,
                                            modifier = Modifier.height(48.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                        ) {
                                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.addFolder, maxLines = 1)
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (state.analyzerBreadcrumbs.size > 1) {
                                        ExpressiveMorphIconButton(
                                            onClick = onNavigateUp,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                        }
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        itemsIndexed(state.analyzerBreadcrumbs) { idx, crumb ->
                                            val isCurrent = idx == state.analyzerBreadcrumbs.lastIndex
                                            ExpressiveMorphChip(
                                                selected = isCurrent,
                                                label = crumb.title,
                                                onClick = { onNavigateCrumb(idx) },
                                            )
                                        }
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        ExpressiveMorphChip(
                                            selected = sort == ExplorerSort.SIZE,
                                            label = if (strings.isRussian) "По размеру" else "Size",
                                            onClick = { sort = ExplorerSort.SIZE },
                                        )
                                    }
                                    item {
                                        ExpressiveMorphChip(
                                            selected = sort == ExplorerSort.NAME,
                                            label = if (strings.isRussian) "По имени" else "Name",
                                            onClick = { sort = ExplorerSort.NAME },
                                        )
                                    }
                                    item {
                                        ExpressiveMorphChip(
                                            selected = sort == ExplorerSort.DATE,
                                            label = if (strings.isRussian) "По дате" else "Date",
                                            onClick = { sort = ExplorerSort.DATE },
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        if (state.analyzerLoading) {
                            item(key = "wide_ex_loading") {
                                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                    ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                                }
                            }
                        } else if (sortedEntries.isEmpty()) {
                            item(key = "wide_ex_empty") {
                                MissingPermissionActionCard(
                                    title = if (strings.isRussian) "Нет доступа к папке" else "Folder restricted",
                                    body = if (strings.isRussian) {
                                        "Выберите категорию слева, выдайте «Доступ ко всем файлам» или добавьте папку SAF."
                                    } else {
                                        "Pick a category on the left, grant All Files access, or add a SAF folder."
                                    },
                                    actionLabel = if (strings.isRussian) "Настроить" else "Setup",
                                    onAction = onOpenSetup,
                                )
                            }
                        } else {
                            itemsIndexed(sortedEntries, key = { _, e -> "w_ex_${e.target.id}" }) { index, entry ->
                                val isProtectedRootDir = isAtInternalRoot &&
                                    entry.isDirectory &&
                                    entry.name.lowercase() in PROTECTED_ROOT_FOLDERS
                                Box(modifier = Modifier.padding(bottom = if (index < sortedEntries.lastIndex) 2.5.dp else 0.dp)) {
                                    StorageEntryRow(
                                        entry = entry,
                                        isProtected = isProtectedRootDir,
                                        shape = expressiveGroupShape(index, sortedEntries.size),
                                        barAccent = if (entry.isDirectory) StatusAmber else StatusSky,
                                        showPathSubtitle = false,
                                        onOpen = { if (entry.isDirectory) onOpenEntry(entry) },
                                        onDelete = {
                                            if (state.preferences.confirmBeforeDelete) pendingDelete = entry
                                            else onDeleteEntry(entry)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.Top,
            ) {
                // 1. Hero Storage Breakdown Card (Segmented Stacked Bar + Real Apps/Media/Other/Free)
                item(key = "hero_breakdown") {
                    StorageBreakdownHeroCard(
                        summary = state.storageSummary,
                        isRussian = strings.isRussian,
                        onRefresh = onRefreshAnalyzer,
                    )
                    Spacer(Modifier.height(12.dp))
                }

                // 2. Mode Switcher (Обзор / Проводник)
                item(key = "mode_switcher") {
                    ExpressiveSegmentedPillRow(
                        options = listOf(
                            AnalyzerMode.OVERVIEW to (if (strings.isRussian) "Обзор" else "Overview"),
                            AnalyzerMode.EXPLORER to (if (strings.isRussian) "Проводник" else "Explorer"),
                        ),
                        selected = activeMode,
                        onSelect = { selected ->
                            mode = selected
                            if (selected == AnalyzerMode.OVERVIEW && inSubdirectory) {
                                onNavigateRoot()
                            }
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                }

            if (activeMode == AnalyzerMode.OVERVIEW) {
                if (state.mediaCategories.isNotEmpty()) {
                    item(key = "categories_header") {
                        ExpressiveSectionHeader(
                            title = if (strings.isRussian) "Категории файлов" else "File Categories",
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    item(key = "categories_grid") {
                        val maxCatBytes = remember(state.mediaCategories) {
                            state.mediaCategories.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
                        }
                        val rows = remember(state.mediaCategories) {
                            state.mediaCategories.chunked(2)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { cat ->
                                        CategoryTile(
                                            cat = cat,
                                            maxBytes = maxCatBytes,
                                            isRussian = strings.isRussian,
                                            onClick = {
                                                val label = if (strings.isRussian) cat.titleRu else cat.titleEn
                                                mode = AnalyzerMode.EXPLORER
                                                onOpenMediaCategory(cat.id, label)
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }

                if (!state.permissionStatus.hasAllFilesAccess) {
                    item(key = "overview_perm") {
                        MissingPermissionActionCard(
                            title = if (strings.isRussian) "Точный анализ папок" else "Full folder analysis",
                            body = if (strings.isRussian) {
                                "Выдайте «Доступ ко всем файлам» или Shizuku, чтобы сканировать скрытые каталоги и все тяжёлые файлы."
                            } else {
                                "Grant All Files access or Shizuku to analyze hidden folders and all large files."
                            },
                            actionLabel = if (strings.isRussian) "Открыть" else "Setup",
                            onAction = onOpenSetup,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }

                item(key = "largest_header") {
                    ExpressiveSectionHeader(
                        title = if (strings.isRussian) "Самые большие файлы" else "Largest Files",
                    )
                    Spacer(Modifier.height(8.dp))
                }

                if (state.analyzerLoading && state.analyzerLargestFiles.isEmpty()) {
                    item(key = "largest_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                        }
                    }
                } else if (state.analyzerLargestFiles.isEmpty()) {
                    item(key = "largest_empty") {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (strings.isRussian) "Крупные файлы не найдены" else "No large files found",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = if (strings.isRussian) {
                                        "Нажмите «Обновить» или выдайте доступ к файлам для глубокого поиска."
                                    } else {
                                        "Tap Refresh or grant All Files access to scan all storage."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = state.analyzerLargestFiles,
                        key = { _, entry -> "lg_${entry.target.id}" },
                    ) { idx, entry ->
                        Box(modifier = Modifier.padding(bottom = if (idx < state.analyzerLargestFiles.lastIndex) 2.5.dp else 0.dp)) {
                            StorageEntryRow(
                                entry = entry,
                                isProtected = false,
                                shape = expressiveGroupShape(idx, state.analyzerLargestFiles.size),
                                barAccent = StatusCoral,
                                showPathSubtitle = true,
                                onOpen = {},
                                onDelete = {
                                    if (state.preferences.confirmBeforeDelete) {
                                        pendingDelete = entry
                                    } else {
                                        onDeleteEntry(entry)
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                // EXPLORER MODE (virtualized!)
                item(key = "explorer_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item {
                                ExpressiveMorphTonalButton(
                                    onClick = onNavigateRoot,
                                    modifier = Modifier.height(48.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) {
                                    Icon(Icons.Outlined.Smartphone, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (strings.isRussian) "Память" else "Internal", maxLines = 1)
                                }
                            }
                            items(state.permissionStatus.safTreeUris) { uri ->
                                val label = uri.lastPathSegment?.substringAfterLast(':') ?: "SAF"
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 14.dp, end = 0.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .clickable { onOpenSafRoot(uri, label) }
                                                .padding(vertical = 12.dp, horizontal = 2.dp),
                                        )
                                        IconButton(
                                            onClick = { onRemoveSafFolder(uri) },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = strings.delete,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                ExpressiveMorphTonalButton(
                                    onClick = onAddSafFolder,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("analyzer_add_saf_button"),
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                ) {
                                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.addFolder, maxLines = 1)
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (state.analyzerBreadcrumbs.size > 1) {
                                ExpressiveMorphIconButton(
                                    onClick = onNavigateUp,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(state.analyzerBreadcrumbs) { idx, crumb ->
                                    val isCurrent = idx == state.analyzerBreadcrumbs.lastIndex
                                    ExpressiveMorphChip(
                                        selected = isCurrent,
                                        label = crumb.title,
                                        onClick = { onNavigateCrumb(idx) },
                                    )
                                }
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                ExpressiveMorphChip(
                                    selected = sort == ExplorerSort.SIZE,
                                    label = if (strings.isRussian) "По размеру" else "Size",
                                    onClick = { sort = ExplorerSort.SIZE },
                                )
                            }
                            item {
                                ExpressiveMorphChip(
                                    selected = sort == ExplorerSort.NAME,
                                    label = if (strings.isRussian) "По имени" else "Name",
                                    onClick = { sort = ExplorerSort.NAME },
                                )
                            }
                            item {
                                ExpressiveMorphChip(
                                    selected = sort == ExplorerSort.DATE,
                                    label = if (strings.isRussian) "По дате" else "Date",
                                    onClick = { sort = ExplorerSort.DATE },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                if (isAtInternalRoot && allZeroSizes && !state.permissionStatus.hasAllFilesAccess && !state.analyzerLoading) {
                    item(key = "explorer_perm") {
                        MissingPermissionActionCard(
                            title = if (strings.isRussian) "Ограниченный доступ к размерам" else "Sizes restricted by Android",
                            body = if (strings.isRussian) {
                                "Выдайте «Доступ ко всем файлам» или выберите папку SAF."
                            } else {
                                "Grant All Files access or add a SAF folder for directory sizes."
                            },
                            actionLabel = if (strings.isRussian) "Настроить" else "Setup",
                            onAction = onOpenSetup,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }

                if (state.analyzerLoading) {
                    item(key = "explorer_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) { ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp)) }
                    }
                } else if (sortedEntries.isEmpty()) {
                    item(key = "explorer_empty") {
                        MissingPermissionActionCard(
                            title = if (strings.isRussian) "Нет доступа к папке" else "Folder restricted",
                            body = if (strings.isRussian) {
                                "Выберите категорию в «Обзоре», выдайте «Доступ ко всем файлам» или добавьте папку SAF."
                            } else {
                                "Pick a category in Overview, grant All Files access, or add a SAF folder."
                            },
                            actionLabel = if (strings.isRussian) "Настроить" else "Setup",
                            onAction = onOpenSetup,
                        )
                    }
                } else {
                    itemsIndexed(
                        items = sortedEntries,
                        key = { _, entry -> "ex_${entry.target.id}" },
                    ) { index, entry ->
                        val isProtectedRootDir = isAtInternalRoot &&
                            entry.isDirectory &&
                            entry.name.lowercase() in PROTECTED_ROOT_FOLDERS
                        Box(modifier = Modifier.padding(bottom = if (index < sortedEntries.lastIndex) 2.5.dp else 0.dp)) {
                            StorageEntryRow(
                                entry = entry,
                                isProtected = isProtectedRootDir,
                                shape = expressiveGroupShape(index, sortedEntries.size),
                                barAccent = if (entry.isDirectory) StatusAmber else StatusSky,
                                showPathSubtitle = false,
                                onOpen = { if (entry.isDirectory) onOpenEntry(entry) },
                                onDelete = {
                                    if (state.preferences.confirmBeforeDelete) {
                                        pendingDelete = entry
                                    } else {
                                        onDeleteEntry(entry)
                                    }
                                },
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
private fun StorageBreakdownHeroCard(
    summary: StorageSummary?,
    isRussian: Boolean,
    onRefresh: () -> Unit,
) {
    val total = summary?.totalBytes?.coerceAtLeast(1L) ?: 1L
    val apps = summary?.appUsedBytes ?: 0L
    val media = summary?.mediaUsedBytes ?: 0L
    val other = summary?.otherUsedBytes ?: 0L
    val free = summary?.freeBytes ?: 0L
    val used = summary?.usedBytes ?: 0L

    val appFrac = (apps.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val mediaFrac = (media.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val otherFrac = (other.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val freeFrac = (free.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val usedPercent = ((used.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = if (isRussian) "Занято $usedPercent%" else "$usedPercent% used",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (isRussian) {
                            "${Formatters.formatBytes(used)} из ${Formatters.formatBytes(total)}"
                        } else {
                            "${Formatters.formatBytes(used)} of ${Formatters.formatBytes(total)}"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveMorphIconButton(
                    onClick = onRefresh,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
            }

            // Segmented stacked storage bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (appFrac > 0.01f) {
                    Box(
                        modifier = Modifier
                            .weight(appFrac.coerceAtLeast(0.03f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                if (mediaFrac > 0.01f) {
                    Box(
                        modifier = Modifier
                            .weight(mediaFrac.coerceAtLeast(0.03f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(StatusSky),
                    )
                }
                if (otherFrac > 0.01f) {
                    Box(
                        modifier = Modifier
                            .weight(otherFrac.coerceAtLeast(0.03f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(StatusViolet),
                    )
                }
                if (freeFrac > 0.01f) {
                    Box(
                        modifier = Modifier
                            .weight(freeFrac.coerceAtLeast(0.03f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(StatusPositive.copy(alpha = 0.25f)),
                    )
                }
            }

            // Clean 2x2 legend
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LegendPill(
                        label = if (isRussian) "Приложения" else "Apps",
                        value = Formatters.formatBytes(apps),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    LegendPill(
                        label = if (isRussian) "Медиа и файлы" else "Media",
                        value = Formatters.formatBytes(media),
                        color = StatusSky,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LegendPill(
                        label = if (isRussian) "Система / Прочее" else "System / Other",
                        value = Formatters.formatBytes(other),
                        color = StatusViolet,
                        modifier = Modifier.weight(1f),
                    )
                    LegendPill(
                        label = if (isRussian) "Свободно" else "Free",
                        value = Formatters.formatBytes(free),
                        color = StatusPositive,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CategoryTile(
    cat: MediaCategoryStat,
    maxBytes: Long,
    isRussian: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (icon, color) = categoryVisuals(cat.id, MaterialTheme.colorScheme.primary)
    val barProgress = if (cat.totalBytes > 0L) {
        (cat.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.05f, 1f)
    } else {
        0f
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(color.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = "${cat.count}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isRussian) cat.titleRu else cat.titleEn,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = Formatters.formatBytes(cat.totalBytes),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (cat.totalBytes > 0L) color else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressivePillBar(
                progress = barProgress,
                height = 5.dp,
                fillColor = color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
    }
}

private fun categoryVisuals(id: String, primary: Color): Pair<ImageVector, Color> = when (id) {
    "images" -> Icons.Outlined.Image to primary
    "videos" -> Icons.Outlined.VideoFile to StatusSky
    "audio" -> Icons.Outlined.AudioFile to StatusAmber
    "docs" -> Icons.Outlined.Description to StatusViolet
    "apks" -> Icons.Outlined.Android to StatusPositive
    else -> Icons.Outlined.Download to StatusCoral
}

@Composable
private fun StorageEntryRow(
    entry: StorageEntry,
    isProtected: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    barAccent: Color,
    showPathSubtitle: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onOpen,
        enabled = entry.isDirectory || !showPathSubtitle,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(barAccent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (entry.isDirectory) Icons.Outlined.Folder else Icons.AutoMirrored.Outlined.InsertDriveFile,
                    contentDescription = null,
                    tint = barAccent,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = Formatters.formatBytes(entry.sizeBytes),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (entry.sizeBytes > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showPathSubtitle && entry.target.displayPath.isNotBlank()) {
                    Text(
                        text = entry.target.displayPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(5.dp))
                ExpressivePillBar(
                    progress = if (entry.sizeBytes > 0L) entry.parentShare.coerceIn(0.04f, 1f) else 0f,
                    height = 5.dp,
                    fillColor = barAccent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
            if (isProtected) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
