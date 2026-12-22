package com.example

import android.app.Application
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

class SweepMaidApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.shizukuHelper.registerListeners()
    }
}
