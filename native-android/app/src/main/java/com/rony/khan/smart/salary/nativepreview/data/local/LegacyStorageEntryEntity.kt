package com.rony.khan.smart.salary.nativepreview.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Encrypted staging copy of one origin-scoped legacy WebView localStorage entry. */
@Entity(tableName = "legacy_storage_entries")
data class LegacyStorageEntryEntity(
    @PrimaryKey val storageKey: String,
    val encryptedValueBase64: String,
    val ivBase64: String,
    val valueSha256: String,
    val valueLength: Long,
    val importedAtEpochMillis: Long
)
