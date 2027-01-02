package com.ronykhan.taqwa.feature

import com.ronykhan.taqwa.feature.applock.AttemptPolicy
import com.ronykhan.taqwa.feature.applock.LockTiming
import com.ronykhan.taqwa.feature.applock.PinHasher
import com.ronykhan.taqwa.feature.applock.shouldLockOnReturn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ঐচ্ছিক অ্যাপ লক: PIN hash, ভুল চেষ্টার বিলম্ব ও লকের সময়ের যুক্তি। */
class AppLockCoreTest {

    @Test
    fun pbkdf2MatchesKnownVector() {
        // PBKDF2-HMAC-SHA256("password", "salt", 1) — পরিচিত test vector
        val hash = PinHasher.hash("password", "salt".toByteArray(), iterations = 1)
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            PinHasher.toHex(hash)
        )
        val hash4096 = PinHasher.hash("password", "salt".toByteArray(), iterations = 4096)
        assertEquals(
            "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a",
            PinHasher.toHex(hash4096)
        )
    }

    @Test
    fun verifyAcceptsRightPinAndRejectsWrongPin() {
        val salt = PinHasher.newSalt()
        val stored = PinHasher.toHex(PinHasher.hash("2580", salt, iterations = 1000))
        assertTrue(PinHasher.verify("2580", PinHasher.toHex(salt), stored, 1000))
        assertFalse(PinHasher.verify("2581", PinHasher.toHex(salt), stored, 1000))
        assertFalse(PinHasher.verify("2580", "zz", stored, 1000))
        assertFalse(PinHasher.verify("2580", PinHasher.toHex(salt), "", 1000))
    }

    @Test
    fun samePinWithDifferentSaltGivesDifferentHash() {
        val a = PinHasher.hash("1234", ByteArray(16) { 1 }, iterations = 100)
        val b = PinHasher.hash("1234", ByteArray(16) { 2 }, iterations = 100)
        assertFalse(PinHasher.toHex(a) == PinHasher.toHex(b))
    }

    @Test
    fun pinLengthAndDigitsValidated() {
        assertTrue(PinHasher.isValidPin("1234"))
        assertTrue(PinHasher.isValidPin("12345678"))
        assertFalse(PinHasher.isValidPin("123"))
        assertFalse(PinHasher.isValidPin("123456789"))
        assertFalse(PinHasher.isValidPin("12a4"))
        assertFalse(PinHasher.isValidPin(""))
    }

    @Test
    fun lockoutStartsAfterFreeAttemptsAndCaps() {
        assertEquals(0L, AttemptPolicy.lockoutMillis(0))
        assertEquals(0L, AttemptPolicy.lockoutMillis(4))
        assertEquals(30_000L, AttemptPolicy.lockoutMillis(5))
        assertEquals(60_000L, AttemptPolicy.lockoutMillis(6))
        assertEquals(120_000L, AttemptPolicy.lockoutMillis(7))
        assertEquals(AttemptPolicy.MAX_LOCKOUT_MILLIS, AttemptPolicy.lockoutMillis(50))
    }

    @Test
    fun disabledLockNeverLocks() {
        // ডিফল্ট বন্ধ: চালু না করলে কোনো অবস্থাতেই লক পর্দা নয়।
        assertFalse(shouldLockOnReturn(false, 1_000L, 9_999_999L, LockTiming.ON_OPEN))
        assertFalse(shouldLockOnReturn(false, 1_000L, 9_999_999L, LockTiming.AFTER_15_MIN))
    }

    @Test
    fun lockTimingGraceRespected() {
        val backgroundedAt = 100_000L
        assertTrue(
            shouldLockOnReturn(true, backgroundedAt, backgroundedAt, LockTiming.ON_OPEN)
        )
        assertFalse(
            shouldLockOnReturn(
                true, backgroundedAt, backgroundedAt + 59_000L, LockTiming.AFTER_1_MIN
            )
        )
        assertTrue(
            shouldLockOnReturn(
                true, backgroundedAt, backgroundedAt + 60_000L, LockTiming.AFTER_1_MIN
            )
        )
        assertFalse(
            shouldLockOnReturn(
                true, backgroundedAt, backgroundedAt + 4 * 60_000L, LockTiming.AFTER_5_MIN
            )
        )
        assertTrue(
            shouldLockOnReturn(
                true, backgroundedAt, backgroundedAt + 15 * 60_000L, LockTiming.AFTER_15_MIN
            )
        )
        // পেছনে যাওয়ার রেকর্ড না থাকলে (প্রথম চালু) এই পথে লক নয়।
        assertFalse(shouldLockOnReturn(true, 0L, backgroundedAt, LockTiming.ON_OPEN))
    }
}
