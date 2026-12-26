package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "daily_attendance",
    primaryKeys = ["accountKey", "date", "rowOrdinal"],
    indices = [Index(value = ["accountKey", "date"], name = "index_daily_attendance_accountKey_date")]
)
data class DailyAttendanceEntity(
    val accountKey: String,
    val date: String,
    val rowOrdinal: Int,
    val status: String,
    val shift: String,
    val overtimeLabel: String,
    val overtimeHours: Double,
    val tiffinAmount: Double,
    val nightAmount: Double,
    val encryptedRawJson: String,
    val rawJsonIv: String,
    val sourceSha256: String,
    val importedAtEpochMillis: Long
)
