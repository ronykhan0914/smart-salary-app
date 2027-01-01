package com.ronykhan.taqwa.feature

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PrayerTimesTest {
    private val dhakaLat = 23.8103
    private val dhakaLon = 90.4125
    private val winterDay: LocalDate = LocalDate.of(2027, 1, 2)

    @Test
    fun `dhaka winter timings are ordered through the day`() {
        val t = PrayerTimes.calculate(winterDay, dhakaLat, dhakaLon,
            method = 1, school = 1)
        val minutes = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha)
            .map { PrayerTimings.minutes(it) }
        assertEquals(minutes.sorted(), minutes)
        assertEquals(minutes.distinct(), minutes)
    }

    @Test
    fun `dhaka winter fajr and maghrib are in plausible ranges`() {
        val t = PrayerTimes.calculate(winterDay, dhakaLat, dhakaLon,
            method = 1, school = 1)
        // জানুয়ারিতে ঢাকায় ফজর প্রায় ০৫:২০, মাগরিব প্রায় ১৭:২৫
        assertTrue(PrayerTimings.minutes(t.fajr) in (5 * 60)..(5 * 60 + 45))
        assertTrue(PrayerTimings.minutes(t.maghrib) in (17 * 60)..(17 * 60 + 50))
        assertTrue(PrayerTimings.minutes(t.dhuhr) in (11 * 60 + 45)..(12 * 60 + 30))
    }

    @Test
    fun `hanafi asr is later than shafi asr`() {
        val hanafi = PrayerTimes.calculate(winterDay, dhakaLat, dhakaLon,
            method = 1, school = 1)
        val shafi = PrayerTimes.calculate(winterDay, dhakaLat, dhakaLon,
            method = 1, school = 0)
        assertTrue(PrayerTimings.minutes(hanafi.asr) >
            PrayerTimings.minutes(shafi.asr))
    }

    @Test
    fun `offset shifts only its prayer`() {
        val base = PrayerTimes.calculate(winterDay, dhakaLat, dhakaLon)
        val shifted = PrayerTimes.calculate(winterDay, dhakaLat, dhakaLon,
            offsets = mapOf("Fajr" to 5))
        assertEquals(PrayerTimings.minutes(base.fajr) + 5,
            PrayerTimings.minutes(shifted.fajr))
        assertEquals(base.dhuhr, shifted.dhuhr)
    }

    @Test
    fun `sehri ends before fajr and iftar is after maghrib`() {
        val t = PrayerTimes.calculate(winterDay, dhakaLat, dhakaLon)
        assertEquals(PrayerTimings.minutes(t.fajr) - 3,
            PrayerTimings.minutes(t.sehriEnd))
        assertEquals(PrayerTimings.minutes(t.maghrib) + 3,
            PrayerTimings.minutes(t.iftar))
    }

    @Test
    fun `byId returns each prayer time`() {
        val t = PrayerTimes.calculate(winterDay, dhakaLat, dhakaLon)
        assertEquals(t.fajr, t.byId("fajr"))
        assertEquals(t.dhuhr, t.byId("dhuhr"))
        assertEquals(t.asr, t.byId("asr"))
        assertEquals(t.maghrib, t.byId("maghrib"))
        assertEquals(t.isha, t.byId("isha"))
    }
}
