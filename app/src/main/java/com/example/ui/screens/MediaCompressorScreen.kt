package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.ui.components.ExpressiveSlider
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.engine.CompressPreviewResult
import com.example.domain.engine.MediaCandidateType
import com.example.domain.engine.MediaCompressCandidate
import com.example.i18n.LocalAppStrings
import com.example.ui.components.ExpressiveContainedLoadingIndicator
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphChip
import com.example.ui.components.ExpressivePillBar
import com.example.ui.components.ExpressiveSectionHeader
import com.example.ui.components.ExpressiveSwitch
import com.example.ui.components.expressiveGroupShape
import com.example.ui.theme.StatusPositive
import com.example.ui.theme.StatusSky
import com.example.util.Formatters
import java.io.File

@Composable
fun MediaCompressorScreen(
    candidates: List<MediaCompressCandidate>,
    isBusy: Boolean,
    statusText: String,
    progressFraction: Float,
    preserveExif: Boolean,
    previewResult: CompressPreviewResult?,
    onTogglePreserveExif: (Boolean) -> Unit,
    onScan: (minAgeDays: Int, includeVideos: Boolean) -> Unit,
    onToggleItem: (String) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onPreviewItem: (MediaCompressCandidate, quality: Int, maxDim: Int) -> Unit,
    onDismissPreview: () -> Unit,
    onCompress: (quality: Int, maxDim: Int) -> Unit,
) {
    val strings = LocalAppStrings.current
    var quality by remember { mutableIntStateOf(80) }
    var minAgeDays by remember { mutableIntStateOf(0) }
    var maxDim by remember { mutableIntStateOf(0) }
    var includeVideos by remember { mutableStateOf(true) }

    val selected = remember(candidates) { candidates.filter { it.isSelected } }
    val selectedBytes = remember(selected) { selected.sumOf { it.sizeBytes } }
    val estSavingsPct = ((100 - quality) * 1.15f).toInt().coerceIn(5, 82)
    val estSavedBytes = (selectedBytes * estSavingsPct) / 100L

    if (previewResult != null) {
        MediaBeforeAfterPreviewDialog(
            preview = previewResult,
            isRussian = strings.isRussian,
            onDismiss = onDismissPreview,
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val isWide = maxWidth >= 840.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1220.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.88f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MediaCompressorInfoBanner(isRussian = strings.isRussian)
                    MediaCompressorOptionsCard(
                        quality = quality,
                        onQualityChange = { quality = it },
                        minAgeDays = minAgeDays,
                        onMinAgeChange = { minAgeDays = it },
                        maxDim = maxDim,
                        onMaxDimChange = { maxDim = it },
                        includeVideos = includeVideos,
                        onIncludeVideosChange = { includeVideos = it },
                        preserveExif = preserveExif,
                        onTogglePreserveExif = onTogglePreserveExif,
                        estSavingsPct = estSavingsPct,
                        estSavedBytes = estSavedBytes,
                        selectedCount = selected.size,
                        isBusy = isBusy,
                        statusText = statusText,
                        progressFraction = progressFraction,
                        onScan = { onScan(minAgeDays, includeVideos) },
                        onCompress = { onCompress(quality, maxDim) },
                    )
                    Spacer(Modifier.height(16.dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1.12f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.Top,
                ) {
                    if (candidates.isNotEmpty()) {
                        item(key = "header") {
                            MediaCandidatesHeader(
                                selectedCount = selected.size,
                                totalCount = candidates.size,
                                isRussian = strings.isRussian,
                                selectAllLabel = strings.selectAll,
                                deselectAllLabel = strings.deselectAll,
                                onSelectAll = onSelectAll,
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        itemsIndexed(candidates, key = { _, item -> item.id }) { idx, item ->
                            Box(modifier = Modifier.padding(bottom = if (idx < candidates.lastIndex) 2.5.dp else 0.dp)) {
                                MediaCandidateRow(
                                    item = item,
                                    shape = expressiveGroupShape(idx, candidates.size),
                                    isBusy = isBusy,
                                    isRussian = strings.isRussian,
                                    onToggle = { onToggleItem(item.id) },
                                    onPreview = { onPreviewItem(item, quality, maxDim) },
                                )
                            }
                        }
                    } else if (isBusy) {
                        item(key = "loading") {
                            Box(modifier = Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                                ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                            }
                        }
                    } else {
                        item(key = "empty_wide") {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = if (strings.isRussian) "Список кандидатов пуст" else "No media candidates scanned yet",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = if (strings.isRussian) {
                                            "Нажмите «Сканировать» слева, чтобы найти фото и видео для сжатия."
                                        } else {
                                            "Tap Scan on the left to locate images and videos ready for compression."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                item {
                    MediaCompressorInfoBanner(isRussian = strings.isRussian)
                    Spacer(Modifier.height(12.dp))
                }

                item {
                    MediaCompressorOptionsCard(
                        quality = quality,
                        onQualityChange = { quality = it },
                        minAgeDays = minAgeDays,
                        onMinAgeChange = { minAgeDays = it },
                        maxDim = maxDim,
                        onMaxDimChange = { maxDim = it },
                        includeVideos = includeVideos,
                        onIncludeVideosChange = { includeVideos = it },
                        preserveExif = preserveExif,
                        onTogglePreserveExif = onTogglePreserveExif,
                        estSavingsPct = estSavingsPct,
                        estSavedBytes = estSavedBytes,
                        selectedCount = selected.size,
                        isBusy = isBusy,
                        statusText = statusText,
                        progressFraction = progressFraction,
                        onScan = { onScan(minAgeDays, includeVideos) },
                        onCompress = { onCompress(quality, maxDim) },
                    )
                    Spacer(Modifier.height(12.dp))
                }

                if (candidates.isNotEmpty()) {
                    item {
                        MediaCandidatesHeader(
                            selectedCount = selected.size,
                            totalCount = candidates.size,
                            isRussian = strings.isRussian,
                            selectAllLabel = strings.selectAll,
                            deselectAllLabel = strings.deselectAll,
                            onSelectAll = onSelectAll,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    itemsIndexed(
                        items = candidates,
                        key = { _, item -> item.id },
                    ) { idx, item ->
                        Box(modifier = Modifier.padding(bottom = if (idx < candidates.lastIndex) 2.5.dp else 0.dp)) {
                            MediaCandidateRow(
                                item = item,
                                shape = expressiveGroupShape(idx, candidates.size),
                                isBusy = isBusy,
                                isRussian = strings.isRussian,
                                onToggle = { onToggleItem(item.id) },
                                onPreview = { onPreviewItem(item, quality, maxDim) },
                            )
                        }
                    }
                } else if (isBusy) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaCompressorInfoBanner(isRussian: Boolean) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = if (isRussian) {
                    "Сжатие фото и видео (Media3 H.264) уменьшает вес медиа с сохранением EXIF. Файл перезаписывается только если новая копия меньше исходной."
                } else {
                    "Media compression shrinks photos and videos (Media3 H.264) while optionally keeping EXIF. Files are only overwritten when the compressed copy is smaller."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun MediaCompressorOptionsCard(
    quality: Int,
    onQualityChange: (Int) -> Unit,
    minAgeDays: Int,
    onMinAgeChange: (Int) -> Unit,
    maxDim: Int,
    onMaxDimChange: (Int) -> Unit,
    includeVideos: Boolean,
    onIncludeVideosChange: (Boolean) -> Unit,
    preserveExif: Boolean,
    onTogglePreserveExif: (Boolean) -> Unit,
    estSavingsPct: Int,
    estSavedBytes: Long,
    selectedCount: Int,
    isBusy: Boolean,
    statusText: String,
    progressFraction: Float,
    onScan: () -> Unit,
    onCompress: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (strings.isRussian) "Качество сжатия" else "Compression Quality",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "$quality%",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            ExpressiveSlider(
                value = quality.toFloat(),
                onValueChange = { onQualityChange(it.toInt().coerceIn(20, 95)) },
                valueRange = 20f..95f,
            )
            Text(
                text = if (strings.isRussian) {
                    "Примерная экономия: ~$estSavingsPct% (фото и видео)"
                } else {
                    "Estimated savings: ~$estSavingsPct% (photos & videos)"
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = StatusPositive,
            )

            Text(
                text = if (strings.isRussian) "Минимальный возраст" else "Minimum Age",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val ages = listOf(
                    0 to (if (strings.isRussian) "Все" else "All"),
                    7 to (if (strings.isRussian) "7 дн." else "7d"),
                    30 to (if (strings.isRussian) "30 дн." else "30d"),
                    90 to (if (strings.isRussian) "90 дн." else "90d"),
                )
                ages.forEach { (days, lbl) ->
                    item {
                        ExpressiveMorphChip(
                            selected = minAgeDays == days,
                            label = lbl,
                            onClick = { onMinAgeChange(days) },
                        )
                    }
                }
            }

            Text(
                text = if (strings.isRussian) "Макс. размер стороны" else "Max Resolution",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val dims = listOf(
                    0 to (if (strings.isRussian) "Оригинал" else "Original"),
                    2560 to "2560px",
                    1920 to "1920px",
                    1280 to "1280px",
                )
                dims.forEach { (px, lbl) ->
                    item {
                        ExpressiveMorphChip(
                            selected = maxDim == px,
                            label = lbl,
                            onClick = { onMaxDimChange(px) },
                        )
                    }
                }
            }

            // Include videos & EXIF toggles
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (strings.isRussian) "Включать видео (Media3)" else "Include videos (Media3)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = if (strings.isRussian) "Транскодирование MP4 H.264" else "Hardware MP4 H.264 transcoding",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ExpressiveSwitch(
                            checked = includeVideos,
                            onCheckedChange = onIncludeVideosChange,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = if (strings.isRussian) "Сохранять EXIF / GPS" else "Preserve EXIF / GPS",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = if (strings.isRussian) "Дата съёмки, камера, геолокация" else "Timestamp, camera model, location tags",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ExpressiveSwitch(
                            checked = preserveExif,
                            onCheckedChange = onTogglePreserveExif,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExpressiveMorphButton(
                    onClick = onScan,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("compressor_scan_button"),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.scan, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
                if (selectedCount > 0) {
                    ExpressiveMorphButton(
                        onClick = onCompress,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("compressor_run_button"),
                    ) {
                        Icon(Icons.Outlined.Compress, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (strings.isRussian) "Сжать (~${Formatters.formatBytes(estSavedBytes)})"
                            else "Shrink (~${Formatters.formatBytes(estSavedBytes)})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (isBusy || statusText.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isBusy) {
                        ExpressivePillBar(progress = progressFraction.coerceIn(0.05f, 1f), height = 7.dp)
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaCandidatesHeader(
    selectedCount: Int,
    totalCount: Int,
    isRussian: Boolean,
    selectAllLabel: String,
    deselectAllLabel: String,
    onSelectAll: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExpressiveSectionHeader(
            title = if (isRussian) {
                "Медиа: $selectedCount/$totalCount"
            } else {
                "Media: $selectedCount/$totalCount"
            },
        )
        Row {
            TextButton(onClick = { onSelectAll(true) }) { Text(selectAllLabel) }
            TextButton(onClick = { onSelectAll(false) }) { Text(deselectAllLabel) }
        }
    }
}

@Composable
private fun MediaCandidateRow(
    item: MediaCompressCandidate,
    shape: androidx.compose.ui.graphics.Shape,
    isBusy: Boolean,
    isRussian: Boolean,
    onToggle: () -> Unit,
    onPreview: () -> Unit,
) {
    val isVideo = item.type == MediaCandidateType.VIDEO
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
            Checkbox(
                checked = item.isSelected,
                onCheckedChange = { onToggle() },
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (isVideo) {
                    Icon(
                        imageVector = Icons.Outlined.Videocam,
                        contentDescription = null,
                        tint = StatusSky,
                        modifier = Modifier.size(24.dp),
                    )
                } else {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isVideo) {
                        val totalSec = (item.durationMs / 1000L).coerceAtLeast(0L)
                        val mm = totalSec / 60L
                        val ss = totalSec % 60L
                        Surface(
                            shape = CircleShape,
                            color = StatusSky.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:%02d", mm, ss),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = StatusSky,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = buildString {
                        append(Formatters.formatBytes(item.sizeBytes))
                        if (item.width > 0 && item.height > 0) {
                            append(" • ${item.width}×${item.height}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!isVideo) {
                IconButton(
                    onClick = onPreview,
                    enabled = !isBusy,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Compare,
                        contentDescription = if (isRussian) "Предпросмотр До / После" else "Before / After preview",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaBeforeAfterPreviewDialog(
    preview: CompressPreviewResult,
    isRussian: Boolean,
    onDismiss: () -> Unit,
) {
    val savedBytes = (preview.origBytes - preview.afterBytes).coerceAtLeast(0L)
    val savedPct = if (preview.origBytes > 0L) {
        ((savedBytes.toDouble() / preview.origBytes.toDouble()) * 100.0).toInt()
    } else {
        0
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isRussian) "Сравнение: До / После" else "Before / After Preview",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = preview.candidate.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (isRussian) "До" else "Before",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        AsyncImage(
                            model = preview.candidate.uri,
                            contentDescription = "Original",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                        Text(
                            text = "${Formatters.formatBytes(preview.origBytes)}\n${preview.origWidth}×${preview.origHeight}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (isRussian) "После" else "After",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = StatusPositive,
                        )
                        AsyncImage(
                            model = File(preview.previewFilePath),
                            contentDescription = "Compressed preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                        Text(
                            text = "${Formatters.formatBytes(preview.afterBytes)}\n${preview.afterWidth}×${preview.afterHeight}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusPositive,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = StatusPositive.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (isRussian) {
                            "Экономия: ${Formatters.formatBytes(savedBytes)} (−$savedPct%)"
                        } else {
                            "Estimated saving: ${Formatters.formatBytes(savedBytes)} (−$savedPct%)"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = StatusPositive,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRussian) "Закрыть" else "Close")
            }
        },
    )
}
