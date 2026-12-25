package com.rony.khan.smart.salary.nativepreview.domain.salary

import org.junit.Assert.assertEquals
import org.junit.Test

class DailySalaryCalculatorTest {
    private val rates = SalaryRates(
        monthlySalary = 15000.0,
        perDay = 500.0,
        overtimeHourlyRate = 10000.0 / 208.0 * 2.0
    )

    @Test fun ratesMatchProductionFormula() {
        val result = DailySalaryCalculator.rates(
            earnings = mapOf("basic" to 10000.0, "house" to 4000.0, "medical" to 1000.0),
            adjustment = 500.0,
            basic = 10000.0
        )
        assertEquals(15500.0, result.monthlySalary, 0.000001)
        assertEquals(15500.0 / 30.0, result.perDay, 0.000001)
        assertEquals(10000.0 / 208.0 * 2.0, result.overtimeHourlyRate, 0.000001)
    }

    @Test fun absentWeekdayHasNoWageButKeepsOvertimeCalculation() {
        val result = DailySalaryCalculator.calculate(
            DailyEntry("2026-12-21", "অনুপস্থিত", 2.0, "A"), rates
        )
        assertEquals(0.0, result.wage, 0.0)
        assertEquals(2.0 * rates.overtimeHourlyRate, result.overtime, 0.000001)
        assertEquals(result.overtime, result.total, 0.000001)
    }

    @Test fun fridayGetsDailyWageEvenWhenAbsent() {
        val result = DailySalaryCalculator.calculate(
            DailyEntry("2026-12-25", "অনুপস্থিত", 0.0, "A"), rates
        )
        assertEquals(500.0, result.wage, 0.0)
        assertEquals(500.0, result.total, 0.0)
    }

    @Test fun workedDayGetsWageAndShiftAllowance() {
        val result = DailySalaryCalculator.calculate(
            DailyEntry("2026-12-21", "কাজ", 5.0, "General"), rates
        )
        assertEquals(500.0, result.wage, 0.0)
        assertEquals(22.0, result.tiffinAllowance, 0.0)
        assertEquals(0.0, result.nightAllowance, 0.0)
        assertEquals(5.0 * rates.overtimeHourlyRate, result.overtime, 0.000001)
        assertEquals(
            result.wage + result.overtime + result.tiffinAllowance + result.nightAllowance,
            result.total,
            0.000001
        )
    }

    @Test fun invalidDateDoesNotBecomeFriday() {
        val result = DailySalaryCalculator.calculate(
            DailyEntry("not-a-date", "অনুপস্থিত", 0.0, "A"), rates
        )
        assertEquals(0.0, result.wage, 0.0)
    }
}
