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
    private val importer: LegacyStorageImporter,
    private val attendanceProjector: DailyAttendanceProjectionRepository,
    private val salaryHistoryProjector: SalaryHistoryProjectionRepository
) {
    suspend fun runIfAvailable(): LegacyStorageMigrationOutcome = withContext(Dispatchers.IO) {
        if (!reader.exists()) return@withContext LegacyStorageMigrationOutcome.SnapshotMissing
        val entries = reader.readSnapshot()
        val source = LegacyStorageSnapshotPolicy.prepare(entries)
        val checkpoint = database.migrationCheckpointDao().find(MIGRATION_KEY)
        val alreadyImported = LegacyStorageMigrationDecision.alreadyVerified(checkpoint, source.checksumSha256)
        val rawImport = if (alreadyImported) null else importer.importSnapshot(entries)

        // Typed projections are checked independently so a verified raw snapshot
        // never prevents a later incomplete typed projection from being retried.
        val attendance = attendanceProjector.project(entries)
        val salaryHistory = salaryHistoryProjector.project(entries)
        when {
            rawImport != null ->
                LegacyStorageMigrationOutcome.Imported(rawImport.entryCount, rawImport.checksumSha256)
            attendance is DailyAttendanceProjectionOutcome.Imported ->
                LegacyStorageMigrationOutcome.Imported(attendance.rowCount, attendance.checksumSha256)
            salaryHistory is SalaryHistoryProjectionOutcome.Imported ->
                LegacyStorageMigrationOutcome.Imported(salaryHistory.rowCount, salaryHistory.checksumSha256)
            else -> LegacyStorageMigrationOutcome.AlreadyVerified
        }
    }

    companion object {
        const val MIGRATION_KEY = "legacy-webview-localstorage-v1"
        const val ATTENDANCE_KEY_ALIAS = "smart_salary_attendance_v1"
        const val SALARY_HISTORY_KEY_ALIAS = "smart_salary_salary_history_v1"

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
            val attendanceProjector = DailyAttendanceProjectionRepository(
                database = database,
                attendanceDao = database.dailyAttendanceDao(),
                checkpointDao = database.migrationCheckpointDao(),
                cipher = AndroidKeystoreLegacyStorageCipher(ATTENDANCE_KEY_ALIAS)
            )
            val salaryHistoryProjector = SalaryHistoryProjectionRepository(
                database = database,
                salaryHistoryDao = database.salaryHistoryDao(),
                checkpointDao = database.migrationCheckpointDao(),
                cipher = AndroidKeystoreLegacyStorageCipher(SALARY_HISTORY_KEY_ALIAS)
            )
            return LegacyStorageMigrationRunner(database, reader, importer, attendanceProjector, salaryHistoryProjector)
        }
    }
}
