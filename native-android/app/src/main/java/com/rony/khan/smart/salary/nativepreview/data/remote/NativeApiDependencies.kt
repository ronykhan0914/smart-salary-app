package com.rony.khan.smart.salary.nativepreview.data.remote

import android.content.Context
import com.rony.khan.smart.salary.nativepreview.data.migration.AndroidKeystoreLegacyStorageCipher

/** Single wiring point for the existing Smart Salary API and encrypted user session. */
class NativeApiDependencies(context: Context) {
    val tokenStore = EncryptedSessionTokenStore(
        context = context.applicationContext,
        cipher = AndroidKeystoreLegacyStorageCipher(SESSION_TOKEN_KEY_ALIAS)
    )
    val api: SmartSalaryApi = SmartSalaryApiClient.create(tokenStore)
    val authRepository = AuthRepository(api, tokenStore)

    private companion object {
        const val SESSION_TOKEN_KEY_ALIAS = "smart_salary_session_token_v1"
    }
}
