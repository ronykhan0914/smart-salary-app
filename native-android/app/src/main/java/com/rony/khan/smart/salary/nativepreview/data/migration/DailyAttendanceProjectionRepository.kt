package com.rony.khan.smart.salary.nativepreview.data.migration

import androidx.room.withTransaction
import com.rony.khan.smart.salary.nativepreview.data.local.DailyAttendanceDao
import com.rony.khan.smart.salary.nativepreview.data.local.DailyAttendanceEntity
import com.rony.khan.smart.salary.nativepreview.data.local.MigrationCheckpointDao
import com.rony.khan.smart.salary.nativepreview.data.local.MigrationCheckpointEntity
import com.rony.khan.smart.salary.nativepreview.data.local.SmartSalaryDatabase

sealed interface DailyAttendanceProjectionOutcome {
    data object NoSourceData : DailyAttendanceProjectionOutcome
    data object AlreadyVerified : DailyAttendanceProjectionOutcome
    data class Imported(val accountCount: Int, val rowCount: Int, val checksumSha256: String) :
        DailyAttendanceProjectionOutcome
}

/** Projects day_<account> JSON into typed, encrypted Room rows without deleting the raw snapshot. */
class DailyAttendanceProjectionRepository(
    private val database: SmartSalaryDatabase,
    private val attendanceDao: DailyAttendanceDao,
    private val checkpointDao: MigrationCheckpointDao,
    private val cipher: LegacyStorageCipher,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun project(snapshot: List<LegacyStorageValue>): DailyAttendanceProjectionOutcome {
        val sourceEntries = snapshot.filter { it.key.startsWith("day_") }
        if (sourceEntries.isEmpty()) return DailyAttendanceProjectionOutcome.NoSourceData

        val prepared = LegacyStorageSnapshotPolicy.prepare(sourceEntries)
        val existing = checkpointDao.find(MIGRATION_KEY)
        if (existing?.state == "verified" &&
            existing.checksumSha256.equals(prepared.checksumSha256, ignoreCase = true)
        ) return DailyAttendanceProjectionOutcome.AlreadyVerified

        val startedAt = nowEpochMillis()
        checkpointDao.save(
            MigrationCheckpointEntity(
                migrationKey = MIGRATION_KEY,
                sourceSchema = "legacy-day-json-v1",
                targetSchema = 4,
                state = "started",
                checksumSha256 = null,
                updatedAtEpochMillis = startedAt
            )
        )

        val records = DailyAttendanceMapper.map(sourceEntries)
        val accountKeys = sourceEntries.map { it.key.removePrefix("day_") }.distinct()
        val encryptedByAccount = records.groupBy { it.accountKey }.mapValues { (_, accountRecords) ->
            accountRecords.map { record ->
                val encrypted = cipher.encrypt(record.rawJson)
                DailyAttendanceEntity(
                    accountKey = record.accountKey,
                    date = record.date,
                    rowOrdinal = record.rowOrdinal,
                    status = record.status,
                    shift = record.shift,
                    overtimeLabel = record.overtimeLabel,
                    overtimeHours = record.overtimeHours,
                    tiffinAmount = record.tiffinAmount,
                    nightAmount = record.nightAmount,
                    encryptedRawJson = encrypted.ciphertextBase64,
                    rawJsonIv = encrypted.ivBase64,
                    sourceSha256 = LegacyStorageSnapshotPolicy.sha256(record.rawJson),
                    importedAtEpochMillis = startedAt
                )
            }
        }

        database.withTransaction {
            accountKeys.forEach { accountKey ->
                attendanceDao.clearAccount(accountKey)
                val rows = encryptedByAccount[accountKey].orEmpty()
                if (rows.isNotEmpty()) attendanceDao.insertAll(rows)
                val restored = attendanceDao.readAccount(accountKey)
                check(restored.size == rows.size) { "Daily attendance row count mismatch after Room import." }
                restored.forEach { row ->
                    val raw = cipher.decrypt(row.encryptedRawJson, row.rawJsonIv)
                    check(LegacyStorageSnapshotPolicy.sha256(raw) == row.sourceSha256) {
                        "Daily attendance checksum mismatch after Room read-back."
                    }
                }
            }
            checkpointDao.save(
                MigrationCheckpointEntity(
                    migrationKey = MIGRATION_KEY,
                    sourceSchema = "legacy-day-json-v1",
                    targetSchema = 4,
                    state = "verified",
                    checksumSha256 = prepared.checksumSha256,
                    updatedAtEpochMillis = nowEpochMillis()
                )
            )
        }

        return DailyAttendanceProjectionOutcome.Imported(
            accountCount = accountKeys.size,
            rowCount = records.size,
            checksumSha256 = prepared.checksumSha256
        )
    }

    companion object {
        const val MIGRATION_KEY = "legacy-attendance-projection-v1"
    }
}
