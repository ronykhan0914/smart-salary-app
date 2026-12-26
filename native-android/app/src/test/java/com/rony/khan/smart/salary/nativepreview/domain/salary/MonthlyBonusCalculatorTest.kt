package com.rony.khan.smart.salary.nativepreview.domain.salary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyBonusCalculatorTest {
    @Test fun incompleteMonthDoesNotAwardAttendanceOrShiftOrFestivalBonus() {
        val result = MonthlyBonusCalculator.calculate(
            2026, 12,
            listOf(DailyEntry("2026-12-01", "কাজ", 0.0, "General")),
            MonthlyBonusSettings(500.0, 300.0, "১২", 1000.0)
        )
        assertFalse(result.isComplete)
        assertEquals(0.0, result.attendanceBonus, 0.0)
        assertEquals(0.0, result.shiftBonus, 0.0)
        assertEquals(0.0, result.festivalBonus, 0.0)
    }

    @Test fun completeMonthAwardsAttendanceWhenNoAbsenceAndAtMostOneLeave() {
        val dates = (1..31).map { day ->
            val date = "2026-12-%02d".format(day)
            DailyEntry(date, if (day == 1) "ছুটি" else "কাজ", 0.0, "General")
        }
        val result = MonthlyBonusCalculator.calculate(
            2026, 12, dates, MonthlyBonusSettings(attendanceBonus = 500.0)
        )
        assertTrue(result.isComplete)
        assertEquals(0, result.leaveDays)
        assertEquals(1, result.calendar.otherHolidayDays)
        assertEquals(500.0, result.attendanceBonus, 0.0)
    }

    @Test fun absenceDisqualifiesAttendanceBonusAndReducesShiftBonus() {
        val dates = (1..31).map { day ->
            val status = if (day == 1) "অনুপস্থিত" else "কাজ"
            DailyEntry("2026-12-%02d".format(day), status, 0.0, "General")
        }
        val result = MonthlyBonusCalculator.calculate(
            2026, 12, dates, MonthlyBonusSettings(attendanceBonus = 500.0, shiftBonus = 310.0)
        )
        assertEquals(0.0, result.attendanceBonus, 0.0)
        assertEquals(298.52, result.shiftBonus, 0.01)
    }

    @Test fun fridayOnlyCountsAsWorkingWhenWorkedWithOvertime() {
        val result = MonthlyBonusCalculator.calculate(
            2026, 12,
            listOf(DailyEntry("2026-12-25", "কাজ", 2.0, "B")),
            MonthlyBonusSettings()
        )
        assertEquals(4, result.calendar.fridays)
        assertEquals(1, result.calendar.fridayOvertimeDays)
        assertEquals(28, result.workingDays)
        assertTrue("2026-12-25" in result.calendar.workingDates)
    }

    @Test fun fridayWithoutSavedWorkAndOvertimeRemainsWeeklyOff() {
        val result = MonthlyBonusCalculator.calculate(
            2026, 12,
            emptyList(),
            MonthlyBonusSettings()
        )
        assertEquals(4, result.calendar.fridays)
        assertEquals(0, result.calendar.fridayOvertimeDays)
        assertEquals(27, result.workingDays)
        assertFalse("2026-12-25" in result.calendar.workingDates)
    }

    @Test fun bengaliFestivalMonthIsRecognized() {
        val dates = (1..31).map { DailyEntry("2026-12-%02d".format(it), "কাজ", 0.0, "General") }
        val result = MonthlyBonusCalculator.calculate(
            2026, 12, dates, MonthlyBonusSettings(festivalMonths = "১২, ০৬", festivalBonus = 1200.0)
        )
        assertEquals(1200.0, result.festivalBonus, 0.0)
    }
}
