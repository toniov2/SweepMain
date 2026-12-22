package com.example.domain.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.domain.model.AppStorageInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AppControlEngine(
    private val context: Context,
    private val appCleanerEngine: AppCleanerEngine,
    private val shizukuHelper: ShizukuHelper,
) {
    suspend fun loadInstalledApps(includeSystem: Boolean): List<AppStorageInfo> {
        return appCleanerEngine.scan(
            includeSystemApps = includeSystem,
            exclusions = emptyList(),
        ).sortedByDescending { it.totalBytes }
    }

    fun launchApp(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun createUninstallIntent(packageName: String): Intent {
        return Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
        }
    }

    suspend fun forceStopViaShizuku(packageName: String): Boolean =
        shizukuHelper.forceStopApp(packageName).isSuccess

    suspend fun clearCacheViaShizuku(packageName: String): Boolean =
        shizukuHelper.clearAppCache(packageName).isSuccess

    suspend fun clearDataViaShizuku(packageName: String): Boolean =
        shizukuHelper.clearAppData(packageName).isSuccess

    suspend fun setAppEnabledViaShizuku(packageName: String, enabled: Boolean): Boolean =
        shizukuHelper.setAppEnabled(packageName, enabled).isSuccess

    suspend fun uninstallViaShizuku(packageName: String): Boolean =
        shizukuHelper.uninstallApp(packageName).isSuccess

    suspend fun createShareApkIntent(app: AppStorageInfo): Intent? = withContext(Dispatchers.IO) {
        val source = File(app.sourceDir)
        if (!source.exists() || !source.canRead()) return@withContext null

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        exportDir.listFiles()?.forEach { it.delete() }

        val safeName = app.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destFile = File(exportDir, "${safeName}_${app.versionName}.apk")
        runCatching {
            source.inputStream().use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile,
            )
            Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }
}
