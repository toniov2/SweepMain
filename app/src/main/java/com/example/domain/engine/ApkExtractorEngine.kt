package com.example.domain.engine

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.domain.model.AppStorageInfo
import com.example.domain.model.ExtractedApkInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkExtractorEngine(private val context: Context) {

    companion object {
        const val EXPORT_SUBFOLDER = "SweepMaid_APKs"
    }

    suspend fun extractApp(app: AppStorageInfo): ExtractedApkInfo? = withContext(Dispatchers.IO) {
        val baseFile = File(app.sourceDir)
        if (!baseFile.exists() || !baseFile.canRead()) return@withContext null

        val safeName = app.appName
            .replace(Regex("[^a-zA-Z0-9а-яА-Я._ -]"), "_")
            .trim()
            .ifEmpty { app.packageName }
        val safeVersion = app.versionName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifEmpty { "build_${app.versionCode}" }

        val validSplits = app.splitSourceDirs
            .map { File(it) }
            .filter { it.exists() && it.canRead() }
        val isBundle = validSplits.isNotEmpty()
        val ext = if (isBundle) "apks" else "apk"
        val mime = if (isBundle) "application/zip" else "application/vnd.android.package-archive"
        val fileName = "${safeName}_v${safeVersion}.$ext"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return@withContext extractViaMediaStore(app, baseFile, validSplits, fileName, mime, isBundle)
        }
        return@withContext extractViaLegacyFile(app, baseFile, validSplits, fileName, isBundle)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun extractViaMediaStore(
        app: AppStorageInfo,
        baseFile: File,
        splits: List<File>,
        fileName: String,
        mime: String,
        isBundle: Boolean,
    ): ExtractedApkInfo? {
        val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$EXPORT_SUBFOLDER/"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, relPath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                if (isBundle) {
                    ZipOutputStream(BufferedOutputStream(out, 64 * 1024)).use { zip ->
                        zip.setLevel(Deflater.NO_COMPRESSION)
                        writeBundleManifest(zip, app, splits.size)
                        writeFileToZip(zip, baseFile, "base.apk")
                        splits.forEach { split ->
                            writeFileToZip(zip, split, split.name)
                        }
                    }
                } else {
                    FileInputStream(baseFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                }
            }
            val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, doneValues, null, null)

            var actualName = fileName
            var writtenSize = baseFile.length() + splits.sumOf { it.length() }
            resolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    if (!c.isNull(0)) writtenSize = c.getLong(0)
                    c.getString(1)?.takeIf { it.isNotBlank() }?.let { actualName = it }
                }
            }
            ExtractedApkInfo(
                id = "ms:$uri",
                fileName = actualName,
                displayPath = "Downloads/$EXPORT_SUBFOLDER/$actualName",
                sizeBytes = writtenSize,
                lastModified = System.currentTimeMillis(),
                isBundle = isBundle,
                contentUri = uri,
            )
        }.onFailure {
            runCatching { resolver.delete(uri, null, null) }
        }.getOrNull()
    }

    private fun extractViaLegacyFile(
        app: AppStorageInfo,
        baseFile: File,
        splits: List<File>,
        fileName: String,
        isBundle: Boolean,
    ): ExtractedApkInfo? {
        @Suppress("DEPRECATION")
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val outDir = File(downloadsDir, EXPORT_SUBFOLDER).apply { mkdirs() }
        var destFile = File(outDir, fileName)
        var counter = 1
        val basePart = fileName.substringBeforeLast('.')
        val extPart = fileName.substringAfterLast('.', "apk")
        while (destFile.exists() && counter < 100) {
            destFile = File(outDir, "${basePart}_$counter.$extPart")
            counter++
        }
        return runCatching {
            destFile.outputStream().use { out ->
                if (isBundle) {
                    ZipOutputStream(BufferedOutputStream(out, 64 * 1024)).use { zip ->
                        zip.setLevel(Deflater.NO_COMPRESSION)
                        writeBundleManifest(zip, app, splits.size)
                        writeFileToZip(zip, baseFile, "base.apk")
                        splits.forEach { split ->
                            writeFileToZip(zip, split, split.name)
                        }
                    }
                } else {
                    FileInputStream(baseFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                }
            }
            ExtractedApkInfo(
                id = "file:${destFile.absolutePath}",
                fileName = destFile.name,
                displayPath = destFile.absolutePath,
                sizeBytes = destFile.length(),
                lastModified = destFile.lastModified(),
                isBundle = isBundle,
                filePath = destFile.absolutePath,
            )
        }.getOrNull()
    }

    private fun writeBundleManifest(zip: ZipOutputStream, app: AppStorageInfo, splitCount: Int) {
        val json = """
            {
              "packageName": "${app.packageName.replace("\"", "")}",
              "appName": "${app.appName.replace("\"", "")}",
              "versionName": "${app.versionName.replace("\"", "")}",
              "versionCode": ${app.versionCode},
              "splitCount": $splitCount,
              "exportedBy": "SweepMaid"
            }
        """.trimIndent()
        zip.putNextEntry(ZipEntry("manifest.json"))
        zip.write(json.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun writeFileToZip(zip: ZipOutputStream, file: File, entryName: String) {
        zip.putNextEntry(ZipEntry(entryName))
        FileInputStream(file).use { input ->
            input.copyTo(zip, bufferSize = 64 * 1024)
        }
        zip.closeEntry()
    }

    suspend fun listExtractedApks(): List<ExtractedApkInfo> = withContext(Dispatchers.IO) {
        val results = mutableListOf<ExtractedApkInfo>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.SIZE,
                MediaStore.Downloads.DATE_MODIFIED,
                MediaStore.Downloads.RELATIVE_PATH,
            )
            val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
            val args = arrayOf("%$EXPORT_SUBFOLDER%")
            runCatching {
                resolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    "${MediaStore.Downloads.DATE_MODIFIED} DESC",
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                    val modIdx = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        val name = cursor.getString(nameIdx) ?: continue
                        val size = cursor.getLong(sizeIdx)
                        val mod = cursor.getLong(modIdx) * 1000L
                        val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                        results.add(
                            ExtractedApkInfo(
                                id = "ms:$uri",
                                fileName = name,
                                displayPath = "Downloads/$EXPORT_SUBFOLDER/$name",
                                sizeBytes = size,
                                lastModified = mod,
                                isBundle = name.endsWith(".apks", ignoreCase = true),
                                contentUri = uri,
                            ),
                        )
                    }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                EXPORT_SUBFOLDER,
            )
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.forEach { file ->
                if (file.isFile && (file.extension.equals("apk", true) || file.extension.equals("apks", true))) {
                    results.add(
                        ExtractedApkInfo(
                            id = "file:${file.absolutePath}",
                            fileName = file.name,
                            displayPath = file.absolutePath,
                            sizeBytes = file.length(),
                            lastModified = file.lastModified(),
                            isBundle = file.extension.equals("apks", true),
                            filePath = file.absolutePath,
                        ),
                    )
                }
            }
        }
        results
    }

    fun deleteExtractedApk(info: ExtractedApkInfo): Boolean {
        info.contentUri?.let { uri ->
            return runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
        }
        info.filePath?.let { path ->
            return runCatching { File(path).delete() }.getOrDefault(false)
        }
        return false
    }

    fun createShareIntent(info: ExtractedApkInfo): Intent? {
        val uri = resolveUri(info) ?: return null
        return Intent(Intent.ACTION_SEND).apply {
            type = if (info.isBundle) "application/zip" else "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createInstallIntent(info: ExtractedApkInfo): Intent? {
        val uri = resolveUri(info) ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(
                uri,
                if (info.isBundle) "application/zip" else "application/vnd.android.package-archive",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createOpenDownloadsIntent(): Intent {
        return Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun resolveUri(info: ExtractedApkInfo): Uri? {
        return info.contentUri ?: info.filePath?.let { path ->
            runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
            }.getOrNull()
        }
    }
}
