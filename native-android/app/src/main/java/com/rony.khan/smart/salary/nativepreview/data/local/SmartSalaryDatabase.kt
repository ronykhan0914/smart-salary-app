package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Native local database. Only migration metadata is enabled at this stage.
 * Salary/account entities are added only after the legacy schema is mapped.
 */
@Database(
    entities = [MigrationCheckpointEntity::class],
    version = 1,
    exportSchema = true
)
abstract class SmartSalaryDatabase : RoomDatabase() {
    abstract fun migrationCheckpointDao(): MigrationCheckpointDao
}
