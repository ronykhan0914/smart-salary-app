package com.ronykhan.taqwa.feature.applock

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** PIN যাচাইয়ের ফল। */
enum class PinVerifyResult { SUCCESS, WRONG, LOCKED_OUT }

/**
 * ঐচ্ছিক অ্যাপ লকের সংরক্ষণ — আলাদা SharedPreferences ফাইলে
 * ([PREFS_NAME]), যাতে ব্যাকআপ/পুনরুদ্ধারে লকের তথ্য কখনো না যায়
 * (AndroidManifest-এ backup থেকে এই ফাইল বাদ দেওয়া আছে)।
 *
 * ডিফল্ট: লক বন্ধ। ব্যবহারকারী নিজে PIN দিয়ে চালু না করলে
 * [enabled] false-ই থাকে এবং লক পর্দা কখনো আসে না।
 * PIN plain text-এ থাকে না — শুধু salt + PBKDF2 hash ([PinHasher])।
 */
class AppLockStore private constructor(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, false))
        private set
    var biometricEnabled by mutableStateOf(prefs.getBoolean(KEY_BIOMETRIC, false))
        private set
    var timing by mutableStateOf(readTiming())
        private set

    private fun readTiming(): LockTiming = runCatching {
        LockTiming.valueOf(prefs.getString(KEY_TIMING, LockTiming.ON_OPEN.name) ?: "")
    }.getOrDefault(LockTiming.ON_OPEN)

    /** অন্য instance/প্রসেস থেকে বদল হয়ে থাকলে prefs থেকে আবার পড়া। */
    fun refresh() {
        enabled = prefs.getBoolean(KEY_ENABLED, false)
        biometricEnabled = prefs.getBoolean(KEY_BIOMETRIC, false)
        timing = readTiming()
    }

    /** PIN সেট করে লক চালু করা (প্রথমবার চালু অথবা PIN বদল — দুটোতেই)। */
    fun setPin(pin: String): Boolean {
        if (!PinHasher.isValidPin(pin)) return false
        val salt = PinHasher.newSalt()
        prefs.edit()
            .putString(KEY_SALT, PinHasher.toHex(salt))
            .putString(KEY_HASH, PinHasher.toHex(PinHasher.hash(pin, salt)))
            .putInt(KEY_ITERATIONS, PinHasher.ITERATIONS)
            .putBoolean(KEY_ENABLED, true)
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
        enabled = true
        return true
    }

    /**
     * PIN যাচাই। ভুল হলে হিসাব বাড়ে ও [AttemptPolicy] অনুযায়ী বিলম্ব
     * বসে; বিলম্ব চলাকালে সঠিক PIN দিলেও [PinVerifyResult.LOCKED_OUT]।
     */
    fun verifyPin(pin: String, nowMillis: Long = System.currentTimeMillis()): PinVerifyResult {
        if (!enabled) return PinVerifyResult.SUCCESS
        if (lockoutRemainingMillis(nowMillis) > 0L) return PinVerifyResult.LOCKED_OUT
        val saltHex = prefs.getString(KEY_SALT, "") ?: ""
        val hashHex = prefs.getString(KEY_HASH, "") ?: ""
        val iterations = prefs.getInt(KEY_ITERATIONS, PinHasher.ITERATIONS)
        return if (PinHasher.verify(pin, saltHex, hashHex, iterations)) {
            prefs.edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCKOUT_UNTIL, 0L).apply()
            PinVerifyResult.SUCCESS
        } else {
            val failed = prefs.getInt(KEY_FAILED, 0) + 1
            val lockout = AttemptPolicy.lockoutMillis(failed)
            prefs.edit()
                .putInt(KEY_FAILED, failed)
                .putLong(KEY_LOCKOUT_UNTIL, if (lockout > 0) nowMillis + lockout else 0L)
                .apply()
            if (lockout > 0) PinVerifyResult.LOCKED_OUT else PinVerifyResult.WRONG
        }
    }

    fun failedAttempts(): Int = prefs.getInt(KEY_FAILED, 0)

    fun lockoutRemainingMillis(nowMillis: Long = System.currentTimeMillis()): Long =
        AttemptPolicy.remainingMillis(prefs.getLong(KEY_LOCKOUT_UNTIL, 0L), nowMillis)

    /** বায়োমেট্রিক সফল হলে ভুল-চেষ্টার হিসাব শূন্য (PIN-এর মতোই)। */
    fun onBiometricSuccess() {
        prefs.edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCKOUT_UNTIL, 0L).apply()
    }

    fun setBiometricEnabled(on: Boolean) {
        biometricEnabled = on
        prefs.edit().putBoolean(KEY_BIOMETRIC, on).apply()
    }

    fun setTiming(value: LockTiming) {
        timing = value
        prefs.edit().putString(KEY_TIMING, value.name).apply()
    }

    /** লক সম্পূর্ণ বন্ধ — hash/saltসহ সব লক-তথ্য মুছে যায়। */
    fun disable() {
        prefs.edit().clear().apply()
        enabled = false
        biometricEnabled = false
        timing = LockTiming.ON_OPEN
    }

    companion object {
        const val PREFS_NAME = "taqwa_app_lock"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_BIOMETRIC = "biometric_enabled"
        private const val KEY_TIMING = "timing"
        private const val KEY_SALT = "pin_salt_hex"
        private const val KEY_HASH = "pin_hash_hex"
        private const val KEY_ITERATIONS = "pin_iterations"
        private const val KEY_FAILED = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until_millis"

        @Volatile
        private var instance: AppLockStore? = null

        fun getInstance(context: Context): AppLockStore =
            instance ?: synchronized(this) {
                instance ?: AppLockStore(context).also { instance = it }
            }
    }
}
