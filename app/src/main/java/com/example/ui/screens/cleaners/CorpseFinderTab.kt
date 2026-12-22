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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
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
import com.example.domain.model.CorpseItem
import com.example.domain.model.CorpseReason
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.components.CleanEmptyStateCard
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.MissingPermissionActionCard
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.SoftDiamondShape
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.util.Formatters

@Composable
fun CorpseFinderTab(
    state: MainUiState,
    onScan: () -> Unit,
    onToggleItem: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onClean: () -> Unit,
    onExcludePath: (CorpseItem) -> Unit,
    onOpenSetup: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var showConfirm by remember { mutableStateOf(false) }

    val selectedItems = remember(state.corpseItems) { state.corpseItems.filter { it.isSelected } }
    val selectedBytes = remember(selectedItems) { selectedItems.sumOf { it.sizeBytes } }
    val hasStorageAccess = state.permissionStatus.hasAllFilesAccess || state.permissionStatus.safTreeUris.isNotEmpty()

    if (showConfirm) {
        ConfirmDeleteDialog(
            itemCount = selectedItems.size,
            bytes = selectedBytes,
            onConfirm = {
                showConfirm = false
                onClean()
            },
            onDismiss = { showConfirm = false },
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
                            .testTag("corpse_scan_button"),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.scan,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    if (selectedItems.isNotEmpty()) {
                        ExpressiveMorphButton(
                            onClick = {
                                if (state.preferences.confirmBeforeDelete) showConfirm = true else onClean()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusCoral),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("corpse_clean_button"),
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = Formatters.formatBytes(selectedBytes),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (!hasStorageAccess && !state.scanProgress.isRunning && state.corpseItems.isEmpty()) {
                item(key = "missing_perm") {
                    MissingPermissionActionCard(
                        title = if (strings.isRussian) "Нужен доступ к файлам" else "Storage access needed",
                        body = if (strings.isRussian) {
                            "Выдайте доступ ко всем файлам или SAF-папке, чтобы искать остатки приложений."
                        } else {
                            "Grant All Files or SAF folder access to scan for orphaned app leftovers."
                        },
                        actionLabel = strings.open,
                        onAction = onOpenSetup,
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (state.corpseItems.isNotEmpty()) {
                item(key = "selection_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${selectedItems.size}/${state.corpseItems.size}",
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

            if (state.corpseItems.isEmpty() && !state.scanProgress.isRunning) {
                item(key = "empty") {
                    CleanEmptyStateCard(
                        title = if (state.hasScannedCorpse) strings.nothingFoundTitle else strings.corpseTitle,
                        hint = if (state.hasScannedCorpse) strings.nothingFoundHint else strings.corpseDesc,
                        actionLabel = strings.scan,
                        onAction = onScan,
                        icon = Icons.Outlined.FolderDelete,
                        showActionButton = false,
                        badgeShape = SoftDiamondShape(),
                    )
                }
            } else if (isWide) {
                val rows = state.corpseItems.chunked(2)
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
                                CorpseItemCard(
                                    item = item,
                                    isRussian = strings.isRussian,
                                    shape = RoundedCornerShape(20.dp),
                                    onToggle = { onToggleItem(item.id) },
                                    onExclude = { onExcludePath(item) },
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
                    items = state.corpseItems,
                    key = { _, item -> item.id },
                ) { index, item ->
                    Box(modifier = Modifier.padding(bottom = if (index < state.corpseItems.lastIndex) 2.5.dp else 0.dp)) {
                        CorpseItemCard(
                            item = item,
                            isRussian = strings.isRussian,
                            shape = expressiveGroupShape(index, state.corpseItems.size),
                            onToggle = { onToggleItem(item.id) },
                            onExclude = { onExcludePath(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CorpseItemCard(
    item: CorpseItem,
    isRussian: Boolean,
    shape: Shape,
    onToggle: () -> Unit,
    onExclude: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val reasonLabel = when (item.reason) {
        CorpseReason.UNINSTALLED_APP_DATA -> if (isRussian) "Данные удалённого ПО" else "Uninstalled app data"
        CorpseReason.EMPTY_ORPHAN_FOLDER -> if (isRussian) "Пустая сиротская папка" else "Empty orphan folder"
        CorpseReason.ORPHAN_OBB_OR_MEDIA -> if (isRussian) "Остаток OBB / Media" else "Orphan OBB / Media"
    }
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
                imageVector = Icons.Outlined.FolderDelete,
                contentDescription = null,
                tint = StatusCoral,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.packageName,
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = StatusAmber.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = reasonLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = "${Formatters.formatBytes(item.sizeBytes)} • ${item.fileCount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            IconButton(onClick = onExclude) {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = strings.exclude,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
