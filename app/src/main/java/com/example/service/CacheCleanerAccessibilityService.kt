package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.net.toUri
import com.example.data.prefs.AcsSpeedProfile
import com.example.data.prefs.OsAutomationProfile
import com.example.domain.engine.AppCleanerEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class CacheAutomationState(
    val isActive: Boolean = false,
    val isServiceConnected: Boolean = false,
    val queue: List<String> = emptyList(),
    val currentIndex: Int = 0,
    val currentPackage: String? = null,
    val completedCount: Int = 0,
    val clearedClicks: Int = 0,
    val skippedCount: Int = 0,
    val stepStage: Stage = Stage.IDLE,
    val activeOsProfile: OsAutomationProfile = OsAutomationProfile.AOSP,
    val activeSpeedProfile: AcsSpeedProfile = AcsSpeedProfile.BALANCED,
    val forceStopFirst: Boolean = false,
    val lastLog: String = "",
    val logHistory: List<String> = emptyList(),
    val stageEnteredAtMs: Long = 0L,
) {
    enum class Stage {
        IDLE,
        WAITING_FOR_APP_INFO,
        WAITING_FOR_STORAGE,
        WAITING_FOR_CLEAR_MENU,
        WAITING_FOR_CONFIRM,
        ADVANCING,
        DONE,
    }
}

object OsProfileResolver {
    fun resolve(selected: OsAutomationProfile): OsAutomationProfile {
        if (selected != OsAutomationProfile.AUTO) return selected
        val brand = "${Build.BRAND} ${Build.MANUFACTURER} ${Build.DISPLAY}".lowercase()
        return when {
            brand.contains("samsung") -> OsAutomationProfile.ONE_UI
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") || brand.contains("miui") || brand.contains("hyperos") ->
                OsAutomationProfile.MIUI
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") || brand.contains("coloros") ->
                OsAutomationProfile.COLOR_OS
            brand.contains("huawei") || brand.contains("honor") || brand.contains("emui") || brand.contains("magic") ->
                OsAutomationProfile.EMUI
            else -> OsAutomationProfile.AOSP
        }
    }
}

@SuppressLint("StaticFieldLeak")
object CacheAutomationController {
    private val _state = MutableStateFlow(CacheAutomationState())
    val state: StateFlow<CacheAutomationState> = _state.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayManager: AutomationOverlayManager? = null
    private var showOverlay = true
    private var overlayRussian = Locale.getDefault().language.equals("ru", ignoreCase = true)
    private var appContextRef: Context? = null

    private fun watchdogTimeoutMs(): Long = when (_state.value.activeSpeedProfile) {
        AcsSpeedProfile.FAST -> 5500L
        AcsSpeedProfile.BALANCED -> 7500L
        AcsSpeedProfile.RELIABLE -> 10500L
    }

    private val watchdogRunnable = Runnable {
        val current = _state.value
        val ctx = appContextRef ?: return@Runnable
        if (!current.isActive || current.stepStage == CacheAutomationState.Stage.ADVANCING) return@Runnable
        val timeoutMsg = if (overlayRussian) {
            "Таймаут для ${current.currentPackage ?: "app"}, пропуск"
        } else {
            "Timeout for ${current.currentPackage ?: "app"}, skipping"
        }
        updateLog(timeoutMsg)
        advanceToNext(ctx, clicked = false)
    }

    fun setServiceConnected(connected: Boolean) {
        _state.value = _state.value.copy(isServiceConnected = connected)
    }

    fun setGesturePassThrough(passThrough: Boolean) {
        overlayManager?.setPassThroughForGesture(passThrough)
    }

