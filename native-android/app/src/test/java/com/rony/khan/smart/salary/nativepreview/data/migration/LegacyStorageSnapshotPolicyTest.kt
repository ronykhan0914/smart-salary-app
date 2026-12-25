package com.rony.khan.smart.salary.nativepreview.data.migration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LegacyStorageSnapshotPolicyTest {
    @Test fun checksumIsIndependentOfInputOrder() {
        val entries = listOf(
            LegacyStorageValue("day_user1", "[{\"d\":\"2026-12-25\"}]"),
            LegacyStorageValue("accts", "{\"srv1\":{}}")
        )
        assertEquals(
            LegacyStorageSnapshotPolicy.prepare(entries).checksumSha256,
            LegacyStorageSnapshotPolicy.prepare(entries.reversed()).checksumSha256
        )
    }

    @Test fun changedValueChangesSnapshotChecksum() {
        val before = LegacyStorageSnapshotPolicy.prepare(listOf(LegacyStorageValue("rec_user1", "[]")))
        val after = LegacyStorageSnapshotPolicy.prepare(listOf(LegacyStorageValue("rec_user1", "[1]")))
        assertNotEquals(before.checksumSha256, after.checksumSha256)
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptySnapshotCannotBeMarkedVerified() {
        LegacyStorageSnapshotPolicy.prepare(emptyList())
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateKeysAreRejected() {
        LegacyStorageSnapshotPolicy.prepare(
            listOf(LegacyStorageValue("accts", "{}"), LegacyStorageValue("accts", "{\"x\":1}"))
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankKeysAreRejected() {
        LegacyStorageSnapshotPolicy.prepare(listOf(LegacyStorageValue(" ", "value")))
    }
}
