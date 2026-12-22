package com.example.domain.engine

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.data.db.ExclusionEntity
import com.example.domain.model.ScannedTarget
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

data class VirtualNode(
    val name: String,
    val displayPath: String,
    val target: ScannedTarget,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String,
)

data class PreparedExclusion(
    val patternLower: String,
    val extensionLower: String,
    val type: String,
)

class StorageAccessHelper(private val context: Context) {

    companion object {
        private val HEX_CHARS = "0123456789abcdef".toCharArray()

        fun bytesToHex(bytes: ByteArray): String {
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = HEX_CHARS[v ushr 4]
                out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            return String(out)
        }

        fun prepareExclusions(exclusions: List<ExclusionEntity>): List<PreparedExclusion> {
            if (exclusions.isEmpty()) return emptyList()
            return exclusions.map { ex ->
                val lower = ex.pattern.lowercase()
                PreparedExclusion(
                    patternLower = lower,
                    extensionLower = lower.removePrefix("."),
                    type = ex.type,
                )
            }
        }
    }

    fun queryMediaStoreFiles(uri: Uri, limit: Int = 500): List<VirtualNode> {
        val results = mutableListOf<VirtualNode>()
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.MediaColumns.DATA)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                }

                while (cursor.moveToNext() && results.size < limit) {
                    if (idIdx < 0) continue
                    val id = cursor.getLong(idIdx)
                    val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else continue
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) * 1000L else 0L
                    val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) cursor.getString(mimeIdx) else guessMimeType(name)
                    val relPath = if (relIdx >= 0 && !cursor.isNull(relIdx)) cursor.getString(relIdx) else ""
                    val contentUri = ContentUris.withAppendedId(uri, id)
                    val displayPath = if (relPath.isNotBlank()) {
                        if (relPath.endsWith("/")) "$relPath$name" else "$relPath/$name"
                    } else {
                        name
                    }
                    results.add(
                        VirtualNode(
                            name = name,
                            displayPath = displayPath,
                            target = ScannedTarget(
                                id = "ms:$contentUri",
                                displayPath = displayPath,
                                contentUri = contentUri,
                                isDirectory = false,
                            ),
                            isDirectory = false,
                            sizeBytes = size,
                            lastModified = modified,
                            mimeType = mime,
                        ),
                    )
                }
            }
        }
        return results
    }

    fun getPrimaryStorageRoot(): File = Environment.getExternalStorageDirectory()

    fun getAccessibleRoots(): List<File> {
        val roots = linkedSetOf<File>()
        val primary = Environment.getExternalStorageDirectory()
        if (primary != null && primary.exists() && primary.canRead()) {
            roots.add(primary)
        }
        context.getExternalFilesDir(null)?.let {
            if (it.exists() && it.canRead()) roots.add(it)
        }
        return roots.toList()
    }

    fun getSafTreeRoots(): List<Uri> {
        return context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri }
    }

    fun listFileChildren(dir: File): List<VirtualNode> {
        val children = dir.listFiles() ?: return emptyList()
        return children.map { file ->
            VirtualNode(
                name = file.name,
                displayPath = file.absolutePath,
                target = ScannedTarget(
                    id = "file:${file.absolutePath}",
                    displayPath = file.absolutePath,
                    filePath = file.absolutePath,
                    isDirectory = file.isDirectory,
                ),
                isDirectory = file.isDirectory,
                sizeBytes = if (file.isFile) file.length() else 0L,
                lastModified = file.lastModified(),
                mimeType = guessMimeType(file.name),
            )
        }
    }

    fun listSafChildren(treeUri: Uri, parentDocumentId: String? = null): List<VirtualNode> {
        val docId = parentDocumentId ?: DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val results = mutableListOf<VirtualNode>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val childId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: childId
                    val mime = cursor.getString(mimeIdx) ?: "application/octet-stream"
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                    val modified = if (cursor.isNull(modIdx)) 0L else cursor.getLong(modIdx)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    val displayPath = "SAF://$childId"
                    results.add(
                        VirtualNode(
                            name = name,
                            displayPath = displayPath,
                            target = ScannedTarget(
                                id = "saf:$docUri",
                                displayPath = displayPath,
                                contentUri = docUri,
                                isDirectory = isDir,
                            ),
                            isDirectory = isDir,
                            sizeBytes = size,
                            lastModified = modified,
                            mimeType = mime,
                        ),
                    )
                }
            }
        }
        return results
    }

    fun computeDirectoryStats(file: File, maxDepth: Int = 10): Pair<Long, Int> {
        if (!file.exists()) return 0L to 0
        if (file.isFile) return file.length() to 1
        var bytes = 0L
        var count = 0
        val visited = HashSet<String>()
        runCatching { file.canonicalPath }.getOrNull()?.let { visited.add(it) }
        val stack = ArrayDeque<Pair<File, Int>>()
        stack.add(file to 0)
        while (stack.isNotEmpty()) {
            val (current, depth) = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    if (depth < maxDepth) {
                        val canonical = runCatching { child.canonicalPath }.getOrNull() ?: child.absolutePath
                        if (visited.add(canonical)) {
                            stack.add(child to depth + 1)
                        }
                    }
                } else {
                    bytes += child.length()
                    count++
                }
            }
        }
        return bytes to count
    }

    fun computeSafDirectoryStats(treeUri: Uri, docUri: Uri, maxDepth: Int = 6): Pair<Long, Int> {
        val docId = runCatching { DocumentsContract.getDocumentId(docUri) }.getOrNull() ?: return 0L to 0
        var bytes = 0L
        var count = 0
        val stack = ArrayDeque<Pair<String, Int>>()
        stack.add(docId to 0)
        while (stack.isNotEmpty()) {
            val (currentId, depth) = stack.removeLast()
            val children = listSafChildren(treeUri, currentId)
            for (child in children) {
                if (child.isDirectory) {
                    if (depth < maxDepth) {
                        val childDocId = child.target.contentUri?.let {
                            runCatching { DocumentsContract.getDocumentId(it) }.getOrNull()
                        }
                        if (childDocId != null) stack.add(childDocId to depth + 1)
                    }
                } else {
                    bytes += child.sizeBytes
                    count++
                }
            }
        }
        return bytes to count
    }

    fun deleteTarget(target: ScannedTarget): Boolean {
        target.filePath?.let { path ->
            val file = File(path)
            if (!file.exists()) return true
            return if (file.isDirectory) file.deleteRecursively() else file.delete()
        }
        target.contentUri?.let { uri ->
            return runCatching {
                if (DocumentsContract.isDocumentUri(context, uri)) {
                    DocumentsContract.deleteDocument(context.contentResolver, uri)
                } else {
                    context.contentResolver.delete(uri, null, null) > 0
                }
            }.getOrDefault(false)
        }
        return false
    }

    fun openInputStream(target: ScannedTarget): InputStream? {
        target.filePath?.let { path ->
            val file = File(path)
            if (file.exists() && file.canRead() && file.isFile) {
                return runCatching { file.inputStream() }.getOrNull()
            }
        }
        target.contentUri?.let { uri ->
            return runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
        }
        return null
    }

    fun computePartialHash(target: ScannedTarget, sampleChunkBytes: Int = 8192): String? {
        target.filePath?.let { path ->
            val file = File(path)
            if (file.exists() && file.canRead() && file.isFile) {
                val len = file.length()
                val res = runCatching {
                    java.io.RandomAccessFile(file, "r").use { raf ->
                        val digest = MessageDigest.getInstance("SHA-256")
                        val buffer = ByteArray(sampleChunkBytes)
                        // Head
                        val headRead = raf.read(buffer)
                        if (headRead > 0) digest.update(buffer, 0, headRead)
                        // Middle
                        if (len > sampleChunkBytes * 3L) {
                            raf.seek(len / 2L)
                            val midRead = raf.read(buffer)
                            if (midRead > 0) digest.update(buffer, 0, midRead)
                        }
                        // Tail
                        if (len > sampleChunkBytes * 2L) {
                            raf.seek((len - sampleChunkBytes).coerceAtLeast(0L))
                            val tailRead = raf.read(buffer)
                            if (tailRead > 0) digest.update(buffer, 0, tailRead)
                        }
                        bytesToHex(digest.digest())
                    }
                }.getOrNull()
                if (res != null) return res
            }
        }
        return openInputStream(target)?.use { stream ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(sampleChunkBytes * 2)
            val read = stream.read(buffer)
            if (read > 0) {
                digest.update(buffer, 0, read)
            }
            bytesToHex(digest.digest())
        }
    }

    fun computeFullSha256(target: ScannedTarget): String? {
        return openInputStream(target)?.use { stream ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var bytesRead: Int
            while (stream.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
            bytesToHex(digest.digest())
        }
    }

    fun isExcludedFast(
        path: String,
        name: String,
        packageName: String?,
        exclusions: List<PreparedExclusion>,
    ): Boolean {
        if (exclusions.isEmpty()) return false
        val lowerPath = path.lowercase()
        val ext = name.substringAfterLast('.', "").lowercase()
        val pkgLower = packageName?.lowercase()
        for (i in exclusions.indices) {
            val ex = exclusions[i]
            val matched = when (ex.type) {
                "PATH" -> lowerPath.contains(ex.patternLower)
                "PACKAGE" -> pkgLower == ex.patternLower || lowerPath.contains(ex.patternLower)
                "EXTENSION" -> ext.isNotEmpty() && ext == ex.extensionLower
                else -> lowerPath.contains(ex.patternLower)
            }
            if (matched) return true
        }
        return false
    }

    fun isExcluded(
        path: String,
        name: String,
        packageName: String?,
        exclusions: List<ExclusionEntity>,
    ): Boolean {
        if (exclusions.isEmpty()) return false
        return isExcludedFast(path, name, packageName, prepareExclusions(exclusions))
    }

    fun guessMimeType(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg", "png", "webp", "gif", "heic" -> "image/*"
            "mp4", "mkv", "mov", "webm", "avi" -> "video/*"
            "mp3", "wav", "ogg", "flac", "m4a", "aac" -> "audio/*"
            "pdf", "doc", "docx", "txt", "md", "csv" -> "application/document"
            "apk", "apks", "xapk" -> "application/vnd.android.package-archive"
            "zip", "rar", "7z", "tar", "gz" -> "application/zip"
            else -> "application/octet-stream"
        }
    }
}
