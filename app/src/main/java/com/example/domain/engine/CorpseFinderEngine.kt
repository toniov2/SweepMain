package com.example.domain.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.example.data.db.ExclusionEntity
import com.example.data.prefs.ScanDepth
import com.example.domain.model.CleanResult
import com.example.domain.model.CorpseItem
import com.example.domain.model.CorpseReason
import com.example.domain.model.ScannedTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File

class CorpseFinderEngine(
    private val context: Context,
    private val storageHelper: StorageAccessHelper,
    private val shizukuHelper: ShizukuHelper,
) {
    private val packageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+){1,}$")
    private val mediaExtensions = setOf("jpg", "jpeg", "png", "webp", "heic", "mp4", "mkv", "mov", "mp3", "wav", "flac", "pdf", "zip")
    private val commonRiskyNames = setOf("backup", "backups", "saved", "notes", "exported", "temp", "tmp", "logs", "adcache")
    private val protectedPackages = setOf(
        context.packageName,
        "android",
        "com.android.providers.media",
        "com.android.providers.media.module",
        "com.android.providers.downloads",
        "com.android.providers.settings",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.vending",
        "com.android.chrome",
        "com.android.settings",
        "com.android.systemui",
    )

    suspend fun scan(
        exclusions: List<ExclusionEntity>,
        preferShizuku: Boolean = true,
        scanDepth: ScanDepth = ScanDepth.DEEP,
        includeKeepWorthy: Boolean = false,
        includeCommonNames: Boolean = false,
        onProgress: (String) -> Unit = {},
    ): List<CorpseItem> = withContext(Dispatchers.IO) {
        val installedPackages = loadInstalledPackages()
        val preparedExclusions = StorageAccessHelper.prepareExclusions(exclusions)
        val found = linkedMapOf<String, CorpseItem>()
        val seenPaths = HashSet<String>()
        val useShizuku = preferShizuku && shizukuHelper.refreshStatus().isPrivilegedReady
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

        // 1. Shizuku privileged scan of Android/data, obb, media (unlocks Android 11-16!)
        if (useShizuku) {
            val privilegedContainers = buildList {
                add("/sdcard/Android/data" to CorpseReason.UNINSTALLED_APP_DATA)
                add("/sdcard/Android/obb" to CorpseReason.ORPHAN_OBB_OR_MEDIA)
                if (includeKeepWorthy) {
                    add("/sdcard/Android/media" to CorpseReason.ORPHAN_OBB_OR_MEDIA)
                }
            }
            for ((dirPath, reason) in privilegedContainers) {
                onProgress("1/3 • Shizuku: $dirPath")
                val entries = shizukuHelper.listDirectoryNames(dirPath)
                entries.forEachIndexed { idx, pkg ->
                    if (idx % 6 == 0) {
                        yield()
                        onProgress("1/3 • Shizuku: $pkg (${idx + 1}/${entries.size})")
                    }
                    if (pkg.startsWith(".") || pkg in protectedPackages || pkg in installedPackages) return@forEachIndexed
                    if (!packageRegex.matches(pkg)) return@forEachIndexed
                    val fullPath = "$dirPath/$pkg"
                    if (storageHelper.isExcludedFast(fullPath, pkg, pkg, preparedExclusions)) return@forEachIndexed
                    val (size, count) = shizukuHelper.getDirectoryStats(fullPath)
                    val target = ScannedTarget(
                        id = "shizuku:$fullPath",
                        displayPath = fullPath,
                        filePath = fullPath,
                        isDirectory = true,
                        requiresShizuku = true,
                    )
                    seenPaths.add(fullPath)
                    found[target.id] = CorpseItem(
                        id = target.id,
                        packageName = pkg,
                        title = pkg,
                        target = target,
                        sizeBytes = size,
                        fileCount = count,
                        reason = if (count == 0) CorpseReason.EMPTY_ORPHAN_FOLDER else reason,
                    )
                }
            }
        }

        // 2. Direct File API scan
        val primaryRoot = Environment.getExternalStorageDirectory()
        if (primaryRoot != null && primaryRoot.exists() && primaryRoot.canRead()) {
            val androidSubDirs = buildList {
                add(File(primaryRoot, "Android/data") to CorpseReason.UNINSTALLED_APP_DATA)
                add(File(primaryRoot, "Android/obb") to CorpseReason.ORPHAN_OBB_OR_MEDIA)
                add(File(primaryRoot, "Android/media") to CorpseReason.ORPHAN_OBB_OR_MEDIA)
            }

            for ((dir, reason) in androidSubDirs) {
                if (dir.exists() && dir.canRead()) {
                    onProgress("2/3 • ${dir.name}")
                    scanPackageContainerDir(
                        container = dir,
                        reason = reason,
                        installedPackages = installedPackages,
                        exclusions = preparedExclusions,
                        includeKeepWorthy = includeKeepWorthy,
                        maxDepth = maxFileDepth,
                        onProgress = onProgress,
                        seenPaths = seenPaths,
                        out = found,
                    )
                }
            }

            onProgress("2/3 • ${primaryRoot.name}")
            val rootChildren = primaryRoot.listFiles() ?: emptyArray()
            rootChildren.forEachIndexed { idx, child ->
                if (idx % 4 == 0) yield()
                if (!child.isDirectory) return@forEachIndexed
                val name = child.name
                if (name.startsWith(".") || name == "Android") return@forEachIndexed
                if (child.absolutePath in seenPaths) return@forEachIndexed
                if (storageHelper.isExcludedFast(child.absolutePath, name, name, preparedExclusions)) return@forEachIndexed

                val matchesPackage = packageRegex.matches(name) && name !in installedPackages && name !in protectedPackages
                val matchesCommon = includeCommonNames && name.lowercase() in commonRiskyNames
                if (!matchesPackage && !matchesCommon) return@forEachIndexed

                onProgress("2/3 • $name (${idx + 1}/${rootChildren.size})")
                val (size, count) = storageHelper.computeDirectoryStats(child, maxDepth = maxFileDepth)
                if (count > 0 && !includeKeepWorthy && containsMediaFiles(child, maxCheckDepth = 2)) return@forEachIndexed
                val target = ScannedTarget(
                    id = "file:${child.absolutePath}",
                    displayPath = child.absolutePath,
                    filePath = child.absolutePath,
                    isDirectory = true,
                )
                seenPaths.add(child.absolutePath)
                found[target.id] = CorpseItem(
                    id = target.id,
                    packageName = name,
                    title = name,
                    target = target,
                    sizeBytes = size,
                    fileCount = count,
                    reason = if (count == 0) CorpseReason.EMPTY_ORPHAN_FOLDER else CorpseReason.UNINSTALLED_APP_DATA,
                )
            }
        }

        // 3. SAF granted trees
        val safRoots = storageHelper.getSafTreeRoots()
        safRoots.forEachIndexed { idx, treeUri ->
            yield()
            onProgress("3/3 • SAF (${idx + 1}/${safRoots.size})")
            scanSafTreeForCorpses(
                treeUri = treeUri,
                installedPackages = installedPackages,
                exclusions = preparedExclusions,
                maxDepth = maxSafDepth,
                onProgress = onProgress,
                out = found,
            )
        }

        found.values.sortedByDescending { it.sizeBytes }
    }

    private fun containsMediaFiles(dir: File, maxCheckDepth: Int, depth: Int = 0): Boolean {
        if (depth > maxCheckDepth) return false
        val children = dir.listFiles() ?: return false
        for (child in children) {
            if (child.isFile) {
                val ext = child.name.substringAfterLast('.', "").lowercase()
                if (ext in mediaExtensions) return true
            } else if (child.isDirectory && depth < maxCheckDepth) {
                if (containsMediaFiles(child, maxCheckDepth, depth + 1)) return true
            }
        }
        return false
    }

    private suspend fun scanPackageContainerDir(
        container: File,
        reason: CorpseReason,
        installedPackages: Set<String>,
        exclusions: List<PreparedExclusion>,
        includeKeepWorthy: Boolean,
        maxDepth: Int,
        onProgress: (String) -> Unit,
        seenPaths: MutableSet<String>,
        out: MutableMap<String, CorpseItem>,
    ) {
        val children = container.listFiles() ?: return
        children.forEachIndexed { idx, child ->
            if (idx % 4 == 0) {
                yield()
                onProgress("2/3 • ${container.name}/${child.name} (${idx + 1}/${children.size})")
            }
            if (!child.isDirectory) return@forEachIndexed
            val pkg = child.name
            if (pkg.startsWith(".") || pkg in protectedPackages || pkg in installedPackages) return@forEachIndexed
            if (!packageRegex.matches(pkg)) return@forEachIndexed
            if (child.absolutePath in seenPaths) return@forEachIndexed
            if (storageHelper.isExcludedFast(child.absolutePath, pkg, pkg, exclusions)) return@forEachIndexed
            if (!includeKeepWorthy && reason == CorpseReason.ORPHAN_OBB_OR_MEDIA && container.name == "media" && containsMediaFiles(child, maxCheckDepth = 2)) {
                return@forEachIndexed
            }

            val (size, count) = storageHelper.computeDirectoryStats(child, maxDepth = maxDepth)
            val target = ScannedTarget(
                id = "file:${child.absolutePath}",
                displayPath = child.absolutePath,
                filePath = child.absolutePath,
                isDirectory = true,
            )
            seenPaths.add(child.absolutePath)
            out[target.id] = CorpseItem(
                id = target.id,
                packageName = pkg,
                title = pkg,
                target = target,
                sizeBytes = size,
                fileCount = count,
                reason = if (count == 0) CorpseReason.EMPTY_ORPHAN_FOLDER else reason,
            )
        }
    }

    private suspend fun scanSafTreeForCorpses(
        treeUri: Uri,
        installedPackages: Set<String>,
        exclusions: List<PreparedExclusion>,
        maxDepth: Int,
        onProgress: (String) -> Unit,
        out: MutableMap<String, CorpseItem>,
    ) {
        val children = storageHelper.listSafChildren(treeUri)
        children.forEachIndexed { idx, node ->
            if (idx % 4 == 0) {
                yield()
                onProgress("3/3 • SAF: ${node.name} (${idx + 1}/${children.size})")
            }
            if (!node.isDirectory) return@forEachIndexed
            val name = node.name
            if (name in protectedPackages || name in installedPackages) return@forEachIndexed
            if (!packageRegex.matches(name)) return@forEachIndexed
            if (storageHelper.isExcludedFast(node.displayPath, name, name, exclusions)) return@forEachIndexed
            val docUri = node.target.contentUri ?: return@forEachIndexed
            val (size, count) = storageHelper.computeSafDirectoryStats(treeUri, docUri, maxDepth = maxDepth)
            out[node.target.id] = CorpseItem(
                id = node.target.id,
                packageName = name,
                title = name,
                target = node.target,
                sizeBytes = size,
                fileCount = count,
                reason = if (count == 0) CorpseReason.EMPTY_ORPHAN_FOLDER else CorpseReason.UNINSTALLED_APP_DATA,
            )
        }
    }

    suspend fun clean(items: List<CorpseItem>): CleanResult = withContext(Dispatchers.IO) {
        var deletedCount = 0
        var bytesFreed = 0L
        for (item in items.filter { it.isSelected }) {
            val deleted = if (item.target.requiresShizuku && item.target.filePath != null) {
                shizukuHelper.removePath(item.target.filePath)
            } else {
                storageHelper.deleteTarget(item.target) ||
                    (item.target.filePath != null && shizukuHelper.refreshStatus().isPrivilegedReady && shizukuHelper.removePath(item.target.filePath))
            }
            if (deleted) {
                deletedCount++
                bytesFreed += item.sizeBytes
            }
        }
        CleanResult(itemsDeleted = deletedCount, bytesFreed = bytesFreed)
    }

    private fun loadInstalledPackages(): Set<String> {
        val pm = context.packageManager
        val result = HashSet<String>()
        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }
        apps.forEach { result.add(it.packageName) }

        val mainIntent = Intent(Intent.ACTION_MAIN)
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        activities.forEach { info ->
            info.activityInfo?.packageName?.let { result.add(it) }
        }
        return result
    }
}
