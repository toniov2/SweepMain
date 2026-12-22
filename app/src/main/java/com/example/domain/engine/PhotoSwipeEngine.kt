package com.example.domain.engine

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.domain.model.PhotoBatchDeleteResult
import com.example.domain.model.PhotoBucketInfo
import com.example.domain.model.PhotoDecisionType
import com.example.domain.model.PhotoSwipeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File

enum class PhotoSortMode {
    NEWEST,
    LARGEST,
    SIMILAR_FIRST,
}

class PhotoSwipeEngine(
    private val context: Context,
) {
    suspend fun loadBuckets(): List<PhotoBucketInfo> = withContext(Dispatchers.IO) {
        val counts = linkedMapOf<String, Pair<Int, Long>>()
        val projection = arrayOf(
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Images.Media.SIZE} > 0",
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                while (cursor.moveToNext()) {
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty().ifBlank { "Camera" } else "Camera"
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val prev = counts[bucket] ?: (0 to 0L)
                    counts[bucket] = (prev.first + 1) to (prev.second + size)
                }
            }
        }
        counts.entries
            .map { PhotoBucketInfo(bucketName = it.key, count = it.value.first, totalBytes = it.value.second) }
            .sortedByDescending { it.count }
    }

    suspend fun loadPhotos(folderFilter: String, customUrisCsv: String): List<PhotoSwipeItem> = withContext(Dispatchers.IO) {
        if (folderFilter == PICKED_FILTER && customUrisCsv.isNotBlank()) {
            val uriStrings = customUrisCsv.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            return@withContext resolvePickedUris(uriStrings)
        }

        val items = mutableListOf<PhotoSwipeItem>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
        )
        val selection: String
        val args: Array<String>?
        if (folderFilter.isNotBlank()) {
            selection = "${MediaStore.Images.Media.SIZE} > 0 AND ${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} = ?"
            args = arrayOf(folderFilter)
        } else {
            selection = "${MediaStore.Images.Media.SIZE} > 0"
            args = null
        }

        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                var count = 0
                while (cursor.moveToNext() && count < 1000) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val contentUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty().ifBlank { "photo_$id.jpg" } else "photo_$id.jpg"
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val date = if (dateCol >= 0) cursor.getLong(dateCol).coerceAtLeast(0L) else 0L
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty().ifBlank { "Photos" } else "Photos"
                    val w = if (widthCol >= 0) cursor.getInt(widthCol).coerceAtLeast(0) else 0
                    val h = if (heightCol >= 0) cursor.getInt(heightCol).coerceAtLeast(0) else 0
                    items.add(
                        PhotoSwipeItem(
                            uriString = contentUri.toString(),
                            displayName = name,
                            sizeBytes = size,
                            dateModifiedSeconds = date,
                            bucketName = bucket,
                            width = w,
                            height = h,
                        ),
                    )
                    count++
                }
            }
        }
        items
    }

    suspend fun sortPhotos(
        items: List<PhotoSwipeItem>,
        mode: PhotoSortMode,
    ): List<PhotoSwipeItem> = withContext(Dispatchers.IO) {
        when (mode) {
            PhotoSortMode.NEWEST -> items.sortedByDescending { it.dateModifiedSeconds }
            PhotoSortMode.LARGEST -> items.sortedByDescending { it.sizeBytes }
            PhotoSortMode.SIMILAR_FIRST -> {
                if (items.size <= 2) return@withContext items
                val head = items.take(240)
                val tail = if (items.size > 240) items.drop(240) else emptyList()
                val hashed = head.mapIndexed { idx, item ->
                    if (idx % 20 == 0) yield()
                    val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
                    val hash = ImageHashHelper.computeDHash(context, uri, uri?.path)
                    item to hash
                }
                val used = BooleanArray(hashed.size)
                val groups = mutableListOf<List<PhotoSwipeItem>>()
                val singles = mutableListOf<PhotoSwipeItem>()
                for (i in hashed.indices) {
                    if (used[i]) continue
                    val (baseItem, baseHash) = hashed[i]
                    used[i] = true
                    if (baseHash == null) {
                        singles.add(baseItem)
                        continue
                    }
                    val cluster = mutableListOf(baseItem)
                    for (j in (i + 1) until hashed.size) {
                        if (used[j]) continue
                        val (candItem, candHash) = hashed[j]
                        if (candHash != null && ImageHashHelper.hammingDistance(baseHash, candHash) <= 10) {
                            used[j] = true
                            cluster.add(candItem)
                        }
                    }
                    if (cluster.size >= 2) {
                        groups.add(cluster.sortedByDescending { it.sizeBytes })
                    } else {
                        singles.add(baseItem)
                    }
                }
                val ordered = mutableListOf<PhotoSwipeItem>()
                groups.sortedByDescending { it.size }.forEach { ordered.addAll(it) }
                ordered.addAll(singles)
                ordered.addAll(tail)
                ordered
            }
        }
    }

    suspend fun resolvePickedUris(uriStrings: List<String>): List<PhotoSwipeItem> = withContext(Dispatchers.IO) {
        uriStrings.mapNotNull { raw ->
            runCatching {
                val uri = Uri.parse(raw)
                var name = uri.lastPathSegment?.substringAfterLast('/') ?: "photo.jpg"
                var size = 0L
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) c.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
                PhotoSwipeItem(
                    uriString = raw,
                    displayName = name,
                    sizeBytes = size,
                    dateModifiedSeconds = System.currentTimeMillis() / 1000L,
                    bucketName = "Выбранные",
                )
            }.getOrNull()
        }
    }

    suspend fun prepareOrExecuteBatchDelete(
        items: List<Pair<String, Long>>, // uriString to sizeBytes
    ): PhotoBatchDeleteResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext PhotoBatchDeleteResult.Completed(0, 0L)

        val mediaStoreUris = mutableListOf<Uri>()
        var directDeleted = 0
        var directFreed = 0L

        for ((uriStr, size) in items) {
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            when {
                uri.scheme == "file" && uri.path != null -> {
                    val f = File(uri.path!!)
                    if (!f.exists() || f.delete()) {
                        directDeleted++
                        directFreed += size
                    }
                }
                uri.toString().startsWith(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString()) -> {
                    mediaStoreUris.add(uri)
                }
                else -> {
                    val deleted = runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
                    if (deleted) {
                        directDeleted++
                        directFreed += size
                    } else {
                        mediaStoreUris.add(uri)
                    }
                }
            }
        }

        if (mediaStoreUris.isEmpty()) {
            return@withContext PhotoBatchDeleteResult.Completed(directDeleted, directFreed)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val validMediaUris = mediaStoreUris.filter { uri ->
                runCatching {
                    context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media._ID), null, null, null)?.use { it.moveToFirst() } == true
                }.getOrDefault(false)
            }
            if (validMediaUris.isNotEmpty()) {
                val sender = runCatching {
                    MediaStore.createDeleteRequest(context.contentResolver, validMediaUris).intentSender
                }.getOrNull()
                if (sender != null) {
                    return@withContext PhotoBatchDeleteResult.NeedsConfirmation(
                        intentSender = sender,
                        uris = validMediaUris.map { it.toString() },
                    )
                }
            }
        }

        var deleted = directDeleted
        var freed = directFreed
        val sizeLookup = items.toMap()
        for (uri in mediaStoreUris) {
            val ok = runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
            if (ok) {
                deleted++
                freed += sizeLookup[uri.toString()] ?: 0L
            }
        }
        if (deleted > 0) {
            PhotoBatchDeleteResult.Completed(deleted, freed)
        } else {
            PhotoBatchDeleteResult.Error("Не удалось удалить фото. Проверьте доступ к хранилищу или подтвердите удаление.")
        }
    }

    companion object {
        const val PICKED_FILTER = "__PICKED__"
    }
}
