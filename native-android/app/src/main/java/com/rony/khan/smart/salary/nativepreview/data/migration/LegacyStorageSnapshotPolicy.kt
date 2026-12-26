package com.rony.khan.smart.salary.nativepreview.data.migration

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class LegacyStorageValue(val key: String, val value: String)
data class PreparedLegacySnapshot(val entries: List<LegacyStorageValue>, val checksumSha256: String, val totalUtf8Bytes: Long)

object LegacyStorageSnapshotPolicy {
    const val MAX_ENTRIES = 100_000
    const val MAX_KEY_UTF8_BYTES = 512
    const val MAX_VALUE_UTF8_BYTES = 8 * 1024 * 1024
    const val MAX_TOTAL_UTF8_BYTES = 32L * 1024L * 1024L

    fun prepare(input: List<LegacyStorageValue>): PreparedLegacySnapshot {
        require(input.isNotEmpty()) { "Legacy snapshot is empty; refusing to mark migration verified." }
        require(input.size <= MAX_ENTRIES) { "Legacy snapshot contains too many entries." }
        val ordered = input.sortedBy { it.key }
        require(ordered.all { it.key.isNotBlank() }) { "Legacy storage contains an empty key." }
        require(ordered.map { it.key }.distinct().size == ordered.size) { "Legacy snapshot contains duplicate storage keys." }

        var total = 0L
        ordered.forEach { entry ->
            val keyBytes = entry.key.toByteArray(StandardCharsets.UTF_8)
            val valueBytes = entry.value.toByteArray(StandardCharsets.UTF_8)
            require(keyBytes.size <= MAX_KEY_UTF8_BYTES) { "Legacy storage key exceeds the safe limit." }
            require(valueBytes.size <= MAX_VALUE_UTF8_BYTES) { "A legacy storage value exceeds the safe limit." }
            total += keyBytes.size.toLong() + valueBytes.size.toLong()
            require(total <= MAX_TOTAL_UTF8_BYTES) { "Legacy snapshot exceeds the safe import limit." }
        }

        val digest = MessageDigest.getInstance("SHA-256")
        ordered.forEach { entry ->
            val keyBytes = entry.key.toByteArray(StandardCharsets.UTF_8)
            val valueBytes = entry.value.toByteArray(StandardCharsets.UTF_8)
            digest.update(ByteBuffer.allocate(4).putInt(keyBytes.size).array())
            digest.update(keyBytes)
            digest.update(ByteBuffer.allocate(4).putInt(valueBytes.size).array())
            digest.update(valueBytes)
        }
        val checksum = digest.digest().joinToString("") { "%02x".format(it) }
        return PreparedLegacySnapshot(ordered, checksum, total)
    }

    fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
