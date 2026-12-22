package com.example.ui.screens.cleaners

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.SystemCleanItem
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.components.CleanEmptyStateCard
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphTonalButton
import com.example.ui.components.ExpressiveSwitch
import com.example.ui.components.MissingPermissionActionCard
import com.example.ui.components.RoundedCloverShape
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusCoral
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemCleanerTab(
    state: MainUiState,
    onScan: () -> Unit,
    onToggleItem: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onClean: () -> Unit,
    onExcludeItem: (SystemCleanItem) -> Unit,
    onToggleBuiltInFilter: (String, Boolean) -> Unit,
    onAddCustomFilter: (String, String, String) -> Unit,
    onToggleCustomFilter: (Long, Boolean) -> Unit,
    onDeleteCustomFilter: (Long) -> Unit,
    onOpenSetup: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showAddFilterDialog by remember { mutableStateOf(false) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    val selected = remember(state.systemItems) { state.systemItems.filter { it.isSelected } }
    val selectedBytes = remember(selected) { selected.sumOf { it.sizeBytes } }
    val hasStorageAccess = state.permissionStatus.hasAllFilesAccess || state.permissionStatus.safTreeUris.isNotEmpty()

    if (showConfirmDelete) {
        ConfirmDeleteDialog(
            itemCount = selected.size,
            bytes = selectedBytes,
            onConfirm = {
                showConfirmDelete = false
                onClean()
            },
            onDismiss = { showConfirmDelete = false },
        )
    }

    if (showFiltersSheet) {
        ModalBottomSheet(onDismissRequest = { showFiltersSheet = false }) {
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
                    Text(
                        text = strings.filters,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    FilledTonalButton(
                        onClick = { showAddFilterDialog = true },
                        shape = CircleShape,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addCustomFilter)
                    }
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(2.5.dp),
                ) {
                    val totalFilters = state.builtInFilters.size + state.customFilters.size
                    itemsIndexed(state.builtInFilters, key = { _, spec -> spec.id }) { idx, spec ->
                        val enabled = spec.id in state.preferences.enabledBuiltInFilterIds
                        Surface(
                            shape = expressiveGroupShape(idx, totalFilters, 22.dp, 6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                ) {
                                    Text(
                                        text = if (strings.isRussian) spec.titleRu else spec.titleEn,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = if (strings.isRussian) spec.descRu else spec.descEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = enabled,
                                    onCheckedChange = { onToggleBuiltInFilter(spec.id, it) },
                                )
                            }
                        }
                    }
                    itemsIndexed(state.customFilters, key = { _, cf -> "custom_${cf.id}" }) { cIdx, cf ->
                        Surface(
                            shape = expressiveGroupShape(state.builtInFilters.size + cIdx, totalFilters, 22.dp, 6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                ) {
                                    Text(
                                        text = cf.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            cf.extensionsCsv.takeIf { it.isNotBlank() }?.let { "ext: $it" },
                                            cf.pathContains.takeIf { it.isNotBlank() }?.let { "path: $it" },
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpressiveSwitch(
                                    checked = cf.enabled,
                                    onCheckedChange = { onToggleCustomFilter(cf.id, it) },
                                )
                                IconButton(onClick = { onDeleteCustomFilter(cf.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = strings.delete, tint = StatusCoral)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddFilterDialog) {
        var name by remember { mutableStateOf("") }
        var extensions by remember { mutableStateOf("") }
        var pathContains by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFilterDialog = false },
            title = { Text(strings.addCustomFilter) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (strings.isRussian) "Название" else "Filter Name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = extensions,
                        onValueChange = { extensions = it },
                        label = { Text(if (strings.isRussian) "Расширения (напр. bak,tmp)" else "Extensions (e.g. bak,tmp)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = pathContains,
                        onValueChange = { pathContains = it },
                        label = { Text(if (strings.isRussian) "Путь содержит (необяз.)" else "Path contains (optional)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank() && (extensions.isNotBlank() || pathContains.isNotBlank())) {
                            onAddCustomFilter(name, extensions, pathContains)
                            showAddFilterDialog = false
                        }
                    },
                ) { Text(if (strings.isRussian) "Сохранить" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddFilterDialog = false }) { Text(strings.cancel) }
            },
        )
    }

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

            item(key = "actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExpressiveMorphButton(
                        onClick = onScan,
                        enabled = !state.scanProgress.isRunning,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("system_scan_button"),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.scan,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    ExpressiveMorphTonalButton(
                        onClick = { showFiltersSheet = true },
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("system_filters_button"),
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.filters)
                    }
                    if (selected.isNotEmpty()) {
                        ExpressiveMorphButton(
                            onClick = {
                                if (state.preferences.confirmBeforeDelete) showConfirmDelete = true else onClean()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusCoral),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("system_clean_button"),
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Formatters.formatBytes(selectedBytes))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (!hasStorageAccess && !state.scanProgress.isRunning && state.systemItems.isEmpty()) {
                item(key = "missing_perm") {
                    MissingPermissionActionCard(
                        title = if (strings.isRussian) "Нужен доступ к файлам" else "Storage access needed",
                        body = if (strings.isRussian) {
                            "Выдайте доступ ко всем файлам для глубокого поиска логов, временных файлов и пустых папок."
                        } else {
                            "Grant All Files access for deep scanning of logs, temp files, and empty folders."
                        },
                        actionLabel = strings.open,
                        onAction = onOpenSetup,
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (state.systemItems.isNotEmpty()) {
                item(key = "selection_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${selected.size}/${state.systemItems.size}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row {
                            TextButton(onClick = { onSelectAll(true) }) { Text(strings.selectAll) }
                            TextButton(onClick = { onSelectAll(false) }) { Text(strings.deselectAll) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            if (state.systemItems.isEmpty() && !state.scanProgress.isRunning) {
                item(key = "empty") {
                    CleanEmptyStateCard(
                        title = if (state.hasScannedSystem) strings.nothingFoundTitle else strings.systemTitle,
                        hint = if (state.hasScannedSystem) strings.nothingFoundHint else strings.systemDesc,
                        actionLabel = strings.scan,
                        onAction = onScan,
                        icon = Icons.Outlined.CleaningServices,
                        showActionButton = false,
                        badgeShape = RoundedCloverShape(amplitude = 0.13f),
                    )
                }
            } else if (isWide) {
                val rows = state.systemItems.chunked(2)
                itemsIndexed(
                    items = rows,
                    key = { idx, pair -> "${idx}_${pair.first().id}" },
                ) { rowIdx, pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (rowIdx < rows.lastIndex) 8.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { item ->
                            Box(modifier = Modifier.weight(1f)) {
                                SystemItemCard(
                                    item = item,
                                    excludeDescription = strings.exclude,
                                    shape = RoundedCornerShape(20.dp),
                                    onToggle = { onToggleItem(item.id) },
                                    onExclude = { onExcludeItem(item) },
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
                    items = state.systemItems,
                    key = { _, item -> item.id },
                ) { index, item ->
                    Box(modifier = Modifier.padding(bottom = if (index < state.systemItems.lastIndex) 2.5.dp else 0.dp)) {
                        SystemItemCard(
                            item = item,
                            excludeDescription = strings.exclude,
                            shape = expressiveGroupShape(index, state.systemItems.size),
                            onToggle = { onToggleItem(item.id) },
                            onExclude = { onExcludeItem(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemItemCard(
    item: SystemCleanItem,
    excludeDescription: String,
    shape: androidx.compose.ui.graphics.Shape,
    onToggle: () -> Unit,
    onExclude: () -> Unit,
) {
    Surface(
        onClick = onToggle,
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
            Checkbox(checked = item.isSelected, onCheckedChange = { onToggle() })
            Icon(
                imageVector = Icons.Outlined.CleaningServices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.target.displayPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = item.filterName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = Formatters.formatBytes(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
            IconButton(onClick = onExclude) {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = excludeDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
