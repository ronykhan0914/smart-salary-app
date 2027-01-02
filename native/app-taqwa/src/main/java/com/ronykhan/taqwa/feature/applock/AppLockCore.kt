package com.ronykhan.taqwa.feature.applock

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * ঐচ্ছিক অ্যাপ লকের মূল নিরাপত্তা যুক্তি (Android-নির্ভরতা ছাড়া, unit test-যোগ্য)।
 *
 * মালিকের নির্দেশ (2027-01-02): লক বাধ্যতামূলক নয়, স্বাধীন/ঐচ্ছিক —
 * ডিফল্ট বন্ধ, ব্যবহারকারী নিজে চালু করলেই কেবল কাজ করবে।
 *
 * PIN কখনো plain text-এ রাখা হয় না: প্রতিটি PIN-এর জন্য আলাদা random
 * saltসহ PBKDF2-HMAC-SHA256 hash রাখা হয়। PBKDF2 এখানে Mac দিয়ে
 * নিজে বাস্তবায়ন করা হয়েছে, কারণ SecretKeyFactory-র
 * "PBKDF2WithHmacSHA256" API 26+ ছাড়া পাওয়া যায় না (minSdk 24)।
 */
object PinHasher {
    /** hash-এর পুনরাবৃত্তি সংখ্যা — brute-force ধীর করার জন্য। */
    const val ITERATIONS = 120_000
    const val SALT_BYTES = 16
    const val KEY_BYTES = 32
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 8

    fun isValidPin(pin: String): Boolean =
        pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    /** PBKDF2-HMAC-SHA256 (RFC 2898), dkLen = [KEY_BYTES] (একটি block-ই যথেষ্ট)। */
    fun hash(pin: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        require(iterations > 0) { "iterations must be positive" }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(pin.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        // U1 = PRF(password, salt || INT32_BE(1))
        mac.update(salt)
        var u = mac.doFinal(byteArrayOf(0, 0, 0, 1))
        val result = u.copyOf()
        repeat(iterations - 1) {
            u = mac.doFinal(u)
            for (i in result.indices) result[i] = (result[i].toInt() xor u[i].toInt()).toByte()
        }
        return result
    }

    /** ধ্রুব-সময় তুলনা (timing attack রোধে)। */
    fun verify(pin: String, saltHex: String, hashHex: String, iterations: Int): Boolean {
        val salt = fromHex(saltHex) ?: return false
        val expected = fromHex(hashHex) ?: return false
        if (expected.isEmpty()) return false
        return MessageDigest.isEqual(hash(pin, salt, iterations), expected)
    }

    fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    fun fromHex(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        return runCatching {
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}

/**
 * ভুল PIN চেষ্টার সীমা: প্রথম [FREE_ATTEMPTS] বার ভুল হলে শুধু সতর্কবার্তা,
 * তারপর প্রতিবার বিলম্ব দ্বিগুণ হয়ে সর্বোচ্চ [MAX_LOCKOUT_MILLIS] পর্যন্ত।
 * সঠিক PIN দিলেই হিসাব শূন্যে ফেরে।
 */
object AttemptPolicy {
    const val FREE_ATTEMPTS = 5
    const val BASE_LOCKOUT_MILLIS = 30_000L
    const val MAX_LOCKOUT_MILLIS = 15 * 60_000L

    /** [failedCount] বার টানা ভুলের পর কতক্ষণ অপেক্ষা করতে হবে (মিলিসেকেন্ড)। */
    fun lockoutMillis(failedCount: Int): Long {
        if (failedCount < FREE_ATTEMPTS) return 0L
        val exponent = (failedCount - FREE_ATTEMPTS).coerceAtMost(10)
        return (BASE_LOCKOUT_MILLIS shl exponent).coerceAtMost(MAX_LOCKOUT_MILLIS)
    }

    fun remainingMillis(lockoutUntil: Long, now: Long): Long =
        (lockoutUntil - now).coerceAtLeast(0L)
}

/** লক কখন আবার আসবে — ব্যবহারকারীর পছন্দ, সরল চারটি বিকল্প। */
enum class LockTiming(val labelBn: String, val graceMillis: Long) {
    ON_OPEN("অ্যাপ খুললেই", 0L),
    AFTER_1_MIN("পেছনে যাওয়ার ১ মিনিট পর", 60_000L),
    AFTER_5_MIN("পেছনে যাওয়ার ৫ মিনিট পর", 5 * 60_000L),
    AFTER_15_MIN("পেছনে যাওয়ার ১৫ মিনিট পর", 15 * 60_000L)
}

/**
 * পেছনে যাওয়া থেকে ফেরার সময় লক দেখাতে হবে কি না।
 * লক বন্ধ থাকলে কখনোই নয় (ডিফল্ট বন্ধের নিশ্চয়তা)। অ্যাপ চালু থাকা
 * অবস্থায় (foreground) কখনো লক আসে না — নামাজের অ্যালার্ম/নোটিফিকেশন
 * এই পর্দার বাইরে, তাই লকে আটকে যায় না।
 */
fun shouldLockOnReturn(
    enabled: Boolean,
    backgroundedAtMillis: Long,
    nowMillis: Long,
    timing: LockTiming
): Boolean {
    if (!enabled) return false
    if (backgroundedAtMillis <= 0L) return false
    return nowMillis - backgroundedAtMillis >= timing.graceMillis
}
