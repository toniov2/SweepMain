package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

enum class MediaCandidateType { IMAGE, VIDEO }

data class MediaCompressCandidate(
    val id: String,
    val name: String,
    val displayPath: String,
    val uri: Uri,
    val filePath: String?,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateModifiedMs: Long,
    val type: MediaCandidateType = MediaCandidateType.IMAGE,
    val durationMs: Long = 0L,
    val isSelected: Boolean = true,
)

data class MediaCompressResult(
    val compressedCount: Int,
    val failedCount: Int,
    val bytesBefore: Long,
    val bytesAfter: Long,
) {
    val bytesSaved: Long get() = (bytesBefore - bytesAfter).coerceAtLeast(0L)
}

data class CompressPreviewResult(
    val candidate: MediaCompressCandidate,
    val origBytes: Long,
    val afterBytes: Long,
    val origWidth: Int,
    val origHeight: Int,
    val afterWidth: Int,
    val afterHeight: Int,
    val previewFilePath: String,
)

class MediaCompressorEngine(private val context: Context) {

    companion object {
        private val PRESERVED_EXIF_TAGS = arrayOf(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_FLASH,
        )
    }

    suspend fun scanImages(
        minAgeDays: Int = 0,
        minSizeBytes: Long = 100 * 1024L,
    ): List<MediaCompressCandidate> = scanMedia(
        includeImages = true,
        includeVideos = false,
        minAgeDays = minAgeDays,
        minSizeBytes = minSizeBytes,
    )

    suspend fun scanMedia(
        includeImages: Boolean = true,
        includeVideos: Boolean = true,
        minAgeDays: Int = 0,
        minSizeBytes: Long = 100 * 1024L,
    ): List<MediaCompressCandidate> = withContext(Dispatchers.IO) {
        val cutoffMs = if (minAgeDays > 0) {
            System.currentTimeMillis() - minAgeDays.toLong() * 24L * 60L * 60L * 1000L
        } else {
            Long.MAX_VALUE
        }
        val out = linkedMapOf<String, MediaCompressCandidate>()

        if (includeImages) {
            queryImages(minAgeDays, cutoffMs, minSizeBytes, out)
            val root = Environment.getExternalStorageDirectory()
            if (root != null && root.exists() && root.canRead()) {
                for (d in listOf("DCIM", "Pictures", "Download")) {
                    val folder = File(root, d)
                    if (folder.exists() && folder.canRead()) {
                        walkImages(folder, 0, minAgeDays, cutoffMs, minSizeBytes, out)
                    }
                }
            }
        }

        if (includeVideos) {
            queryVideos(minAgeDays, cutoffMs, maxOf(minSizeBytes, 2L * 1024L * 1024L), out)
        }

        out.values.sortedByDescending { it.sizeBytes }
    }

