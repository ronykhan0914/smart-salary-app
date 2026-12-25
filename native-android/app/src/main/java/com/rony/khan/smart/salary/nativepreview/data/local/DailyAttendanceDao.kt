package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DailyAttendanceDao {
    @Query("SELECT * FROM daily_attendance WHERE accountKey = :accountKey ORDER BY date ASC, rowOrdinal ASC")
    suspend fun readAccount(accountKey: String): List<DailyAttendanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<DailyAttendanceEntity>)

    @Query("DELETE FROM daily_attendance WHERE accountKey = :accountKey")
    suspend fun clearAccount(accountKey: String)

    @Query("SELECT COUNT(*) FROM daily_attendance WHERE accountKey = :accountKey")
    suspend fun countForAccount(accountKey: String): Int
}
