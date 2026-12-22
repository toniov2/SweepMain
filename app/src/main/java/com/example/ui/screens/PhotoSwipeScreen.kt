package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.db.PhotoSwipeDecisionEntity
import com.example.data.db.PhotoSwipeSessionEntity
import com.example.domain.engine.PhotoSortMode
import com.example.domain.engine.PhotoSwipeEngine
import com.example.domain.model.PhotoDecisionType
import com.example.domain.model.PhotoSwipeItem
import com.example.i18n.LocalAppStrings
import com.example.ui.MainUiState
import com.example.ui.components.ExpressiveContainedLoadingIndicator
import com.example.ui.components.ExpressiveMorphButton
import com.example.ui.components.ExpressiveMorphChip
import com.example.ui.components.ExpressiveMorphIconButton
import com.example.ui.components.ExpressiveMorphTonalButton
import com.example.ui.components.ExpressivePillBar
import com.example.ui.components.ExpressiveSectionHeader
import com.example.ui.components.PebbleShape
import com.example.ui.components.SoftDiamondShape
import com.example.ui.components.expressiveGroupShape
import com.example.util.Formatters
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PhotoSwipeScreen(
    state: MainUiState,
    onCreateSession: (String, String) -> Unit,
    onPickPhotosForNewSession: (String) -> Unit,
    onOpenSession: (Long) -> Unit,
    onCloseSession: () -> Unit,
    onSwipePhoto: (PhotoSwipeItem, PhotoDecisionType) -> Unit,
    onUndoSwipe: () -> Unit,
    onSortModeChange: (PhotoSortMode) -> Unit,
    onToggleReviewMode: (Boolean) -> Unit,
    onUnmarkDelete: (PhotoSwipeDecisionEntity) -> Unit,
    onCommitDeletion: () -> Unit,
    onDeleteSession: (Long) -> Unit,
    onRefreshBuckets: () -> Unit,
) {
    val activeSession = state.activePhotoSession

    LaunchedEffect(Unit) {
        if (activeSession == null) onRefreshBuckets()
    }

    if (activeSession != null) {
        BackHandler {
            if (state.photoSwipeReviewMode && state.activePhotoQueue.isNotEmpty()) {
                onToggleReviewMode(false)
            } else {
                onCloseSession()
            }
        }
        if (state.photoSwipeReviewMode || (state.activePhotoQueue.isEmpty() && !state.photoSwipeLoading)) {
            PhotoSwipeReviewView(
                state = state,
                session = activeSession,
                onBackToDeck = {
                    if (state.activePhotoQueue.isNotEmpty()) onToggleReviewMode(false) else onCloseSession()
                },
                onSaveAndExit = onCloseSession,
                onUnmarkDelete = onUnmarkDelete,
                onCommitDeletion = onCommitDeletion,
            )
        } else {
            PhotoSwipeDeckView(
                state = state,
                session = activeSession,
                onSaveAndExit = onCloseSession,
                onOpenReview = { onToggleReviewMode(true) },
                onSwipePhoto = onSwipePhoto,
                onUndoSwipe = onUndoSwipe,
                onSortModeChange = onSortModeChange,
                onUnmarkDelete = onUnmarkDelete,
            )
        }
    } else {
        PhotoSwipeSessionsHub(
            state = state,
            onCreateSession = onCreateSession,
            onPickPhotosForNewSession = onPickPhotosForNewSession,
            onOpenSession = onOpenSession,
            onDeleteSession = onDeleteSession,
        )
    }
}

