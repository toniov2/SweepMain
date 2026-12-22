package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exclusions")
data class ExclusionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val type: String, // PATH, PACKAGE, EXTENSION
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "clean_history")
data class CleanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolId: String,
    val itemsCleaned: Int,
    val bytesFreed: Long,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "custom_filters")
data class CustomFilterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val extensionsCsv: String, // e.g. "tmp,bak,log"
    val pathContains: String = "",
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "photo_swipe_sessions")
data class PhotoSwipeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val folderFilter: String = "", // empty = all photos, or bucket name, or "__PICKED__"
    val totalPhotos: Int = 0,
    val reviewedCount: Int = 0,
    val markedDeleteCount: Int = 0,
    val markedKeepCount: Int = 0,
    val estimatedBytesToFree: Long = 0L,
    val status: String = "ACTIVE", // ACTIVE, REVIEW, COMPLETED
    val customUrisCsv: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "photo_swipe_decisions",
    indices = [androidx.room.Index(value = ["sessionId", "mediaUri"], unique = true)],
)
data class PhotoSwipeDecisionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val mediaUri: String,
    val displayName: String,
    val sizeBytes: Long,
    val dateModified: Long,
    val bucketName: String,
    val decision: String, // KEEP, DELETE
    val decidedAt: Long = System.currentTimeMillis(),
)

