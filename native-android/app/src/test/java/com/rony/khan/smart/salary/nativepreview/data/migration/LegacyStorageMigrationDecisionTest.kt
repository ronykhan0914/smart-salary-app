package com.rony.khan.smart.salary.nativepreview.data.migration

import com.rony.khan.smart.salary.nativepreview.data.local.MigrationCheckpointEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyStorageMigrationDecisionTest {
    private val checksum = "a".repeat(64)

    @Test fun matchingVerifiedCheckpointSkipsDuplicateImport() {
        val checkpoint = MigrationCheckpointEntity(
            migrationKey = LegacyStorageMigrationRunner.MIGRATION_KEY,
            sourceSchema = "capacitor-webview-localstorage",
            targetSchema = 2,
            state = "verified",
            checksumSha256 = checksum,
            updatedAtEpochMillis = 1L
        )
        assertTrue(LegacyStorageMigrationDecision.alreadyVerified(checkpoint, checksum))
    }

    @Test fun startedCheckpointMustRetryImport() {
        val checkpoint = MigrationCheckpointEntity(
            migrationKey = LegacyStorageMigrationRunner.MIGRATION_KEY,
            sourceSchema = "capacitor-webview-localstorage",
            targetSchema = 2,
            state = "started",
            checksumSha256 = null,
            updatedAtEpochMillis = 1L
        )
        assertFalse(LegacyStorageMigrationDecision.alreadyVerified(checkpoint, checksum))
    }

    @Test fun changedSnapshotMustNotBeSkipped() {
        val checkpoint = MigrationCheckpointEntity(
            migrationKey = LegacyStorageMigrationRunner.MIGRATION_KEY,
            sourceSchema = "capacitor-webview-localstorage",
            targetSchema = 2,
            state = "verified",
            checksumSha256 = checksum,
            updatedAtEpochMillis = 1L
        )
        assertFalse(LegacyStorageMigrationDecision.alreadyVerified(checkpoint, "b".repeat(64)))
    }

    @Test fun malformedChecksumCannotMarkMigrationVerified() {
        val checkpoint = MigrationCheckpointEntity(
            migrationKey = LegacyStorageMigrationRunner.MIGRATION_KEY,
            sourceSchema = "capacitor-webview-localstorage",
            targetSchema = 2,
            state = "verified",
            checksumSha256 = "invalid",
            updatedAtEpochMillis = 1L
        )
        assertFalse(LegacyStorageMigrationDecision.alreadyVerified(checkpoint, "invalid"))
    }
}
