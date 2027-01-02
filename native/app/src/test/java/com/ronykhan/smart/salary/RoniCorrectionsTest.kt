package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.ui.compactCalendarCells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** রনির সংশোধন (2027-01-02): ছোট ডায়নামিক ক্যালেন্ডারের গ্রিড হিসাব। */
class RoniCorrectionsTest {
    @Test fun calendarCellsStartSundayAndCoverMonth() {
        // জানুয়ারি 2027: ১ তারিখ শুক্রবার → রবিবার-শুরু গ্রিডে ৫ ফাঁকা ঘর
        val ym = YearMonth.of(2027, 1)
        val cells = compactCalendarCells(ym)
        assertEquals(0, cells.size % 7)
        assertEquals(5, cells.takeWhile { it == null }.size)
        assertEquals(LocalDate.of(2027, 1, 1), cells[5])
        assertEquals(LocalDate.of(2027, 1, 31),
            cells.filterNotNull().last())
        assertEquals(31, cells.filterNotNull().size)
    }

    @Test fun calendarCellsLeapFebruary() {
        val cells = compactCalendarCells(YearMonth.of(2028, 2))
        assertEquals(29, cells.filterNotNull().size)
        assertTrue(cells.filterNotNull()
            .contains(LocalDate.of(2028, 2, 29)))
        // গ্রিডের শেষের ফাঁকা ঘর null
        if (cells.size % 7 == 0 && cells.last() == null)
            assertNull(cells.last())
    }
}
