package com.ronykhan.taqwa.feature

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HijriTest {
    @Test
    fun `bangladesh anchor start is 1 rajab 1448`() {
        val h = Hijri.fromGregorian(LocalDate.of(2026, 12, 11))
        assertEquals(1448, h.year)
        assertEquals(7, h.month)
        assertEquals(1, h.day)
        assertEquals("রজব", h.monthName)
        assertTrue(h.moonSightingAnchored)
    }

    @Test
    fun `anchor month runs 30 days`() {
        val last = Hijri.fromGregorian(LocalDate.of(2027, 1, 9))
        assertEquals(1448, last.year)
        assertEquals(7, last.month)
        assertEquals(30, last.day)
        assertTrue(last.moonSightingAnchored)
        // anchor শেষের পরের দিন আর anchored নয়
        val after = Hijri.fromGregorian(LocalDate.of(2027, 1, 10))
        assertFalse(after.moonSightingAnchored)
    }

    @Test
    fun `anchor converts back to gregorian`() {
        assertEquals(LocalDate.of(2026, 12, 11), Hijri.toGregorian(1448, 7, 1))
        assertEquals(LocalDate.of(2027, 1, 9), Hijri.toGregorian(1448, 7, 30))
    }

    @Test
    fun `ramadan round trip keeps month 9`() {
        val firstRamadan = Hijri.toGregorian(1448, 9, 1)
        val back = Hijri.fromGregorian(firstRamadan)
        assertEquals(1448, back.year)
        assertEquals(9, back.month)
        assertEquals(1, back.day)
        assertTrue(back.isRamadan)
        assertTrue(TaqwaCalendar.isRamadanDate(firstRamadan))
    }

    @Test
    fun `hijri label contains month name and year`() {
        val label = TaqwaCalendar.hijriLabel(LocalDate.of(2026, 12, 11))
        assertTrue(label.contains("রজব"))
    }
}
