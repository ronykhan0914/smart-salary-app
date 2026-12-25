package com.rony.khan.smart.salary.nativepreview.domain.salary

import org.junit.Assert.assertEquals
import org.junit.Test

class SalaryReportCalculatorTest {
    private val rates = SalaryRates(15000.0, 500.0, 10000.0 / 208.0 * 2.0)

    @Test fun monthlyReportFiltersByYearMonthAndShift() {
        val entries = listOf(
            DailyEntry("2026-12-01", "কাজ", 5.0, "General"),
            DailyEntry("2026-12-02", "ছুটি", 0.0, "A"),
            DailyEntry("2026-11-03", "কাজ", 7.0, "B"),
            DailyEntry("2025-12-04", "কাজ", 2.0, "General")
        )
        val result = SalaryReportCalculator.summarize(
            entries, rates, 2026, month = 12, shiftFilter = "General",
            savedRecords = listOf(
                SavedSalaryRecord(2026, 12, 12000.0),
                SavedSalaryRecord(2026, 11, 9000.0),
                SavedSalaryRecord(2025, 12, 8000.0)
            )
        )
        assertEquals(1, result.shifts.first { it.shift == "General" }.days)
        assertEquals(1, result.overtimeDays)
        assertEquals(5.0, result.overtimeHours, 0.0)
        assertEquals(1, result.savedSalaryRecordCount)
        assertEquals(12000.0, result.savedSalaryTotal, 0.0)
        assertEquals(1, result.periods.size)
        assertEquals(1, result.periods.single().label)
    }

    @Test fun annualReportContainsTwelveMonthlyBucketsAndSavedRecords() {
        val entries = listOf(
            DailyEntry("2026-01-03", "কাজ", 0.0, "A"),
            DailyEntry("2026-12-25", "শুক্রবার", 0.0, "B")
        )
        val result = SalaryReportCalculator.summarize(
            entries, rates, 2026, savedRecords = listOf(
                SavedSalaryRecord(2026, 1, 10000.0),
                SavedSalaryRecord(2026, 12, 15000.0),
                SavedSalaryRecord(2025, 12, 8000.0)
            )
        )
        assertEquals(12, result.periods.size)
        assertEquals(1, result.periods.first().label)
        assertEquals(12, result.periods.last().label)
        assertEquals(2, result.savedSalaryRecordCount)
        assertEquals(25000.0, result.savedSalaryTotal, 0.0)
        assertEquals(2, result.presentDays + result.holidayDays)
    }

    @Test fun attendanceRateUsesProductionStatusGroups() {
        val entries = listOf(
            DailyEntry("2026-12-01", "কাজ", 0.0, "A"),
            DailyEntry("2026-12-02", "উপস্থিত", 0.0, "A"),
            DailyEntry("2026-12-03", "ছুটি", 0.0, "A"),
            DailyEntry("2026-12-04", "শুক্রবার", 0.0, "A"),
            DailyEntry("2026-12-05", "হলিডে", 0.0, "A"),
            DailyEntry("2026-12-06", "অনুপস্থিত", 0.0, "A")
        )
        val result = SalaryReportCalculator.summarize(entries, rates, 2026, month = 12)
        assertEquals(2, result.presentDays)
        assertEquals(1, result.leaveDays)
        assertEquals(2, result.holidayDays)
        assertEquals(1, result.absentDays)
        assertEquals(33, result.attendanceRatePercent)
    }
}
