package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SalaryHistoryDao {
    @Query("SELECT * FROM salary_history WHERE accountKey = :accountKey ORDER BY year ASC, month ASC, recordType ASC, rowOrdinal ASC")
    suspend fun readAccount(accountKey: String): List<SalaryHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<SalaryHistoryEntity>)

    @Query("DELETE FROM salary_history WHERE accountKey = :accountKey AND recordType IN (:recordTypes)")
    suspend fun clearAccountTypes(accountKey: String, recordTypes: List<String>)

    @Query("SELECT COUNT(*) FROM salary_history WHERE accountKey = :accountKey")
    suspend fun countForAccount(accountKey: String): Int
}
