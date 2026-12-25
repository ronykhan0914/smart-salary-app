package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.taqwa.Hijri
import com.ronykhan.smart.salary.taqwa.PrayerTimes
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * ধাপ ৫ unit test — প্রত্যাশিত মান Python ও বর্তমান অ্যাপের মূল JS
 * (nmOfflinePrayerTimings / nmQiblaBearing) দুটোতেই চালিয়ে যাচাই করা।
 * Build NOT RUN (Java নেই) — test ফাইল তৈরি, চালানো হয়নি।
 */
class Stage5Test {
    @Test fun dhakaHanafi() {
        val t = PrayerTimes.calculate(LocalDate.of(2026, 12, 25), 23.8103, 90.4125, 1, 1)
        assertEquals("05:17", t.fajr); assertEquals("06:38", t.sunrise)
        assertEquals("11:59", t.dhuhr); assertEquals("15:42", t.asr)
        assertEquals("17:18", t.maghrib); assertEquals("18:39", t.isha)
        assertEquals("05:14", t.sehriEnd); assertEquals("17:21", t.iftar)
    }
    @Test fun dhakaShafiiAsr() {
        val t = PrayerTimes.calculate(LocalDate.of(2026, 12, 25), 23.8103, 90.4125, 1, 0)
        assertEquals("14:58", t.asr)
    }
    @Test fun chattogramSummer() {
        val t = PrayerTimes.calculate(LocalDate.of(2026, 6, 21), 22.3569, 91.7832, 1, 1)
        assertEquals("03:43", t.fajr); assertEquals("16:34", t.asr)
        assertEquals("18:40", t.maghrib); assertEquals("20:06", t.isha)
    }
    @Test fun offsetApplied() {
        val t = PrayerTimes.calculate(LocalDate.of(2026, 12, 25), 23.8103, 90.4125, 1, 1,
            mapOf("Fajr" to 5, "Isha" to -15))
        assertEquals("05:22", t.fajr); assertEquals("18:24", t.isha)
        assertEquals("06:38", t.sunrise) // সূর্যোদয়ে offset প্রযোজ্য নয়
    }
    @Test fun qibla() {
        assertEquals(277.57, PrayerTimes.qiblaBearing(23.8103, 90.4125), 0.01)
        assertEquals(279.26, PrayerTimes.qiblaBearing(22.3569, 91.7832), 0.01)
    }
    @Test fun hijri() {
        // বর্তমান অ্যাপের বাংলাদেশি anchor: 2026-12-11 = ১ রজব ১৪৪৮
        val h = Hijri.fromGregorian(LocalDate.of(2026, 12, 25))
        assertEquals(1448, h.year); assertEquals(7, h.month); assertEquals(15, h.day)
    }
}
