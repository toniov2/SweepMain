package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ExclusionDao {
    @Query("SELECT * FROM exclusions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ExclusionEntity>>

    @Query("SELECT * FROM exclusions")
    suspend fun getAllSync(): List<ExclusionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ExclusionEntity)

    @Query("DELETE FROM exclusions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CleanHistoryDao {
    @Query("SELECT * FROM clean_history ORDER BY timestamp DESC LIMIT 100")
    fun observeRecent(): Flow<List<CleanHistoryEntity>>

    @Query("SELECT COALESCE(SUM(bytesFreed), 0) FROM clean_history")
    fun observeTotalBytesFreed(): Flow<Long>

    @Query("SELECT COALESCE(SUM(itemsCleaned), 0) FROM clean_history")
    fun observeTotalItemsCleaned(): Flow<Int>

    @Insert
    suspend fun insert(entity: CleanHistoryEntity)

    @Query("DELETE FROM clean_history")
    suspend fun clearAll()
}

@Dao
interface CustomFilterDao {
    @Query("SELECT * FROM custom_filters ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomFilterEntity>>

    @Query("SELECT * FROM custom_filters")
    suspend fun getAllSync(): List<CustomFilterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CustomFilterEntity)

    @Query("UPDATE custom_filters SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM custom_filters WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PhotoSwipeDao {
    @Query("SELECT * FROM photo_swipe_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<PhotoSwipeSessionEntity>>

    @Query("SELECT * FROM photo_swipe_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): PhotoSwipeSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: PhotoSwipeSessionEntity): Long

    @Query(
        """
        UPDATE photo_swipe_sessions
        SET totalPhotos = :totalPhotos,
            reviewedCount = :reviewedCount,
            markedDeleteCount = :markedDeleteCount,
            markedKeepCount = :markedKeepCount,
            estimatedBytesToFree = :estimatedBytesToFree,
            status = :status,
            updatedAt = :updatedAt
        WHERE id = :sessionId
        """,
    )
    suspend fun updateSessionStats(
        sessionId: Long,
        totalPhotos: Int,
        reviewedCount: Int,
        markedDeleteCount: Int,
        markedKeepCount: Int,
        estimatedBytesToFree: Long,
        status: String,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM photo_swipe_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Query("SELECT * FROM photo_swipe_decisions WHERE sessionId = :sessionId ORDER BY decidedAt DESC")
    fun observeDecisions(sessionId: Long): Flow<List<PhotoSwipeDecisionEntity>>

    @Query("SELECT * FROM photo_swipe_decisions WHERE sessionId = :sessionId ORDER BY decidedAt DESC")
    suspend fun getDecisionsForSession(sessionId: Long): List<PhotoSwipeDecisionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDecision(decision: PhotoSwipeDecisionEntity)

    @Query("DELETE FROM photo_swipe_decisions WHERE sessionId = :sessionId AND mediaUri = :mediaUri")
    suspend fun deleteDecision(sessionId: Long, mediaUri: String)

    @Query("DELETE FROM photo_swipe_decisions WHERE sessionId = :sessionId")
    suspend fun deleteDecisionsForSession(sessionId: Long)
}

