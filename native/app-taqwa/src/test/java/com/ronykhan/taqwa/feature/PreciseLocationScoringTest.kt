package com.ronykhan.taqwa.feature

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PreciseLocationScoring-এর বিশুদ্ধ হিসাব: gate, score (বয়সের শাস্তি),
 * outlier/mock/নির্ভুলতা-হীন বাদ, মসজিদ hysteresis।
 */
class PreciseLocationScoringTest {
    private val nowMs = 1_800_000_000_000L
    private val nowElapsed = 500_000_000_000L // ns

    private fun fix(
        lat: Double = 23.8103,
        lon: Double = 90.4125,
        accuracy: Float? = 10f,
        ageSeconds: Double = 0.0,
        mock: Boolean = false
    ): PreciseFix = PreciseFix(
        latitude = lat,
        longitude = lon,
        accuracyMeters = accuracy,
        timeMs = nowMs - (ageSeconds * 1000).toLong(),
        elapsedRealtimeNanos = nowElapsed - (ageSeconds * 1_000_000_000).toLong(),
        provider = "gps",
        isMock = mock
    )

    @Test
    fun `gate general - 50 good, 100 warning, above rejected, unknown rejected`() {
        assertEquals(GateVerdict.GOOD,
            PreciseLocationScoring.gate(50f, LocationPurpose.GENERAL))
        assertEquals(GateVerdict.WARNING,
            PreciseLocationScoring.gate(50.1f, LocationPurpose.GENERAL))
        assertEquals(GateVerdict.WARNING,
            PreciseLocationScoring.gate(100f, LocationPurpose.GENERAL))
        assertEquals(GateVerdict.REJECTED_INACCURATE,
            PreciseLocationScoring.gate(100.1f, LocationPurpose.GENERAL))
        assertEquals(GateVerdict.REJECTED_UNKNOWN,
            PreciseLocationScoring.gate(null, LocationPurpose.GENERAL))
        assertEquals(GateVerdict.REJECTED_UNKNOWN,
            PreciseLocationScoring.gate(0f, LocationPurpose.GENERAL))
    }

    @Test
    fun `gate mosque - only 30 or better accepted`() {
        assertEquals(GateVerdict.GOOD,
            PreciseLocationScoring.gate(30f, LocationPurpose.MOSQUE))
        assertEquals(GateVerdict.REJECTED_INACCURATE,
            PreciseLocationScoring.gate(30.1f, LocationPurpose.MOSQUE))
        assertEquals(GateVerdict.REJECTED_UNKNOWN,
            PreciseLocationScoring.gate(null, LocationPurpose.MOSQUE))
    }

    @Test
    fun `score penalizes age so fresher slightly worse fix can win`() {
        val oldAccurate = fix(accuracy = 8f, ageSeconds = 20.0)
        val fresh = fix(accuracy = 15f, ageSeconds = 0.0)
        assertTrue(
            PreciseLocationScoring.score(fresh, nowMs, nowElapsed) <
                PreciseLocationScoring.score(oldAccurate, nowMs, nowElapsed)
        )
        val best = PreciseLocationScoring.selectBest(
            listOf(oldAccurate, fresh), nowMs, nowElapsed
        )
        assertEquals(fresh, best)
    }

    @Test
    fun `mock, unknown accuracy and stale fixes are excluded`() {
        val mock = fix(accuracy = 3f, mock = true)
        val unknown = fix(accuracy = null)
        val stale = fix(accuracy = 5f, ageSeconds = 120.0)
        val good = fix(accuracy = 40f)
        assertEquals(
            good,
            PreciseLocationScoring.selectBest(
                listOf(mock, unknown, stale, good), nowMs, nowElapsed
            )
        )
        assertNull(
            PreciseLocationScoring.selectBest(
                listOf(mock, unknown, stale), nowMs, nowElapsed
            )
        )
    }

    @Test
    fun `far outlier is rejected even with best claimed accuracy`() {
        val cluster = listOf(
            fix(lat = 23.81030, lon = 90.41250, accuracy = 12f),
            fix(lat = 23.81035, lon = 90.41255, accuracy = 15f),
            fix(lat = 23.81025, lon = 90.41245, accuracy = 18f)
        )
        // প্রায় ৫ কিমি দূরের ভুল পাঠ, দাবি করা নির্ভুলতা সবচেয়ে ভালো।
        val outlier = fix(lat = 23.85530, lon = 90.41250, accuracy = 4f)
        val best = PreciseLocationScoring.selectBest(
            cluster + outlier, nowMs, nowElapsed
        )
        assertEquals(cluster[0], best)
    }

    @Test
    fun `two far apart fixes fall back to better score`() {
        val a = fix(lat = 23.8103, lon = 90.4125, accuracy = 10f)
        val b = fix(lat = 23.9103, lon = 90.4125, accuracy = 60f)
        assertEquals(
            a,
            PreciseLocationScoring.selectBest(listOf(a, b), nowMs, nowElapsed)
        )
    }

    @Test
    fun `mosque hysteresis keeps previous state inside band`() {
        // radius 100, নির্ভুলতা 30: বাহির সীমা 130।
        assertEquals(true, PreciseLocationScoring.mosqueInside(
            95.0, 100, 30f, false, wasInside = false))
        assertEquals(true, PreciseLocationScoring.mosqueInside(
            120.0, 100, 30f, false, wasInside = true))
        assertEquals(false, PreciseLocationScoring.mosqueInside(
            120.0, 100, 30f, false, wasInside = false))
        assertEquals(false, PreciseLocationScoring.mosqueInside(
            131.0, 100, 30f, false, wasInside = true))
    }

    @Test
    fun `mosque gate blocks unknown, mock and coarse fixes`() {
        assertNull(PreciseLocationScoring.mosqueInside(
            10.0, 100, null, false, wasInside = false))
        assertNull(PreciseLocationScoring.mosqueInside(
            10.0, 100, 10f, true, wasInside = false))
        assertNull(PreciseLocationScoring.mosqueInside(
            10.0, 100, 80f, false, wasInside = false))
    }
}
