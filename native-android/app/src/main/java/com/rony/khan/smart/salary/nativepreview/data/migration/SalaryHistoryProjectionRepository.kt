package com.rony.khan.smart.salary.nativepreview.data.migration

import androidx.room.withTransaction
import com.google.gson.JsonParser
import com.rony.khan.smart.salary.nativepreview.data.local.MigrationCheckpointDao
import com.rony.khan.smart.salary.nativepreview.data.local.MigrationCheckpointEntity
import com.rony.khan.smart.salary.nativepreview.data.local.SalaryHistoryDao
import com.rony.khan.smart.salary.nativepreview.data.local.SalaryHistoryEntity
import com.rony.khan.smart.salary.nativepreview.data.local.SmartSalaryDatabase

sealed interface SalaryHistoryProjectionOutcome {
    data object NoSourceData : SalaryHistoryProjectionOutcome
    data object AlreadyVerified : SalaryHistoryProjectionOutcome
    data class Imported(val accountCount: Int, val rowCount: Int, val checksumSha256: String) :
        SalaryHistoryProjectionOutcome
}

/** Projects rec_<account> and accts.hist/detail into encrypted typed salary history rows. */
class SalaryHistoryProjectionRepository(
    private val database: SmartSalaryDatabase,
    private val salaryHistoryDao: SalaryHistoryDao,
    private val checkpointDao: MigrationCheckpointDao,
    private val cipher: LegacyStorageCipher,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun project(snapshot: List<LegacyStorageValue>): SalaryHistoryProjectionOutcome {
        val sourceEntries = snapshot.filter { it.key.startsWith("rec_") || it.key == "accts" }
        if (sourceEntries.isEmpty()) return SalaryHistoryProjectionOutcome.NoSourceData

        val prepared = LegacyStorageSnapshotPolicy.prepare(sourceEntries)
        val existing = checkpointDao.find(MIGRATION_KEY)
        if (existing?.state == "verified" &&
            existing.checksumSha256.equals(prepared.checksumSha256, ignoreCase = true)
        ) return SalaryHistoryProjectionOutcome.AlreadyVerified

        val savedAccounts = sourceEntries.filter { it.key.startsWith("rec_") }
            .map { it.key.removePrefix("rec_") }.filter { it.isNotBlank() }.distinct()
        val profileAccounts = sourceEntries.firstOrNull { it.key == "accts" }?.let { entry ->
            val root = JsonParser.parseString(entry.value)
            require(root.isJsonObject) { "Legacy account collection must be a JSON object." }
            root.asJsonObject.keySet().toList()
        }.orEmpty()
        val records = SalaryHistoryMapper.map(sourceEntries)
        val now = nowEpochMillis()

        checkpointDao.save(
            MigrationCheckpointEntity(
                migrationKey = MIGRATION_KEY,
                sourceSchema = "legacy-salary-history-v1",
                targetSchema = 5,
                state = "started",
                checksumSha256 = null,
                updatedAtEpochMillis = now
            )
        )

        val encrypted = records.map { record ->
            val sealed = cipher.encrypt(record.rawJson)
            SalaryHistoryEntity(
                accountKey = record.accountKey,
                year = record.year,
                month = record.month,
                recordType = record.recordType,
                rowOrdinal = record.rowOrdinal,
                payAmount = record.payAmount,
                encryptedRawJson = sealed.ciphertextBase64,
                rawJsonIv = sealed.ivBase64,
                sourceSha256 = LegacyStorageSnapshotPolicy.sha256(record.rawJson),
                importedAtEpochMillis = now
            )
        }

        database.withTransaction {
            savedAccounts.forEach { accountKey ->
                salaryHistoryDao.clearAccountTypes(accountKey, listOf("saved"))
            }
            profileAccounts.forEach { accountKey ->
                salaryHistoryDao.clearAccountTypes(accountKey, listOf("excel", "slip"))
            }
            if (encrypted.isNotEmpty()) salaryHistoryDao.insertAll(encrypted)

            (savedAccounts + profileAccounts).distinct().forEach { accountKey ->
                salaryHistoryDao.readAccount(accountKey).forEach { row ->
                    val raw = cipher.decrypt(row.encryptedRawJson, row.rawJsonIv)
                    check(LegacyStorageSnapshotPolicy.sha256(raw) == row.sourceSha256) {
                        "Salary history checksum mismatch after Room read-back."
                    }
                }
            }
            checkpointDao.save(
                MigrationCheckpointEntity(
                    migrationKey = MIGRATION_KEY,
                    sourceSchema = "legacy-salary-history-v1",
                    targetSchema = 5,
                    state = "verified",
                    checksumSha256 = prepared.checksumSha256,
                    updatedAtEpochMillis = nowEpochMillis()
                )
            )
        }

        return SalaryHistoryProjectionOutcome.Imported(
            accountCount = (savedAccounts + profileAccounts).distinct().size,
            rowCount = encrypted.size,
            checksumSha256 = prepared.checksumSha256
        )
    }

    companion object {
        const val MIGRATION_KEY = "legacy-salary-history-projection-v1"
    }
}
