package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.db.SweepMaidDatabase
import com.example.data.db.SweepMaidRepository
import com.example.data.prefs.UserPreferencesRepository
import com.example.domain.engine.ApkExtractorEngine
import com.example.domain.engine.AppCleanerEngine
import com.example.domain.engine.AppControlEngine
import com.example.domain.engine.CorpseFinderEngine
import com.example.domain.engine.DeduplicatorEngine
import com.example.domain.engine.MediaCompressorEngine
import com.example.domain.engine.PhotoSwipeEngine
import com.example.domain.engine.ShizukuHelper
import com.example.domain.engine.StorageAccessHelper
import com.example.domain.engine.StorageAnalyzerEngine
import com.example.domain.engine.StoragePermissionHelper
import com.example.domain.engine.SystemCleanerEngine

class AppContainer(application: Application) {
    val database = SweepMaidDatabase.getInstance(application)
    val repository = SweepMaidRepository(
        exclusionDao = database.exclusionDao(),
        cleanHistoryDao = database.cleanHistoryDao(),
        customFilterDao = database.customFilterDao(),
        photoSwipeDao = database.photoSwipeDao(),
    )
    val preferencesRepository = UserPreferencesRepository(application)
    val shizukuHelper = ShizukuHelper(application)
    val permissionHelper = StoragePermissionHelper(application, shizukuHelper)
    val storageAccessHelper = StorageAccessHelper(application)
    val corpseFinderEngine = CorpseFinderEngine(application, storageAccessHelper, shizukuHelper)
    val systemCleanerEngine = SystemCleanerEngine(storageAccessHelper, shizukuHelper)
    val appCleanerEngine = AppCleanerEngine(application, storageAccessHelper, permissionHelper, shizukuHelper)
    val deduplicatorEngine = DeduplicatorEngine(application, storageAccessHelper)
    val photoSwipeEngine = PhotoSwipeEngine(application)
    val mediaCompressorEngine = MediaCompressorEngine(application)
    val appControlEngine = AppControlEngine(application, appCleanerEngine, shizukuHelper)
    val apkExtractorEngine = ApkExtractorEngine(application)
    val storageAnalyzerEngine = StorageAnalyzerEngine(application, storageAccessHelper, shizukuHelper)
}

class SweepMaidApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.shizukuHelper.registerListeners()
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_thumb_cache"))
                    .maxSizeBytes(48L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(160)
            .respectCacheHeaders(false)
            .build()
    }
}