@Composable
private fun PhotoSwipeSessionsHub(
    state: MainUiState,
    onCreateSession: (String, String) -> Unit,
    onPickPhotosForNewSession: (String) -> Unit,
    onOpenSession: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
) {
    val s = LocalAppStrings.current
    var showCreateDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isWide = maxWidth >= 800.dp
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = if (isWide) 1040.dp else 720.dp)
                .testTag("photo_swipe_hub"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        // Hero card with scalloped M3 Expressive visual
        item {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Style,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.photoSwipeTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = s.photoSwipeDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ExpressiveMorphButton(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("photo_new_session_button"),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (s.isRussian) "Новая сессия" else "New Session",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ExpressiveMorphTonalButton(
                            onClick = {
                                val label = if (s.isRussian) "Выбор #${state.photoSwipeSessions.size + 1}" else "Picked #${state.photoSwipeSessions.size + 1}"
                                onPickPhotosForNewSession(label)
                            },
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("photo_pick_button"),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (s.isRussian) "Выбрать" else "Pick",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Quick bucket chips
        if (state.photoBuckets.isNotEmpty()) {
            item {
                ExpressiveSectionHeader(if (s.isRussian) "Альбомы на устройстве" else "Device Albums")
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.photoBuckets.forEach { bucket ->
                        Surface(
                            onClick = {
                                onCreateSession(bucket.bucketName, bucket.bucketName)
                            },
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.height(48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "${bucket.bucketName} · ${bucket.count}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Saved Sessions
        item {
            ExpressiveSectionHeader(
                if (s.isRussian) "Сохранённые сессии" else "Saved Sessions",
            )
        }

        if (state.photoSwipeSessions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(PebbleShape())
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Text(
                            text = if (s.isRussian) "Пока нет сессий" else "No saved sessions yet",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (s.isRussian) {
                                "Создайте сессию — фото не удаляются сразу, а собираются в очередь до самого конца."
                            } else {
                                "Start a session — photos are queued safely and deleted only when you finish."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else if (isWide) {
            val sessionPairs = state.photoSwipeSessions.chunked(2)
            items(sessionPairs) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { session ->
                        Box(modifier = Modifier.weight(1f)) {
                            PhotoSessionCard(
                                session = session,
                                shape = RoundedCornerShape(24.dp),
                                onResume = { onOpenSession(session.id) },
                                onDelete = { onDeleteSession(session.id) },
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            itemsIndexed(state.photoSwipeSessions, key = { _, item -> item.id }) { idx, session ->
                PhotoSessionCard(
                    session = session,
                    shape = expressiveGroupShape(idx, state.photoSwipeSessions.size),
                    onResume = { onOpenSession(session.id) },
                    onDelete = { onDeleteSession(session.id) },
                )
            }
        }
        }
    }

    if (showCreateDialog) {
        CreatePhotoSessionDialog(
            state = state,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, folder ->
                showCreateDialog = false
                onCreateSession(name, folder)
            },
            onPickFromGallery = { name ->
                showCreateDialog = false
                onPickPhotosForNewSession(name)
            },
        )
    }
}

@Composable
private fun PhotoSessionCard(
    session: PhotoSwipeSessionEntity,
    shape: androidx.compose.ui.graphics.Shape,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    val s = LocalAppStrings.current
    val progress = if (session.totalPhotos > 0) {
        session.reviewedCount.toFloat() / session.totalPhotos.toFloat()
    } else {
        0f
    }
    val statusText = when (session.status) {
        "COMPLETED" -> if (s.isRussian) "Завершена" else "Completed"
        "REVIEW" -> if (s.isRussian) "Готова к удалению" else "Ready to delete"
        else -> if (s.isRussian) "В процессе" else "In progress"
    }
    val folderText = when (session.folderFilter) {
        "" -> if (s.isRussian) "Все фото" else "All photos"
        PhotoSwipeEngine.PICKED_FILTER -> if (s.isRussian) "Выбранные" else "Picked photos"
        else -> session.folderFilter
    }

    Surface(
        onClick = onResume,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("photo_session_card_${session.id}"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (session.status == "COMPLETED") {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (session.status == "COMPLETED") Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (session.status == "COMPLETED") {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$folderText • $statusText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = s.delete,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ExpressivePillBar(progress = progress, height = 8.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${session.reviewedCount} / ${session.totalPhotos} ${if (s.isRussian) "фото" else "photos"}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (session.markedDeleteCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = "${if (s.isRussian) "К удалению" else "Queued"}: ${session.markedDeleteCount} · ${Formatters.formatBytes(session.estimatedBytesToFree)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatePhotoSessionDialog(
    state: MainUiState,
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
    onPickFromGallery: (String) -> Unit,
) {
    val s = LocalAppStrings.current
    val defaultName = if (s.isRussian) "Разбор #${state.photoSwipeSessions.size + 1}" else "Session #${state.photoSwipeSessions.size + 1}"
    var name by remember { mutableStateOf(defaultName) }
    var selectedFolder by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (s.isRussian) "Новая сессия разбора" else "New Photo Session",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(if (s.isRussian) "Название сессии" else "Session name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = if (s.isRussian) "Источник фотографий" else "Photo source",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExpressiveMorphChip(
                        selected = selectedFolder == "",
                        onClick = { selectedFolder = "" },
                        label = if (s.isRussian) "Все фото" else "All photos",
                    )
                    state.photoBuckets.forEach { bucket ->
                        ExpressiveMorphChip(
                            selected = selectedFolder == bucket.bucketName,
                            onClick = { selectedFolder = bucket.bucketName },
                            label = "${bucket.bucketName} (${bucket.count})",
                        )
                    }
                }
                ExpressiveMorphTonalButton(
                    onClick = { onPickFromGallery(name.ifBlank { defaultName }) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (s.isRussian) "Выбрать вручную из галереи" else "Pick photos manually")
                }
            }
        },
        confirmButton = {
            ExpressiveMorphButton(
                onClick = { onCreate(name.ifBlank { defaultName }, selectedFolder) },
            ) {
                Text(if (s.isRussian) "Начать" else "Start")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel)
            }
        },
    )
}

@Composable
private fun PhotoSwipeDeckView(
    state: MainUiState,
    session: PhotoSwipeSessionEntity,
    onSaveAndExit: () -> Unit,
    onOpenReview: () -> Unit,
    onSwipePhoto: (PhotoSwipeItem, PhotoDecisionType) -> Unit,
    onUndoSwipe: () -> Unit,
    onSortModeChange: (PhotoSortMode) -> Unit,
    onUnmarkDelete: (PhotoSwipeDecisionEntity) -> Unit,
) {
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val queue = state.activePhotoQueue
    val topCard = queue.firstOrNull()
    val nextCard = queue.getOrNull(1)
    val queuedCount = state.queuedDeletePhotos.size

    val offsetX = remember(topCard?.uriString) { Animatable(0f) }
    val offsetY = remember(topCard?.uriString) { Animatable(0f) }
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 125.dp.toPx() }

    val progress = if (session.totalPhotos > 0) {
        session.reviewedCount.toFloat() / session.totalPhotos.toFloat()
    } else {
        0f
    }

    fun triggerSwipe(decision: PhotoDecisionType) {
        val card = topCard ?: return
        val targetX = if (decision == PhotoDecisionType.KEEP) 1200f else -1200f
        scope.launch {
            offsetX.animateTo(targetX, animationSpec = tween(220))
            onSwipePhoto(card, decision)
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isWide = maxWidth >= 800.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = if (isWide) 1140.dp else 720.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Session Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExpressiveMorphIconButton(
                    onClick = onSaveAndExit,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("photo_exit_session_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.onboardingBack)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${session.reviewedCount}/${session.totalPhotos} · ${if (s.isRussian) "сохранено" else "saved"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveMorphTonalButton(
                    onClick = onOpenReview,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (queuedCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (queuedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("photo_finish_session_button"),
                ) {
                    Text(
                        text = if (s.isRussian) "Итог ($queuedCount)" else "Finish ($queuedCount)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }

            // Sort mode selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExpressiveMorphChip(
                    selected = state.photoSortMode == PhotoSortMode.NEWEST,
                    label = if (s.isRussian) "Новые" else "Newest",
                    onClick = { onSortModeChange(PhotoSortMode.NEWEST) },
                )
                ExpressiveMorphChip(
                    selected = state.photoSortMode == PhotoSortMode.LARGEST,
                    label = if (s.isRussian) "Тяжёлые" else "Largest",
                    onClick = { onSortModeChange(PhotoSortMode.LARGEST) },
                )
                ExpressiveMorphChip(
                    selected = state.photoSortMode == PhotoSortMode.SIMILAR_FIRST,
                    label = if (s.isRussian) "Похожие серии" else "Similar Burst",
                    onClick = { onSortModeChange(PhotoSortMode.SIMILAR_FIRST) },
                )
            }

            ExpressivePillBar(progress = progress, height = 8.dp)

            val deckAndControls: @Composable (Modifier) -> Unit = { colModifier ->
                Column(
                    modifier = colModifier,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Stacked Tinder Card Deck
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clipToBounds(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.photoSwipeLoading) {
                            ExpressiveContainedLoadingIndicator(modifier = Modifier.size(56.dp))
                        } else if (topCard != null) {
                            // Background card peeking behind
                            if (nextCard != null) {
                                val dragRatio = (abs(offsetX.value) / swipeThresholdPx).coerceIn(0f, 1f)
                                val bgScale by animateFloatAsState(
                                    targetValue = 0.93f + 0.07f * dragRatio,
                                    animationSpec = spring(stiffness = 400f),
                                    label = "next_card_scale",
                                )
                                Surface(
                                    shape = RoundedCornerShape(32.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .widthIn(max = 460.dp)
                                        .fillMaxSize()
                                        .padding(vertical = 8.dp, horizontal = 4.dp)
                                        .graphicsLayer {
                                            scaleX = bgScale
                                            scaleY = bgScale
                                            alpha = 0.75f + 0.25f * dragRatio
                                        },
                                ) {
                                    AsyncImage(
                                        model = nextCard.uriString,
                                        contentDescription = nextCard.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            // Active draggable card
                            val dragProgress = (offsetX.value / swipeThresholdPx).coerceIn(-1f, 1f)
                            val rotation = dragProgress * 14f
                            Surface(
                                shape = RoundedCornerShape(32.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .widthIn(max = 460.dp)
                                    .fillMaxSize()
                                    .padding(vertical = 4.dp)
                                    .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                                    .rotate(rotation)
                                    .pointerInput(topCard.uriString) {
                                        detectDragGestures(
                                            onDragEnd = {
                                                when {
                                                    offsetX.value > swipeThresholdPx -> triggerSwipe(PhotoDecisionType.KEEP)
                                                    offsetX.value < -swipeThresholdPx -> triggerSwipe(PhotoDecisionType.DELETE)
                                        else -> scope.launch {
                                            launch { offsetX.animateTo(0f, spring(stiffness = 380f, dampingRatio = 0.7f)) }
                                            launch { offsetY.animateTo(0f, spring(stiffness = 380f, dampingRatio = 0.7f)) }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        launch { offsetX.animateTo(0f, spring(stiffness = 380f)) }
                                        launch { offsetY.animateTo(0f, spring(stiffness = 380f)) }
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        offsetX.snapTo(offsetX.value + dragAmount.x)
                                        offsetY.snapTo(offsetY.value + dragAmount.y * 0.35f)
                                    }
                                },
                            )
                        }
                        .testTag("photo_swipe_card"),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = topCard.uriString,
                            contentDescription = topCard.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Bottom gradient metadata pill
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                    ),
                                )
                                .padding(20.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = topCard.displayName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${topCard.bucketName} · ${Formatters.formatBytes(topCard.sizeBytes)}" +
                                        if (topCard.width > 0 && topCard.height > 0) " · ${topCard.width}×${topCard.height}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                )
                            }
                        }

                        // KEEP stamp overlay (right drag)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = dragProgress > 0.12f,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(24.dp)
                                .rotate(-12f),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                modifier = Modifier
                                    .alpha(dragProgress.coerceIn(0f, 1f))
                                    .border(2.dp, Color.White, RoundedCornerShape(14.dp)),
                            ) {
                                Text(
                                    text = if (s.isRussian) "ОСТАВИТЬ" else "KEEP",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }

                        // DELETE stamp overlay (left drag)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = dragProgress < -0.12f,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(24.dp)
                                .rotate(12f),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.92f),
                                modifier = Modifier
                                    .alpha((-dragProgress).coerceIn(0f, 1f))
                                    .border(2.dp, Color.White, RoundedCornerShape(14.dp)),
                            ) {
                                Text(
                                    text = if (s.isRussian) "УДАЛИТЬ" else "DELETE",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = MaterialTheme.colorScheme.onError,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Tactile Morphing Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExpressiveMorphIconButton(
                onClick = { triggerSwipe(PhotoDecisionType.DELETE) },
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .size(68.dp)
                    .testTag("photo_swipe_delete_button"),
                restCornerRadius = 34.dp,
                pressedCornerRadius = 18.dp,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = s.delete, modifier = Modifier.size(32.dp))
            }

            ExpressiveMorphIconButton(
                onClick = onUndoSwipe,
                enabled = state.activePhotoLastSwiped != null,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (state.activePhotoLastSwiped != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
                modifier = Modifier
                    .size(52.dp)
                    .testTag("photo_swipe_undo_button"),
                restCornerRadius = 26.dp,
                pressedCornerRadius = 14.dp,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = if (s.isRussian) "Отменить" else "Undo",
                    modifier = Modifier.size(24.dp),
                )
            }

            ExpressiveMorphIconButton(
                onClick = { triggerSwipe(PhotoDecisionType.KEEP) },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .size(68.dp)
                    .testTag("photo_swipe_keep_button"),
                restCornerRadius = 34.dp,
                pressedCornerRadius = 18.dp,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = if (s.isRussian) "Оставить" else "Keep",
                    modifier = Modifier.size(30.dp),
                )
            }
        }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    deckAndControls(Modifier.weight(1.15f))
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .weight(0.85f)
                            .padding(bottom = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (s.isRussian) "К удалению ($queuedCount)" else "Delete Queue ($queuedCount)",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (queuedCount > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = Formatters.formatBytes(state.queuedDeleteBytes),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (queuedCount > 0) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            if (state.queuedDeletePhotos.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (s.isRussian) {
                                            "Свайпайте влево, чтобы добавить фото в очередь безопасного удаления."
                                        } else {
                                            "Swipe left to queue photos for safe batch deletion."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items(state.queuedDeletePhotos, key = { it.mediaUri }) { dec ->
                                        Surface(
                                            onClick = { onUnmarkDelete(dec) },
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                AsyncImage(
                                                    model = dec.mediaUri,
                                                    contentDescription = dec.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(10.dp)),
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = dec.displayName,
                                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = Formatters.formatBytes(dec.sizeBytes),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.Rounded.RestoreFromTrash,
                                                    contentDescription = "Rescue",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (queuedCount > 0) {
                                ExpressiveMorphButton(
                                    onClick = onOpenReview,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                ) {
                                    Text(if (s.isRussian) "Перейти к удалению" else "Review & Delete")
                                }
                            }
                        }
                    }
                }
            } else {
                deckAndControls(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PhotoSwipeReviewView(
    state: MainUiState,
    session: PhotoSwipeSessionEntity,
    onBackToDeck: () -> Unit,
    onSaveAndExit: () -> Unit,
    onUnmarkDelete: (PhotoSwipeDecisionEntity) -> Unit,
    onCommitDeletion: () -> Unit,
) {
    val s = LocalAppStrings.current
    val toDelete = state.queuedDeletePhotos
    val freedBytes = state.queuedDeleteBytes

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExpressiveMorphIconButton(
                onClick = onBackToDeck,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.onboardingBack)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (s.isRussian) "Итог сессии: ${session.name}" else "Session Review",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (s.isRussian) {
                        "К удалению: ${toDelete.size} · ${Formatters.formatBytes(freedBytes)}"
                    } else {
                        "Queued for deletion: ${toDelete.size} · ${Formatters.formatBytes(freedBytes)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (toDelete.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(SoftDiamondShape())
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (s.isRussian) "Очередь удаления пуста" else "No photos queued for deletion",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (s.isRussian) "Все просмотренные фото оставлены." else "Every reviewed photo is kept safe.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            Text(
                text = if (s.isRussian) "Нажмите на фото, чтобы спасти его от удаления" else "Tap any photo to rescue it from deletion",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(toDelete, key = { it.mediaUri }) { decision ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onUnmarkDelete(decision) },
                    ) {
                        AsyncImage(
                            model = decision.mediaUri,
                            contentDescription = decision.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestoreFromTrash,
                                contentDescription = "Rescue",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = Formatters.formatBytes(decision.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExpressiveMorphTonalButton(
                onClick = onSaveAndExit,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
            ) {
                Text(
                    text = if (s.isRussian) "Сохранить и выйти" else "Save & Exit",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (toDelete.isNotEmpty()) {
                ExpressiveMorphButton(
                    onClick = onCommitDeletion,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(54.dp)
                        .testTag("photo_commit_delete_button"),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (s.isRussian) "Удалить (${toDelete.size})" else "Delete (${toDelete.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }
        }
        }
    }
}
