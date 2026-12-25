package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Native local database. Version 2 adds encrypted legacy WebView storage staging.
 * Existing migration checkpoints are retained; no destructive fallback is allowed.
 */
@Database(
    entities = [MigrationCheckpointEntity::class, LegacyStorageEntryEntity::class],
    version = 2,
    exportSchema = true
)
abstract class SmartSalaryDatabase : RoomDatabase() {
    abstract fun migrationCheckpointDao(): MigrationCheckpointDao
    abstract fun legacyStorageDao(): LegacyStorageDao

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
    }
}
