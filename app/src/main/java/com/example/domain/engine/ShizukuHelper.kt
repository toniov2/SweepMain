package com.example.domain.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.domain.model.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
) {
    val isSuccess: Boolean get() = exitCode == 0
    val summary: String
        get() = when {
            stdout.isNotBlank() -> stdout
            stderr.isNotBlank() -> stderr
            isSuccess -> "OK"
            else -> "Exit $exitCode"
        }
}

class ShizukuHelper(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private val ALT_SHIZUKU_PACKAGES = listOf(
            SHIZUKU_PACKAGE,
            "moe.shizuku.manager",
        )
        private val SU_PATHS = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/vendor/bin/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su",
            "/product/bin/su",
        )
        private const val REQUEST_CODE_SHIZUKU = 4201
        private const val DEFAULT_TIMEOUT_MS = 25_000L
    }

    private val _status = MutableStateFlow(ShizukuStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    var preferRootWhenAvailable: Boolean = true

    @Volatile
    var preferShizukuWhenAvailable: Boolean = true

    @Volatile
    private var cachedSuPath: String? = null

    @Volatile
    private var cachedRootGranted: Boolean = false

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        refreshStatus()
    }
    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                refreshStatus()
            }
        }

    private var listenersRegistered = false

    private val newProcessMethod: Method? by lazy {
        try {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            ).apply { isAccessible = true }
        } catch (_: Throwable) {
            null
        }
    }

    fun registerListeners() {
        if (listenersRegistered) return
        listenersRegistered = true
        runCatching { initSuiIfPresent() }
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        } catch (_: Throwable) {
            // Binder unavailable on devices without Shizuku
        }
        refreshStatus()
    }

    fun unregisterListeners() {
        if (!listenersRegistered) return
        listenersRegistered = false
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        } catch (_: Throwable) {
            // Ignore cleanup failure
        }
    }

    private fun initSuiIfPresent(): Boolean {
        return runCatching {
            val suiClass = Class.forName("rikka.sui.Sui")
            val initMethod = suiClass.getMethod("init", String::class.java)
            initMethod.invoke(null, context.packageName) as? Boolean ?: false
        }.getOrDefault(false)
    }

    private fun isSuiActive(): Boolean {
        return runCatching {
            val suiClass = Class.forName("rikka.sui.Sui")
            val isSuiMethod = suiClass.getMethod("isSui")
            isSuiMethod.invoke(null) as? Boolean ?: false
        }.getOrDefault(false)
    }

    private fun findSuBinary(): String? {
        cachedSuPath?.let { path ->
            if (File(path).exists()) return path
        }
        for (candidate in SU_PATHS) {
            val f = File(candidate)
            if (f.exists()) {
                cachedSuPath = candidate
                return candidate
            }
        }
        val pathEnv = System.getenv("PATH").orEmpty()
        for (dir in pathEnv.split(':')) {
            if (dir.isBlank()) continue
            val f = File(dir, "su")
            if (f.exists()) {
                cachedSuPath = f.absolutePath
                return f.absolutePath
            }
        }
        return null
    }

    fun refreshStatus(): ShizukuStatus {
        val pkgInstalled = isShizukuPackageInstalled()
        val running = try { Shizuku.pingBinder() } catch (_: Throwable) { false }
        val sui = running && (!pkgInstalled || isSuiActive())
        val preV11 = if (running) try { Shizuku.isPreV11() } catch (_: Throwable) { false } else false
        val granted = running && !preV11 && try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
        val uid = if (running) try { Shizuku.getUid() } catch (_: Throwable) { -1 } else -1
        val version = if (running) try { Shizuku.getVersion() } catch (_: Throwable) { -1 } else -1
        val suPath = findSuBinary()

        val current = ShizukuStatus(
            isInstalled = pkgInstalled || running,
            isRunning = running,
            isGranted = granted,
            uid = uid,
            version = version,
            isSui = sui,
            hasRootBinary = suPath != null,
            isRootGranted = cachedRootGranted && suPath != null,
            suPath = suPath,
        )
        _status.value = current
        return current
    }

    suspend fun probeRootAccess(): Boolean = withContext(Dispatchers.IO) {
        val suPath = findSuBinary()
        if (suPath == null) {
            cachedRootGranted = false
            refreshStatus()
            return@withContext false
        }
        val res = runProcessWithTimeout(arrayOf(suPath, "-c", "id"), timeoutMs = 5_000L)
        val ok = res.isSuccess && res.stdout.contains("uid=0")
        cachedRootGranted = ok
        refreshStatus()
        ok
    }

    fun isPrivilegedReady(): Boolean = refreshStatus().isPrivilegedReady

    private fun isShizukuPackageInstalled(): Boolean {
        for (pkg in ALT_SHIZUKU_PACKAGES) {
            val found = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        pkg,
                        PackageManager.PackageInfoFlags.of(0L),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(pkg, 0)
                }
                true
            } catch (_: Throwable) {
                false
            }
            if (found) return true
        }
        return false
    }

    fun isShizukuInstalled(): Boolean = isShizukuPackageInstalled() || try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    fun requestPermission(): Boolean {
        val s = refreshStatus()
        if (!s.isRunning) return false
        if (s.isGranted) return true
        return try {
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun createOpenShizukuOrStoreIntent(): Intent {
        for (pkg in ALT_SHIZUKU_PACKAGES) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return launch
            }
        }
        return Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://shizuku.rikka.app/"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun spawnShizukuProcess(cmd: Array<String>): Process? {
        newProcessMethod?.let { method ->
            val proc = runCatching { method.invoke(null, cmd, null, null) as? Process }.getOrNull()
            if (proc != null) return proc
        }
        // Fallback via raw IShizukuService binder + ShizukuRemoteProcess constructor if reflection on Shizuku.newProcess was stripped
        return runCatching {
            val binder = Shizuku.getBinder() ?: return@runCatching null
            val service = IShizukuService.Stub.asInterface(binder) ?: return@runCatching null
            val remote = service.newProcess(cmd, null, null) ?: return@runCatching null
            val procClass = Class.forName("rikka.shizuku.ShizukuRemoteProcess")
            val ctor = procClass.getDeclaredConstructor(Class.forName("moe.shizuku.server.IRemoteProcess"))
            ctor.isAccessible = true
            ctor.newInstance(remote) as? Process
        }.getOrNull()
    }

    private fun drainProcess(process: Process, timeoutMs: Long): ShellResult {
        // Close stdin immediately so non-interactive sh/su invocations never hang waiting on input.
        runCatching { process.outputStream.close() }

        val stderrBuilder = StringBuilder()
        val stderrThread = Thread {
            runCatching {
                BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        if (stderrBuilder.length < 16_384) {
                            if (stderrBuilder.isNotEmpty()) stderrBuilder.append('\n')
                            stderrBuilder.append(line)
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "priv-shell-stderr"
            start()
        }

        val stdout = try {
            BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
        } finally {
            runCatching { stderrThread.join(1_500L) }
        }

        val exited = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        } else {
            val deadline = System.currentTimeMillis() + timeoutMs
            var done = false
            while (System.currentTimeMillis() < deadline) {
                try {
                    process.exitValue()
                    done = true
                    break
                } catch (_: IllegalThreadStateException) {
                    Thread.sleep(25L)
                }
            }
            done
        }

        val exitCode = if (exited) {
            runCatching { process.exitValue() }.getOrElse {
                runCatching { process.waitFor() }.getOrDefault(-1)
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { process.destroyForcibly() }
            }
            runCatching { process.destroy() }
            return ShellResult(-1, stdout.trim(), "Command timed out after ${timeoutMs / 1000}s")
        }

        runCatching { process.destroy() }
        return ShellResult(exitCode, stdout.trim(), stderrBuilder.toString().trim())
    }

    private fun runProcessWithTimeout(cmd: Array<String>, timeoutMs: Long = DEFAULT_TIMEOUT_MS): ShellResult {
        return try {
            val process = ProcessBuilder(*cmd).start()
            drainProcess(process, timeoutMs)
        } catch (t: Throwable) {
            ShellResult(-1, "", t.message ?: "Process execution failed")
        }
    }

    suspend fun execRootShell(command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): ShellResult =
        withContext(Dispatchers.IO) {
            val suPath = findSuBinary() ?: return@withContext ShellResult(-1, "", "su binary not found")
            val res = runProcessWithTimeout(arrayOf(suPath, "-c", command), timeoutMs)
            if (res.exitCode == 0 && !cachedRootGranted) {
                cachedRootGranted = true
                refreshStatus()
            }
            res
        }

    suspend fun execShell(command: String): ShellResult = withContext(Dispatchers.IO) {
        val st = refreshStatus()
        val useRootFirst = st.isRootGranted && (preferRootWhenAvailable && (!st.isReady || !preferShizukuWhenAvailable))
        if (useRootFirst) {
            return@withContext execRootShell(command)
        }
        if (st.isReady && preferShizukuWhenAvailable) {
            val process = spawnShizukuProcess(arrayOf("sh", "-c", command))
            if (process != null) {
                return@withContext try {
                    drainProcess(process, DEFAULT_TIMEOUT_MS)
                } catch (t: Throwable) {
                    ShellResult(-1, "", t.cause?.message ?: t.message ?: "Shizuku shell error")
                }
            }
        }
        if (st.isRootGranted) {
            return@withContext execRootShell(command)
        }
        ShellResult(-1, "", "Neither Shizuku nor Root shell is ready")
    }

    suspend fun runDiagnostic(): ShellResult {
        val st = refreshStatus()
        if (!st.isReady && st.hasRootBinary && !st.isRootGranted) {
            probeRootAccess()
        }
        return execShell("id && echo \"pkgs: $(pm list packages 2>/dev/null | wc -l)\"")
    }

    private fun quote(arg: String): String = "'" + arg.replace("'", "'\\''") + "'"

    suspend fun trimAllCaches(): ShellResult = execShell("pm trim-caches 999999999999")

    suspend fun clearAppCache(packageName: String): ShellResult {
        val isRoot = refreshStatus().isRootMode
        val extClear = "rm -rf ${quote("/sdcard/Android/data/$packageName/cache")}/* " +
            "${quote("/sdcard/Android/data/$packageName/code_cache")}/*"
        val cmd = if (isRoot) {
            "$extClear " +
                "${quote("/data/user/0/$packageName/cache")}/* " +
                "${quote("/data/user/0/$packageName/code_cache")}/*"
        } else {
            extClear
        }
        return execShell(cmd)
    }

    suspend fun clearAppData(packageName: String): ShellResult =
        execShell("pm clear ${quote(packageName)}")

    suspend fun forceStopApp(packageName: String): ShellResult =
        execShell("am force-stop ${quote(packageName)}")

    suspend fun setAppEnabled(packageName: String, enabled: Boolean): ShellResult =
        if (enabled) execShell("pm enable ${quote(packageName)}")
        else execShell("pm disable-user --user 0 ${quote(packageName)}")

    suspend fun uninstallApp(packageName: String): ShellResult =
        execShell("pm uninstall --user 0 ${quote(packageName)}")

    suspend fun getAllExternalCacheSizes(): Map<String, Long> {
        val isRoot = refreshStatus().isRootMode
        val cmd = if (isRoot) {
            "du -sk /sdcard/Android/data/*/cache /sdcard/Android/data/*/code_cache /data/user/0/*/cache /data/user/0/*/code_cache 2>/dev/null"
        } else {
            "du -sk /sdcard/Android/data/*/cache /sdcard/Android/data/*/code_cache 2>/dev/null"
        }
        val result = execShell(cmd)
        if (result.stdout.isBlank()) return emptyMap()
        val map = mutableMapOf<String, Long>()
        val extRegex = Regex("/Android/data/([^/]+)/(?:code_)?cache")
        val intRegex = Regex("/data/user/0/([^/]+)/(?:code_)?cache")
        for (line in result.stdout.lines()) {
            val parts = line.trim().split(Regex("\\s+"), limit = 2)
            if (parts.size < 2) continue
            val kb = parts[0].toLongOrNull() ?: continue
            val path = parts[1]
            val pkg = extRegex.find(path)?.groupValues?.get(1)
                ?: intRegex.find(path)?.groupValues?.get(1)
                ?: continue
            map[pkg] = (map[pkg] ?: 0L) + (kb * 1024L)
        }
        return map
    }

    suspend fun listDirectoryNames(path: String): List<String> {
        val result = execShell("ls -1A ${quote(path)} 2>/dev/null")
        if (!result.isSuccess || result.stdout.isBlank()) return emptyList()
        return result.stdout.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
    }

    suspend fun listDirectoryDetailed(path: String): List<Triple<String, Boolean, Long>> {
        val safePath = path.trimEnd('/')
        val res = execShell(
            "for f in ${quote(safePath)}/*; do [ -e \"\$f\" ] || continue; " +
                "if [ -d \"\$f\" ]; then sz=\$(du -sk \"\$f\" 2>/dev/null | cut -f1); echo \"D|\${sz:-0}|\$f\"; " +
                "else sz=\$(stat -c %s \"\$f\" 2>/dev/null || wc -c < \"\$f\" 2>/dev/null || echo 0); echo \"F|\${sz:-0}|\$f\"; fi; done",
        )
        if (res.stdout.isBlank()) return emptyList()
        return res.stdout.lines().mapNotNull { line ->
            val parts = line.split('|', limit = 3)
            if (parts.size < 3) return@mapNotNull null
            val isDir = parts[0] == "D"
            val rawSize = parts[1].trim().toLongOrNull() ?: 0L
            val bytes = if (isDir) rawSize * 1024L else rawSize
            val fullPath = parts[2].trim()
            if (fullPath.isEmpty()) null else Triple(fullPath, isDir, bytes)
        }
    }

    suspend fun getDirectoryStats(path: String): Pair<Long, Int> {
        val sizeRes = execShell("du -sk ${quote(path)} 2>/dev/null | cut -f1")
        val kb = sizeRes.stdout.trim().toLongOrNull() ?: 0L
        val countRes = execShell("find ${quote(path)} -type f 2>/dev/null | wc -l")
        val count = countRes.stdout.trim().toIntOrNull() ?: 0
        return (kb * 1024L) to count
    }

    suspend fun removePath(path: String): Boolean {
        val normalized = path.trimEnd('/')
        if (normalized.length < 12 || !normalized.startsWith("/")) return false
        if (normalized in setOf("/sdcard", "/sdcard/Android", "/sdcard/Android/data", "/sdcard/Android/obb", "/storage/emulated/0", "/data/user/0")) {
            return false
        }
        return execShell("rm -rf ${quote(normalized)}").isSuccess
    }
}
