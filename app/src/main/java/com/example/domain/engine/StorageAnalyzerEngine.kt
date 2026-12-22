package com.example.domain.engine

import android.app.usage.StorageStatsManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.domain.model.MediaCategoryStat
import com.example.domain.model.ScannedTarget
import com.example.domain.model.StorageEntry
import com.example.domain.model.StorageSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class StorageAnalyzerEngine(
    private val context: Context,
    private val storageHelper: StorageAccessHelper,
    private val shizukuHelper: ShizukuHelper,
) {
    private val imageExts = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
    private val videoExts = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
    private val audioExts = setOf("mp3", "m4a", "flac", "wav", "ogg", "aac", "opus", "wma")
    private val docExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "zip", "rar", "7z", "tar")
    private val apkExts = setOf("apk", "apks", "xapk", "apkm")

    suspend fun getStorageSummary(knownAppsTotalBytes: Long = 0L): StorageSummary = withContext(Dispatchers.IO) {
        var total = 0L
        var free = 0L

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                total = statsManager.getTotalBytes(StorageManager.UUID_DEFAULT)
                free = statsManager.getFreeBytes(StorageManager.UUID_DEFAULT)
            }
        }

        if (total <= 0L) {
            val stat = StatFs(Environment.getDataDirectory().absolutePath)
            total = stat.totalBytes
            free = stat.availableBytes
        }

        val used = (total - free).coerceAtLeast(0L)
        val categories = getMediaCategories()
        val mediaTotal = categories.sumOf { it.totalBytes }.coerceAtMost(used)
        val realAppsBytes = if (knownAppsTotalBytes > 0L) {
            knownAppsTotalBytes.coerceAtMost((used - mediaTotal).coerceAtLeast(0L))
        } else {
            estimateInstalledApkBytes().coerceAtMost((used - mediaTotal).coerceAtLeast(0L))
        }
        val otherBytes = (used - mediaTotal - realAppsBytes).coerceAtLeast(0L)

        StorageSummary(
            totalBytes = total,
            freeBytes = free,
            usedBytes = used,
            appUsedBytes = realAppsBytes,
            mediaUsedBytes = mediaTotal,
            otherUsedBytes = otherBytes,
        )
    }

    private fun estimateInstalledApkBytes(): Long {
        return runCatching {
            val pm = context.packageManager
            val apps = pm.getInstalledApplications(0)
            apps.sumOf { info ->
                var size = File(info.sourceDir).length()
                info.splitSourceDirs?.forEach { split -> size += File(split).length() }
                size
            }
        }.getOrDefault(0L)
    }

    suspend fun getMediaCategories(): List<MediaCategoryStat> = withContext(Dispatchers.IO) {
        var images = queryMediaStoreStats(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        var videos = queryMediaStoreStats(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        var audio = queryMediaStoreStats(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
        var downloads = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreStats(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
        } else {
            0 to 0L
        }
        var docsCount = 0
        var docsBytes = 0L
        var apksCount = 0
        var apksBytes = 0L

        // Merge with real filesystem scan (Download, DCIM, Pictures, Documents, Movies, Music)
        // so non-indexed files and emulators never show misleading zeros!
        val root = Environment.getExternalStorageDirectory()
        val countedPaths = HashSet<String>()
        if (root != null && root.exists() && root.canRead()) {
            var fsImgCount = 0; var fsImgBytes = 0L
            var fsVidCount = 0; var fsVidBytes = 0L
            var fsAudCount = 0; var fsAudBytes = 0L
            var fsDlCount = 0; var fsDlBytes = 0L

            val dirsToWalk = listOf("DCIM", "Pictures", "Movies", "Music", "Download", "Documents", "Podcasts", "Audiobooks", "Recordings")
            for (name in dirsToWalk) {
                val d = File(root, name)
                if (!d.exists() || !d.canRead()) continue
                walkQuick(d, maxDepth = 4) { file ->
                    val path = file.absolutePath
                    if (!countedPaths.add(path)) return@walkQuick
                    val len = file.length()
                    val ext = file.extension.lowercase()
                    if (name == "Download") {
                        fsDlCount++
                        fsDlBytes += len
                    }
                    when (ext) {
                        in imageExts -> { fsImgCount++; fsImgBytes += len }
                        in videoExts -> { fsVidCount++; fsVidBytes += len }
                        in audioExts -> { fsAudCount++; fsAudBytes += len }
                        in apkExts -> { apksCount++; apksBytes += len }
                        in docExts -> { docsCount++; docsBytes += len }
                    }
                }
            }
            if (fsImgBytes > images.second || fsImgCount > images.first) {
                images = maxOf(images.first, fsImgCount) to maxOf(images.second, fsImgBytes)
            }
            if (fsVidBytes > videos.second || fsVidCount > videos.first) {
                videos = maxOf(videos.first, fsVidCount) to maxOf(videos.second, fsVidBytes)
            }
            if (fsAudBytes > audio.second || fsAudCount > audio.first) {
                audio = maxOf(audio.first, fsAudCount) to maxOf(audio.second, fsAudBytes)
            }
            if (fsDlBytes > downloads.second || fsDlCount > downloads.first) {
                downloads = maxOf(downloads.first, fsDlCount) to maxOf(downloads.second, fsDlBytes)
            }
        }

        // Also query Downloads folder directly if MediaStore size returned 0 for existing files
        if (downloads.second == 0L) {
            val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (dlDir != null && dlDir.exists() && dlDir.canRead()) {
                var c = 0; var b = 0L
                walkQuick(dlDir, maxDepth = 3) { f -> c++; b += f.length() }
                if (c > 0) downloads = maxOf(downloads.first, c) to b
            }
        }

        listOf(
            MediaCategoryStat("images", "Images", "Фото и картинки", images.first, images.second),
            MediaCategoryStat("videos", "Videos", "Видео", videos.first, videos.second),
            MediaCategoryStat("audio", "Audio", "Аудио", audio.first, audio.second),
            MediaCategoryStat("docs", "Documents", "Документы", docsCount, docsBytes),
            MediaCategoryStat("apks", "APK Files", "Установщики APK", apksCount, apksBytes),
            MediaCategoryStat("downloads", "Downloads", "Загрузки", downloads.first, downloads.second),
        )
    }

    suspend fun getLargestFiles(limit: Int = 20): List<StorageEntry> = withContext(Dispatchers.IO) {
        val found = mutableMapOf<String, StorageEntry>()

        // 1. MediaStore files (works even without All Files Access)
        val uris = buildList {
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
        }
        for (uri in uris) {
            val nodes = storageHelper.queryMediaStoreFiles(uri, limit = 250)
            for (n in nodes) {
                if (n.sizeBytes <= 0L) continue
                found[n.target.displayPath.ifBlank { n.target.id }] = StorageEntry(
                    id = n.target.id,
                    name = n.name,
                    target = n.target,
                    isDirectory = false,
                    sizeBytes = n.sizeBytes,
                    childCount = 1,
                    lastModified = n.lastModified,
                    parentShare = 0f,
                )
            }
        }

        // 2. Direct filesystem scan if readable
        val root = Environment.getExternalStorageDirectory()
        if (root != null && root.exists() && root.canRead()) {
            val topFiles = ArrayList<File>(256)
            walkQuick(root, maxDepth = 5, skipAndroid = true) { f ->
                if (f.length() >= 100 * 1024L) topFiles.add(f)
            }
            topFiles.sortByDescending { it.length() }
            for (f in topFiles.take(limit * 2)) {
                val target = ScannedTarget(
                    id = "file:${f.absolutePath}",
                    displayPath = f.absolutePath,
                    filePath = f.absolutePath,
                    isDirectory = false,
                )
                found[f.absolutePath] = StorageEntry(
                    id = target.id,
                    name = f.name,
                    target = target,
                    isDirectory = false,
                    sizeBytes = f.length(),
                    childCount = 1,
                    lastModified = f.lastModified(),
                    parentShare = 0f,
                )
            }
        }

        // 3. SAF trees
        for (treeUri in storageHelper.getSafTreeRoots()) {
            val children = storageHelper.listSafChildren(treeUri, null)
            for (node in children) {
                if (!node.isDirectory && node.sizeBytes >= 100 * 1024L) {
                    found[node.target.id] = StorageEntry(
                        id = node.target.id,
                        name = node.name,
                        target = node.target,
                        isDirectory = false,
                        sizeBytes = node.sizeBytes,
                        childCount = 1,
                        lastModified = node.lastModified,
                        parentShare = 0f,
                    )
                }
            }
        }

        val sorted = found.values.sortedByDescending { it.sizeBytes }.take(limit)
        val maxBytes = sorted.maxOfOrNull { it.sizeBytes }?.coerceAtLeast(1L) ?: 1L
        sorted.map { it.copy(parentShare = (it.sizeBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.03f, 1f)) }
    }

    private fun walkQuick(
        dir: File,
        maxDepth: Int,
        depth: Int = 0,
        skipAndroid: Boolean = false,
        onFile: (File) -> Unit,
    ) {
        if (depth > maxDepth) return
        val list = dir.listFiles() ?: return
        for (child in list) {
            if (child.isDirectory) {
                if (skipAndroid && depth == 0 && child.name.equals("Android", ignoreCase = true)) continue
                walkQuick(child, maxDepth, depth + 1, skipAndroid, onFile)
            } else if (child.isFile) {
                onFile(child)
            }
        }
    }

    private fun queryMediaStoreStats(uri: Uri): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        runCatching {
            val projection = arrayOf(MediaStore.MediaColumns.SIZE)
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext()) {
                    count++
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        bytes += cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        return count to bytes
    }

    suspend fun listDirectory(
        directoryFile: File?,
        safTreeUri: Uri? = null,
        safDocId: String? = null,
    ): List<StorageEntry> = withContext(Dispatchers.IO) {
        if (safTreeUri != null) {
            val nodes = storageHelper.listSafChildren(safTreeUri, safDocId)
            val sized = nodes.map { node ->
                val docUri = node.target.contentUri
                val (size, count) = if (node.isDirectory && docUri != null) {
                    storageHelper.computeSafDirectoryStats(safTreeUri, docUri, maxDepth = 4)
                } else {
                    node.sizeBytes to 1
                }
                Triple(node, size, count)
            }
            val total = sized.sumOf { it.second }.coerceAtLeast(1L)
            return@withContext sized.map { (node, size, count) ->
                StorageEntry(
                    id = node.target.id,
                    name = node.name,
                    target = node.target,
                    isDirectory = node.isDirectory,
                    sizeBytes = size,
                    childCount = count,
                    lastModified = node.lastModified,
                    parentShare = (size.toFloat() / total.toFloat()).coerceIn(0f, 1f),
                )
            }.sortedByDescending { it.sizeBytes }
        }

        val dir = directoryFile ?: Environment.getExternalStorageDirectory()
        val children = dir.listFiles().orEmpty()
        val looksRestricted = children.isEmpty() || (children.size == 1 && children[0].name == "Android")

        if (looksRestricted && shizukuHelper.refreshStatus().isPrivilegedReady) {
            val detailed = shizukuHelper.listDirectoryDetailed(dir.absolutePath)
            if (detailed.isNotEmpty()) {
                val total = detailed.sumOf { it.third }.coerceAtLeast(1L)
                return@withContext detailed.map { (fullPath, isDir, bytes) ->
                    val name = fullPath.substringAfterLast('/')
                    val target = ScannedTarget(
                        id = "shizuku:$fullPath",
                        displayPath = fullPath,
                        filePath = fullPath,
                        isDirectory = isDir,
                        requiresShizuku = true,
                    )
                    StorageEntry(
                        id = target.id,
                        name = name,
                        target = target,
                        isDirectory = isDir,
                        sizeBytes = bytes,
                        childCount = 1,
                        lastModified = 0L,
                        parentShare = (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f),
                    )
                }.sortedByDescending { it.sizeBytes }
            }
        }

        if (children.isEmpty()) return@withContext emptyList()
        val sized = children.map { child ->
            val (size, count) = if (child.isDirectory) {
                storageHelper.computeDirectoryStats(child, maxDepth = 5)
            } else {
                child.length() to 1
            }
            Triple(child, size, count)
        }
        val total = sized.sumOf { it.second }.coerceAtLeast(1L)
        sized.map { (file, size, count) ->
            val target = ScannedTarget(
                id = "file:${file.absolutePath}",
                displayPath = file.absolutePath,
                filePath = file.absolutePath,
                isDirectory = file.isDirectory,
            )
            StorageEntry(
                id = target.id,
                name = file.name,
                target = target,
                isDirectory = file.isDirectory,
                sizeBytes = size,
                childCount = count,
                lastModified = file.lastModified(),
                parentShare = (size.toFloat() / total.toFloat()).coerceIn(0f, 1f),
            )
        }.sortedByDescending { it.sizeBytes }
    }

    suspend fun listMediaCategory(categoryId: String): List<StorageEntry> = withContext(Dispatchers.IO) {
        if (categoryId == "docs" || categoryId == "apks") {
            val exts = if (categoryId == "docs") docExts else apkExts
            val out = mutableListOf<StorageEntry>()
            val root = Environment.getExternalStorageDirectory()
            if (root != null && root.exists() && root.canRead()) {
                walkQuick(root, maxDepth = 5, skipAndroid = true) { f ->
                    if (f.extension.lowercase() in exts) {
                        val target = ScannedTarget(
                            id = "file:${f.absolutePath}",
                            displayPath = f.absolutePath,
                            filePath = f.absolutePath,
                            isDirectory = false,
                        )
                        out.add(
                            StorageEntry(
                                id = target.id,
                                name = f.name,
                                target = target,
                                isDirectory = false,
                                sizeBytes = f.length(),
                                childCount = 1,
                                lastModified = f.lastModified(),
                                parentShare = 0f,
                            ),
                        )
                    }
                }
            }
            val total = out.sumOf { it.sizeBytes }.coerceAtLeast(1L)
            return@withContext out.sortedByDescending { it.sizeBytes }
                .map { it.copy(parentShare = (it.sizeBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)) }
        }

        val uri = when (categoryId) {
            "images" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            "videos" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            "downloads" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Files.getContentUri("external")
            }
            else -> return@withContext emptyList()
        }
        val nodes = storageHelper.queryMediaStoreFiles(uri, limit = 500)
        val merged = linkedMapOf<String, StorageEntry>()
        for (node in nodes) {
            merged[node.target.displayPath.ifBlank { node.target.id }] = StorageEntry(
                id = node.target.id,
                name = node.name,
                target = node.target,
                isDirectory = false,
                sizeBytes = node.sizeBytes,
                childCount = 1,
                lastModified = node.lastModified,
                parentShare = 0f,
            )
        }
        // Fallback merge for Downloads directory directly
        if (categoryId == "downloads") {
            val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (dlDir != null && dlDir.exists() && dlDir.canRead()) {
                walkQuick(dlDir, maxDepth = 3) { f ->
                    val target = ScannedTarget(
                        id = "file:${f.absolutePath}",
                        displayPath = f.absolutePath,
                        filePath = f.absolutePath,
                        isDirectory = false,
                    )
                    merged.putIfAbsent(
                        f.absolutePath,
                        StorageEntry(
                            id = target.id,
                            name = f.name,
                            target = target,
                            isDirectory = false,
                            sizeBytes = f.length(),
                            childCount = 1,
                            lastModified = f.lastModified(),
                            parentShare = 0f,
                        ),
                    )
                }
            }
        }
        val total = merged.values.sumOf { it.sizeBytes }.coerceAtLeast(1L)
        merged.values.sortedByDescending { it.sizeBytes }
            .map { it.copy(parentShare = (it.sizeBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)) }
    }

    fun getSafDocId(uri: Uri): String? = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
}
