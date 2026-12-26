package com.rony.khan.smart.salary.nativepreview.data

enum class MigrationState(val wireValue: String) {
    STARTED("started"),
    VERIFIED("verified"),
    BLOCKED("blocked")
}

/**
 * A checkpoint can only be marked verified after a source checksum is present.
 * This prevents an empty/partial export from being recorded as migrated.
 */
object MigrationStatePolicy {
    fun canMarkVerified(checksumSha256: String?): Boolean =
        checksumSha256?.matches(Regex("^[a-fA-F0-9]{64}$")) == true
}
