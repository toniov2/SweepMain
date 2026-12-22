package com.example.domain.model

import android.content.IntentSender

enum class PhotoDecisionType {
    KEEP,
    DELETE,
}

data class PhotoSwipeItem(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val dateModifiedSeconds: Long,
    val bucketName: String,
    val width: Int = 0,
    val height: Int = 0,
)

data class PhotoBucketInfo(
    val bucketName: String,
    val count: Int,
    val totalBytes: Long,
)

sealed class PhotoBatchDeleteResult {
    data class NeedsConfirmation(val intentSender: IntentSender, val uris: List<String>) : PhotoBatchDeleteResult()
    data class Completed(val deletedCount: Int, val freedBytes: Long) : PhotoBatchDeleteResult()
    data class Error(val message: String) : PhotoBatchDeleteResult()
}
