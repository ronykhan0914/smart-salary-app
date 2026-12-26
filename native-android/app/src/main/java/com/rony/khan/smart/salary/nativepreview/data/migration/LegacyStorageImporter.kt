package com.rony.khan.smart.salary.nativepreview.data.migration

import androidx.room.withTransaction
import com.rony.khan.smart.salary.nativepreview.data.local.LegacyStorageDao
import com.rony.khan.smart.salary.nativepreview.data.local.LegacyStorageEntryEntity
import com.rony.khan.smart.salary.nativepreview.data.local.MigrationCheckpointDao
import com.rony.khan.smart.salary.nativepreview.data.local.MigrationCheckpointEntity
import com.rony.khan.smart.salary.nativepreview.data.local.SmartSalaryDatabase

data class LegacyStorageImportResult(val entryCount: Int, val checksumSha256: String, val totalUtf8Bytes: Long)

/**
 * Idempotent encrypted staging import. VERIFIED is committed in the same Room
 * transaction as the stored snapshot, only after decrypt/read-back checks pass.
 */
class LegacyStorageImporter(
    private val database: SmartSalaryDatabase,
    private val storageDao: LegacyStorageDao,
    private val checkpointDao: MigrationCheckpointDao,
    private val cipher: LegacyStorageCipher,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun importSnapshot(input: List<LegacyStorageValue>): LegacyStorageImportResult {
        val prepared = LegacyStorageSnapshotPolicy.prepare(input)
        val migrationKey = "legacy-webview-localstorage-v1"
        val startedAt = nowEpochMillis()
        checkpointDao.save(
            MigrationCheckpointEntity(
                migrationKey = migrationKey,
                sourceSchema = "capacitor-webview-localstorage",
                targetSchema = 2,
                state = "started",
                checksumSha256 = null,
                updatedAtEpochMillis = startedAt
            )
        )

        val encryptedRows = prepared.entries.map { entry ->
            val encrypted = cipher.encrypt(entry.value)
            LegacyStorageEntryEntity(
                storageKey = entry.key,
                encryptedValueBase64 = encrypted.ciphertextBase64,
                ivBase64 = encrypted.ivBase64,
                valueSha256 = LegacyStorageSnapshotPolicy.sha256(entry.value),
                valueLength = entry.value.toByteArray(Charsets.UTF_8).size.toLong(),
                importedAtEpochMillis = startedAt
            )
        }

        database.withTransaction {
            storageDao.clearAll()
            storageDao.insertAll(encryptedRows)
            val restored = storageDao.readAll().map { row ->
                val plaintext = cipher.decrypt(row.encryptedValueBase64, row.ivBase64)
                check(LegacyStorageSnapshotPolicy.sha256(plaintext) == row.valueSha256) {
                    "Legacy storage value checksum mismatch."
                }
                check(plaintext.toByteArray(Charsets.UTF_8).size.toLong() == row.valueLength) {
                    "Legacy storage value length mismatch."
                }
                LegacyStorageValue(row.storageKey, plaintext)
            }
            val verified = LegacyStorageSnapshotPolicy.prepare(restored)
            check(verified.checksumSha256 == prepared.checksumSha256) {
                "Legacy storage snapshot checksum mismatch after Room read-back."
            }
            checkpointDao.save(
                MigrationCheckpointEntity(
                    migrationKey = migrationKey,
                    sourceSchema = "capacitor-webview-localstorage",
                    targetSchema = 2,
                    state = "verified",
                    checksumSha256 = verified.checksumSha256,
                    updatedAtEpochMillis = nowEpochMillis()
                )
            )
        }

        return LegacyStorageImportResult(prepared.entries.size, prepared.checksumSha256, prepared.totalUtf8Bytes)
    }
}
