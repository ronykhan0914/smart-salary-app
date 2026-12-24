package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Stores migration bookkeeping only. It deliberately does not copy salary,
 * identity, credential, or user data until the legacy data contract is audited.
 */
@Entity(tableName = "migration_checkpoints")
data class MigrationCheckpointEntity(
    @PrimaryKey val migrationKey: String,
    val sourceSchema: String,
    val targetSchema: Int,
    val state: String,
    val checksumSha256: String?,
    val updatedAtEpochMillis: Long
)