    private fun queryImages(
        minAgeDays: Int,
        cutoffMs: Long,
        minSizeBytes: Long,
        out: MutableMap<String, MediaCompressCandidate>,
    ) {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.MIME_TYPE,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.SIZE} DESC",
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameIdx = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dataIdx = c.getColumnIndex(MediaStore.Images.Media.DATA)
                val sizeIdx = c.getColumnIndex(MediaStore.Images.Media.SIZE)
                val wIdx = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val hIdx = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val modIdx = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val mimeIdx = c.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                while (c.moveToNext() && out.size < 300) {
                    val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty().lowercase() else ""
                    if (mime.contains("gif") || mime.contains("svg")) continue
                    val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else 0L
                    if (size < minSizeBytes) continue
                    val modMs = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) * 1000L else 0L
                    if (minAgeDays > 0 && modMs > cutoffMs) continue
                    val id = c.getLong(idIdx)
                    val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                    val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else "image_$id.jpg"
                    val path = if (dataIdx >= 0) c.getString(dataIdx) else null
                    val w = if (wIdx >= 0 && !c.isNull(wIdx)) c.getInt(wIdx) else 0
                    val h = if (hIdx >= 0 && !c.isNull(hIdx)) c.getInt(hIdx) else 0
                    val key = path ?: uri.toString()
                    out[key] = MediaCompressCandidate(
                        id = key,
                        name = name,
                        displayPath = path ?: name,
                        uri = uri,
                        filePath = path,
                        sizeBytes = size,
                        width = w,
                        height = h,
                        dateModifiedMs = modMs,
                        type = MediaCandidateType.IMAGE,
                    )
                }
            }
        }
    }

    private fun queryVideos(
        minAgeDays: Int,
        cutoffMs: Long,
        minSizeBytes: Long,
        out: MutableMap<String, MediaCompressCandidate>,
    ) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATE_MODIFIED,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.SIZE} DESC",
            )?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameIdx = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val dataIdx = c.getColumnIndex(MediaStore.Video.Media.DATA)
                val sizeIdx = c.getColumnIndex(MediaStore.Video.Media.SIZE)
                val wIdx = c.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val hIdx = c.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val durIdx = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                val modIdx = c.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                while (c.moveToNext() && out.size < 400) {
                    val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else 0L
                    if (size < minSizeBytes) continue
                    val modMs = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) * 1000L else 0L
                    if (minAgeDays > 0 && modMs > cutoffMs) continue
                    val id = c.getLong(idIdx)
                    val uri = Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id.toString())
                    val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else "video_$id.mp4"
                    val path = if (dataIdx >= 0) c.getString(dataIdx) else null
                    val w = if (wIdx >= 0 && !c.isNull(wIdx)) c.getInt(wIdx) else 0
                    val h = if (hIdx >= 0 && !c.isNull(hIdx)) c.getInt(hIdx) else 0
                    val dur = if (durIdx >= 0 && !c.isNull(durIdx)) c.getLong(durIdx) else 0L
                    val key = path ?: uri.toString()
                    out[key] = MediaCompressCandidate(
                        id = key,
                        name = name,
                        displayPath = path ?: name,
                        uri = uri,
                        filePath = path,
                        sizeBytes = size,
                        width = w,
                        height = h,
                        dateModifiedMs = modMs,
                        type = MediaCandidateType.VIDEO,
                        durationMs = dur,
                    )
                }
            }
        }
    }

    private fun walkImages(
        dir: File,
        depth: Int,
        minAgeDays: Int,
        cutoffMs: Long,
        minSizeBytes: Long,
        out: MutableMap<String, MediaCompressCandidate>,
    ) {
        if (depth > 3 || out.size >= 300) return
        val children = dir.listFiles() ?: return
        for (f in children) {
            if (f.isDirectory) {
                if (!f.name.startsWith(".")) walkImages(f, depth + 1, minAgeDays, cutoffMs, minSizeBytes, out)
            } else if (f.isFile) {
                val ext = f.extension.lowercase()
                if (ext !in setOf("jpg", "jpeg", "png", "webp")) continue
                val size = f.length()
                if (size < minSizeBytes) continue
                val modMs = f.lastModified()
                if (minAgeDays > 0 && modMs > cutoffMs) continue
                if (out.containsKey(f.absolutePath)) continue
                out[f.absolutePath] = MediaCompressCandidate(
                    id = f.absolutePath,
                    name = f.name,
                    displayPath = f.absolutePath,
                    uri = Uri.fromFile(f),
                    filePath = f.absolutePath,
                    sizeBytes = size,
                    width = 0,
                    height = 0,
                    dateModifiedMs = modMs,
                    type = MediaCandidateType.IMAGE,
                )
            }
        }
    }

    suspend fun generateBeforeAfterPreview(
        item: MediaCompressCandidate,
        quality: Int,
        maxDimension: Int,
    ): CompressPreviewResult? = withContext(Dispatchers.IO) {
        if (item.type != MediaCandidateType.IMAGE) return@withContext null
        val clampedQuality = quality.coerceIn(15, 95)
        val (origW, origH) = readImageBounds(item)
        val bitmap = loadBitmap(item, maxDimension) ?: return@withContext null
        val afterW = bitmap.width
        val afterH = bitmap.height
        val previewFile = File(context.cacheDir, "compress_preview_${System.currentTimeMillis()}.jpg")
        // Remove stale previews
        context.cacheDir.listFiles()?.forEach {
            if (it.name.startsWith("compress_preview_") && it.name != previewFile.name) it.delete()
        }
        val bytes = try {
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, clampedQuality, baos)
            baos.toByteArray()
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        if (bytes.isEmpty()) return@withContext null
        previewFile.writeBytes(bytes)
        CompressPreviewResult(
            candidate = item,
            origBytes = item.sizeBytes,
            afterBytes = bytes.size.toLong(),
            origWidth = if (origW > 0) origW else item.width,
            origHeight = if (origH > 0) origH else item.height,
            afterWidth = afterW,
            afterHeight = afterH,
            previewFilePath = previewFile.absolutePath,
        )
    }

    suspend fun compressSelected(
        items: List<MediaCompressCandidate>,
        quality: Int,
        maxDimension: Int = 0,
        preserveExif: Boolean = true,
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> },
    ): MediaCompressResult = withContext(Dispatchers.IO) {
        val clampedQuality = quality.coerceIn(15, 95)
        var ok = 0
        var fail = 0
        var before = 0L
        var after = 0L

        items.forEachIndexed { idx, item ->
            onProgress(idx + 1, items.size, item.name)
            if (item.type == MediaCandidateType.VIDEO) {
                val newSize = compressVideo(item, clampedQuality, maxDimension)
                if (newSize != null && newSize in 1 until item.sizeBytes) {
                    ok++
                    before += item.sizeBytes
                    after += newSize
                } else if (newSize != null) {
                    before += item.sizeBytes
                    after += item.sizeBytes
                } else {
                    fail++
                }
                return@forEachIndexed
            }

            try {
                val exifBackup = if (preserveExif) readExifSnapshot(item) else emptyMap()
                val bitmap = loadBitmap(item, maxDimension) ?: run { fail++; return@forEachIndexed }
                val isWebp = item.name.endsWith(".webp", ignoreCase = true)
                val compressedBytes = try {
                    val format = when {
                        isWebp -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
                            else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                        }
                        else -> Bitmap.CompressFormat.JPEG
                    }
                    val baos = ByteArrayOutputStream()
                    bitmap.compress(format, clampedQuality, baos)
                    baos.toByteArray()
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }

                if (compressedBytes.isEmpty() || compressedBytes.size.toLong() >= item.sizeBytes) {
                    before += item.sizeBytes
                    after += item.sizeBytes
                    return@forEachIndexed
                }

                val finalBytes = if (preserveExif && !isWebp && exifBackup.isNotEmpty()) {
                    applyExifToJpegBytes(compressedBytes, exifBackup)
                } else {
                    compressedBytes
                }

                val written = writeCompressedBytes(item, finalBytes)
                if (written) {
                    ok++
                    before += item.sizeBytes
                    after += finalBytes.size.toLong()
                } else {
                    fail++
                }
            } catch (_: Throwable) {
                fail++
            }
        }
        MediaCompressResult(ok, fail, before, after)
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun compressVideo(
        item: MediaCompressCandidate,
        quality: Int,
        maxDimension: Int,
    ): Long? {
        val tempOut = File(context.cacheDir, "vid_comp_${System.currentTimeMillis()}.mp4")
        return try {
            val targetHeight = when {
                maxDimension in 480..1080 -> minOf(maxDimension, 720)
                maxDimension in 1081..2160 -> 1080
                else -> 720
            }
            val targetBitrate = when {
                quality <= 60 -> 1_600_000
                quality <= 80 -> 2_600_000
                else -> 4_000_000
            }

            val exportedOk = withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    val mediaItem = MediaItem.fromUri(item.uri)
                    val videoEffects = if (item.height == 0 || item.height > targetHeight) {
                        listOf(Presentation.createForHeight(targetHeight))
                    } else {
                        emptyList()
                    }
                    val editedMediaItem = EditedMediaItem.Builder(mediaItem)
                        .setEffects(Effects(emptyList(), videoEffects))
                        .build()

                    val encoderFactory = DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder()
                                .setBitrate(targetBitrate)
                                .build(),
                        )
                        .build()

                    val transformer = Transformer.Builder(context)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setEncoderFactory(encoderFactory)
                        .addListener(
                            object : Transformer.Listener {
                                override fun onCompleted(composition: androidx.media3.transformer.Composition, exportResult: ExportResult) {
                                    if (cont.isActive) cont.resume(true)
                                }

                                override fun onError(
                                    composition: androidx.media3.transformer.Composition,
                                    exportResult: ExportResult,
                                    exportException: ExportException,
                                ) {
                                    if (cont.isActive) cont.resume(false)
                                }
                            },
                        )
                        .build()

                    cont.invokeOnCancellation { runCatching { transformer.cancel() } }
                    runCatching {
                        transformer.start(editedMediaItem, tempOut.absolutePath)
                    }.onFailure {
                        if (cont.isActive) cont.resume(false)
                    }
                }
            }

            if (!exportedOk || !tempOut.exists()) return null
            val outLen = tempOut.length()
            if (outLen <= 0L || outLen >= item.sizeBytes) return item.sizeBytes

            val copied = withContext(Dispatchers.IO) {
                writeCompressedFile(item, tempOut)
            }
            if (copied) outLen else null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { tempOut.delete() }
        }
    }

    private fun readExifSnapshot(item: MediaCompressCandidate): Map<String, String> {
        val map = linkedMapOf<String, String>()
        runCatching {
            val exif = item.filePath?.let { path ->
                val f = File(path)
                if (f.exists() && f.canRead()) ExifInterface(f) else null
            } ?: context.contentResolver.openInputStream(item.uri)?.use { stream ->
                ExifInterface(stream)
            }
            if (exif != null) {
                for (tag in PRESERVED_EXIF_TAGS) {
                    val value = exif.getAttribute(tag)
                    if (!value.isNullOrBlank()) {
                        map[tag] = value
                    }
                }
            }
        }
        return map
    }

    private fun applyExifToJpegBytes(jpegBytes: ByteArray, tags: Map<String, String>): ByteArray {
        val tmp = File(context.cacheDir, "exif_tmp_${System.nanoTime()}.jpg")
        return try {
            tmp.writeBytes(jpegBytes)
            val exif = ExifInterface(tmp)
            tags.forEach { (k, v) -> exif.setAttribute(k, v) }
            exif.saveAttributes()
            tmp.readBytes()
        } catch (_: Throwable) {
            jpegBytes
        } finally {
            runCatching { tmp.delete() }
        }
    }

    private fun readImageBounds(item: MediaCompressCandidate): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val got = runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.isSuccess
        if (!got || opts.outWidth <= 0) {
            item.filePath?.let { runCatching { BitmapFactory.decodeFile(it, opts) } }
        }
        return opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0)
    }

    private fun loadBitmap(item: MediaCompressCandidate, maxDimension: Int): Bitmap? {
        val targetMax = if (maxDimension > 0) maxDimension else 4096
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val gotBounds = runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
        }.isSuccess
        if (!gotBounds || boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            item.filePath?.let { BitmapFactory.decodeFile(it, boundsOpts) }
        }

        var sampleSize = 1
        val largestOrig = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        if (largestOrig > targetMax) {
            val halfLargest = largestOrig / 2
            while (halfLargest / sampleSize >= targetMax) {
                sampleSize *= 2
            }
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: item.filePath?.let { BitmapFactory.decodeFile(it, decodeOpts) } ?: return null

        if (maxDimension <= 0) return raw
        val largest = maxOf(raw.width, raw.height)
        if (largest <= maxDimension) return raw
        val scale = maxDimension.toFloat() / largest.toFloat()
        val newW = (raw.width * scale).toInt().coerceAtLeast(1)
        val newH = (raw.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, newW, newH, true)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    private fun writeCompressedBytes(item: MediaCompressCandidate, bytes: ByteArray): Boolean {
        val file = item.filePath?.let { File(it) }
        if (file != null && file.exists() && file.canWrite()) {
            return runCatching {
                file.writeBytes(bytes)
                true
            }.getOrDefault(false)
        }
        return runCatching {
            context.contentResolver.openOutputStream(item.uri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
                true
            } ?: false
        }.getOrDefault(false)
    }

    private fun writeCompressedFile(item: MediaCompressCandidate, source: File): Boolean {
        val file = item.filePath?.let { File(it) }
        if (file != null && file.exists() && file.canWrite()) {
            return runCatching {
                source.inputStream().use { input ->
                    FileOutputStream(file, false).use { output ->
                        input.copyTo(output, 64 * 1024)
                        output.flush()
                    }
                }
                true
            }.getOrDefault(false)
        }
        return runCatching {
            context.contentResolver.openOutputStream(item.uri, "wt")?.use { out ->
                source.inputStream().use { input ->
                    input.copyTo(out, 64 * 1024)
                }
                out.flush()
                true
            } ?: false
        }.getOrDefault(false)
    }

    fun estimateSavingsPercent(quality: Int): Int {
        val clamped = quality.coerceIn(15, 95)
        return ((100 - clamped) * 1.15f).toInt().coerceIn(5, 82)
    }
}
