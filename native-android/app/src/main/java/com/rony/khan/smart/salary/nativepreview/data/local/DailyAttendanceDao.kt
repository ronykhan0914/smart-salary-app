package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DailyAttendanceDao {
    @Query("SELECT * FROM daily_attendance WHERE accountKey = :accountKey ORDER BY date ASC, rowOrdinal ASC")
    suspend fun readAccount(accountKey: String): List<DailyAttendanceEntity>

    @Query("SELECT * FROM daily_attendance WHERE accountKey = :accountKey AND date = :date ORDER BY rowOrdinal ASC")
    suspend fun readDate(accountKey: String, date: String): List<DailyAttendanceEntity>

    @Query("SELECT COALESCE(MAX(rowOrdinal), -1) + 1 FROM daily_attendance WHERE accountKey = :accountKey AND date = :date")
    suspend fun nextRowOrdinal(accountKey: String, date: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<DailyAttendanceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: DailyAttendanceEntity)

    @Query("DELETE FROM daily_attendance WHERE accountKey = :accountKey AND date = :date AND rowOrdinal = :rowOrdinal")
    suspend fun deleteRow(accountKey: String, date: String, rowOrdinal: Int)

    @Query("DELETE FROM daily_attendance WHERE accountKey = :accountKey")
    suspend fun clearAccount(accountKey: String)

    @Query("SELECT COUNT(*) FROM daily_attendance WHERE accountKey = :accountKey")
    suspend fun countForAccount(accountKey: String): Int
}
