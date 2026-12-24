package com.rony.khan.smart.salary.nativepreview.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MigrationStatePolicyTest {
    @Test fun rejectsMissingChecksum() {
        assertFalse(MigrationStatePolicy.canMarkVerified(null))
    }

    @Test fun rejectsMalformedChecksum() {
        assertFalse(MigrationStatePolicy.canMarkVerified("abc123"))
    }

    @Test fun acceptsSha256Checksum() {
        assertTrue(MigrationStatePolicy.canMarkVerified("a".repeat(64)))
    }
}
