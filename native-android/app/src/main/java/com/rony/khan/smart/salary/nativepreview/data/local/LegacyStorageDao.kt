package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface LegacyStorageDao {
    @Query("SELECT * FROM legacy_storage_entries ORDER BY storageKey ASC")
    suspend fun readAll(): List<LegacyStorageEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<LegacyStorageEntryEntity>)

    @Query("DELETE FROM legacy_storage_entries")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM legacy_storage_entries")
    suspend fun count(): Int
}
