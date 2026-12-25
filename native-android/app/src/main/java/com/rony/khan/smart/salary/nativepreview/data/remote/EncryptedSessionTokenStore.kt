package com.rony.khan.smart.salary.nativepreview.data.remote

import android.content.Context
import com.rony.khan.smart.salary.nativepreview.data.migration.LegacyStorageCipher

interface AccessTokenProvider {
    fun currentToken(): String?
}

interface SessionTokenStore : AccessTokenProvider {
    fun save(userId: Long, token: String)
    fun clearActiveSession()
}

class EncryptedSessionTokenStore(
    context: Context,
    private val cipher: LegacyStorageCipher
) : SessionTokenStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun save(userId: Long, token: String) {
        require(userId > 0L) { "Server user ID is invalid." }
        require(token.isNotBlank() && token.length <= MAX_TOKEN_LENGTH) { "Access token is invalid." }
        val encrypted = cipher.encrypt(token)
        val saved = preferences.edit()
            .putString(ACTIVE_USER_ID, userId.toString())
            .putString(tokenCipherKey(userId), encrypted.ciphertextBase64)
            .putString(tokenIvKey(userId), encrypted.ivBase64)
            .commit()
        check(saved) { "Encrypted access token could not be persisted." }
    }

    override fun currentToken(): String? {
        val userId = preferences.getString(ACTIVE_USER_ID, null)?.toLongOrNull() ?: return null
        val ciphertext = preferences.getString(tokenCipherKey(userId), null) ?: return null
        val iv = preferences.getString(tokenIvKey(userId), null) ?: return null
        return runCatching { cipher.decrypt(ciphertext, iv) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    fun activeUserId(): Long? =
        preferences.getString(ACTIVE_USER_ID, null)?.toLongOrNull()

    @Synchronized
    override fun clearActiveSession() {
        val userId = activeUserId()
        val editor = preferences.edit().remove(ACTIVE_USER_ID)
        if (userId != null) {
            editor.remove(tokenCipherKey(userId)).remove(tokenIvKey(userId))
        }
        check(editor.commit()) { "Encrypted session could not be cleared." }
    }

    private fun tokenCipherKey(userId: Long) = "access_token_cipher_$userId"
    private fun tokenIvKey(userId: Long) = "access_token_iv_$userId"

    private companion object {
        const val PREFERENCES_NAME = "smart_salary_native_secure_session"
        const val ACTIVE_USER_ID = "active_user_id"
        const val MAX_TOKEN_LENGTH = 16_384
    }
}
