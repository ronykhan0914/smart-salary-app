package com.ronykhan.taqwa.feature

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaTest {
    @Test
    fun `qibla from dhaka points west-northwest about 277_6 degrees`() {
        val bearing = PrayerTimes.qiblaBearing(23.8103, 90.4125)
        assertEquals(277.57, bearing, 0.5)
    }

    @Test
    fun `qibla from chattogram is about 279_3 degrees`() {
        val bearing = PrayerTimes.qiblaBearing(22.3569, 91.7832)
        assertEquals(279.26, bearing, 0.5)
    }

    @Test
    fun `makkah distance from dhaka is about 5172 km`() {
        val km = PrayerTimes.makkahDistanceKm(23.8103, 90.4125)
        assertEquals(5172.0, km, 30.0)
    }

    @Test
    fun `bearing is always normalized to 0 until 360`() {
        val places = listOf(
            23.8103 to 90.4125,   // ঢাকা
            51.5074 to -0.1278,   // লন্ডন
            -33.8688 to 151.2093, // সিডনি
            40.7128 to -74.0060   // নিউইয়র্ক
        )
        for ((lat, lon) in places) {
            val bearing = PrayerTimes.qiblaBearing(lat, lon)
            assertTrue(bearing >= 0.0 && bearing < 360.0)
        }
    }
}
