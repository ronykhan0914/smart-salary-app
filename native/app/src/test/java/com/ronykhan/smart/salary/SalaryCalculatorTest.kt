package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.salary.SalaryCalculator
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

class NightTiffinRulesTest {
    private fun rule(shift: String, bill: String, op: String, hours: Double,
                     maxHours: Double = hours, amount: Double) =
        SalaryCalculator.NightTiffinRule(shift, bill, op, hours, maxHours, amount)

    @Test fun defaultRulesMatchMain() {
        // General ঠিক ৫ঘ টিফিন ২২, ঠিক ৭ঘ নাইট ১০০; B কমপক্ষে ১ঘ নাইট ৪৫
        assertEquals(22.0, SalaryCalculator.dailyAllowances("General", 5.0).tiffin, 0.0)
        assertEquals(100.0, SalaryCalculator.dailyAllowances("General", 7.0).night, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("General", 6.0).night, 0.0)
        assertEquals(45.0, SalaryCalculator.dailyAllowances("B", 3.0).night, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("B", 0.5).night, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("A", 7.0).night, 0.0)
    }

    @Test fun customRulesFirstMatchPerBill() {
        val rules = listOf(
            rule("A", "tiffin", "min", 2.0, amount = 30.0),
            rule("A", "tiffin", "eq", 3.0, amount = 99.0), // প্রথমটি মিললে এটি নয়
            rule("B", "night", "range", 2.0, 4.0, 60.0),
            rule("General", "night", "gt", 7.0, amount = 120.0)
        )
        assertEquals(30.0, SalaryCalculator.dailyAllowances("A", 3.0, rules).tiffin, 0.0)
        assertEquals(60.0, SalaryCalculator.dailyAllowances("B", 3.0, rules).night, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("B", 5.0, rules).night, 0.0)
        assertEquals(120.0, SalaryCalculator.dailyAllowances("General", 8.0, rules).night, 0.0)
        assertEquals(0.0, SalaryCalculator.dailyAllowances("General", 7.0, rules).night, 0.0)
    }

    @Test fun ruleValidation() {
        assertEquals(true, SalaryCalculator.isValidRule(
            rule("A", "tiffin", "eq", 1.0, amount = 10.0)))
        assertEquals(false, SalaryCalculator.isValidRule(
            rule("A", "tiffin", "range", 5.0, 2.0, 10.0)))
        assertEquals(false, SalaryCalculator.isValidRule(
            rule("X", "tiffin", "eq", 1.0, amount = 10.0)))
    }
}
