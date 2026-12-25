package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SyncOutboxDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(operation: SyncOutboxEntity): Long

    @Query("""
        SELECT * FROM sync_outbox
        WHERE accountId = :accountId AND nextAttemptAtEpochMillis <= :nowEpochMillis
        ORDER BY createdAtEpochMillis ASC
        LIMIT :limit
    """)
    suspend fun pending(accountId: Long, nowEpochMillis: Long, limit: Int): List<SyncOutboxEntity>

    @Query("DELETE FROM sync_outbox WHERE operationId IN (:operationIds)")
    suspend fun deleteCompleted(operationIds: List<String>)

    @Query("""
        UPDATE sync_outbox
        SET attemptCount = attemptCount + 1,
            nextAttemptAtEpochMillis = :nextAttemptAtEpochMillis,
            lastError = :lastError
        WHERE operationId = :operationId
    """)
    suspend fun markFailed(
        operationId: String,
        nextAttemptAtEpochMillis: Long,
        lastError: String
    )

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE accountId = :accountId")
    suspend fun countForAccount(accountId: Long): Int

    @Query("DELETE FROM sync_outbox WHERE accountId = :accountId")
    suspend fun clearForAccount(accountId: Long)
}
