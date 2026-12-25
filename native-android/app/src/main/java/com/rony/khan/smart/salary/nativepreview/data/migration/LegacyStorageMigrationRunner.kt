package com.rony.khan.smart.salary.nativepreview.data.migration

import android.content.Context
import com.rony.khan.smart.salary.nativepreview.data.local.MigrationCheckpointEntity
import com.rony.khan.smart.salary.nativepreview.data.local.SmartSalaryDatabase
import com.rony.khan.smart.salary.nativepreview.data.local.SmartSalaryDatabaseProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface LegacyStorageMigrationOutcome {
    data object SnapshotMissing : LegacyStorageMigrationOutcome
    data object AlreadyVerified : LegacyStorageMigrationOutcome
    data class Imported(val entryCount: Int, val checksumSha256: String) : LegacyStorageMigrationOutcome
}

object LegacyStorageMigrationDecision {
    fun alreadyVerified(checkpoint: MigrationCheckpointEntity?, sourceChecksumSha256: String): Boolean =
        checkpoint?.state == "verified" &&
            checkpoint.checksumSha256.equals(sourceChecksumSha256, ignoreCase = true) &&
            sourceChecksumSha256.matches(Regex("^[a-fA-F0-9]{64}$"))
}

/**
 * Startup entry point for the staged WebView→Native migration.
 * It never deletes the encrypted source snapshot and is safe to retry.
 */
class LegacyStorageMigrationRunner(
    private val database: SmartSalaryDatabase,
    private val reader: LegacyStorageSnapshotFileReader,
    private val importer: LegacyStorageImporter
) {
    suspend fun runIfAvailable(): LegacyStorageMigrationOutcome = withContext(Dispatchers.IO) {
        if (!reader.exists()) return@withContext LegacyStorageMigrationOutcome.SnapshotMissing
        val entries = reader.readSnapshot()
        val source = LegacyStorageSnapshotPolicy.prepare(entries)
        val checkpoint = database.migrationCheckpointDao().find(MIGRATION_KEY)
        if (LegacyStorageMigrationDecision.alreadyVerified(checkpoint, source.checksumSha256)) {
            return@withContext LegacyStorageMigrationOutcome.AlreadyVerified
        }
        val result = importer.importSnapshot(entries)
        LegacyStorageMigrationOutcome.Imported(result.entryCount, result.checksumSha256)
    }

    companion object {
        const val MIGRATION_KEY = "legacy-webview-localstorage-v1"

        fun from(context: Context): LegacyStorageMigrationRunner {
            val database = SmartSalaryDatabaseProvider.get(context)
            val cipher = AndroidKeystoreLegacyStorageCipher()
            val reader = LegacyStorageSnapshotFileReader(context, cipher)
            val importer = LegacyStorageImporter(
                database = database,
                storageDao = database.legacyStorageDao(),
                checkpointDao = database.migrationCheckpointDao(),
                cipher = cipher
            )
            return LegacyStorageMigrationRunner(database, reader, importer)
        }
    }
}
