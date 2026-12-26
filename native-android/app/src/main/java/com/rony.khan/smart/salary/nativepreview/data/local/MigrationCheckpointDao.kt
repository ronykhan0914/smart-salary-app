package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface MigrationCheckpointDao {
    @Query("SELECT * FROM migration_checkpoints WHERE migrationKey = :key LIMIT 1")
    suspend fun find(key: String): MigrationCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(checkpoint: MigrationCheckpointEntity)

    @Query("DELETE FROM migration_checkpoints WHERE migrationKey = :key")
    suspend fun remove(key: String)
}
