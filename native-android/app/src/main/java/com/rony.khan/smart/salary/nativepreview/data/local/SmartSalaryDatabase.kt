package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Native local database. Version 4 adds typed encrypted daily attendance projection.
 * Every upgrade is explicit and non-destructive; no destructive fallback is allowed.
 */
@Database(
    entities = [
        MigrationCheckpointEntity::class,
        LegacyStorageEntryEntity::class,
        SyncOutboxEntity::class,
        DailyAttendanceEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class SmartSalaryDatabase : RoomDatabase() {
    abstract fun migrationCheckpointDao(): MigrationCheckpointDao
    abstract fun legacyStorageDao(): LegacyStorageDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun dailyAttendanceDao(): DailyAttendanceDao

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
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_attendance (
                        accountKey TEXT NOT NULL,
                        date TEXT NOT NULL,
                        rowOrdinal INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        shift TEXT NOT NULL,
                        overtimeLabel TEXT NOT NULL,
                        overtimeHours REAL NOT NULL,
                        tiffinAmount REAL NOT NULL,
                        nightAmount REAL NOT NULL,
                        encryptedRawJson TEXT NOT NULL,
                        rawJsonIv TEXT NOT NULL,
                        sourceSha256 TEXT NOT NULL,
                        importedAtEpochMillis INTEGER NOT NULL,
                        PRIMARY KEY(accountKey, date, rowOrdinal)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_daily_attendance_accountKey_date ON daily_attendance(accountKey, date)"
                )
            }
        }

    }
}
