package com.rony.khan.smart.salary.nativepreview.domain.salary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyPayrollCalculatorTest {
    @Test fun monthlyNetPayMatchesProductionHistAutoTotalFormula() {
        val result = MonthlyPayrollCalculator.calculate(
            earnings = mapOf("basic" to 10000.0, "house" to 5000.0),
            adjustment = 500.0,
            basic = 10000.0,
            overtimeHours = 20.0,
            recordedTiffinAndNight = 122.0,
            fundDeduction = 500.0,
            transportDeduction = 100.0,
            bonuses = MonthlyBonusBreakdown(
                attendanceBonus = 300.0,
                shiftBonus = 250.0,
                festivalBonus = 1000.0,
                leaveDays = 1,
                absentDays = 0,
                dutyDays = 25,
                workingDays = 26,
                recordedWorkdays = 26,
                isComplete = true
            )
        )
        val rate = 10000.0 / 208.0 * 2.0
        assertEquals(15500.0, result.baseSalary, 0.000001)
        assertEquals(rate, result.overtimeRate, 0.000001)
        assertEquals(20.0 * rate, result.overtimePay, 0.000001)
        assertEquals(19095.0769230769, result.gross, 0.000001)
        assertEquals(18495.08, result.netPay, 0.000001)
        assertTrue(result.isComplete)
    }

    @Test fun positiveRateOverrideAndDeductionsAreApplied() {
        val result = MonthlyPayrollCalculator.calculate(
            earnings = mapOf("basic" to 12000.0),
            adjustment = 0.0,
            basic = 12000.0,
            overtimeHours = 2.5,
            recordedTiffinAndNight = 22.0,
            fundDeduction = 200.0,
            transportDeduction = 50.0,
            bonuses = MonthlyBonusBreakdown(),
            overtimeRateOverride = 125.0
        )
        assertEquals(125.0, result.overtimeRate, 0.0)
        assertEquals(312.5, result.overtimePay, 0.0)
        assertEquals(12084.5, result.netPay, 0.000001)
    }

    @Test fun incompleteMonthIsReportedAsIncompleteWithoutInventingBonuses() {
        val result = MonthlyPayrollCalculator.calculate(
            earnings = mapOf("basic" to 10000.0),
            adjustment = 0.0,
            basic = 10000.0,
            overtimeHours = 0.0,
            recordedTiffinAndNight = 0.0,
            fundDeduction = 0.0,
            transportDeduction = 0.0,
            bonuses = MonthlyBonusBreakdown(isComplete = false)
        )
        assertFalse(result.isComplete)
        assertEquals(10000.0, result.netPay, 0.0)
    }
    @Test fun monthBonusRulesFeedDirectlyIntoNetPayroll() {
        val records = (1..31).map { day ->
            DailyEntry("2026-12-%02d".format(day), "কাজ", 0.0, "General")
        }
        val result = MonthlyPayrollCalculator.calculateForMonth(
            year = 2026,
            month = 12,
            entries = records,
            bonusSettings = MonthlyBonusSettings(
                attendanceBonus = 500.0,
                shiftBonus = 0.0,
                festivalMonths = "১২",
                festivalBonus = 1000.0
            ),
            earnings = mapOf("basic" to 10000.0, "house" to 5000.0),
            adjustment = 0.0,
            basic = 10000.0,
            overtimeHours = 0.0,
            recordedTiffinAndNight = 0.0,
            fundDeduction = 500.0,
            transportDeduction = 100.0
        )
        assertTrue(result.isComplete)
        assertEquals(500.0, result.attendanceBonus, 0.0)
        assertEquals(1000.0, result.festivalBonus, 0.0)
        assertEquals(15900.0, result.netPay, 0.0)
    }

    @Test fun overtimeHoursUseProductionNumericFormulaWithoutSilentClamping() {
        val result = MonthlyPayrollCalculator.calculate(
            earnings = mapOf("basic" to 10000.0),
            adjustment = 0.0,
            basic = 10000.0,
            overtimeHours = -1.0,
            recordedTiffinAndNight = 0.0,
            fundDeduction = 0.0,
            transportDeduction = 0.0,
            bonuses = MonthlyBonusBreakdown()
        )
        assertEquals(-10000.0 / 208.0 * 2.0, result.overtimePay, 0.000001)
    }

}
