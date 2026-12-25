package com.rony.khan.smart.salary.nativepreview.data.migration

data class EncryptedLegacyValue(val ciphertextBase64: String, val ivBase64: String)

interface LegacyStorageCipher {
    fun encrypt(plaintext: String): EncryptedLegacyValue
    fun decrypt(ciphertextBase64: String, ivBase64: String): String
}
