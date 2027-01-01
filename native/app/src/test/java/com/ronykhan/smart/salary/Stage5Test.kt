package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.taqwa.Hijri
import com.ronykhan.smart.salary.taqwa.PrayerAlarmRules
import com.ronykhan.smart.salary.taqwa.PrayerTimes
import com.ronykhan.smart.salary.taqwa.TaqwaStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    @Test fun fixedDhuhrAndJumuahAlarm() {
        // 2027-01-01 শুক্রবার, 2027-01-02 শনিবার (Asia/Dhaka তারিখ)
        val friday = LocalDate.of(2027, 1, 1)
        val saturday = LocalDate.of(2027, 1, 2)
        assertEquals(12 * 60 + 30, PrayerAlarmRules.fixedDhuhrMinutes(friday))
        assertEquals(12 * 60 + 45, PrayerAlarmRules.fixedDhuhrMinutes(saturday))
        // যোহরে manual/delay প্রযোজ্য নয় (মূল scheduler হুবহু)
        assertEquals(12 * 60 + 30, PrayerAlarmRules.waqtMinutes(
            "dhuhr", friday, "11:59", true, "13:00", 15))
        assertEquals("জুম্মা নামাজের অ্যালার্ম",
            PrayerAlarmRules.title("dhuhr", "waqt", friday))
        assertEquals("জুম্মার নামাজের সময় হয়েছে।",
            PrayerAlarmRules.body("dhuhr", "waqt", friday))
        assertEquals("যোহর নামাজের ওয়াক্ত",
            PrayerAlarmRules.title("dhuhr", "waqt", saturday))
    }

    @Test fun waqtAlarmDelayAndManual() {
        val day = LocalDate.of(2027, 1, 2)
        // ডিফল্ট ব্যবধান ৫ মিনিট; সীমা 0..15
        assertEquals(5 * 60 + 22, PrayerAlarmRules.waqtMinutes(
            "fajr", day, "05:17", false, "", 5))
        assertEquals(5 * 60 + 32, PrayerAlarmRules.waqtMinutes(
            "fajr", day, "05:17", false, "", 99))
        assertEquals(5 * 60 + 17, PrayerAlarmRules.waqtMinutes(
            "fajr", day, "05:17", false, "", -3))
        // বৈধ manual সময় জেতে; অবৈধ হলে স্বয়ংক্রিয়
        assertEquals(4 * 60 + 45, PrayerAlarmRules.waqtMinutes(
            "fajr", day, "05:17", true, "04:45", 5))
        assertEquals(5 * 60 + 22, PrayerAlarmRules.waqtMinutes(
            "fajr", day, "05:17", true, "25:99", 5))
        assertEquals("ইশা জামাত", PrayerAlarmRules.title("isha", "jamaat", day))
        assertEquals("ইশা নামাজের জামাতের সময় হয়েছে।",
            PrayerAlarmRules.body("isha", "jamaat", day))
    }

    @Test fun alarmChannelDefaults() {
        assertEquals("smart_salary_prayer_alarm_channel_v3",
            PrayerAlarmRules.channelId(""))
        val custom = PrayerAlarmRules.channelId("content://media/alarm/1")
        assertTrue(custom.startsWith("smart_salary_prayer_alarm_channel_v3_"))
        assertEquals(custom,
            PrayerAlarmRules.channelId("content://media/alarm/1"))
    }

    @Test fun villageSuggestions() {
        val names = listOf("চরপাড়া", "চরভদ্রাসন", "নতুন চর", "চরপাড়া", "")
        assertEquals(listOf("চরপাড়া", "চরভদ্রাসন", "নতুন চর"),
            TaqwaStore.filterVillageSuggestions(names, ""))
        assertEquals(listOf("চরভদ্রাসন", "নতুন চর"),
            TaqwaStore.filterVillageSuggestions(names, "চর").filter {
                it != "চরপাড়া" })
        // হুবহু মিল সাজেশনে থাকে না
        assertFalse(TaqwaStore.filterVillageSuggestions(names, "চরপাড়া")
            .contains("চরপাড়া"))
    }

    @Test fun hijri() {
        // বর্তমান অ্যাপের বাংলাদেশি anchor: 2026-12-11 = ১ রজব ১৪৪৮
        val h = Hijri.fromGregorian(LocalDate.of(2026, 12, 25))
        assertEquals(1448, h.year); assertEquals(7, h.month); assertEquals(15, h.day)
        assertTrue(h.moonSightingAnchored)
    }

    @Test fun hijriAnchorWindow() {
        // মূল anchor: 2026-12-11 = ১ রজব ১৪৪৮, ৩০ দিন পর্যন্ত
        val first = Hijri.fromGregorian(LocalDate.of(2026, 12, 11))
        assertEquals(1, first.day); assertEquals(7, first.month)
        assertTrue(first.moonSightingAnchored)
        val last = Hijri.fromGregorian(LocalDate.of(2027, 1, 9))
        assertEquals(30, last.day); assertTrue(last.moonSightingAnchored)
        // anchor-এর বাইরে উম্মুল কুরা (মূল অ্যাপ হুবহু): ২ শাবান ১৪৪৮
        val outside = Hijri.fromGregorian(LocalDate.of(2027, 1, 10))
        assertFalse(outside.moonSightingAnchored)
        assertEquals(8, outside.month); assertEquals(2, outside.day)
    }
}