    fun startQueue(
        context: Context,
        packages: List<String>,
        useOverlay: Boolean = true,
        osProfile: OsAutomationProfile = OsAutomationProfile.AUTO,
        speedProfile: AcsSpeedProfile = AcsSpeedProfile.BALANCED,
        forceStopFirst: Boolean = false,
        protectSystemPackages: Boolean = true,
        isRussian: Boolean = Locale.getDefault().language.equals("ru", ignoreCase = true),
    ) {
        val distinct = packages.distinct().filter { pkg ->
            pkg.isNotBlank() &&
                pkg != context.packageName &&
                (!protectSystemPackages || !AppCleanerEngine.isProtectedPackage(pkg))
        }
        if (distinct.isEmpty()) return
        showOverlay = useOverlay
        overlayRussian = isRussian
        val resolvedOs = OsProfileResolver.resolve(osProfile)
        val appContext = context.applicationContext
        appContextRef = appContext
        if (overlayManager == null) {
            overlayManager = AutomationOverlayManager(appContext)
        }
        val first = distinct.first()
        val now = System.currentTimeMillis()
        val initLog = "[${resolvedOs.name}] $first"
        _state.value = _state.value.copy(
            isActive = true,
            queue = distinct,
            currentIndex = 0,
            currentPackage = first,
            completedCount = 0,
            clearedClicks = 0,
            skippedCount = 0,
            stepStage = CacheAutomationState.Stage.WAITING_FOR_APP_INFO,
            activeOsProfile = resolvedOs,
            activeSpeedProfile = speedProfile,
            forceStopFirst = forceStopFirst,
            lastLog = initLog,
            logHistory = listOf(initLog),
            stageEnteredAtMs = now,
        )
        refreshOverlay()
        scheduleWatchdog()
        openAppDetails(appContext, first)
    }

    private fun appendLog(current: List<String>, line: String): List<String> {
        if (line.isBlank()) return current
        if (current.lastOrNull() == line) return current
        return (current + line).takeLast(30)
    }

    fun updateStage(stage: CacheAutomationState.Stage, log: String) {
        _state.value = _state.value.copy(
            stepStage = stage,
            lastLog = log,
            logHistory = appendLog(_state.value.logHistory, log),
            stageEnteredAtMs = System.currentTimeMillis(),
        )
        refreshOverlay()
        if (stage != CacheAutomationState.Stage.ADVANCING && stage != CacheAutomationState.Stage.DONE) {
            scheduleWatchdog()
        }
    }

    fun updateLog(log: String) {
        _state.value = _state.value.copy(
            lastLog = log,
            logHistory = appendLog(_state.value.logHistory, log),
        )
        refreshOverlay()
    }

    fun advanceToNext(context: Context, clicked: Boolean) {
        mainHandler.removeCallbacks(watchdogRunnable)
        val current = _state.value
        if (!current.isActive) return
        val newCleared = if (clicked) current.clearedClicks + 1 else current.clearedClicks
        val newSkipped = if (!clicked) current.skippedCount + 1 else current.skippedCount
        val nextIndex = current.currentIndex + 1

        if (nextIndex >= current.queue.size) {
            val doneCount = current.completedCount + 1
            val doneMsg = "Готово: очищено $newCleared, пропущено $newSkipped"
            _state.value = _state.value.copy(
                isActive = false,
                completedCount = doneCount,
                clearedClicks = newCleared,
                skippedCount = newSkipped,
                currentPackage = null,
                stepStage = CacheAutomationState.Stage.DONE,
                lastLog = doneMsg,
                logHistory = appendLog(_state.value.logHistory, doneMsg),
                stageEnteredAtMs = System.currentTimeMillis(),
            )
            overlayManager?.hide()
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                runCatching { context.startActivity(intent) }
            }
            return
        }

