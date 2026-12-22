package com.example.data.db

import kotlinx.coroutines.flow.Flow

class SweepMaidRepository(
    private val exclusionDao: ExclusionDao,
    private val cleanHistoryDao: CleanHistoryDao,
    private val customFilterDao: CustomFilterDao,
    private val photoSwipeDao: PhotoSwipeDao,
) {
    val exclusions: Flow<List<ExclusionEntity>> = exclusionDao.observeAll()
    val recentHistory: Flow<List<CleanHistoryEntity>> = cleanHistoryDao.observeRecent()
    val totalBytesFreed: Flow<Long> = cleanHistoryDao.observeTotalBytesFreed()
    val totalItemsCleaned: Flow<Int> = cleanHistoryDao.observeTotalItemsCleaned()
    val customFilters: Flow<List<CustomFilterEntity>> = customFilterDao.observeAll()
    val photoSwipeSessions: Flow<List<PhotoSwipeSessionEntity>> = photoSwipeDao.observeSessions()

    suspend fun getExclusionsSync(): List<ExclusionEntity> = exclusionDao.getAllSync()

    suspend fun addExclusion(pattern: String, type: String, note: String = "") {
        val trimmed = pattern.trim()
        if (trimmed.isNotEmpty()) {
            exclusionDao.insert(ExclusionEntity(pattern = trimmed, type = type, note = note))
        }
    }

    suspend fun removeExclusion(id: Long) = exclusionDao.deleteById(id)

    suspend fun recordClean(toolId: String, itemsCleaned: Int, bytesFreed: Long) {
        if (itemsCleaned > 0 || bytesFreed > 0L) {
            cleanHistoryDao.insert(
                CleanHistoryEntity(
                    toolId = toolId,
                    itemsCleaned = itemsCleaned,
                    bytesFreed = bytesFreed,
                ),
            )
        }
    }

    suspend fun clearHistory() = cleanHistoryDao.clearAll()

    suspend fun getCustomFiltersSync(): List<CustomFilterEntity> = customFilterDao.getAllSync()

    suspend fun addCustomFilter(name: String, extensionsCsv: String, pathContains: String) {
        customFilterDao.insert(
            CustomFilterEntity(
                name = name.trim(),
                extensionsCsv = extensionsCsv.trim(),
                pathContains = pathContains.trim(),
                enabled = true,
            ),
        )
    }

    suspend fun setCustomFilterEnabled(id: Long, enabled: Boolean) =
        customFilterDao.setEnabled(id, enabled)

    suspend fun removeCustomFilter(id: Long) = customFilterDao.deleteById(id)

    suspend fun createPhotoSession(
        name: String,
        folderFilter: String,
        totalPhotos: Int,
        customUrisCsv: String = "",
    ): Long {
        return photoSwipeDao.insertSession(
            PhotoSwipeSessionEntity(
                name = name.trim().ifBlank { "Сессия" },
                folderFilter = folderFilter,
                totalPhotos = totalPhotos,
                customUrisCsv = customUrisCsv,
            ),
        )
    }

    suspend fun getPhotoSession(sessionId: Long): PhotoSwipeSessionEntity? =
        photoSwipeDao.getSessionById(sessionId)

    suspend fun getPhotoDecisions(sessionId: Long): List<PhotoSwipeDecisionEntity> =
        photoSwipeDao.getDecisionsForSession(sessionId)

    suspend fun recordPhotoDecision(
        sessionId: Long,
        mediaUri: String,
        displayName: String,
        sizeBytes: Long,
        dateModified: Long,
        bucketName: String,
        decision: String,
    ) {
        photoSwipeDao.upsertDecision(
            PhotoSwipeDecisionEntity(
                sessionId = sessionId,
                mediaUri = mediaUri,
                displayName = displayName,
                sizeBytes = sizeBytes,
                dateModified = dateModified,
                bucketName = bucketName,
                decision = decision,
            ),
        )
    }

    suspend fun deletePhotoDecision(sessionId: Long, mediaUri: String) =
        photoSwipeDao.deleteDecision(sessionId, mediaUri)

    suspend fun updatePhotoSessionStats(
        sessionId: Long,
        totalPhotos: Int,
        reviewedCount: Int,
        markedDeleteCount: Int,
        markedKeepCount: Int,
        estimatedBytesToFree: Long,
        status: String,
    ) {
        photoSwipeDao.updateSessionStats(
            sessionId = sessionId,
            totalPhotos = totalPhotos,
            reviewedCount = reviewedCount,
            markedDeleteCount = markedDeleteCount,
            markedKeepCount = markedKeepCount,
            estimatedBytesToFree = estimatedBytesToFree,
            status = status,
        )
    }

    suspend fun deletePhotoSession(sessionId: Long) {
        photoSwipeDao.deleteDecisionsForSession(sessionId)
        photoSwipeDao.deleteSessionById(sessionId)
    }
}

