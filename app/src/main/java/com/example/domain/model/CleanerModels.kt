package com.example.domain.model

import android.net.Uri

enum class ToolId {
    CORPSE_FINDER,
    SYSTEM_CLEANER,
    APP_CLEANER,
    DEDUPLICATOR,
    APP_CONTROL,
    APK_EXTRACTOR,
    MEDIA_COMPRESSOR,
    STORAGE_ANALYZER,
}

data class ShizukuStatus(
    val isInstalled: Boolean = false,
    val isRunning: Boolean = false,
    val isGranted: Boolean = false,
    val uid: Int = -1,
    val version: Int = -1,
    val isSui: Boolean = false,
    val hasRootBinary: Boolean = false,
    val isRootGranted: Boolean = false,
    val suPath: String? = null,
) {
    val isReady: Boolean get() = isRunning && isGranted
    val isRootMode: Boolean get() = (isReady && uid == 0) || isRootGranted
    val isPrivilegedReady: Boolean get() = isReady || isRootGranted
}

data class PermissionStatus(
    val hasAllFilesAccess: Boolean,
    val hasUsageStatsAccess: Boolean,
    val hasOverlayAccess: Boolean,
    val hasAccessibilityEnabled: Boolean,
    val shizukuStatus: ShizukuStatus = ShizukuStatus(),
    val safTreeUris: List<Uri> = emptyList(),
)

data class StorageSummary(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long,
    val appUsedBytes: Long,
    val mediaUsedBytes: Long,
    val otherUsedBytes: Long,
)

data class ScannedTarget(
    val id: String,
    val displayPath: String,
    val filePath: String? = null,
    val contentUri: Uri? = null,
    val isDirectory: Boolean = false,
    val requiresShizuku: Boolean = false,
)

data class CorpseItem(
    val id: String,
    val packageName: String,
    val title: String,
    val target: ScannedTarget,
    val sizeBytes: Long,
    val fileCount: Int,
    val reason: CorpseReason,
    val isSelected: Boolean = true,
)

enum class CorpseReason {
    UNINSTALLED_APP_DATA,
    EMPTY_ORPHAN_FOLDER,
    ORPHAN_OBB_OR_MEDIA,
}

data class BuiltInFilterSpec(
    val id: String,
    val titleEn: String,
    val titleRu: String,
    val descEn: String,
    val descRu: String,
    val extensions: Set<String> = emptySet(),
    val folderNames: Set<String> = emptySet(),
    val fileNames: Set<String> = emptySet(),
    val emptyFoldersOnly: Boolean = false,
)

data class SystemCleanItem(
    val id: String,
    val name: String,
    val filterId: String,
    val filterName: String,
    val target: ScannedTarget,
    val sizeBytes: Long,
    val lastModified: Long,
    val isSelected: Boolean = true,
)

data class AppStorageInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val isSystemApp: Boolean,
    val isProtectedSystemApp: Boolean = false,
    val isEnabled: Boolean = true,
    val targetSdk: Int,
    val minSdk: Int,
    val installTime: Long,
    val updateTime: Long,
    val sourceDir: String,
    val splitSourceDirs: List<String> = emptyList(),
    val apkSizeBytes: Long,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val accessibleExternalCacheBytes: Long,
    val isSelectedForClean: Boolean = false,
    val isSelectedForExtract: Boolean = false,
) {
    val isSplitApk: Boolean get() = splitSourceDirs.isNotEmpty()

    val totalCacheBytes: Long
        get() = maxOf(cacheBytes, accessibleExternalCacheBytes)

    val canClearCache: Boolean
        get() = !isProtectedSystemApp

    val totalBytes: Long
        get() = if (appBytes > 0L) appBytes + dataBytes + cacheBytes else apkSizeBytes + accessibleExternalCacheBytes
}

data class ExtractedApkInfo(
    val id: String,
    val fileName: String,
    val displayPath: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isBundle: Boolean,
    val contentUri: Uri? = null,
    val filePath: String? = null,
)

data class DuplicateFile(
    val id: String,
    val name: String,
    val target: ScannedTarget,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String,
    val isSelected: Boolean,
)

data class DuplicateCluster(
    val hash: String,
    val fileSize: Long,
    val files: List<DuplicateFile>,
    val isSimilarCluster: Boolean = false,
) {
    val reclaimableBytes: Long
        get() = if (isSimilarCluster) {
            files.filter { it.isSelected }.sumOf { it.sizeBytes }
        } else {
            files.count { it.isSelected }.toLong() * fileSize
        }
}

data class MediaCategoryStat(
    val id: String,
    val titleEn: String,
    val titleRu: String,
    val count: Int,
    val totalBytes: Long,
)

data class StorageEntry(
    val id: String,
    val name: String,
    val target: ScannedTarget,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val childCount: Int,
    val lastModified: Long,
    val parentShare: Float,
)

data class ScanProgress(
    val isRunning: Boolean = false,
    val currentTool: ToolId? = null,
    val currentPath: String = "",
    val progressFraction: Float = 0f,
)

data class CleanResult(
    val itemsDeleted: Int,
    val bytesFreed: Long,
    val pendingMediaStoreUris: List<Uri> = emptyList(),
)
