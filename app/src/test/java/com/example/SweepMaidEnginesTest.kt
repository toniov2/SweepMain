package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.ExclusionEntity
import com.example.data.db.SweepMaidDatabase
import com.example.data.db.SweepMaidRepository
import com.example.domain.engine.ImageHashHelper
import com.example.domain.engine.StorageAccessHelper
import com.example.domain.model.DuplicateCluster
import com.example.domain.model.DuplicateFile
import com.example.domain.model.ScannedTarget
import com.example.domain.model.ShizukuStatus
import com.example.util.Formatters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SweepMaidEnginesTest {

    @Test
    fun `formatBytes formats common sizes cleanly`() {
        assertEquals("0 B", Formatters.formatBytes(0L))
        assertEquals("512 B", Formatters.formatBytes(512L))
        assertEquals("1 KB", Formatters.formatBytes(1024L))
        assertEquals("2.5 MB", Formatters.formatBytes((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `storageAccessHelper hashes identical files identically and deletes target`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = StorageAccessHelper(context)
        val tempDir = createTempDirectory("sweepmaid_test").toFile()

        try {
            val fileA = File(tempDir, "copy_a.tmp").apply { writeText("hello sweepmaid duplicate content") }
            val fileB = File(tempDir, "copy_b.tmp").apply { writeText("hello sweepmaid duplicate content") }
            val fileC = File(tempDir, "unique.txt").apply { writeText("different content") }

            val targetA = ScannedTarget("a", fileA.absolutePath, fileA.absolutePath, isDirectory = false)
            val targetB = ScannedTarget("b", fileB.absolutePath, fileB.absolutePath, isDirectory = false)
            val targetC = ScannedTarget("c", fileC.absolutePath, fileC.absolutePath, isDirectory = false)

            val hashA = helper.computeFullSha256(targetA)
            val hashB = helper.computeFullSha256(targetB)
            val hashC = helper.computeFullSha256(targetC)

            assertNotNull(hashA)
            assertEquals(hashA, hashB)
            assertFalse(hashA == hashC)

            assertTrue(helper.deleteTarget(targetA))
            assertFalse(fileA.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `exclusion matching checks path package and extension`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = StorageAccessHelper(context)
        val exclusions = listOf(
            ExclusionEntity(pattern = "/KeepMe", type = "PATH"),
            ExclusionEntity(pattern = "com.important.app", type = "PACKAGE"),
            ExclusionEntity(pattern = ".db", type = "EXTENSION"),
        )
        val prepared = StorageAccessHelper.prepareExclusions(exclusions)

        assertTrue(helper.isExcluded("/sdcard/KeepMe/file.tmp", "file.tmp", null, exclusions))
        assertTrue(helper.isExcluded("/sdcard/Android/data/com.important.app", "com.important.app", "com.important.app", exclusions))
        assertTrue(helper.isExcluded("/sdcard/notes.db", "notes.db", null, exclusions))
        assertFalse(helper.isExcluded("/sdcard/Download/junk.tmp", "junk.tmp", null, exclusions))

        assertTrue(helper.isExcludedFast("/sdcard/KeepMe/file.tmp", "file.tmp", null, prepared))
        assertTrue(helper.isExcludedFast("/sdcard/Android/data/com.important.app", "com.important.app", "com.important.app", prepared))
        assertTrue(helper.isExcludedFast("/sdcard/notes.db", "notes.db", null, prepared))
        assertFalse(helper.isExcludedFast("/sdcard/Download/junk.tmp", "junk.tmp", null, prepared))
    }

    @Test
    fun `storageAccessHelper computes directory stats and lowercase hex accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = StorageAccessHelper(context)
        val tempDir = createTempDirectory("sweepmaid_stats").toFile()
        try {
            val binFile = File(tempDir, "one.bin")
            binFile.writeBytes(byteArrayOf(0x00, 0x0F, 0x7F, 0xFF.toByte()))
            val sub = File(tempDir, "nested").apply { mkdirs() }
            File(sub, "two.txt").writeText("123456")

            val (totalBytes, fileCount) = helper.computeDirectoryStats(tempDir)
            assertEquals(10L, totalBytes)
            assertEquals(2, fileCount)

            val sha = helper.computeFullSha256(ScannedTarget("hex", binFile.absolutePath, binFile.absolutePath, isDirectory = false))
            assertNotNull(sha)
            assertEquals(64, sha!!.length)
            assertTrue(sha.all { it in '0'..'9' || it in 'a'..'f' })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `repository persists exclusions clean history and custom filters`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = SweepMaidDatabase.getInstance(context)
        val repo = SweepMaidRepository(
            db.exclusionDao(),
            db.cleanHistoryDao(),
            db.customFilterDao(),
            db.photoSwipeDao(),
        )

        repo.addExclusion("/sdcard/Important", "PATH")
        repo.recordClean("SYSTEM_CLEANER", 4, 2048L)
        repo.addCustomFilter("Old Backups", "bak,old", "Download")

        val exclusions = repo.exclusions.first()
        val history = repo.recentHistory.first()
        val filters = repo.customFilters.first()

        assertTrue(exclusions.any { it.pattern == "/sdcard/Important" })
        assertTrue(history.any { it.toolId == "SYSTEM_CLEANER" && it.bytesFreed == 2048L })
        assertTrue(filters.any { it.name == "Old Backups" && it.extensionsCsv == "bak,old" })
    }

    @Test
    fun `repository persists photo swipe sessions decisions and undo`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = SweepMaidDatabase.getInstance(context)
        val repo = SweepMaidRepository(
            db.exclusionDao(),
            db.cleanHistoryDao(),
            db.customFilterDao(),
            db.photoSwipeDao(),
        )

        val sessionId = repo.createPhotoSession("Камера тест", "Camera", 2)
        repo.recordPhotoDecision(sessionId, "content://media/1", "img1.jpg", 1024L, 100L, "Camera", "DELETE")
        repo.recordPhotoDecision(sessionId, "content://media/2", "img2.jpg", 2048L, 200L, "Camera", "KEEP")
        assertEquals(2, repo.getPhotoDecisions(sessionId).size)

        repo.deletePhotoDecision(sessionId, "content://media/1")
        val remaining = repo.getPhotoDecisions(sessionId)
        assertEquals(1, remaining.size)
        assertEquals("KEEP", remaining.first().decision)

        repo.deletePhotoSession(sessionId)
        assertTrue(repo.getPhotoSession(sessionId) == null)
    }

    @Test
    fun `imageHashHelper computes hamming distance and bitmap dHash`() {
        assertEquals(0, ImageHashHelper.hammingDistance(0x0F0FL, 0x0F0FL))
        assertEquals(4, ImageHashHelper.hammingDistance(0b0000L, 0b1111L))
        assertEquals(64, ImageHashHelper.hammingDistance(0L, -1L))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = createTempDirectory("sweepmaid_dhash").toFile()
        try {
            val bmpA = android.graphics.Bitmap.createBitmap(18, 16, android.graphics.Bitmap.Config.ARGB_8888)
            val bmpB = android.graphics.Bitmap.createBitmap(18, 16, android.graphics.Bitmap.Config.ARGB_8888)
            for (y in 0 until 16) {
                for (x in 0 until 18) {
                    val v = (x * 14).coerceIn(0, 255)
                    val color = android.graphics.Color.rgb(v, v, v)
                    bmpA.setPixel(x, y, color)
                    bmpB.setPixel(x, y, color)
                }
            }
            val fileA = File(tempDir, "grad_a.png")
            val fileB = File(tempDir, "grad_b.png")
            fileA.outputStream().use { bmpA.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            fileB.outputStream().use { bmpB.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

            val hashA = ImageHashHelper.computeDHash(context, null, fileA.absolutePath)
            val hashB = ImageHashHelper.computeDHash(context, null, fileB.absolutePath)
            assertNotNull(hashA)
            assertNotNull(hashB)
            assertEquals(0, ImageHashHelper.hammingDistance(hashA!!, hashB!!))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `shizukuStatus derives isPrivilegedReady and isRootMode correctly`() {
        val adbShizuku = ShizukuStatus(isInstalled = true, isRunning = true, isGranted = true, uid = 2000)
        assertTrue(adbShizuku.isReady)
        assertTrue(adbShizuku.isPrivilegedReady)
        assertFalse(adbShizuku.isRootMode)

        val rootShizuku = ShizukuStatus(isInstalled = true, isRunning = true, isGranted = true, uid = 0, isSui = true)
        assertTrue(rootShizuku.isPrivilegedReady)
        assertTrue(rootShizuku.isRootMode)

        val directSu = ShizukuStatus(isInstalled = false, isRunning = false, isGranted = false, hasRootBinary = true, isRootGranted = true, suPath = "/system/bin/su")
        assertFalse(directSu.isReady)
        assertTrue(directSu.isPrivilegedReady)
        assertTrue(directSu.isRootMode)
    }

    @Test
    fun `duplicateCluster calculates reclaimableBytes for exact and similar clusters`() {
        val f1 = DuplicateFile("1", "a.jpg", ScannedTarget("1", "/a.jpg"), 1000L, 1L, "image/jpeg", isSelected = false)
        val f2 = DuplicateFile("2", "b.jpg", ScannedTarget("2", "/b.jpg"), 850L, 2L, "image/jpeg", isSelected = true)
        val f3 = DuplicateFile("3", "c.jpg", ScannedTarget("3", "/c.jpg"), 900L, 3L, "image/jpeg", isSelected = true)

        val exact = DuplicateCluster(hash = "sha", fileSize = 1000L, files = listOf(f1, f2, f3), isSimilarCluster = false)
        assertEquals(2000L, exact.reclaimableBytes)

        val similar = DuplicateCluster(hash = "dhash:1", fileSize = 1000L, files = listOf(f1, f2, f3), isSimilarCluster = true)
        assertEquals(1750L, similar.reclaimableBytes)
    }
}