        val nextPkg = current.queue[nextIndex]
        val nextMsg = "[${current.activeOsProfile.name}] $nextPkg"
        _state.value = _state.value.copy(
            currentIndex = nextIndex,
            currentPackage = nextPkg,
            completedCount = current.completedCount + 1,
            clearedClicks = newCleared,
            skippedCount = newSkipped,
            stepStage = CacheAutomationState.Stage.WAITING_FOR_APP_INFO,
            lastLog = nextMsg,
            logHistory = appendLog(_state.value.logHistory, nextMsg),
            stageEnteredAtMs = System.currentTimeMillis(),
        )
        refreshOverlay()
        scheduleWatchdog()
        openAppDetails(context, nextPkg)
    }

    fun stop() {
        mainHandler.removeCallbacks(watchdogRunnable)
        val stoppedMsg = if (overlayRussian) "Остановлено" else "Cancelled"
        _state.value = _state.value.copy(
            isActive = false,
            currentPackage = null,
            stepStage = CacheAutomationState.Stage.IDLE,
            lastLog = stoppedMsg,
            logHistory = appendLog(_state.value.logHistory, stoppedMsg),
        )
        overlayManager?.hide()
        appContextRef?.let { ctx ->
            ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.let { intent ->
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                runCatching { ctx.startActivity(intent) }
            }
        }
    }

    private fun refreshOverlay() {
        if (!showOverlay) return
        val s = _state.value
        if (!s.isActive) return
        val ctx = appContextRef
        overlayManager?.showOrUpdate(
            title = "SweepMaid • ${s.currentIndex + 1}/${s.queue.size} (✓${s.clearedClicks}) [${s.activeOsProfile.name}]",
            subtitle = s.lastLog.ifBlank { s.currentPackage ?: "" },
            currentStep = s.currentIndex + 1,
            totalSteps = s.queue.size.coerceAtLeast(1),
            isRussian = overlayRussian,
            onSkipClick = {
                if (ctx != null) advanceToNext(ctx, clicked = false)
            },
            onStopClick = { stop() },
        )
    }

    private fun scheduleWatchdog() {
        mainHandler.removeCallbacks(watchdogRunnable)
        mainHandler.postDelayed(watchdogRunnable, watchdogTimeoutMs())
    }

    private fun openAppDetails(context: Context, packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:$packageName".toUri()
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
        }
        runCatching { context.startActivity(intent) }
    }
}

class CacheCleanerAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastActionTimeMs = 0L
    private var scrollAttempts = 0
    private var trackedPackage: String? = null
    private var computingWaitStartedMs = 0L
    private var forceStopAttempted = false
    private var advanceScheduled = false

    // Strict label lists tailored for AOSP, Samsung One UI, Xiaomi MIUI/HyperOS, ColorOS/Realme/OnePlus, EMUI/MagicOS
    private val storageExactLabels = listOf(
        "storage & cache",
        "storage and cache",
        "storage usage",
        "app storage",
        "storage",
        "хранилище и кэш",
        "память и кэш",
        "использование памяти",
        "хранилище и кеш",
        "хранилище",
        "память",
    )

    private val storageForbiddenSubstrings = listOf(
        "ram",
        "оперативн",
        "memory usage",
        "battery",
        "батаре",
        "permissions",
        "разрешени",
        "notifications",
        "уведомлени",
        "mobile data",
        "мобильн",
        "clear storage",
        "clear data",
        "очистить данные",
        "удалить данные",
        "стереть данные",
        "очистить хранилище",
    )

    private val clearCacheLabels = listOf(
        "clear cache",
        "clear temporary",
        "delete cache",
        "clean cache",
        "очистить кэш",
        "очистить кеш",
        "очистка кэша",
        "удалить кэш",
        "удалить кеш",
        "стереть кэш",
    )

    // MIUI / HyperOS App Info bottom bar trigger that opens a menu containing "Clear cache"
    private val miuiClearMenuTriggers = listOf(
        "clear data",
        "clean",
        "очистить",
        "очистить данные",
        "очистка",
    )

    private val forceStopLabels = listOf(
        "force stop",
        "остановить",
        "принудительно остановить",
        "завершить",
    )

    private val clearDataForbiddenLabels = listOf(
        "clear storage",
        "clear all data",
        "wipe data",
        "manage space",
        "manage storage",
        "очистить хранилище",
        "удалить все данные",
        "стереть все данные",
        "очистить всё",
        "очистить все",
        "удалить данные",
        "стереть данные",
        "управление местом",
        "управление памятью",
    )

    private val confirmDialogButtons = listOf(
        "ok",
        "ок",
        "yes",
        "да",
        "delete",
        "удалить",
        "clear",
        "очистить",
        "confirm",
        "подтвердить",
    )

    private val confirmDialogIndicators = listOf(
        "clear cache",
        "cache?",
        "очистить кэш",
        "очистить кеш",
        "удалить кэш",
        "кэш?",
        "кеш?",
    )

    private val computingLabels = listOf(
        "computing",
        "calculating",
        "вычисление",
        "подсчёт",
        "подсчет",
        "расчёт",
        "расчет",
    )

    private fun pollDelayMs(): Long = when (CacheAutomationController.state.value.activeSpeedProfile) {
        AcsSpeedProfile.FAST -> 300L
        AcsSpeedProfile.BALANCED -> 450L
        AcsSpeedProfile.RELIABLE -> 680L
    }

    private fun actionDebounceMs(): Long = when (CacheAutomationController.state.value.activeSpeedProfile) {
        AcsSpeedProfile.FAST -> 240L
        AcsSpeedProfile.BALANCED -> 360L
        AcsSpeedProfile.RELIABLE -> 560L
    }

    private fun advanceDelayMs(): Long = when (CacheAutomationController.state.value.activeSpeedProfile) {
        AcsSpeedProfile.FAST -> 420L
        AcsSpeedProfile.BALANCED -> 620L
        AcsSpeedProfile.RELIABLE -> 920L
    }

    private fun softAdvanceDelayMs(): Long = when (CacheAutomationController.state.value.activeSpeedProfile) {
        AcsSpeedProfile.FAST -> 700L
        AcsSpeedProfile.BALANCED -> 950L
        AcsSpeedProfile.RELIABLE -> 1450L
    }

    private fun computingWaitMs(): Long = when (CacheAutomationController.state.value.activeSpeedProfile) {
        AcsSpeedProfile.FAST -> 2400L
        AcsSpeedProfile.BALANCED -> 3500L
        AcsSpeedProfile.RELIABLE -> 5000L
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            val automation = CacheAutomationController.state.value
            if (!automation.isActive) return
            processCurrentWindow(automation)
            if (CacheAutomationController.state.value.isActive) {
                handler.postDelayed(this, pollDelayMs())
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        CacheAutomationController.setServiceConnected(true)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacksAndMessages(null)
        CacheAutomationController.setServiceConnected(false)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val automation = CacheAutomationController.state.value
        if (!automation.isActive) return
        val pkg = event?.packageName?.toString()?.lowercase() ?: return
        if (!isSettingsPackage(pkg)) return

        handler.removeCallbacks(pollRunnable)
        handler.postDelayed(pollRunnable, pollDelayMs())
        processCurrentWindow(automation)
    }

    override fun onInterrupt() {
        handler.removeCallbacksAndMessages(null)
        CacheAutomationController.stop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        CacheAutomationController.setServiceConnected(false)
        super.onDestroy()
    }

    private fun isSettingsPackage(pkg: String): Boolean {
        return pkg == "com.android.settings" ||
            pkg == "com.google.android.settings" ||
            pkg == "com.samsung.android.settings" ||
            pkg == "com.samsung.android.lool" ||
            pkg == "com.miui.securitycenter" ||
            pkg == "com.miui.cleanmaster" ||
            pkg == "com.oplus.safecenter" ||
            pkg == "com.coloros.safecenter" ||
            pkg == "com.oplus.appdetail" ||
            pkg == "com.huawei.systemmanager" ||
            pkg == "com.hihonor.systemmanager" ||
            pkg == "com.vivo.permissionmanager" ||
            pkg == "com.iqoo.secure" ||
            pkg.contains("settings")
    }

    private fun resetPerAppStateIfChanged(currentPkg: String?) {
        if (currentPkg != trackedPackage) {
            trackedPackage = currentPkg
            scrollAttempts = 0
            computingWaitStartedMs = 0L
            forceStopAttempted = false
            advanceScheduled = false
        }
    }

    private fun processCurrentWindow(automation: CacheAutomationState) {
        if (!automation.isActive || automation.stepStage == CacheAutomationState.Stage.ADVANCING) return
        resetPerAppStateIfChanged(automation.currentPackage)

        val now = System.currentTimeMillis()
        if (now - lastActionTimeMs < actionDebounceMs()) return

        val root = rootInActiveWindow ?: return
        val activePkg = root.packageName?.toString()?.lowercase() ?: return
        if (!isSettingsPackage(activePkg)) return

        // Safety check: if a "Clear cache?" confirmation dialog is visible on ANY stage, handle it cleanly!
        if (isClearCacheConfirmDialog(root)) {
            handleConfirmDialog(root, automation, now)
            return
        }

        val os = automation.activeOsProfile
        when (automation.stepStage) {
            CacheAutomationState.Stage.WAITING_FOR_APP_INFO -> {
                // Optional Force Stop on App Info before clearing cache
                if (automation.forceStopFirst && !forceStopAttempted) {
                    val stopNode = findNodeByLabels(
                        root,
                        forceStopLabels,
                        forbidden = clearDataForbiddenLabels,
                        preferExact = true,
                    )
                    if (stopNode != null && isNodeActionableEnabled(stopNode)) {
                        forceStopAttempted = true
                        lastActionTimeMs = now
                        CacheAutomationController.updateLog("Остановка ${automation.currentPackage}…")
                        performClickRobust(stopNode)
                        return
                    }
                }

                // Guard: if Settings landed directly on Storage or a screen with Clear cache button
                val directClear = findClearCacheNode(root, os)
                if (directClear != null) {
                    lastActionTimeMs = now
                    CacheAutomationController.updateStage(
                        CacheAutomationState.Stage.WAITING_FOR_STORAGE,
                        "Кнопка кэша найдена: ${automation.currentPackage}",
                    )
                    handleStoragePage(root, automation, now)
                    return
                }

                // Special path: MIUI / HyperOS App Info bottom bar ("Очистить" / "Clear data" opens a safe menu with "Clear cache")
                if (os == OsAutomationProfile.MIUI || activePkg == "com.miui.securitycenter") {
                    val storageRowMiui = findStorageRowNode(root, os)
                    if (storageRowMiui != null && !activePkg.contains("securitycenter")) {
                        lastActionTimeMs = now
                        CacheAutomationController.updateStage(
                            CacheAutomationState.Stage.WAITING_FOR_STORAGE,
                            "MIUI: открываю Память…",
                        )
                        performClickRobust(storageRowMiui)
                        return
                    }
                    // Look for the MIUI bottom action bar trigger ONLY if it's NOT inside a confirmation dialog
                    val clearTrigger = findMiuiBottomClearTrigger(root)
                    if (clearTrigger != null) {
                        lastActionTimeMs = now
                        CacheAutomationController.updateStage(
                            CacheAutomationState.Stage.WAITING_FOR_CLEAR_MENU,
                            "MIUI: открываю меню очистки…",
                        )
                        performClickRobust(clearTrigger)
                        return
                    }
                    if (storageRowMiui != null) {
                        lastActionTimeMs = now
                        CacheAutomationController.updateStage(
                            CacheAutomationState.Stage.WAITING_FOR_STORAGE,
                            "MIUI: открываю Память…",
                        )
                        performClickRobust(storageRowMiui)
                        return
                    }
                }

                // Standard path (AOSP / Pixel / One UI / ColorOS / EMUI): find Storage row
                val storageNode = findStorageRowNode(root, os)
                if (storageNode != null) {
                    lastActionTimeMs = now
                    CacheAutomationController.updateStage(
                        CacheAutomationState.Stage.WAITING_FOR_STORAGE,
                        "Открываю «Память / Хранилище»…",
                    )
                    performClickRobust(storageNode)
                } else if (scrollAttempts < 5) {
                    val scrollable = findFirstScrollable(root)
                    if (scrollable != null) {
                        scrollAttempts++
                        lastActionTimeMs = now
                        CacheAutomationController.updateLog("Прокрутка ($scrollAttempts/5)…")
                        scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    }
                }
            }

            CacheAutomationState.Stage.WAITING_FOR_CLEAR_MENU -> {
                // Inside MIUI/HyperOS bottom sheet or popup: click ONLY "Очистить кэш" / "Clear cache"!
                val clearCacheOption = findClearCacheNode(root, os)
                if (clearCacheOption != null) {
                    lastActionTimeMs = now
                    if (isNodeActionableEnabled(clearCacheOption)) {
                        CacheAutomationController.updateStage(
                            CacheAutomationState.Stage.WAITING_FOR_CONFIRM,
                            "MIUI: выбираю «Очистить кэш»…",
                        )
                        performClickRobust(clearCacheOption)
                        // In case this MIUI version clears instantly without a confirm dialog, schedule soft advance
                        scheduleSoftAdvanceAfterClick(automation.currentPackage, delayMs = softAdvanceDelayMs())
                    } else {
                        scheduleAdvance(clicked = false, log = "Кэш уже пуст: ${automation.currentPackage}")
                    }
                } else {
                    // Fallback: maybe it opened the Storage subpage instead of a menu
                    handleStoragePage(root, automation, now)
                }
            }

            CacheAutomationState.Stage.WAITING_FOR_STORAGE -> {
                handleStoragePage(root, automation, now)
            }

            CacheAutomationState.Stage.WAITING_FOR_CONFIRM -> {
                // Check if confirm dialog appeared; otherwise wait for soft advance
                if (isClearCacheConfirmDialog(root)) {
                    handleConfirmDialog(root, automation, now)
                }
            }

            else -> Unit
        }
    }

    private fun handleConfirmDialog(
        root: AccessibilityNodeInfo,
        automation: CacheAutomationState,
        now: Long,
    ) {
        if (advanceScheduled) return
        val okIds = listOf("android:id/button1", "miui:id/button1", "com.miui.securitycenter:id/button1")
        for (id in okIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id).orEmpty()
            val candidate = nodes.firstOrNull { node ->
                val txt = "${node.text?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()}".trim().lowercase()
                node.isEnabled && confirmDialogButtons.any { txt == it || txt.contains(it) }
            }
            if (candidate != null) {
                lastActionTimeMs = now
                performClickRobust(candidate)
                scheduleAdvance(clicked = true, log = "Подтверждено: ${automation.currentPackage}")
                return
            }
        }
        val byLabel = findNodeByLabels(
            root,
            confirmDialogButtons,
            forbidden = clearDataForbiddenLabels + listOf("cancel", "отмена"),
            preferExact = true,
        )
        if (byLabel != null && isNodeActionableEnabled(byLabel)) {
            lastActionTimeMs = now
            performClickRobust(byLabel)
            scheduleAdvance(clicked = true, log = "Подтверждено: ${automation.currentPackage}")
        }
    }

    private fun handleStoragePage(
        root: AccessibilityNodeInfo,
        automation: CacheAutomationState,
        now: Long,
    ) {
        if (advanceScheduled) return
        val clearNode = findClearCacheNode(root, automation.activeOsProfile)
        if (clearNode == null) {
            // One UI & some ColorOS pages place buttons at the bottom requiring a slight scroll
            if (scrollAttempts < 4) {
                val scrollable = findFirstScrollable(root)
                if (scrollable != null) {
                    scrollAttempts++
                    lastActionTimeMs = now
                    scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                }
            }
            return
        }

        // Wait while Settings computes app cache size based on selected speed profile
        if (containsAnyLabel(root, computingLabels)) {
            if (computingWaitStartedMs == 0L) computingWaitStartedMs = now
            if (now - computingWaitStartedMs < computingWaitMs()) {
                lastActionTimeMs = now
                CacheAutomationController.updateLog("Подсчёт кэша…")
                return
            }
        }

        lastActionTimeMs = now
        val enabled = isNodeActionableEnabled(clearNode)
        val clicked = if (enabled) {
            CacheAutomationController.updateLog("Нажимаю «Очистить кэш»…")
            performClickRobust(clearNode)
        } else {
            CacheAutomationController.updateLog("Кнопка недоступна (0 B)")
            false
        }

        if (clicked && (automation.activeOsProfile == OsAutomationProfile.MIUI || automation.activeOsProfile == OsAutomationProfile.EMUI)) {
            CacheAutomationController.updateStage(
                CacheAutomationState.Stage.WAITING_FOR_CONFIRM,
                "Ожидание подтверждения…",
            )
            scheduleSoftAdvanceAfterClick(automation.currentPackage, delayMs = softAdvanceDelayMs())
        } else {
            scheduleAdvance(
                clicked = clicked,
                log = if (clicked) "Очищено: ${automation.currentPackage}" else "Пропущено (0 B): ${automation.currentPackage}",
            )
        }
    }

    private fun scheduleSoftAdvanceAfterClick(pkg: String?, delayMs: Long) {
        handler.postDelayed({
            val s = CacheAutomationController.state.value
            if (s.isActive && s.currentPackage == pkg && s.stepStage == CacheAutomationState.Stage.WAITING_FOR_CONFIRM && !advanceScheduled) {
                scheduleAdvance(clicked = true, log = "Очищено: $pkg")
            }
        }, delayMs)
    }

    private fun scheduleAdvance(clicked: Boolean, log: String) {
        if (advanceScheduled) return
        advanceScheduled = true
        CacheAutomationController.updateStage(CacheAutomationState.Stage.ADVANCING, log)
        handler.postDelayed({
            advanceScheduled = false
            CacheAutomationController.advanceToNext(this, clicked = clicked)
        }, advanceDelayMs())
    }

    private fun isClearCacheConfirmDialog(root: AccessibilityNodeInfo): Boolean {
        val textBlob = collectVisibleTexts(root, maxNodes = 40).joinToString(" ").lowercase()
        val hasConfirmCue = confirmDialogIndicators.any { textBlob.contains(it) }
        val hasDangerCue = textBlob.contains("all data") || textBlob.contains("все данные") || textBlob.contains("учетн") || textBlob.contains("аккаунт")
        return hasConfirmCue && !hasDangerCue && (textBlob.contains("cancel") || textBlob.contains("отмена") || textBlob.contains("ok") || textBlob.contains("ок"))
    }

    private fun collectVisibleTexts(root: AccessibilityNodeInfo, maxNodes: Int): List<String> {
        val out = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && out.size < maxNodes) {
            val n = queue.removeFirst()
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { queue.add(it) }
            }
        }
        return out
    }

    private fun findMiuiBottomClearTrigger(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val candidateIds = listOf(
            "com.miui.securitycenter:id/bottom_bar",
            "com.miui.securitycenter:id/btn_clear_data",
            "miui:id/action_menu_presenter",
            "android:id/button2",
        )
        for (id in candidateIds) {
            for (node in root.findAccessibilityNodeInfosByViewId(id).orEmpty()) {
                val txt = "${node.text?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()}".trim().lowercase()
                if (miuiClearMenuTriggers.any { txt == it || txt.contains(it) }) {
                    return node
                }
            }
        }
        // Fallback: find a clickable node near bottom of screen with "Очистить" / "Clear data"
        val bounds = Rect()
        root.getBoundsInScreen(bounds)
        val minY = (bounds.height() * 0.72f).toInt()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = "${node.text?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()}".trim().lowercase()
            if (text.isNotEmpty() && miuiClearMenuTriggers.any { text == it || (it.length >= 6 && text.contains(it)) }) {
                val nb = Rect()
                node.getBoundsInScreen(nb)
                if (nb.centerY() >= minY && isNodeActionableEnabled(node)) {
                    return node
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findStorageRowNode(root: AccessibilityNodeInfo, os: OsAutomationProfile): AccessibilityNodeInfo? {
        // 1. OEM-specific view IDs first (most reliable, avoids false positives)
        val titleIds = when (os) {
            OsAutomationProfile.ONE_UI -> listOf(
                "android:id/title",
                "com.android.settings:id/title",
                "com.samsung.android.settings:id/title",
            )
            OsAutomationProfile.MIUI -> listOf(
                "android:id/title",
                "com.miui.securitycenter:id/title",
                "com.android.settings:id/title",
            )
            else -> listOf(
                "android:id/title",
                "com.android.settings:id/title",
                "com.google.android.settings:id/title",
            )
        }
        // Pass 1: exact matches inside title views
        for (id in titleIds) {
            for (node in root.findAccessibilityNodeInfosByViewId(id).orEmpty()) {
                val label = node.text?.toString()?.trim()?.lowercase().orEmpty()
                if (label.isNotEmpty() && storageForbiddenSubstrings.none { label.contains(it) }) {
                    if (storageExactLabels.any { label == it }) return node
                }
            }
        }
        // Pass 2: contains match inside title views (still strictly filtered)
        for (id in titleIds) {
            for (node in root.findAccessibilityNodeInfosByViewId(id).orEmpty()) {
                val label = node.text?.toString()?.trim()?.lowercase().orEmpty()
                if (label.isNotEmpty() && label.length <= 28 && storageForbiddenSubstrings.none { label.contains(it) }) {
                    if (storageExactLabels.any { label.contains(it) }) return node
                }
            }
        }
        // Pass 3: full tree exact match first, then tight contains
        return findNodeByLabels(
            root,
            storageExactLabels,
            forbidden = storageForbiddenSubstrings,
            preferExact = true,
        )
    }

    private fun findClearCacheNode(root: AccessibilityNodeInfo, os: OsAutomationProfile): AccessibilityNodeInfo? {
        // 1. Direct text/contentDescription match (strictly excluding Clear Data / Clear Storage!)
        val byLabel = findNodeByLabels(
            root,
            clearCacheLabels,
            forbidden = clearDataForbiddenLabels,
            preferExact = true,
        )
        if (byLabel != null) return byLabel

        // 2. OEM view IDs for Clear Cache button (One UI / AOSP / MIUI / ColorOS)
        val viewIds = buildList {
            add("com.android.settings:id/button2")
            add("com.android.settings:id/button_right")
            add("com.android.settings:id/button2_negative")
            add("com.android.settings:id/clear_cache_button")
            add("com.google.android.settings:id/button2")
            if (os == OsAutomationProfile.ONE_UI) {
                add("com.samsung.android.settings:id/button2")
                add("com.samsung.android.settings:id/right_button")
                add("android:id/button2")
            }
            if (os == OsAutomationProfile.MIUI) {
                add("com.miui.securitycenter:id/action_menu_item_child_text")
                add("android:id/text1")
            }
            if (os == OsAutomationProfile.COLOR_OS) {
                add("com.oplus.appdetail:id/btn_clear_cache")
                add("com.coloros.safecenter:id/btn_clear_cache")
            }
        }
        for (id in viewIds) {
            for (node in root.findAccessibilityNodeInfosByViewId(id).orEmpty()) {
                val combined = "${node.text?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()}".trim().lowercase()
                if (combined.isBlank()) continue
                if (clearDataForbiddenLabels.any { combined.contains(it) }) continue
                if (clearCacheLabels.any { combined.contains(it) } ||
                    combined.contains("cache") ||
                    combined.contains("кэш") ||
                    combined.contains("кеш")
                ) {
                    return node
                }
            }
        }
        return null
    }

    private fun findNodeByLabels(
        root: AccessibilityNodeInfo,
        labels: List<String>,
        forbidden: List<String> = emptyList(),
        preferExact: Boolean = false,
    ): AccessibilityNodeInfo? {
        val exactHits = mutableListOf<AccessibilityNodeInfo>()
        val partialHits = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            val isForbidden = forbidden.any { text.contains(it) || desc.contains(it) }
            if (!isForbidden) {
                val exactMatch = (text.isNotEmpty() && labels.any { text == it }) ||
                    (desc.isNotEmpty() && labels.any { desc == it })
                val partialMatch = (text.isNotEmpty() && text.length <= 42 && labels.any { text.contains(it) }) ||
                    (desc.isNotEmpty() && desc.length <= 42 && labels.any { desc.contains(it) })
                if (exactMatch) {
                    exactHits.add(node)
                } else if (partialMatch) {
                    partialHits.add(node)
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        if (preferExact && exactHits.isNotEmpty()) {
            return exactHits.firstOrNull { isNodeActionableEnabled(it) } ?: exactHits.first()
        }
        return exactHits.firstOrNull { isNodeActionableEnabled(it) }
            ?: partialHits.firstOrNull { isNodeActionableEnabled(it) }
            ?: exactHits.firstOrNull()
            ?: partialHits.firstOrNull()
    }

    private fun containsAnyLabel(root: AccessibilityNodeInfo, labels: List<String>): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
            if (text.isNotEmpty() && labels.any { text.contains(it) }) return true
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    private fun findFirstScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isScrollable) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun isNodeActionableEnabled(node: AccessibilityNodeInfo): Boolean {
        // Walk up to the actual clickable control (crucial for One UI / MIUI where child TextView reports enabled even if parent button is disabled!)
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable) {
                return current.isEnabled
            }
            if (!current.isEnabled) return false
            current = current.parent
            depth++
        }
        return node.isEnabled
    }

    private fun performClickRobust(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            current = current.parent
            depth++
        }
        return dispatchTapGesture(node)
    }

    private fun dispatchTapGesture(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.isEmpty || bounds.centerX() <= 0 || bounds.centerY() <= 0) return false
        val path = Path().apply {
            moveTo(bounds.exactCenterX(), bounds.exactCenterY())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        CacheAutomationController.setGesturePassThrough(true)
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    CacheAutomationController.setGesturePassThrough(false)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    CacheAutomationController.setGesturePassThrough(false)
                }
            },
            handler,
        )
        if (!dispatched) {
            CacheAutomationController.setGesturePassThrough(false)
        } else {
            handler.postDelayed({ CacheAutomationController.setGesturePassThrough(false) }, 220L)
        }
        return dispatched
    }
}
