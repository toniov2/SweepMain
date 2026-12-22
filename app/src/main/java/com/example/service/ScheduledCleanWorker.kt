package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.SweepMaidApp
import com.example.util.Formatters
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class ScheduledCleanWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SweepMaidApp ?: return Result.failure()
        val container = app.container
        return try {
            val prefs = container.preferencesRepository.preferences.first()
            val exclusions = container.repository.getExclusionsSync()
            val customFilters = container.repository.getCustomFiltersSync()

            var totalItems = 0
            var totalBytes = 0L

            // 1. Corpse Finder
            val corpses = container.corpseFinderEngine.scan(
                exclusions = exclusions,
                includeKeepWorthy = prefs.corpseIncludeKeepWorthy,
                includeCommonNames = prefs.corpseIncludeCommonNames,
                scanDepth = prefs.scanDepth,
                preferShizuku = prefs.preferShizukuWhenAvailable,
            )
            if (corpses.isNotEmpty()) {
                val res = container.corpseFinderEngine.clean(corpses)
                totalItems += res.itemsDeleted
                totalBytes += res.bytesFreed
            }

            // 2. System Cleaner
            val isRu = com.example.i18n.stringsFor(prefs.language).isRussian
            val sysItems = container.systemCleanerEngine.scan(
                enabledBuiltInIds = prefs.enabledBuiltInFilterIds,
                customFilters = customFilters,
                exclusions = exclusions,
                isRussian = isRu,
                scanDepth = prefs.scanDepth,
            )
            if (sysItems.isNotEmpty()) {
                val res = container.systemCleanerEngine.clean(sysItems)
                totalItems += res.itemsDeleted
                totalBytes += res.bytesFreed
            }

            // 3. App Cache Cleaner (direct + Shizuku/Root when ready)
            val minCacheBytes = prefs.minAppCacheKb.toLong() * 1024L
            val apps = container.appCleanerEngine.scan(
                includeSystemApps = prefs.includeSystemAppsInCleaner,
                protectSystemPackages = prefs.protectSystemPackages,
                exclusions = exclusions,
            ).filter { it.totalCacheBytes == 0L || it.totalCacheBytes >= minCacheBytes }
            val direct = container.appCleanerEngine.clearDirectlyAccessibleCaches(apps)
            totalItems += direct.itemsDeleted
            totalBytes += direct.bytesFreed

            if (container.shizukuHelper.refreshStatus().isPrivilegedReady) {
                val priv = container.appCleanerEngine.clearCachesViaShizuku(apps)
                totalItems += priv.itemsDeleted
                totalBytes += priv.bytesFreed
            }

            val now = System.currentTimeMillis()
            container.preferencesRepository.recordScheduledCleanRun(now, totalBytes)
            if (totalItems > 0 || totalBytes > 0L) {
                container.repository.recordClean("SCHEDULED_CLEAN", totalItems, totalBytes)
            }

            if (prefs.schedulerNotify) {
                postSummaryNotification(applicationContext, totalItems, totalBytes)
            }
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    private fun postSummaryNotification(context: Context, items: Int, bytes: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Scheduled Cleaning",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = if (bytes > 0L) {
            "Freed ${Formatters.formatBytes(bytes)} ($items items)"
        } else {
            "Device check completed — storage is clean"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("SweepMaid Scheduler")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }

    companion object {
        private const val CHANNEL_ID = "sweepmaid_scheduler"
        private const val NOTIFICATION_ID = 7101
    }
}

object SchedulerHelper {
    private const val UNIQUE_PERIODIC_WORK = "sweepmaid_periodic_clean"

    fun syncSchedule(
        context: Context,
        enabled: Boolean,
        intervalHours: Int,
        requiresCharging: Boolean,
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            return
        }
        val safeHours = intervalHours.coerceIn(6, 168).toLong()
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiresCharging(requiresCharging)
            .build()
        val request = PeriodicWorkRequestBuilder<ScheduledCleanWorker>(safeHours, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun runOnceNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<ScheduledCleanWorker>().build()
        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }
}
