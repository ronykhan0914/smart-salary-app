package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(
            value = ["accountId", "nextAttemptAtEpochMillis", "createdAtEpochMillis"],
            name = "index_sync_outbox_accountId_nextAttemptAtEpochMillis_createdAtEpochMillis"
        )
    ]
)
data class SyncOutboxEntity(
    @PrimaryKey val operationId: String,
    val accountId: Long,
    val entity: String,
    val encryptedPayloadBase64: String,
    val payloadIvBase64: String,
    val createdAtEpochMillis: Long,
    val attemptCount: Int = 0,
    val nextAttemptAtEpochMillis: Long,
    val lastError: String? = null
)
