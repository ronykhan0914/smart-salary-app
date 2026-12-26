package com.rony.khan.smart.salary.nativepreview.data.remote

import android.content.Context
import com.rony.khan.smart.salary.nativepreview.data.migration.AndroidKeystoreLegacyStorageCipher
import com.rony.khan.smart.salary.nativepreview.data.local.SmartSalaryDatabaseProvider
import com.rony.khan.smart.salary.nativepreview.data.local.DailyAttendanceRepository

/** Single wiring point for the existing Smart Salary API and encrypted user session. */
class NativeApiDependencies(context: Context) {
    val tokenStore = EncryptedSessionTokenStore(
        context = context.applicationContext,
        cipher = AndroidKeystoreLegacyStorageCipher(SESSION_TOKEN_KEY_ALIAS)
    )
    val api: SmartSalaryApi = SmartSalaryApiClient.create(tokenStore)
    val authRepository = AuthRepository(api, tokenStore) { SyncOutboxWorkScheduler.scheduleNow(context.applicationContext) }
    val attendanceRepository = DailyAttendanceRepository(
        dao = SmartSalaryDatabaseProvider.get(context).dailyAttendanceDao(),
        cipher = AndroidKeystoreLegacyStorageCipher(ATTENDANCE_KEY_ALIAS)
    )
    val syncOutboxRepository = SyncOutboxRepository(
        dao = SmartSalaryDatabaseProvider.get(context).syncOutboxDao(),
        api = api,
        cipher = AndroidKeystoreLegacyStorageCipher(SYNC_OUTBOX_KEY_ALIAS)
    )

    private companion object {
        const val SESSION_TOKEN_KEY_ALIAS = "smart_salary_session_token_v1"
        const val SYNC_OUTBOX_KEY_ALIAS = "smart_salary_sync_outbox_v1"
        const val ATTENDANCE_KEY_ALIAS = "smart_salary_attendance_v1"
    }
}
