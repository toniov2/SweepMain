package com.example.data.prefs

import android.content.Context
import android.net.Uri
import com.example.data.db.CustomFilterEntity
import com.example.data.db.ExclusionEntity
import com.example.data.db.SweepMaidRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupImportSummary(
    val importedExclusions: Int,
    val importedFilters: Int,
)

object SettingsBackupHelper {

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        prefs: UserPreferences,
        exclusions: List<ExclusionEntity>,
        customFilters: List<CustomFilterEntity>,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject().apply {
                put("schemaVersion", 1)
                put("exportedAt", System.currentTimeMillis())
                put("preferences", JSONObject().apply {
                    put("themeMode", prefs.themeMode.name)
                    put("dynamicColor", prefs.dynamicColor)
                    put("language", prefs.language.name)
                    put("osProfile", prefs.osProfile.name)
                    put("scanDepth", prefs.scanDepth.name)
                    put("acsSpeedProfile", prefs.acsSpeedProfile.name)
                    put("protectSystemPackages", prefs.protectSystemPackages)
                    put("includeSystemAppsInCleaner", prefs.includeSystemAppsInCleaner)
                    put("minAppCacheKb", prefs.minAppCacheKb)
                    put("minDuplicateSizeKb", prefs.minDuplicateSizeKb)
                    put("deepHashVerification", prefs.deepHashVerification)
                    put("duplicateKeepStrategy", prefs.duplicateKeepStrategy.name)
                    put("enabledBuiltInFilterIds", JSONArray(prefs.enabledBuiltInFilterIds.toList()))
                })
                put("exclusions", JSONArray().apply {
                    exclusions.forEach { ex ->
                        put(JSONObject().apply {
                            put("pattern", ex.pattern)
                            put("type", ex.type)
                        })
                    }
                })
                put("customFilters", JSONArray().apply {
                    customFilters.forEach { cf ->
                        put(JSONObject().apply {
                            put("name", cf.name)
                            put("extensionsCsv", cf.extensionsCsv)
                            put("pathContains", cf.pathContains)
                            put("enabled", cf.enabled)
                        })
                    }
                })
            }
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
                out.flush()
                true
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        prefsRepo: UserPreferencesRepository,
        repository: SweepMaidRepository,
    ): BackupImportSummary? = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: return@runCatching null

            val root = JSONObject(raw)
            val pObj = root.optJSONObject("preferences")
            if (pObj != null) {
                val filterIds = mutableSetOf<String>()
                val fArr = pObj.optJSONArray("enabledBuiltInFilterIds")
                if (fArr != null) {
                    for (i in 0 until fArr.length()) {
                        fArr.optString(i).takeIf { it.isNotBlank() }?.let { filterIds.add(it) }
                    }
                }
                val defaults = UserPreferences()
                prefsRepo.applyImportedPreferences(
                    themeMode = runCatching { ThemeMode.valueOf(pObj.optString("themeMode")) }.getOrDefault(defaults.themeMode),
                    dynamicColor = pObj.optBoolean("dynamicColor", defaults.dynamicColor),
                    language = runCatching { AppLanguage.valueOf(pObj.optString("language")) }.getOrDefault(defaults.language),
                    osProfile = runCatching { OsAutomationProfile.valueOf(pObj.optString("osProfile")) }.getOrDefault(defaults.osProfile),
                    scanDepth = runCatching { ScanDepth.valueOf(pObj.optString("scanDepth")) }.getOrDefault(defaults.scanDepth),
                    acsSpeedProfile = runCatching { AcsSpeedProfile.valueOf(pObj.optString("acsSpeedProfile")) }.getOrDefault(defaults.acsSpeedProfile),
                    protectSystemPackages = pObj.optBoolean("protectSystemPackages", defaults.protectSystemPackages),
                    includeSystemAppsInCleaner = pObj.optBoolean("includeSystemAppsInCleaner", defaults.includeSystemAppsInCleaner),
                    minAppCacheKb = pObj.optInt("minAppCacheKb", defaults.minAppCacheKb),
                    minDuplicateSizeKb = pObj.optInt("minDuplicateSizeKb", defaults.minDuplicateSizeKb),
                    deepHashVerification = pObj.optBoolean("deepHashVerification", defaults.deepHashVerification),
                    duplicateKeepStrategy = runCatching { DuplicateKeepStrategy.valueOf(pObj.optString("duplicateKeepStrategy")) }
                        .getOrDefault(defaults.duplicateKeepStrategy),
                    enabledFilterIds = if (filterIds.isEmpty()) defaults.enabledBuiltInFilterIds else filterIds,
                )
            }

            var addedExclusions = 0
            val existingExclusions = repository.getExclusionsSync().map { "${it.type}:${it.pattern.lowercase()}" }.toHashSet()
            val exArr = root.optJSONArray("exclusions")
            if (exArr != null) {
                for (i in 0 until exArr.length()) {
                    val item = exArr.optJSONObject(i) ?: continue
                    val pattern = item.optString("pattern").trim()
                    val type = item.optString("type", "PATH").trim().ifBlank { "PATH" }
                    if (pattern.isNotBlank() && existingExclusions.add("$type:${pattern.lowercase()}")) {
                        repository.addExclusion(pattern, type)
                        addedExclusions++
                    }
                }
            }

            var addedFilters = 0
            val existingFilters = repository.getCustomFiltersSync().map { it.name.lowercase() }.toHashSet()
            val cfArr = root.optJSONArray("customFilters")
            if (cfArr != null) {
                for (i in 0 until cfArr.length()) {
                    val item = cfArr.optJSONObject(i) ?: continue
                    val name = item.optString("name").trim()
                    val exts = item.optString("extensionsCsv").trim()
                    val pathContains = item.optString("pathContains").trim()
                    if (name.isNotBlank() && existingFilters.add(name.lowercase())) {
                        repository.addCustomFilter(name, exts, pathContains)
                        addedFilters++
                    }
                }
            }

            BackupImportSummary(addedExclusions, addedFilters)
        }.getOrNull()
    }
}
