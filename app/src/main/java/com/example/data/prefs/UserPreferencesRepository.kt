package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sweepmaid_prefs")

enum class ThemeMode { SYSTEM, DARK, LIGHT }
enum class AppLanguage { AUTO, RU, EN }
enum class OsAutomationProfile { AUTO, AOSP, ONE_UI, MIUI, COLOR_OS, EMUI }
enum class DuplicateKeepStrategy { OLDEST, NEWEST, SHORTEST_PATH }
enum class ScanDepth { FAST, STANDARD, DEEP }
enum class AcsSpeedProfile { FAST, BALANCED, RELIABLE }

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val language: AppLanguage = AppLanguage.AUTO,
    val osProfile: OsAutomationProfile = OsAutomationProfile.AUTO,
    val scanDepth: ScanDepth = ScanDepth.DEEP,
    val acsSpeedProfile: AcsSpeedProfile = AcsSpeedProfile.BALANCED,
    val showFilePreviews: Boolean = true,
    val oneTapCleanMode: Boolean = false,
    val autoShowSummary: Boolean = true,
    val debugMode: Boolean = false,
    // Corpse Finder
    val corpseIncludeKeepWorthy: Boolean = false,
    val corpseIncludeCommonNames: Boolean = false,
    // App Cleaner
    val includeSystemAppsInCleaner: Boolean = false,
    val protectSystemPackages: Boolean = true,
    val forceStopBeforeClean: Boolean = false,
    val minAppCacheKb: Int = 49,
    // Deduplicator
    val skipHiddenInDeduplicator: Boolean = true,
    val minDuplicateSizeKb: Int = 10,
    val deepHashVerification: Boolean = true,
    val allowDeleteAllDuplicates: Boolean = false,
    val duplicateKeepStrategy: DuplicateKeepStrategy = DuplicateKeepStrategy.OLDEST,
    // General
    val includeSystemApps: Boolean = false,
    val confirmBeforeDelete: Boolean = true,
    val showOverlayDuringAutomation: Boolean = true,
    val preferShizukuWhenAvailable: Boolean = true,
    val preferRootWhenAvailable: Boolean = true,
    val duplicateSimilarityMode: Boolean = false,
    val similarityThreshold: Int = 8,
    val preserveExifOnCompress: Boolean = true,
    val schedulerEnabled: Boolean = false,
    val schedulerIntervalHours: Int = 24,
    val schedulerRequiresCharging: Boolean = true,
    val schedulerNotify: Boolean = true,
    val lastScheduledCleanAt: Long = 0L,
    val lastScheduledBytesFreed: Long = 0L,
    val enabledBuiltInFilterIds: Set<String> = setOf(
        "empty_dirs",
        "temp_files",
        "log_files",
        "thumbnails",
        "installer_apks",
        "cache_dirs",
        "ad_files",
        "lost_dir",
        "os_junk",
        "analytics_files",
    ),
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val LANGUAGE = stringPreferencesKey("language")
        val OS_PROFILE = stringPreferencesKey("os_profile")
        val SCAN_DEPTH = stringPreferencesKey("scan_depth")
        val ACS_SPEED_PROFILE = stringPreferencesKey("acs_speed_profile")
        val SHOW_FILE_PREVIEWS = booleanPreferencesKey("show_file_previews")
        val ONE_TAP_CLEAN = booleanPreferencesKey("one_tap_clean")
        val AUTO_SHOW_SUMMARY = booleanPreferencesKey("auto_show_summary")
        val DEBUG_MODE = booleanPreferencesKey("debug_mode")
        val CORPSE_KEEP_WORTHY = booleanPreferencesKey("corpse_keep_worthy")
        val CORPSE_COMMON_NAMES = booleanPreferencesKey("corpse_common_names")
        val INCLUDE_SYS_IN_CLEANER = booleanPreferencesKey("include_sys_in_cleaner")
        val PROTECT_SYS_PACKAGES = booleanPreferencesKey("protect_sys_packages")
        val FORCE_STOP_BEFORE_CLEAN = booleanPreferencesKey("force_stop_before_clean")
        val MIN_APP_CACHE_KB = intPreferencesKey("min_app_cache_kb")
        val SKIP_HIDDEN_DEDUP = booleanPreferencesKey("skip_hidden_dedup")
        val MIN_DUP_SIZE_KB = intPreferencesKey("min_dup_size_kb")
        val DEEP_HASH_VERIFICATION = booleanPreferencesKey("deep_hash_verification")
        val ALLOW_DELETE_ALL_DUP = booleanPreferencesKey("allow_delete_all_dup")
        val DUP_KEEP_STRATEGY = stringPreferencesKey("dup_keep_strategy")
        val INCLUDE_SYSTEM_APPS = booleanPreferencesKey("include_system_apps")
        val CONFIRM_BEFORE_DELETE = booleanPreferencesKey("confirm_before_delete")
        val SHOW_OVERLAY_AUTOMATION = booleanPreferencesKey("show_overlay_automation")
        val PREFER_SHIZUKU = booleanPreferencesKey("prefer_shizuku")
        val PREFER_ROOT = booleanPreferencesKey("prefer_root")
        val DUP_SIMILARITY_MODE = booleanPreferencesKey("dup_similarity_mode")
        val SIMILARITY_THRESHOLD = intPreferencesKey("similarity_threshold")
        val PRESERVE_EXIF_COMPRESS = booleanPreferencesKey("preserve_exif_compress")
        val SCHEDULER_ENABLED = booleanPreferencesKey("scheduler_enabled")
        val SCHEDULER_INTERVAL_HOURS = intPreferencesKey("scheduler_interval_hours")
        val SCHEDULER_REQUIRES_CHARGING = booleanPreferencesKey("scheduler_requires_charging")
        val SCHEDULER_NOTIFY = booleanPreferencesKey("scheduler_notify")
        val LAST_SCHEDULED_CLEAN_AT = longPreferencesKey("last_scheduled_clean_at")
        val LAST_SCHEDULED_BYTES_FREED = longPreferencesKey("last_scheduled_bytes_freed")
        val ENABLED_BUILTIN_FILTERS = stringSetPreferencesKey("enabled_builtin_filters")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val defaults = UserPreferences()
        UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            language = prefs[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.AUTO,
            osProfile = prefs[Keys.OS_PROFILE]?.let { runCatching { OsAutomationProfile.valueOf(it) }.getOrNull() }
                ?: OsAutomationProfile.AUTO,
            scanDepth = prefs[Keys.SCAN_DEPTH]?.let { runCatching { ScanDepth.valueOf(it) }.getOrNull() }
                ?: ScanDepth.DEEP,
            acsSpeedProfile = prefs[Keys.ACS_SPEED_PROFILE]?.let { runCatching { AcsSpeedProfile.valueOf(it) }.getOrNull() }
                ?: AcsSpeedProfile.BALANCED,
            showFilePreviews = prefs[Keys.SHOW_FILE_PREVIEWS] ?: true,
            oneTapCleanMode = prefs[Keys.ONE_TAP_CLEAN] ?: false,
            autoShowSummary = prefs[Keys.AUTO_SHOW_SUMMARY] ?: true,
            debugMode = prefs[Keys.DEBUG_MODE] ?: false,
            corpseIncludeKeepWorthy = prefs[Keys.CORPSE_KEEP_WORTHY] ?: false,
            corpseIncludeCommonNames = prefs[Keys.CORPSE_COMMON_NAMES] ?: false,
            includeSystemAppsInCleaner = prefs[Keys.INCLUDE_SYS_IN_CLEANER] ?: false,
            protectSystemPackages = prefs[Keys.PROTECT_SYS_PACKAGES] ?: true,
            forceStopBeforeClean = prefs[Keys.FORCE_STOP_BEFORE_CLEAN] ?: false,
            minAppCacheKb = prefs[Keys.MIN_APP_CACHE_KB] ?: 49,
            skipHiddenInDeduplicator = prefs[Keys.SKIP_HIDDEN_DEDUP] ?: true,
            minDuplicateSizeKb = prefs[Keys.MIN_DUP_SIZE_KB] ?: 10,
            deepHashVerification = prefs[Keys.DEEP_HASH_VERIFICATION] ?: true,
            allowDeleteAllDuplicates = prefs[Keys.ALLOW_DELETE_ALL_DUP] ?: false,
            duplicateKeepStrategy = prefs[Keys.DUP_KEEP_STRATEGY]?.let {
                runCatching { DuplicateKeepStrategy.valueOf(it) }.getOrNull()
            } ?: DuplicateKeepStrategy.OLDEST,
            includeSystemApps = prefs[Keys.INCLUDE_SYSTEM_APPS] ?: false,
            confirmBeforeDelete = prefs[Keys.CONFIRM_BEFORE_DELETE] ?: true,
            showOverlayDuringAutomation = prefs[Keys.SHOW_OVERLAY_AUTOMATION] ?: true,
            preferShizukuWhenAvailable = prefs[Keys.PREFER_SHIZUKU] ?: true,
            preferRootWhenAvailable = prefs[Keys.PREFER_ROOT] ?: true,
            duplicateSimilarityMode = prefs[Keys.DUP_SIMILARITY_MODE] ?: false,
            similarityThreshold = prefs[Keys.SIMILARITY_THRESHOLD] ?: 8,
            preserveExifOnCompress = prefs[Keys.PRESERVE_EXIF_COMPRESS] ?: true,
            schedulerEnabled = prefs[Keys.SCHEDULER_ENABLED] ?: false,
            schedulerIntervalHours = prefs[Keys.SCHEDULER_INTERVAL_HOURS] ?: 24,
            schedulerRequiresCharging = prefs[Keys.SCHEDULER_REQUIRES_CHARGING] ?: true,
            schedulerNotify = prefs[Keys.SCHEDULER_NOTIFY] ?: true,
            lastScheduledCleanAt = prefs[Keys.LAST_SCHEDULED_CLEAN_AT] ?: 0L,
            lastScheduledBytesFreed = prefs[Keys.LAST_SCHEDULED_BYTES_FREED] ?: 0L,
            enabledBuiltInFilterIds = prefs[Keys.ENABLED_BUILTIN_FILTERS] ?: defaults.enabledBuiltInFilterIds,
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setOsProfile(profile: OsAutomationProfile) {
        context.dataStore.edit { it[Keys.OS_PROFILE] = profile.name }
    }

    suspend fun setShowFilePreviews(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_FILE_PREVIEWS] = show }
    }

    suspend fun setOneTapCleanMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ONE_TAP_CLEAN] = enabled }
    }

    suspend fun setAutoShowSummary(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SHOW_SUMMARY] = enabled }
    }

    suspend fun setDebugMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEBUG_MODE] = enabled }
    }

    suspend fun setCorpseIncludeKeepWorthy(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CORPSE_KEEP_WORTHY] = enabled }
    }

    suspend fun setCorpseIncludeCommonNames(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CORPSE_COMMON_NAMES] = enabled }
    }

    suspend fun setIncludeSystemAppsInCleaner(enabled: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_SYS_IN_CLEANER] = enabled }
    }

    suspend fun setForceStopBeforeClean(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FORCE_STOP_BEFORE_CLEAN] = enabled }
    }

    suspend fun setMinAppCacheKb(kb: Int) {
        context.dataStore.edit { it[Keys.MIN_APP_CACHE_KB] = kb.coerceIn(0, 51200) }
    }

    suspend fun setSkipHiddenInDeduplicator(skip: Boolean) {
        context.dataStore.edit { it[Keys.SKIP_HIDDEN_DEDUP] = skip }
    }

    suspend fun setMinDuplicateSizeKb(kb: Int) {
        context.dataStore.edit { it[Keys.MIN_DUP_SIZE_KB] = kb.coerceIn(0, 102400) }
    }

    suspend fun setAllowDeleteAllDuplicates(allow: Boolean) {
        context.dataStore.edit { it[Keys.ALLOW_DELETE_ALL_DUP] = allow }
    }

    suspend fun setDuplicateKeepStrategy(strategy: DuplicateKeepStrategy) {
        context.dataStore.edit { it[Keys.DUP_KEEP_STRATEGY] = strategy.name }
    }

    suspend fun setIncludeSystemApps(include: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_SYSTEM_APPS] = include }
    }

    suspend fun setConfirmBeforeDelete(confirm: Boolean) {
        context.dataStore.edit { it[Keys.CONFIRM_BEFORE_DELETE] = confirm }
    }

    suspend fun setShowOverlayDuringAutomation(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_OVERLAY_AUTOMATION] = show }
    }

    suspend fun setPreferShizukuWhenAvailable(prefer: Boolean) {
        context.dataStore.edit { it[Keys.PREFER_SHIZUKU] = prefer }
    }

    suspend fun setPreferRootWhenAvailable(prefer: Boolean) {
        context.dataStore.edit { it[Keys.PREFER_ROOT] = prefer }
    }

    suspend fun setDuplicateSimilarityMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DUP_SIMILARITY_MODE] = enabled }
    }

    suspend fun setSimilarityThreshold(threshold: Int) {
        context.dataStore.edit { it[Keys.SIMILARITY_THRESHOLD] = threshold.coerceIn(2, 16) }
    }

    suspend fun setPreserveExifOnCompress(preserve: Boolean) {
        context.dataStore.edit { it[Keys.PRESERVE_EXIF_COMPRESS] = preserve }
    }

    suspend fun setSchedulerEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SCHEDULER_ENABLED] = enabled }
    }

    suspend fun setSchedulerIntervalHours(hours: Int) {
        context.dataStore.edit { it[Keys.SCHEDULER_INTERVAL_HOURS] = hours.coerceIn(6, 168) }
    }

    suspend fun setSchedulerRequiresCharging(charging: Boolean) {
        context.dataStore.edit { it[Keys.SCHEDULER_REQUIRES_CHARGING] = charging }
    }

    suspend fun setSchedulerNotify(notify: Boolean) {
        context.dataStore.edit { it[Keys.SCHEDULER_NOTIFY] = notify }
    }

    suspend fun recordScheduledCleanRun(timestamp: Long, bytesFreed: Long) {
        context.dataStore.edit {
            it[Keys.LAST_SCHEDULED_CLEAN_AT] = timestamp
            it[Keys.LAST_SCHEDULED_BYTES_FREED] = bytesFreed
        }
    }

    suspend fun applyImportedPreferences(
        themeMode: ThemeMode,
        dynamicColor: Boolean,
        language: AppLanguage,
        osProfile: OsAutomationProfile,
        scanDepth: ScanDepth,
        acsSpeedProfile: AcsSpeedProfile,
        protectSystemPackages: Boolean,
        includeSystemAppsInCleaner: Boolean,
        minAppCacheKb: Int,
        minDuplicateSizeKb: Int,
        deepHashVerification: Boolean,
        duplicateKeepStrategy: DuplicateKeepStrategy,
        enabledFilterIds: Set<String>,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = dynamicColor
            prefs[Keys.LANGUAGE] = language.name
            prefs[Keys.OS_PROFILE] = osProfile.name
            prefs[Keys.SCAN_DEPTH] = scanDepth.name
            prefs[Keys.ACS_SPEED_PROFILE] = acsSpeedProfile.name
            prefs[Keys.PROTECT_SYS_PACKAGES] = protectSystemPackages
            prefs[Keys.INCLUDE_SYS_IN_CLEANER] = includeSystemAppsInCleaner
            prefs[Keys.MIN_APP_CACHE_KB] = minAppCacheKb
            prefs[Keys.MIN_DUP_SIZE_KB] = minDuplicateSizeKb
            prefs[Keys.DEEP_HASH_VERIFICATION] = deepHashVerification
            prefs[Keys.DUP_KEEP_STRATEGY] = duplicateKeepStrategy.name
            prefs[Keys.ENABLED_BUILTIN_FILTERS] = enabledFilterIds
        }
    }

    suspend fun setScanDepth(depth: ScanDepth) {
        context.dataStore.edit { it[Keys.SCAN_DEPTH] = depth.name }
    }

    suspend fun setAcsSpeedProfile(profile: AcsSpeedProfile) {
        context.dataStore.edit { it[Keys.ACS_SPEED_PROFILE] = profile.name }
    }

    suspend fun setProtectSystemPackages(protect: Boolean) {
        context.dataStore.edit { it[Keys.PROTECT_SYS_PACKAGES] = protect }
    }

    suspend fun setDeepHashVerification(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEEP_HASH_VERIFICATION] = enabled }
    }

    suspend fun resetToDefaults() {
        context.dataStore.edit { prefs ->
            val keepOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: true
            prefs.clear()
            prefs[Keys.ONBOARDING_COMPLETED] = keepOnboarding
        }
    }

    suspend fun toggleBuiltInFilter(filterId: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_BUILTIN_FILTERS] ?: UserPreferences().enabledBuiltInFilterIds
            prefs[Keys.ENABLED_BUILTIN_FILTERS] = if (enabled) current + filterId else current - filterId
        }
    }
}
