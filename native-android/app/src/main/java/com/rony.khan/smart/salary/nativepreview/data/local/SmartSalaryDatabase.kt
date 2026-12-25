package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Native local database. Version 3 adds a durable offline sync outbox.
 * Every upgrade is explicit and non-destructive; no destructive fallback is allowed.
 */
@Database(
    entities = [
        MigrationCheckpointEntity::class,
        LegacyStorageEntryEntity::class,
        SyncOutboxEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class SmartSalaryDatabase : RoomDatabase() {
    abstract fun migrationCheckpointDao(): MigrationCheckpointDao
    abstract fun legacyStorageDao(): LegacyStorageDao
    abstract fun syncOutboxDao(): SyncOutboxDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS legacy_storage_entries (
                        storageKey TEXT NOT NULL,
                        encryptedValueBase64 TEXT NOT NULL,
                        ivBase64 TEXT NOT NULL,
                        valueSha256 TEXT NOT NULL,
                        valueLength INTEGER NOT NULL,
                        importedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(storageKey)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_outbox (
                        operationId TEXT NOT NULL,
                        accountId INTEGER NOT NULL,
                        entity TEXT NOT NULL,
                        encryptedPayloadBase64 TEXT NOT NULL,
                        payloadIvBase64 TEXT NOT NULL,
                        createdAtEpochMillis INTEGER NOT NULL,
                        attemptCount INTEGER NOT NULL,
                        nextAttemptAtEpochMillis INTEGER NOT NULL,
                        lastError TEXT,
                        PRIMARY KEY(operationId)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS
                    index_sync_outbox_accountId_nextAttemptAtEpochMillis_createdAtEpochMillis
                    ON sync_outbox(accountId, nextAttemptAtEpochMillis, createdAtEpochMillis)
                    """.trimIndent()
                )
            }
        }
    }
}
