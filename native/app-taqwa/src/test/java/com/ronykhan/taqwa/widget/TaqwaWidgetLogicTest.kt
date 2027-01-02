package com.ronykhan.taqwa.widget

import com.ronykhan.taqwa.feature.PrayerTimings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class TaqwaWidgetLogicTest {

    // ঢাকার শীতের দিনের মতো নির্দিষ্ট সময় (হিসাব পরীক্ষার জন্য স্থির)।
    private val today = PrayerTimings(
        fajr = "05:20", sunrise = "06:41", dhuhr = "12:05",
        asr = "15:42", maghrib = "17:25", sunset = "17:25", isha = "18:46"
    )
    private val tomorrowFajr = "05:21"

    private fun at(hour: Int, minute: Int, second: Int = 0) =
        TaqwaWidgetLogic.snapshot(
            today, tomorrowFajr, LocalDateTime.of(2027, 1, 2, hour, minute, second)
        )

    @Test
    fun `waqt ranges follow existing windows and isha ends at tomorrow fajr`() {
        val waqts = TaqwaWidgetLogic.waqts(today, tomorrowFajr)
        assertEquals(listOf("fajr", "dhuhr", "asr", "maghrib", "isha"),
            waqts.map { it.id })
        assertEquals("06:41", waqts[0].end)
        assertEquals("15:42", waqts[1].end)
        assertEquals("17:25", waqts[2].end)
        assertEquals("18:46", waqts[3].end)
        assertEquals("05:21", waqts[4].end)
    }

    @Test
    fun `fajr is current before sunrise with remaining time`() {
        val s = at(5, 50)
        assertEquals("fajr", s.currentId)
        assertEquals(51, s.remainingMinutes)
        assertTrue(s.headline.startsWith("ফজর চলমান"))
    }

    @Test
    fun `between sunrise and dhuhr no waqt is current, dhuhr is next`() {
        val s = at(9, 0)
        assertNull(s.currentId)
        assertEquals(185, s.remainingMinutes)
        assertTrue(s.headline.startsWith("যোহর শুরু হতে বাকি"))
    }

    @Test
    fun `before fajr previous isha is running until fajr`() {
        val s = at(4, 20)
        assertNull(s.currentId)
        assertEquals(60, s.remainingMinutes)
        assertTrue(s.headline.startsWith("এশা চলমান · ফজর শুরু হতে বাকি"))
    }

    @Test
    fun `exactly at maghrib start maghrib becomes current`() {
        val s = at(17, 25)
        assertEquals("maghrib", s.currentId)
        assertEquals(81, s.remainingMinutes)
    }

    @Test
    fun `after isha remaining runs to tomorrow fajr across midnight`() {
        val s = at(23, 21)
        assertEquals("isha", s.currentId)
        assertEquals(360, s.remainingMinutes)
        assertTrue(s.headline.contains("৬ ঘণ্টা"))
    }

    @Test
    fun `remaining minutes round up so zero is never shown`() {
        val s = at(15, 41, 30)
        assertEquals("dhuhr", s.currentId)
        assertEquals(1, s.remainingMinutes)
    }

    @Test
    fun `remaining format uses bengali digits`() {
        assertEquals("৪৫ মিনিট", TaqwaWidgetLogic.formatRemaining(45))
        assertEquals("২ ঘণ্টা", TaqwaWidgetLogic.formatRemaining(120))
        assertEquals("২ ঘণ্টা ১৫ মিনিট", TaqwaWidgetLogic.formatRemaining(135))
        assertEquals("১ মিনিট", TaqwaWidgetLogic.formatRemaining(0))
    }

    @Test
    fun `next tick lands just after the next minute boundary`() {
        val delay = TaqwaWidgetLogic.millisUntilNextMinute(
            LocalDateTime.of(2027, 1, 2, 10, 30, 20)
        )
        assertEquals(41_000L, delay)
        val onBoundary = TaqwaWidgetLogic.millisUntilNextMinute(
            LocalDateTime.of(2027, 1, 2, 10, 30, 0)
        )
        assertTrue(onBoundary in 60_000L..61_000L)
    }

    @Test
    fun `weekday and day length are exact`() {
        // 2027-01-02 শনিবার।
        assertEquals("শনিবার",
            TaqwaWidgetLogic.weekdayBn(LocalDate.of(2027, 1, 2)))
        assertEquals("রবিবার",
            TaqwaWidgetLogic.weekdayBn(LocalDate.of(2027, 1, 3)))
        // সূর্যোদয় ০৬:৪১ থেকে সূর্যাস্ত ১৭:২৫ = ১০ ঘণ্টা ৪৪ মিনিট।
        assertEquals("১০ ঘণ্টা ৪৪ মিনিট",
            TaqwaWidgetLogic.dayLength("06:41", "17:25"))
    }
}
