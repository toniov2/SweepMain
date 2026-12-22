package com.example.domain.engine

import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.data.db.CustomFilterEntity
import com.example.data.db.ExclusionEntity
import com.example.data.prefs.ScanDepth
import com.example.domain.model.BuiltInFilterSpec
import com.example.domain.model.CleanResult
import com.example.domain.model.ScannedTarget
import com.example.domain.model.SystemCleanItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File

class SystemCleanerEngine(
    private val storageHelper: StorageAccessHelper,
    private val shizukuHelper: ShizukuHelper,
) {
    val builtInFilters: List<BuiltInFilterSpec> = listOf(
        BuiltInFilterSpec(
            id = "empty_dirs",
            titleEn = "Empty Folders",
            titleRu = "Пустые папки",
            descEn = "Zero-byte empty directories cluttering storage",
            descRu = "Пустые каталоги без файлов, засоряющие память",
            emptyFoldersOnly = true,
        ),
        BuiltInFilterSpec(
            id = "temp_files",
            titleEn = "Temporary Files",
            titleRu = "Временные файлы",
            descEn = ".tmp, .temp, .bak, .part and backup leftovers",
            descRu = "Файлы .tmp, .temp, .bak, .part и резервные копии",
            extensions = setOf("tmp", "temp", "bak", "old", "part", "crdownload"),
        ),
        BuiltInFilterSpec(
            id = "log_files",
            titleEn = "Logs & Crash Reports",
            titleRu = "Логи и отчёты сбоев",
            descEn = ".log, .dmp and diagnostic trace files",
            descRu = "Файлы журналов .log, дампы .dmp и отчёты",
            extensions = setOf("log", "dmp", "tombstone", "xlog"),
        ),
        BuiltInFilterSpec(
            id = "thumbnails",
            titleEn = "Thumbnail & OS Clutter",
            titleRu = "Эскизы и системный мусор",
            descEn = ".thumbnails folders, Thumbs.db, .DS_Store, desktop.ini",
            descRu = "Папки .thumbnails, Thumbs.db, .DS_Store, desktop.ini",
            folderNames = setOf(".thumbnails", ".thumb"),
            fileNames = setOf("thumbs.db", ".ds_store", "desktop.ini", ".nomedia.tmp"),
        ),
        BuiltInFilterSpec(
            id = "installer_apks",
            titleEn = "Installer Packages (APK)",
            titleRu = "Установочные APK-файлы",
            descEn = "Leftover .apk, .apks and .xapk installers",
            descRu = "Оставшиеся установщики .apk, .apks и .xapk",
            extensions = setOf("apk", "apks", "xapk"),
        ),
        BuiltInFilterSpec(
            id = "cache_dirs",
            titleEn = "Cache Folders",
            titleRu = "Папки кэша",
            descEn = "cache and .cache directories in accessible storage",
            descRu = "Каталоги cache и .cache в доступной памяти",
            folderNames = setOf(".cache", "cache", "imgcache", "videocache"),
        ),
        BuiltInFilterSpec(
            id = "ad_files",
            titleEn = "Advertising Files",
            titleRu = "Файлы рекламы",
            descEn = "Leftover ad caches and tracking folders",
            descRu = "Файлы и папки, созданные рекламными сетями",
            folderNames = setOf(".adcache", "adcache", "ads", ".umeng", ".mobvista", ".pangle", ".bytedance"),
        ),
        BuiltInFilterSpec(
            id = "trash_bins",
            titleEn = "Trash & Recycle Bins",
            titleRu = "Мусор и корзины",
            descEn = "Files in app trash folders marked for deletion",
            descRu = "Файлы в папках корзин различных приложений",
            folderNames = setOf(".trash", ".trashes", "trash", ".recycle"),
        ),
        BuiltInFilterSpec(
            id = "lost_dir",
            titleEn = "LOST.DIR Folders",
            titleRu = "Папки LOST.DIR",
            descEn = "Recovery fragments created by Android storage transfers",
            descRu = "Временные фрагменты после передачи данных или сбоев",
            folderNames = setOf("lost.dir"),
        ),
        BuiltInFilterSpec(
            id = "os_junk",
            titleEn = "Linux / Mac / Windows Junk",
            titleRu = "Файлы Linux / Mac / Windows",
            descEn = ".Spotlight-V100, .fseventsd, System Volume Information, ._ files",
            descRu = "Служебный мусор от ПК (.fseventsd, .Spotlight-V100, \$RECYCLE.BIN)",
            folderNames = setOf(".spotlight-v100", ".fseventsd", "system volume information", "\$recycle.bin"),
            fileNames = setOf(".directory", ".apdisk", "folder.htt"),
        ),
        BuiltInFilterSpec(
            id = "analytics_files",
            titleEn = "Analytics & Telemetry",
            titleRu = "Файлы аналитики",
            descEn = "Cached crash traces and analytics databases",
            descRu = "Данные аналитики, отладки и отслеживания ошибок",
            extensions = setOf("anr", "trace", "metrics"),
            folderNames = setOf(".analytics", "crashlytics", "bugly"),
        ),
    )

    suspend fun scan(
        enabledBuiltInIds: Set<String>,
        customFilters: List<CustomFilterEntity>,
        exclusions: List<ExclusionEntity>,
        isRussian: Boolean,
        scanDepth: ScanDepth = ScanDepth.DEEP,
        onProgress: (String) -> Unit = {},
    ): List<SystemCleanItem> = withContext(Dispatchers.IO) {
        val activeBuiltIns = builtInFilters.filter { it.id in enabledBuiltInIds }
        val activeCustom = customFilters.filter { it.enabled }
        if (activeBuiltIns.isEmpty() && activeCustom.isEmpty()) return@withContext emptyList()

        val maxFileDepth = when (scanDepth) {
            ScanDepth.FAST -> 4
            ScanDepth.STANDARD -> 8
            ScanDepth.DEEP -> 14
        }
        val maxSafDepth = when (scanDepth) {
            ScanDepth.FAST -> 3
            ScanDepth.STANDARD -> 6
            ScanDepth.DEEP -> 10
        }
        val dirStatsDepth = when (scanDepth) {
            ScanDepth.FAST -> 3
            ScanDepth.STANDARD -> 6
            ScanDepth.DEEP -> 10
        }
        val mediaStoreLimit = when (scanDepth) {
            ScanDepth.FAST -> 2500
            ScanDepth.STANDARD -> 6000
            ScanDepth.DEEP -> 15000
        }
        val shizukuLogDepth = when (scanDepth) {
            ScanDepth.FAST -> 3
            ScanDepth.STANDARD -> 5
            ScanDepth.DEEP -> 8
        }
        val shizukuLogCap = when (scanDepth) {
            ScanDepth.FAST -> 80
            ScanDepth.STANDARD -> 200
            ScanDepth.DEEP -> 400
        }

        val preparedExclusions = StorageAccessHelper.prepareExclusions(exclusions)
        val parsedCustomFilters = activeCustom.map { filter ->
            ParsedCustomFilter(
                entity = filter,
                extensions = filter.extensionsCsv.split(',', ';', ' ')
                    .mapNotNull { it.trim().removePrefix(".").lowercase().ifEmpty { null } }
                    .toSet(),
                pathContainsLower = filter.pathContains.lowercase(),
            )
        }
        val visitCounter = IntArray(1)
        val results = linkedMapOf<String, SystemCleanItem>()
        val root = Environment.getExternalStorageDirectory()
        if (root != null && root.exists() && root.canRead()) {
            onProgress(if (isRussian) "1/4 • Проверка папок…" else "1/4 • Scanning folders…")
            scanFileTree(
                dir = root,
                builtIns = activeBuiltIns,
                customs = parsedCustomFilters,
                exclusions = preparedExclusions,
                isRussian = isRussian,
                out = results,
                onProgress = onProgress,
                depth = 0,
                maxDepth = maxFileDepth,
                dirStatsDepth = dirStatsDepth,
                visitCounter = visitCounter,
            )
        }

        val safRoots = storageHelper.getSafTreeRoots()
        safRoots.forEachIndexed { idx, treeUri ->
            yield()
            onProgress("2/4 • SAF (${idx + 1}/${safRoots.size})")
            scanSafTree(
                treeUri = treeUri,
                builtIns = activeBuiltIns,
                customs = parsedCustomFilters,
                exclusions = preparedExclusions,
                isRussian = isRussian,
                out = results,
                onProgress = onProgress,
                maxDepth = maxSafDepth,
                dirStatsDepth = dirStatsDepth,
            )
        }

        // Shizuku deep scan of Android/data/*/cache and files/logs
        if (shizukuHelper.refreshStatus().isPrivilegedReady) {
            val cacheSpec = activeBuiltIns.firstOrNull { it.id == "cache_dirs" }
            if (cacheSpec != null) {
                onProgress("3/4 • Shizuku: Android/data/*/cache")
                val caches = shizukuHelper.getAllExternalCacheSizes()
                for ((pkg, bytes) in caches) {
                    if (bytes <= 0L) continue
                    val fullPath = "/sdcard/Android/data/$pkg/cache"
                    if (storageHelper.isExcludedFast(fullPath, "cache", pkg, preparedExclusions)) continue
                    val target = ScannedTarget(
                        id = "shizuku:$fullPath",
                        displayPath = fullPath,
                        filePath = fullPath,
                        isDirectory = true,
                        requiresShizuku = true,
                    )
                    results[target.id] = SystemCleanItem(
                        id = target.id,
                        name = "$pkg/cache",
                        filterId = cacheSpec.id,
                        filterName = if (isRussian) cacheSpec.titleRu else cacheSpec.titleEn,
                        target = target,
                        sizeBytes = bytes,
                        lastModified = System.currentTimeMillis(),
                    )
                }
            }
            val logSpec = activeBuiltIns.firstOrNull { it.id == "log_files" }
            if (logSpec != null) {
                onProgress("3/4 • Shizuku: Android/data logs")
                val logRes = shizukuHelper.execShell(
                    "find /sdcard/Android/data -maxdepth $shizukuLogDepth -type f " +
                        "\\( -name '*.log' -o -name '*.dmp' -o -name '*.xlog' -o -name '*.tmp' -o -name '*.bak' \\) " +
                        "-exec stat -c '%s|%n' {} + 2>/dev/null | head -n $shizukuLogCap",
                )
                val logLines = logRes.stdout.lines()
                logLines.forEachIndexed { idx, rawLine ->
                    if (idx % 32 == 0) yield()
                    val sep = rawLine.indexOf('|')
                    if (sep <= 0) return@forEachIndexed
                    val bytes = rawLine.substring(0, sep).trim().toLongOrNull() ?: 0L
                    val path = rawLine.substring(sep + 1).trim()
                    if (!path.startsWith("/")) return@forEachIndexed
                    val fileName = path.substringAfterLast('/')
                    if (storageHelper.isExcludedFast(path, fileName, null, preparedExclusions)) return@forEachIndexed
                    val target = ScannedTarget(
                        id = "shizuku:$path",
                        displayPath = path,
                        filePath = path,
                        isDirectory = false,
                        requiresShizuku = true,
                    )
                    results[target.id] = SystemCleanItem(
                        id = target.id,
                        name = fileName,
                        filterId = logSpec.id,
                        filterName = if (isRussian) logSpec.titleRu else logSpec.titleEn,
                        target = target,
                        sizeBytes = bytes,
                        lastModified = System.currentTimeMillis(),
                    )
                }
            }
        }

        // MediaStore scan (Files already covers Downloads/Documents/Media on modern Android)
        val msUris = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
            add(MediaStore.Files.getContentUri("external"))
        }
        val existingNormPaths = results.values.mapTo(HashSet()) { normalizePath(it.target.displayPath) }
        msUris.forEachIndexed { uriIdx, uri ->
            yield()
            onProgress("4/4 • MediaStore (${uriIdx + 1}/${msUris.size})")
            val nodes = storageHelper.queryMediaStoreFiles(uri, limit = mediaStoreLimit)
            nodes.forEachIndexed { idx, node ->
                if (idx % 250 == 0) yield()
                if (storageHelper.isExcludedFast(node.displayPath, node.name, null, preparedExclusions)) return@forEachIndexed
                val normNodePath = normalizePath(node.displayPath)
                if (normNodePath in existingNormPaths) return@forEachIndexed
                val beforeSize = results.size
                matchFile(
                    name = node.name,
                    path = node.displayPath,
                    size = node.sizeBytes,
                    modified = node.lastModified,
                    target = node.target,
                    builtIns = activeBuiltIns,
                    customs = parsedCustomFilters,
                    isRussian = isRussian,
                    out = results,
                )
                if (results.size > beforeSize) {
                    existingNormPaths.add(normNodePath)
                }
            }
        }

        results.values.sortedWith(
            compareByDescending<SystemCleanItem> { it.sizeBytes > 0L }
                .thenByDescending { it.sizeBytes }
                .thenBy { it.name.lowercase() },
        )
    }

    private fun normalizePath(path: String): String =
        path.removePrefix("/storage/emulated/0").removePrefix("/sdcard").trimStart('/').lowercase()

    private data class ParsedCustomFilter(
        val entity: CustomFilterEntity,
        val extensions: Set<String>,
        val pathContainsLower: String,
    )

    private suspend fun scanFileTree(
        dir: File,
        builtIns: List<BuiltInFilterSpec>,
        customs: List<ParsedCustomFilter>,
        exclusions: List<PreparedExclusion>,
        isRussian: Boolean,
        out: MutableMap<String, SystemCleanItem>,
        onProgress: (String) -> Unit,
        depth: Int,
        maxDepth: Int,
        dirStatsDepth: Int,
        visitCounter: IntArray,
    ) {
        if (depth > maxDepth) return
        val path = dir.absolutePath
        if (storageHelper.isExcludedFast(path, dir.name, null, exclusions)) return
        // Avoid descending into system-restricted Android/data unless explicitly targeted
        if (depth == 1 && dir.name == "Android") {
            val media = File(dir, "media")
            if (media.exists() && media.canRead()) {
                scanFileTree(media, builtIns, customs, exclusions, isRussian, out, onProgress, depth + 1, maxDepth, dirStatsDepth, visitCounter)
            }
            return
        }

        visitCounter[0]++
        if (depth <= 4 || visitCounter[0] % 32 == 0) {
            yield()
            onProgress("1/4 • ${dir.name} (${out.size})")
        }
        val children = dir.listFiles() ?: return

        if (children.isEmpty() && depth > 0) {
            val emptySpec = builtIns.firstOrNull { it.emptyFoldersOnly }
            if (emptySpec != null && !dir.name.startsWith(".android")) {
                val target = ScannedTarget(
                    id = "file:$path",
                    displayPath = path,
                    filePath = path,
                    isDirectory = true,
                )
                out[target.id] = SystemCleanItem(
                    id = target.id,
                    name = dir.name,
                    filterId = emptySpec.id,
                    filterName = if (isRussian) emptySpec.titleRu else emptySpec.titleEn,
                    target = target,
                    sizeBytes = 0L,
                    lastModified = dir.lastModified(),
                )
            }
            return
        }

        for (child in children) {
            val childPath = child.absolutePath
            val childName = child.name
            if (storageHelper.isExcludedFast(childPath, childName, null, exclusions)) continue

            if (child.isDirectory) {
                val folderMatch = builtIns.firstOrNull { spec ->
                    spec.folderNames.any { it.equals(childName, ignoreCase = true) }
                }
                if (folderMatch != null) {
                    val (size, _) = storageHelper.computeDirectoryStats(child, maxDepth = dirStatsDepth)
                    val target = ScannedTarget(
                        id = "file:$childPath",
                        displayPath = childPath,
                        filePath = childPath,
                        isDirectory = true,
                    )
                    out[target.id] = SystemCleanItem(
                        id = target.id,
                        name = childName,
                        filterId = folderMatch.id,
                        filterName = if (isRussian) folderMatch.titleRu else folderMatch.titleEn,
                        target = target,
                        sizeBytes = size,
                        lastModified = child.lastModified(),
                    )
                } else {
                    scanFileTree(child, builtIns, customs, exclusions, isRussian, out, onProgress, depth + 1, maxDepth, dirStatsDepth, visitCounter)
                }
            } else if (child.isFile) {
                matchFile(
                    name = childName,
                    path = childPath,
                    size = child.length(),
                    modified = child.lastModified(),
                    target = ScannedTarget(
                        id = "file:$childPath",
                        displayPath = childPath,
                        filePath = childPath,
                        isDirectory = false,
                    ),
                    builtIns = builtIns,
                    customs = customs,
                    isRussian = isRussian,
                    out = out,
                )
            }
        }
    }

    private suspend fun scanSafTree(
        treeUri: Uri,
        builtIns: List<BuiltInFilterSpec>,
        customs: List<ParsedCustomFilter>,
        exclusions: List<PreparedExclusion>,
        isRussian: Boolean,
        out: MutableMap<String, SystemCleanItem>,
        onProgress: (String) -> Unit,
        maxDepth: Int,
        dirStatsDepth: Int,
    ) {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)
        var visited = 0
        while (queue.isNotEmpty()) {
            val (docId, depth) = queue.removeFirst()
            if (depth > maxDepth) continue
            visited++
            if (visited % 4 == 0) {
                yield()
                onProgress("2/4 • SAF: ${docId.substringAfterLast('/')} (${out.size})")
            }
            val children = storageHelper.listSafChildren(treeUri, docId)
            for (node in children) {
                if (storageHelper.isExcludedFast(node.displayPath, node.name, null, exclusions)) continue
                if (node.isDirectory) {
                    val folderMatch = builtIns.firstOrNull { spec ->
                        spec.folderNames.any { it.equals(node.name, ignoreCase = true) }
                    }
                    if (folderMatch != null) {
                        val uri = node.target.contentUri ?: continue
                        val (size, _) = storageHelper.computeSafDirectoryStats(treeUri, uri, maxDepth = dirStatsDepth)
                        out[node.target.id] = SystemCleanItem(
                            id = node.target.id,
                            name = node.name,
                            filterId = folderMatch.id,
                            filterName = if (isRussian) folderMatch.titleRu else folderMatch.titleEn,
                            target = node.target,
                            sizeBytes = size,
                            lastModified = node.lastModified,
                        )
                    } else {
                        val childId = node.target.contentUri?.let {
                            runCatching { DocumentsContract.getDocumentId(it) }.getOrNull()
                        }
                        if (childId != null) queue.add(childId to depth + 1)
                    }
                } else {
                    matchFile(
                        name = node.name,
                        path = node.displayPath,
                        size = node.sizeBytes,
                        modified = node.lastModified,
                        target = node.target,
                        builtIns = builtIns,
                        customs = customs,
                        isRussian = isRussian,
                        out = out,
                    )
                }
            }
        }
    }

    private fun matchFile(
        name: String,
        path: String,
        size: Long,
        modified: Long,
        target: ScannedTarget,
        builtIns: List<BuiltInFilterSpec>,
        customs: List<ParsedCustomFilter>,
        isRussian: Boolean,
        out: MutableMap<String, SystemCleanItem>,
    ) {
        val lowerName = name.lowercase()
        val ext = lowerName.substringAfterLast('.', "")
        val lowerPath = if (customs.isNotEmpty()) path.lowercase() else ""

        val builtInMatch = builtIns.firstOrNull { spec ->
            (ext.isNotEmpty() && ext in spec.extensions) || lowerName in spec.fileNames
        }
        if (builtInMatch != null) {
            out[target.id] = SystemCleanItem(
                id = target.id,
                name = name,
                filterId = builtInMatch.id,
                filterName = if (isRussian) builtInMatch.titleRu else builtInMatch.titleEn,
                target = target,
                sizeBytes = size,
                lastModified = modified,
            )
            return
        }

        val customMatch = customs.firstOrNull { filter ->
            val extMatches = filter.extensions.isEmpty() || ext in filter.extensions
            val pathMatches = filter.pathContainsLower.isBlank() ||
                lowerPath.contains(filter.pathContainsLower)
            (filter.extensions.isNotEmpty() || filter.pathContainsLower.isNotBlank()) && extMatches && pathMatches
        }
        if (customMatch != null) {
            out[target.id] = SystemCleanItem(
                id = target.id,
                name = name,
                filterId = "custom_${customMatch.entity.id}",
                filterName = customMatch.entity.name,
                target = target,
                sizeBytes = size,
                lastModified = modified,
            )
        }
    }

    suspend fun clean(items: List<SystemCleanItem>): CleanResult = withContext(Dispatchers.IO) {
        var count = 0
        var freed = 0L
        for (item in items.filter { it.isSelected }) {
            if (storageHelper.deleteTarget(item.target)) {
                count++
                freed += item.sizeBytes
            }
        }
        CleanResult(itemsDeleted = count, bytesFreed = freed)
    }
}
