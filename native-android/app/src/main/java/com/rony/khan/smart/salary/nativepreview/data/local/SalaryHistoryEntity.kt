package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "salary_history",
    primaryKeys = ["accountKey", "year", "month", "recordType", "rowOrdinal"],
    indices = [Index(value = ["accountKey", "year", "month"], name = "index_salary_history_accountKey_year_month")]
)
data class SalaryHistoryEntity(
    val accountKey: String,
    val year: Int,
    val month: Int,
    val recordType: String,
    val rowOrdinal: Int,
    val payAmount: Double?,
    val encryptedRawJson: String,
    val rawJsonIv: String,
    val sourceSha256: String,
    val importedAtEpochMillis: Long
)
