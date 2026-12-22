package com.example.domain.engine

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.Process
import com.example.data.db.ExclusionEntity
import com.example.domain.model.AppStorageInfo
import com.example.domain.model.CleanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File

class AppCleanerEngine(
    private val context: Context,
    private val storageHelper: StorageAccessHelper,
    private val permissionHelper: StoragePermissionHelper,
    private val shizukuHelper: ShizukuHelper,
) {
    companion object {
        val PROTECTED_SYSTEM_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.phone",
            "com.android.shell",
            "com.android.keychain",
            "com.android.bluetooth",
            "com.android.nfc",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.providers.settings",
            "com.android.providers.media",
            "com.android.providers.media.module",
            "com.android.providers.downloads",
            "com.android.providers.contacts",
            "com.android.providers.telephony",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.android.vending",
            "com.samsung.android.incallui",
            "com.samsung.android.settings",
            "com.miui.securitycenter",
            "com.miui.powerkeeper",
            "com.miui.home",
            "com.coloros.safecenter",
            "com.oplus.appdetail",
            "com.huawei.systemmanager",
            "com.android.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
        )

        fun isProtectedPackage(packageName: String, appInfo: ApplicationInfo? = null): Boolean {
            if (packageName in PROTECTED_SYSTEM_PACKAGES) return true
            if (packageName.startsWith("com.android.providers.")) return true
            if (packageName.startsWith("android.ext.")) return true
            if (appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_PERSISTENT) != 0) return true
            return false
        }
    }

    suspend fun scan(
        includeSystemApps: Boolean,
        protectSystemPackages: Boolean = true,
        exclusions: List<ExclusionEntity>,
        onProgress: (String) -> Unit = {},
    ): List<AppStorageInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val hasUsageStats = permissionHelper.hasUsageStatsAccess()
        val statsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasUsageStats) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else {
            null
        }

        val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(0)
        }

        val extRoot = Environment.getExternalStorageDirectory()
        val shizukuCaches = if (shizukuHelper.refreshStatus().isPrivilegedReady) {
            onProgress("Shizuku: Android/data/*/cache")
            shizukuHelper.getAllExternalCacheSizes()
        } else {
            emptyMap()
        }
        val preparedExclusions = StorageAccessHelper.prepareExclusions(exclusions)
        val cacheSubPaths = arrayOf(
            "cache",
            "code_cache",
            "files/cache",
            "app_webview/Default/Cache",
            "temp",
            "tmp",
            ".cache",
        )
        val results = mutableListOf<AppStorageInfo>()

        apps.forEachIndexed { appIdx, appInfo ->
            if (appIdx % 6 == 0) yield()
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            if (!includeSystemApps && isSystem) return@forEachIndexed
            if (storageHelper.isExcludedFast(appInfo.packageName, appInfo.packageName, appInfo.packageName, preparedExclusions)) {
                return@forEachIndexed
            }

            val isProtected = protectSystemPackages && isProtectedPackage(appInfo.packageName, appInfo)

            val rawLabel = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(appInfo.packageName).trim()
            val label = if (rawLabel.isBlank() || rawLabel == appInfo.packageName) {
                prettifyPackageName(appInfo.packageName)
            } else {
                rawLabel
            }
            onProgress(label)

            val pkgInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(appInfo.packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(appInfo.packageName, 0)
                }
            }.getOrNull()

            val splits = appInfo.splitSourceDirs?.toList().orEmpty()
            val apkSize = runCatching { File(appInfo.sourceDir).length() }.getOrDefault(0L) +
                splits.sumOf { runCatching { File(it).length() }.getOrDefault(0L) }

            var appBytes = 0L
            var dataBytes = 0L
            var cacheBytes = 0L

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && statsManager != null) {
                runCatching {
                    val uuid = appInfo.storageUuid
                    val stats = statsManager.queryStatsForPackage(
                        uuid,
                        appInfo.packageName,
                        Process.myUserHandle(),
                    )
                    appBytes = stats.appBytes
                    dataBytes = stats.dataBytes
                    cacheBytes = stats.cacheBytes
                }
            }

            var extCacheSize = shizukuCaches[appInfo.packageName] ?: 0L
            if (extCacheSize == 0L && extRoot != null && extRoot.canRead()) {
                val baseAppDir = File(extRoot, "Android/data/${appInfo.packageName}")
                if (baseAppDir.exists() && baseAppDir.canRead()) {
                    var sum = 0L
                    for (sub in cacheSubPaths) {
                        val subDir = File(baseAppDir, sub)
                        if (subDir.exists() && subDir.canRead()) {
                            sum += storageHelper.computeDirectoryStats(subDir, maxDepth = 6).first
                        }
                    }
                    extCacheSize = sum
                }
            }
            if (appInfo.packageName == context.packageName) {
                val ownInternal = storageHelper.computeDirectoryStats(context.cacheDir, maxDepth = 5).first
                val ownCodeCache = storageHelper.computeDirectoryStats(context.codeCacheDir, maxDepth = 5).first
                val ownExternal = context.externalCacheDir?.let {
                    storageHelper.computeDirectoryStats(it, maxDepth = 5).first
                } ?: 0L
                extCacheSize = maxOf(extCacheSize, ownInternal + ownCodeCache + ownExternal)
            }

            val totalCache = maxOf(cacheBytes, extCacheSize)
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo?.longVersionCode ?: 0L
            } else {
                @Suppress("DEPRECATION")
                pkgInfo?.versionCode?.toLong() ?: 0L
            }
            val versionName = pkgInfo?.versionName?.takeIf { it.isNotBlank() } ?: "build $versionCode"

            results.add(
                AppStorageInfo(
                    packageName = appInfo.packageName,
                    appName = label,
                    versionName = versionName,
                    versionCode = versionCode,
                    isSystemApp = isSystem,
                    isProtectedSystemApp = isProtected,
                    isEnabled = appInfo.enabled,
                    targetSdk = appInfo.targetSdkVersion,
                    minSdk = appInfo.minSdkVersion,
                    installTime = pkgInfo?.firstInstallTime ?: 0L,
                    updateTime = pkgInfo?.lastUpdateTime ?: 0L,
                    sourceDir = appInfo.sourceDir ?: "",
                    splitSourceDirs = splits,
                    apkSizeBytes = apkSize,
                    appBytes = appBytes,
                    dataBytes = dataBytes,
                    cacheBytes = cacheBytes,
                    accessibleExternalCacheBytes = extCacheSize,
                    // Never auto-select protected system apps; prefer apps with real detected cache
                    isSelectedForClean = !isProtected && (totalCache > 0L || (!hasUsageStats && !isSystem)),
                ),
            )
        }

        // Clearable apps with biggest cache first, then user apps, then system apps, protected last
        results.sortedWith(
            compareBy<AppStorageInfo> { it.isProtectedSystemApp }
                .thenByDescending { it.totalCacheBytes }
                .thenBy { it.isSystemApp }
                .thenByDescending { it.totalBytes },
        )
    }

    private fun prettifyPackageName(pkg: String): String {
        val parts = pkg.split('.').filter {
            it.isNotBlank() && it !in setOf("com", "org", "net", "io", "android", "app", "apps", "google")
        }
        if (parts.isEmpty()) return pkg
        return parts.takeLast(2).joinToString(" ") { segment ->
            segment.replace('_', ' ').replace('-', ' ')
                .replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
        }
    }

    suspend fun clearDirectlyAccessibleCaches(
        selectedApps: List<AppStorageInfo>,
        onProgress: (current: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
    ): CleanResult =
        withContext(Dispatchers.IO) {
            var count = 0
            var freed = 0L
            val extRoot = Environment.getExternalStorageDirectory()
            val total = selectedApps.size.coerceAtLeast(1)

            for ((index, app) in selectedApps.withIndex()) {
                currentCoroutineContext().ensureActive()
                onProgress(index + 1, total, app.appName.ifBlank { app.packageName })
                if (app.isProtectedSystemApp) continue
                if (app.packageName == context.packageName) {
                    val internalBytes = storageHelper.computeDirectoryStats(context.cacheDir).first
                    context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                    val externalBytes = context.externalCacheDir?.let { ext ->
                        val size = storageHelper.computeDirectoryStats(ext).first
                        ext.listFiles()?.forEach { it.deleteRecursively() }
                        size
                    } ?: 0L
                    if (internalBytes + externalBytes > 0L) {
                        count++
                        freed += internalBytes + externalBytes
                    }
                    continue
                }

                if (extRoot != null && extRoot.canWrite()) {
                    val subDirs = arrayOf("cache", "code_cache", "files/cache", "temp", "tmp", ".cache")
                    var appFreed = 0L
                    var deletedAny = false
                    for (sub in subDirs) {
                        currentCoroutineContext().ensureActive()
                        val cacheDir = File(extRoot, "Android/data/${app.packageName}/$sub")
                        if (cacheDir.exists() && cacheDir.canWrite()) {
                            val size = storageHelper.computeDirectoryStats(cacheDir).first
                            var deletedInSub = false
                            cacheDir.listFiles()?.forEach { child ->
                                if (child.deleteRecursively()) deletedInSub = true
                            }
                            if (deletedInSub) {
                                deletedAny = true
                                appFreed += size
                            }
                        }
                    }
                    if (deletedAny) {
                        count++
                        freed += appFreed
                    }
                }
            }
            CleanResult(itemsDeleted = count, bytesFreed = freed)
        }

    suspend fun clearCachesViaShizuku(
        selectedApps: List<AppStorageInfo>,
        onProgress: (current: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
    ): CleanResult =
        withContext(Dispatchers.IO) {
            val clearable = selectedApps.filterNot { it.isProtectedSystemApp }
            if (clearable.isEmpty()) return@withContext CleanResult(0, 0L)
            currentCoroutineContext().ensureActive()
            onProgress(0, clearable.size, "pm trim-caches")
            val trimRes = shizukuHelper.trimAllCaches()
            var cleanedCount = 0
            var freedBytes = 0L
            for ((index, app) in clearable.withIndex()) {
                currentCoroutineContext().ensureActive()
                onProgress(index + 1, clearable.size, app.appName.ifBlank { app.packageName })
                val res = shizukuHelper.clearAppCache(app.packageName)
                if (res.isSuccess) {
                    cleanedCount++
                    freedBytes += app.totalCacheBytes
                }
            }
            if (cleanedCount == 0 && trimRes.isSuccess) {
                return@withContext CleanResult(
                    itemsDeleted = clearable.count { it.totalCacheBytes > 0L },
                    bytesFreed = clearable.sumOf { it.totalCacheBytes },
                )
            }
            CleanResult(
                itemsDeleted = cleanedCount,
                bytesFreed = freedBytes,
            )
        }
}
