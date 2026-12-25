package com.rony.khan.smart.salary.nativepreview.domain.salary

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthEndPayrollFinalizerTest {
    private fun completeDecember() = (1..31).map { day ->
        val hours = if (day == 2) 5.0 else 0.0
        DailyEntry("2026-12-%02d".format(day), "কাজ", hours, "General")
    }

    @Test fun doesNotFinalizeBeforeMonthEnds() {
        val result = MonthEndPayrollFinalizer.calculate(
            2026, 12, LocalDate.parse("2026-12-31"), completeDecember(),
            mapOf("basic" to 10000.0), 0.0, 10000.0, 500.0, 100.0,
            MonthlyBonusSettings(attendanceBonus = 300.0), true
        )
        assertNull(result)
    }

    @Test fun doesNotFinalizeIncompleteMonth() {
        val result = MonthEndPayrollFinalizer.calculate(
            2026, 12, LocalDate.parse("2027-01-01"),
            listOf(DailyEntry("2026-12-01", "কাজ", 0.0, "General")),
            mapOf("basic" to 10000.0), 0.0, 10000.0, 500.0, 100.0,
            MonthlyBonusSettings(), true
        )
        assertNull(result)
    }

    @Test fun doesNotOverwriteManualSavedHistory() {
        val result = MonthEndPayrollFinalizer.calculate(
            2026, 12, LocalDate.parse("2027-01-01"), completeDecember(),
            mapOf("basic" to 10000.0), 0.0, 10000.0, 500.0, 100.0,
            MonthlyBonusSettings(), false
        )
        assertNull(result)
    }

    @Test fun finalizesCompleteMonthAndMatchesProductionAdditions() {
        val result = MonthEndPayrollFinalizer.calculate(
            2026, 12, LocalDate.parse("2027-01-01"), completeDecember(),
            mapOf("basic" to 10000.0, "house" to 5000.0), 0.0, 10000.0, 500.0, 100.0,
            MonthlyBonusSettings(attendanceBonus = 300.0), true
        )!!
        val rate = 10000.0 / 208.0 * 2.0
        assertEquals(5.0, result.overtimeHours, 0.0)
        assertEquals(5.0 * rate, result.overtimePay, 0.000001)
        assertEquals(22.0, result.tiffin, 0.0)
        assertEquals(0.0, result.night, 0.0)
        assertEquals(322.0 + 5.0 * rate, result.additions, 0.000001)
        assertEquals(600.0, result.deductions, 0.0)
        assertEquals(15000.0 + 322.0 + 5.0 * rate - 600.0, result.netPay, 0.01)
    }
}
