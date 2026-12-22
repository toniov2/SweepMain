package com.example.ui.screens.cleaners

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PlayArrow
import com.example.data.prefs.DuplicateKeepStrategy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.DuplicateCluster
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.components.CleanEmptyStateCard
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphChip
import com.example.ui.components.MissingPermissionActionCard
import com.example.ui.components.PebbleShape
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusViolet
import com.example.util.Formatters
import java.io.File

@Composable
fun DeduplicatorTab(
    state: MainUiState,
    onScan: () -> Unit,
    onSetSimilarityMode: (Boolean) -> Unit,
    onToggleFile: (String, String) -> Unit,
    onApplyRule: (DuplicateKeepStrategy) -> Unit,
    onSelectAllDuplicates: () -> Unit,
    onClean: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var showConfirm by remember { mutableStateOf(false) }

    val selectedCount = remember(state.duplicateClusters) {
        state.duplicateClusters.sumOf { c -> c.files.count { it.isSelected } }
    }
    val reclaimable = remember(state.duplicateClusters) {
        state.duplicateClusters.sumOf { it.reclaimableBytes }
    }
    val hasStorageAccess = state.permissionStatus.hasAllFilesAccess || state.permissionStatus.safTreeUris.isNotEmpty()

    if (showConfirm) {
        ConfirmDeleteDialog(
            itemCount = selectedCount,
            bytes = reclaimable,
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

            item {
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
                            .testTag("dedup_scan_button"),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.scan,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    if (selectedCount > 0) {
                        ExpressiveMorphButton(
                            onClick = {
                                if (state.preferences.confirmBeforeDelete) showConfirm = true else onClean()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusCoral),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("dedup_clean_button"),
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = Formatters.formatBytes(reclaimable),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            item(key = "dedup_mode_chips") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        ExpressiveMorphChip(
                            selected = !state.preferences.duplicateSimilarityMode,
                            onClick = { onSetSimilarityMode(false) },
                            label = if (strings.isRussian) "Точные (SHA-256)" else "Exact (SHA-256)",
                        )
                    }
                    item {
                        ExpressiveMorphChip(
                            selected = state.preferences.duplicateSimilarityMode,
                            onClick = { onSetSimilarityMode(true) },
                            label = if (strings.isRussian) {
                                "Похожие фото (dHash ≤ ${state.preferences.similarityThreshold})"
                            } else {
                                "Similar Photos (dHash ≤ ${state.preferences.similarityThreshold})"
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (!hasStorageAccess && !state.scanProgress.isRunning && state.duplicateClusters.isEmpty()) {
                item {
                    MissingPermissionActionCard(
                        title = if (strings.isRussian) "Нужен доступ к файлам" else "Storage access needed",
                        body = if (strings.isRussian) {
                            "Без полного доступа проверяются только медиафайлы MediaStore."
                        } else {
                            "Without All Files access, only MediaStore files are checked for duplicates."
                        },
                        actionLabel = strings.open,
                        onAction = onOpenSetup,
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (state.duplicateClusters.isNotEmpty()) {
                item {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            ExpressiveMorphChip(
                                selected = state.preferences.duplicateKeepStrategy == DuplicateKeepStrategy.OLDEST,
                                onClick = { onApplyRule(DuplicateKeepStrategy.OLDEST) },
                                label = strings.keepOldest,
                            )
                        }
                        item {
                            ExpressiveMorphChip(
                                selected = state.preferences.duplicateKeepStrategy == DuplicateKeepStrategy.NEWEST,
                                onClick = { onApplyRule(DuplicateKeepStrategy.NEWEST) },
                                label = strings.keepNewest,
                            )
                        }
                        item {
                            ExpressiveMorphChip(
                                selected = state.preferences.duplicateKeepStrategy == DuplicateKeepStrategy.SHORTEST_PATH,
                                onClick = { onApplyRule(DuplicateKeepStrategy.SHORTEST_PATH) },
                                label = if (strings.isRussian) "Короткий путь" else "Shortest path",
                            )
                        }
                        if (state.preferences.allowDeleteAllDuplicates) {
                            item {
                                ExpressiveMorphChip(
                                    selected = false,
                                    onClick = onSelectAllDuplicates,
                                    label = if (strings.isRussian) "Удалить всё" else "Delete all",
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (state.duplicateClusters.isEmpty() && !state.scanProgress.isRunning) {
                item(key = "empty") {
                    CleanEmptyStateCard(
                        title = if (state.hasScannedDedup) strings.nothingFoundTitle else strings.dedupTitle,
                        hint = if (state.hasScannedDedup) strings.nothingFoundHint else strings.dedupDesc,
                        actionLabel = strings.scan,
                        onAction = onScan,
                        icon = Icons.Outlined.ContentCopy,
                        showActionButton = false,
                        badgeShape = PebbleShape(),
                    )
                }
            } else if (isWide) {
                val rows = state.duplicateClusters.chunked(2)
                itemsIndexed(
                    items = rows,
                    key = { idx, pair -> "${idx}_${pair.first().hash}" },
                ) { rowIdx, pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (rowIdx < rows.lastIndex) 10.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { cluster ->
                            Box(modifier = Modifier.weight(1f)) {
                                DuplicateClusterCard(
                                    cluster = cluster,
                                    isRussian = strings.isRussian,
                                    shape = RoundedCornerShape(22.dp),
                                    onToggleFile = { fileId -> onToggleFile(cluster.hash, fileId) },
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
                    items = state.duplicateClusters,
                    key = { _, cluster -> cluster.hash },
                ) { index, cluster ->
                    Box(modifier = Modifier.padding(bottom = if (index < state.duplicateClusters.lastIndex) 2.5.dp else 0.dp)) {
                        DuplicateClusterCard(
                            cluster = cluster,
                            isRussian = strings.isRussian,
                            shape = expressiveGroupShape(index, state.duplicateClusters.size),
                            onToggleFile = { fileId -> onToggleFile(cluster.hash, fileId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicateClusterCard(
    cluster: DuplicateCluster,
    isRussian: Boolean,
    shape: Shape,
    onToggleFile: (String) -> Unit,
) {
    val firstFile = cluster.files.firstOrNull()

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (firstFile != null && firstFile.mimeType.startsWith("image/")) {
                    val model: Any? = firstFile.target.filePath?.let { File(it) } ?: firstFile.target.contentUri
                    AsyncImage(
                        model = model,
                        contentDescription = firstFile.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = firstFile?.name ?: cluster.hash.take(12),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (cluster.isSimilarCluster) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                        ) {
                            Text(
                                text = if (cluster.isSimilarCluster) {
                                    "${cluster.files.size}× • ${if (isRussian) "Похожие (dHash)" else "Similar (dHash)"}"
                                } else {
                                    "${cluster.files.size}× • ${Formatters.formatBytes(cluster.fileSize)}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (cluster.isSimilarCluster) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (!cluster.isSimilarCluster) {
                            Text(
                                text = "SHA: ${cluster.hash.take(8)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            cluster.files.forEach { file ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = file.isSelected,
                        onCheckedChange = { onToggleFile(file.id) },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.target.displayPath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${Formatters.formatBytes(file.sizeBytes)} • ${Formatters.formatDate(file.lastModified)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
