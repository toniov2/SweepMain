package com.example.domain.engine

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.data.db.ExclusionEntity
import com.example.data.prefs.DuplicateKeepStrategy
import com.example.data.prefs.ScanDepth
import com.example.domain.model.CleanResult
import com.example.domain.model.DuplicateCluster
import com.example.domain.model.DuplicateFile
import com.example.domain.model.ScannedTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.yield
import kotlinx.coroutines.withContext
import java.io.File

class DeduplicatorEngine(
    private val context: Context,
    private val storageHelper: StorageAccessHelper,
) {
    suspend fun scan(
        minSizeBytes: Long,
        skipHidden: Boolean,
        exclusions: List<ExclusionEntity>,
        scanDepth: ScanDepth = ScanDepth.DEEP,
        keepStrategy: DuplicateKeepStrategy = DuplicateKeepStrategy.OLDEST,
        deepHashVerification: Boolean = true,
        onProgress: (String) -> Unit = {},
    ): List<DuplicateCluster> = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<DuplicateFile>()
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
        val mediaStoreLimit = when (scanDepth) {
            ScanDepth.FAST -> 2000
            ScanDepth.STANDARD -> 6000
            ScanDepth.DEEP -> 15000
        }
        val safeMinSize = maxOf(1L, minSizeBytes)
        val preparedExclusions = StorageAccessHelper.prepareExclusions(exclusions)
        val seenNormPaths = HashSet<String>()

        // Stage 1: Walk accessible filesystem thoroughly
        onProgress("1/3 • Сканирование папок…")
        val root = Environment.getExternalStorageDirectory()
        if (root != null && root.exists() && root.canRead()) {
            collectFileCandidates(
                dir = root,
                minSizeBytes = safeMinSize,
                skipHidden = skipHidden,
                exclusions = preparedExclusions,
                seenNormPaths = seenNormPaths,
                out = candidates,
                onProgress = onProgress,
                depth = 0,
                maxDepth = maxFileDepth,
            )
        }

        // Stage 1b: Walk SAF granted trees
        for (treeUri in storageHelper.getSafTreeRoots()) {
            collectSafCandidates(treeUri, safeMinSize, skipHidden, preparedExclusions, seenNormPaths, candidates, onProgress, maxSafDepth)
        }

        // Stage 1c: Query Downloads + Files once (avoiding redundant Images/Video/Audio passes)
        val msUris = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
            add(MediaStore.Files.getContentUri("external"))
        }
        for (uri in msUris) {
            onProgress("1/3 • MediaStore (${candidates.size})")
            val nodes = storageHelper.queryMediaStoreFiles(uri, limit = mediaStoreLimit)
            nodes.forEachIndexed { idx, node ->
                if (idx % 250 == 0) yield()
                if (node.isDirectory || node.sizeBytes < safeMinSize) return@forEachIndexed
                if (skipHidden && node.name.startsWith(".")) return@forEachIndexed
                if (storageHelper.isExcludedFast(node.displayPath, node.name, null, preparedExclusions)) return@forEachIndexed
                val norm = normalizeCandidatePath(node.displayPath, node.target.id)
                if (!seenNormPaths.add(norm)) return@forEachIndexed
                candidates.add(
                    DuplicateFile(
                        id = node.target.id,
                        name = node.name,
                        target = node.target,
                        sizeBytes = node.sizeBytes,
                        lastModified = node.lastModified,
                        mimeType = node.mimeType,
                        isSelected = false,
                    ),
                )
            }
            yield()
        }

        onProgress("2/3 • Группировка ${candidates.size} файлов…")
        yield()

        // Stage 2: Exact file size grouping
        val sizeGroups = candidates
            .groupBy { it.sizeBytes }
            .filterValues { it.size >= 2 }

        // Stage 2b: Partial hash (head + middle + tail) — preserve actual partial hash key
        val partialGroups = mutableListOf<Triple<Long, String, List<DuplicateFile>>>()
        var processedSizeGroups = 0
        val totalSizeGroups = sizeGroups.size.coerceAtLeast(1)
        for ((size, group) in sizeGroups) {
            processedSizeGroups++
            onProgress("2/3 • Хэш-отпечаток ($processedSizeGroups/$totalSizeGroups): ${group.first().name}")
            val byPartial = group.mapNotNull { item ->
                val pHash = storageHelper.computePartialHash(item.target) ?: return@mapNotNull null
                pHash to item
            }.groupBy({ it.first }, { it.second })
                .filterValues { it.size >= 2 }

            byPartial.forEach { (pHash, matched) ->
                partialGroups.add(Triple(size, pHash, matched))
            }
            yield()
        }

        // Stage 3: Full SHA-256 verification (or exact partial hash when deep check is off)
        val clusters = mutableListOf<DuplicateCluster>()
        var processedClusters = 0
        val totalPartialGroups = partialGroups.size.coerceAtLeast(1)
        for ((size, partialHash, group) in partialGroups) {
            processedClusters++
            val byFullHash = if (deepHashVerification) {
                onProgress("3/3 • SHA-256 ($processedClusters/$totalPartialGroups): ${group.first().name}")
                group.mapNotNull { item ->
                    val full = storageHelper.computeFullSha256(item.target) ?: return@mapNotNull null
                    full to item
                }.groupBy({ it.first }, { it.second })
                    .filterValues { it.size >= 2 }
            } else {
                mapOf("partial_${size}_$partialHash" to group)
            }

            for ((hash, files) in byFullHash) {
                val sorted = sortByKeepStrategy(files, keepStrategy)
                val marked = sorted.mapIndexed { index, file ->
                    file.copy(isSelected = index > 0)
                }
                clusters.add(
                    DuplicateCluster(
                        hash = hash,
                        fileSize = size,
                        files = marked,
                    ),
                )
            }
            yield()
        }

        clusters.sortedByDescending { it.fileSize * (it.files.size - 1) }
    }

    suspend fun scanSimilarPhotos(
        minSizeBytes: Long,
        skipHidden: Boolean,
        exclusions: List<ExclusionEntity>,
        scanDepth: ScanDepth = ScanDepth.STANDARD,
        keepStrategy: DuplicateKeepStrategy = DuplicateKeepStrategy.OLDEST,
        hammingThreshold: Int = 8,
        onProgress: (String) -> Unit = {},
    ): List<DuplicateCluster> = withContext(Dispatchers.IO) {
        val maxImages = when (scanDepth) {
            ScanDepth.FAST -> 500
            ScanDepth.STANDARD -> 1100
            ScanDepth.DEEP -> 2000
        }
        val safeMin = maxOf(1024L, minSizeBytes)
        val preparedExclusions = StorageAccessHelper.prepareExclusions(exclusions)
        val seenNormPaths = HashSet<String>()
        val candidates = mutableListOf<DuplicateFile>()

        onProgress("1/2 • Поиск изображений для dHash…")
        val nodes = storageHelper.queryMediaStoreFiles(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            limit = maxImages,
        )
        for (node in nodes) {
            if (node.isDirectory || node.sizeBytes < safeMin) continue
            if (skipHidden && node.name.startsWith(".")) continue
            if (storageHelper.isExcludedFast(node.displayPath, node.name, null, preparedExclusions)) continue
            val norm = normalizeCandidatePath(node.displayPath, node.target.id)
            if (!seenNormPaths.add(norm)) continue
            candidates.add(
                DuplicateFile(
                    id = node.target.id,
                    name = node.name,
                    target = node.target,
                    sizeBytes = node.sizeBytes,
                    lastModified = node.lastModified,
                    mimeType = node.mimeType,
                    isSelected = false,
                ),
            )
        }
        val root = Environment.getExternalStorageDirectory()
        if (root != null && root.exists() && root.canRead() && candidates.size < maxImages) {
            val photoDirs = listOf("DCIM", "Pictures", "Download")
            for (d in photoDirs) {
                val folder = File(root, d)
                if (!folder.exists() || !folder.canRead()) continue
                val extra = mutableListOf<DuplicateFile>()
                collectFileCandidates(folder, safeMin, skipHidden, preparedExclusions, seenNormPaths, extra, onProgress, 0, 5)
                for (f in extra) {
                    if (f.mimeType.startsWith("image/")) {
                        candidates.add(f)
                        if (candidates.size >= maxImages) break
                    }
                }
                if (candidates.size >= maxImages) break
            }
        }

        val hashed = mutableListOf<Pair<DuplicateFile, Long>>()
        candidates.forEachIndexed { idx, item ->
            if (idx % 20 == 0) {
                onProgress("2/2 • Перцептивный dHash ($idx/${candidates.size})")
                yield()
            }
            val hash = ImageHashHelper.computeDHash(context, item.target.contentUri, item.target.filePath)
            if (hash != null) {
                hashed.add(item to hash)
            }
        }

        val used = BooleanArray(hashed.size)
        val clusters = mutableListOf<DuplicateCluster>()
        for (i in hashed.indices) {
            if (used[i]) continue
            used[i] = true
            val (anchor, anchorHash) = hashed[i]
            val group = mutableListOf(anchor)
            for (j in (i + 1) until hashed.size) {
                if (used[j]) continue
                val (cand, candHash) = hashed[j]
                if (ImageHashHelper.hammingDistance(anchorHash, candHash) <= hammingThreshold) {
                    used[j] = true
                    group.add(cand)
                }
            }
            if (group.size >= 2) {
                val sorted = sortByKeepStrategy(group, keepStrategy)
                val marked = sorted.mapIndexed { idx, file -> file.copy(isSelected = idx > 0) }
                clusters.add(
                    DuplicateCluster(
                        hash = "dhash_${java.lang.Long.toHexString(anchorHash)}_$i",
                        fileSize = marked.maxOf { it.sizeBytes },
                        files = marked,
                        isSimilarCluster = true,
                    ),
                )
            }
        }
        clusters.sortedByDescending { it.reclaimableBytes }
    }

    private fun sortByKeepStrategy(files: List<DuplicateFile>, strategy: DuplicateKeepStrategy): List<DuplicateFile> {
        return when (strategy) {
            DuplicateKeepStrategy.OLDEST -> files.sortedBy { it.lastModified }
            DuplicateKeepStrategy.NEWEST -> files.sortedByDescending { it.lastModified }
            DuplicateKeepStrategy.SHORTEST_PATH -> files.sortedWith(
                compareBy<DuplicateFile> { it.target.displayPath.length }.thenBy { it.lastModified },
            )
        }
    }

    private suspend fun collectFileCandidates(
        dir: File,
        minSizeBytes: Long,
        skipHidden: Boolean,
        exclusions: List<PreparedExclusion>,
        seenNormPaths: MutableSet<String>,
        out: MutableList<DuplicateFile>,
        onProgress: (String) -> Unit,
        depth: Int,
        maxDepth: Int,
    ) {
        if (depth > maxDepth) return
        if (skipHidden && dir.name.startsWith(".") && depth > 0) return
        if (storageHelper.isExcludedFast(dir.absolutePath, dir.name, null, exclusions)) return
        if (depth == 1 && dir.name == "Android") return
        if (depth <= 3) {
            onProgress("1/3 • ${dir.name} (${out.size})")
            yield()
        }

        val children = dir.listFiles() ?: return
        for (child in children) {
            if (skipHidden && child.name.startsWith(".")) continue
            if (storageHelper.isExcludedFast(child.absolutePath, child.name, null, exclusions)) continue
            if (child.isDirectory) {
                collectFileCandidates(child, minSizeBytes, skipHidden, exclusions, seenNormPaths, out, onProgress, depth + 1, maxDepth)
            } else if (child.isFile && child.length() >= minSizeBytes) {
                val id = "file:${child.absolutePath}"
                val norm = normalizeCandidatePath(child.absolutePath, id)
                if (!seenNormPaths.add(norm)) continue
                out.add(
                    DuplicateFile(
                        id = id,
                        name = child.name,
                        target = ScannedTarget(
                            id = id,
                            displayPath = child.absolutePath,
                            filePath = child.absolutePath,
                            isDirectory = false,
                        ),
                        sizeBytes = child.length(),
                        lastModified = child.lastModified(),
                        mimeType = storageHelper.guessMimeType(child.name),
                        isSelected = false,
                    ),
                )
            }
        }
    }

    private suspend fun collectSafCandidates(
        treeUri: Uri,
        minSizeBytes: Long,
        skipHidden: Boolean,
        exclusions: List<PreparedExclusion>,
        seenNormPaths: MutableSet<String>,
        out: MutableList<DuplicateFile>,
        onProgress: (String) -> Unit,
        maxDepth: Int,
    ) {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)
        while (queue.isNotEmpty()) {
            val (docId, depth) = queue.removeFirst()
            if (depth > maxDepth) continue
            if (depth <= 2) {
                onProgress("1/3 • SAF ($docId)")
                yield()
            }
            val children = storageHelper.listSafChildren(treeUri, docId)
            for (node in children) {
                if (skipHidden && node.name.startsWith(".")) continue
                if (storageHelper.isExcludedFast(node.displayPath, node.name, null, exclusions)) continue
                if (node.isDirectory) {
                    val childId = node.target.contentUri?.let {
                        runCatching { DocumentsContract.getDocumentId(it) }.getOrNull()
                    }
                    if (childId != null) queue.add(childId to depth + 1)
                } else if (node.sizeBytes >= minSizeBytes) {
                    val norm = normalizeCandidatePath(node.displayPath, node.target.id)
                    if (!seenNormPaths.add(norm)) continue
                    out.add(
                        DuplicateFile(
                            id = node.target.id,
                            name = node.name,
                            target = node.target,
                            sizeBytes = node.sizeBytes,
                            lastModified = node.lastModified,
                            mimeType = node.mimeType,
                            isSelected = false,
                        ),
                    )
                }
            }
        }
    }

    suspend fun clean(clusters: List<DuplicateCluster>): CleanResult = withContext(Dispatchers.IO) {
        var count = 0
        var freed = 0L
        for (cluster in clusters) {
            for (file in cluster.files.filter { it.isSelected }) {
                if (storageHelper.deleteTarget(file.target)) {
                    count++
                    freed += file.sizeBytes
                }
            }
        }
        CleanResult(itemsDeleted = count, bytesFreed = freed)
    }

    private fun normalizeCandidatePath(displayPath: String, fallbackId: String): String {
        val cleaned = displayPath
            .removePrefix("/storage/emulated/0")
            .removePrefix("/sdcard")
            .trimStart('/')
            .lowercase()
        return cleaned.ifBlank { fallbackId.lowercase() }
    }
}
