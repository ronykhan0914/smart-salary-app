package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.salary.SalaryCalculator
import com.ronykhan.smart.salary.salary.NightTiffinRule
import org.junit.Assert.assertEquals
import org.junit.Test

class SalaryCalculatorTest {
    @Test fun structureFromTotal19200() {
        val s = SalaryCalculator.structureFromTotal(19200.0)
        assertEquals(11166.67, SalaryCalculator.round2(s.basic), 0.01)
        assertEquals(5583.33, SalaryCalculator.round2(s.house), 0.01)
        assertEquals(19200.0, SalaryCalculator.round2(s.total), 0.01)
        assertEquals(107.37, SalaryCalculator.round2(s.otRate), 0.01)
    }
    @Test fun allowances() {
        assertEquals(22.0, SalaryCalculator.dailyAllowances("General", 5.0).tiffin, 0.0)
        assertEquals(100.0, SalaryCalculator.dailyAllowances("General", 7.0).night, 0.0)
        assertEquals(45.0, SalaryCalculator.dailyAllowances("B", 1.0).night, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("A", 7.0).night, 0.0)
    }
    @Test fun officeSpecificNightTiffinRules() {
        val rules = listOf(
            NightTiffinRule("A", "tiffin", "eq", 1.0, 1.0, 18.0),
            NightTiffinRule("B", "night", "min", 2.0, 8.0, 55.0),
            NightTiffinRule("General", "night", "range", 3.0, 6.0, 75.0)
        )
        assertEquals(18.0, SalaryCalculator.dailyAllowances("A", 1.0, rules).tiffin, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("A", 2.0, rules).tiffin, 0.0)
        assertEquals(55.0, SalaryCalculator.dailyAllowances("B", 4.0, rules).night, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("B", 1.0, rules).night, 0.0)
        assertEquals(75.0, SalaryCalculator.dailyAllowances("General", 5.0, rules).night, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("General", 7.0, rules).night, 0.0)
    }

    @Test fun absentDayWageZero() {
        val d = SalaryCalculator.dayCalc("অনুপস্থিত", false, 0.0, "General", 640.0, 107.37)
        assertEquals(0.0, d.wage, 0.0)
    }
    @Test fun payslipNet() {
        val p = SalaryCalculator.payslip(19200.0, 200.0, 0.0, 500.0, 0.0, 0.0, 1073.7, 0.0,
            500.0, 300.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 10.0, 0.0)
        assertEquals(20973.7, SalaryCalculator.round2(p.gross), 0.01)
        assertEquals(20163.7, SalaryCalculator.round2(p.net), 0.01)
    }
}
