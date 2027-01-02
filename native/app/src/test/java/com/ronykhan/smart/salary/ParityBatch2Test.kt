package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.salary.MonthlyRecord
import com.ronykhan.smart.salary.salary.SalaryLogic
import com.ronykhan.smart.salary.salary.SalaryStructureData
import com.ronykhan.smart.salary.ui.NavHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Batch 2 parity: হিসাব (index.html চূড়ান্ত রূপ) + auth/back আচরণ। */
class ParityBatch2Test {
    private val ym = YearMonth.of(2026, 1) // শুক্রবার ২,৯,১৬,২৩,৩০
    private fun st() = SalaryStructureData.fromTotal(19200.0)
        .copy(adj = 200.0, attB = 500.0, shiftB = 300.0,
            festivalBonus = 1000.0, festivalMonths = "1",
            fundDed = 600.0, busDed = 210.0)
    private fun day(d: String, status: String, oh: Double = 0.0) =
        DailyRecord(d, status, "General", oh, 0.0, 0.0)
    private fun workingDays() = (1..31).map { ym.atDay(it) }
        .filter { it.dayOfWeek.value != 5 }
        .map { day(it.toString(), "কাজ") }

    @Test fun workCalendarOnlyFridayAndCalendarHolidays() {
        // ছুটি/সরকারি ছুটি/সাপ্তাহিক ছুটি status দিলেও কার্যদিবস থাকে;
        // শুক্রবার OT কার্যদিবস নয়
        val rows = listOf(
            day("2026-01-01", "ছুটি"), day("2026-01-03", "সরকারি ছুটি"),
            day("2026-01-04", "সাপ্তাহিক ছুটি"),
            day("2026-01-02", "কাজ", 5.0)) // শুক্রবার
        val cal = SalaryLogic.workCalendar(rows, ym)
        assertEquals(26, cal.workingDays) // 31 − 5 শুক্রবার
        assertTrue("2026-01-01" in cal.workingDates)
        assertTrue("2026-01-02" !in cal.workingDates)
        // শুধু calendar_holidays বাদ; শুক্রবারে পড়া ছুটি দ্বিতীয়বার নয়
        val cal2 = SalaryLogic.workCalendar(rows, ym,
            officialHolidays = setOf("2026-01-01", "2026-01-02"),
            otherHolidays = setOf("2026-01-03", "2026-01-01"))
        assertEquals(24, cal2.workingDays)
        assertEquals(1, cal2.officialHolidayCount)
        assertEquals(1, cal2.otherHolidayCount)
    }

    @Test fun monthOtHoursDailyPriorityFinalOverride() {
        val rows = listOf(day("2026-01-01", "কাজ", 5.0))
        // চূড়ান্ত override: দৈনিক যোগ >0 হলে rec.oh উপেক্ষা
        assertEquals(5.0, SalaryLogic.monthOtHours(
            rows, ym, MonthlyRecord(2026, 1, oh = 9.0)), 0.0)
        assertEquals(5.0, SalaryLogic.monthOtHours(
            rows, ym, MonthlyRecord(2026, 1, oh = 0.0)), 0.0)
        // দৈনিক না থাকলে rec.oh fallback
        assertEquals(9.0, SalaryLogic.monthOtHours(
            emptyList(), ym, MonthlyRecord(2026, 1, oh = 9.0)), 0.0)
        assertEquals(0.0, SalaryLogic.monthOtHours(
            emptyList(), ym, MonthlyRecord(2026, 1, oh = 0.0)), 0.0)
    }

    @Test fun calcRAllBranches() {
        val s = st()
        // compactHistory: ot না থাকলে oh × (otRate ?: হার)
        val compact = SalaryLogic.calcMonthly(MonthlyRecord(2026, 1,
            compactHistory = true, sal = 10000.0, oh = 10.0,
            otRate = 50.0, fund = 300.0, hasOt = false), s)
        assertEquals(10200.0, compact.pay, 0.01)
        assertEquals(500.0, compact.add, 0.01)
        // v2: সংরক্ষিত হুবহু
        val v2 = SalaryLogic.calcMonthly(MonthlyRecord(2026, 1, v = 2,
            sal = 1.0, add = 2.0, ded = 3.0, pay = 999.0, bonus = 5.0), s)
        assertEquals(999.0, v2.pay, 0.0)
        // bonus undefined: শুধু pay
        val payOnly = SalaryLogic.calcMonthly(MonthlyRecord(2026, 1,
            pay = 777.0, hasBonus = false), s)
        assertEquals(777.0, payOnly.pay, 0.0)
        // সাধারণ: sal=উপাদান+adj, fund/transport প্রোফাইল থেকে (রেকর্ডে নেই)
        val general = SalaryLogic.calcMonthly(MonthlyRecord(2026, 1,
            bonus = 500.0, ot = 100.0, arrears = 50.0,
            adjustment = -30.0, loan = 20.0,
            hasFund = false, hasTransport = false), s)
        // sal 19400 + add(500+100+50) − ded(600+210+20+30)
        assertEquals(19400.0 + 650.0 - 860.0, general.pay, 0.01)
        // manualFields: adjustment=0 থাকলে adj fallback নয়; manualPay জেতে
        val manual = SalaryLogic.calcMonthly(MonthlyRecord(2026, 1,
            manualFields = true, sal = 10000.0, bonus = 100.0,
            oh = 0.0, fund = 100.0, transport = 50.0,
            adjustment = 0.0, adj = 999.0, manualPay = 12345.0), s)
        assertEquals(12345.0, manual.pay, 0.01)
        assertEquals(100.0, manual.add, 0.01)
        val manualFormula = SalaryLogic.calcMonthly(
            manual.copy(manualPay = null), s)
        assertEquals(10000.0 + 100.0 - 150.0, manualFormula.pay, 0.01)
    }

    @Test fun monthMoneyAdjustmentAndManualPayConditions() {
        val s = st()
        // autoFinalized অসম্পূর্ণ মাসে adjustment আবার যোগ নয়
        val rows = workingDays().take(5)
        val auto = MonthlyRecord(2026, 1, autoFinalized = true,
            calcVersion = 2, adjustment = 5000.0, adj = 0.0, pay = 1.0)
        val plain = SalaryLogic.monthMoney(rows, ym, s)
        assertEquals(plain.net,
            SalaryLogic.monthMoney(rows, ym, s, auto).net, 0.01)
        // manualPay=true সম্পূর্ণ মাসে: pay − অতিরিক্ত কর্তন − ঋণাত্মক সমন্বয়
        val manual = MonthlyRecord(2026, 1, pay = 20000.0,
            manualPayTrue = true, loan = 300.0, adjustment = -100.0)
        assertEquals(19600.0, SalaryLogic.monthMoney(
            workingDays(), ym, s, manual).net, 0.01)
        // bonus undefined + pay (v≠2, manualFields নয়) একই শর্ত
        val legacy = MonthlyRecord(2026, 1, pay = 20000.0,
            hasBonus = false, loan = 300.0, adjustment = 0.0)
        assertEquals(19700.0, SalaryLogic.monthMoney(
            workingDays(), ym, s, legacy).net, 0.01)
        // v=2 হলে ওই শর্ত নয়
        val v2 = legacy.copy(v = 2)
        assertTrue(SalaryLogic.monthMoney(
            workingDays(), ym, s, v2).net != 19700.0)
    }

    @Test fun autoFinalizeTimingProfileAndSnapshot() {
        val s = st().copy(arrears = 100.0, relativeDed = 40.0, loan = 50.0)
        assertEquals(0, SalaryLogic.autoFinalize(workingDays(),
            emptyList(), s, today = LocalDate.of(2026, 1, 31)).size)
        val out = SalaryLogic.autoFinalize(workingDays(), emptyList(), s,
            today = LocalDate.of(2026, 2, 1),
            nowIso = "2026-02-01T00:00:00Z")
        assertEquals(1, out.size)
        val r = out[0]
        assertEquals("2026-02-01T00:00:00Z", r.finalizedAt)
        assertEquals(s.componentSum, r.e.values.sum(), 0.01)
        assertEquals(100.0, r.arrears, 0.01)
        assertEquals(40.0, r.relativeDed, 0.01)
        assertEquals(50.0, r.loan, 0.01)
        // যেকোনো রেকর্ড থাকলে আবার তৈরি নয়
        val again = SalaryLogic.autoFinalize(workingDays(),
            listOf(MonthlyRecord(2026, 1, pay = 5.0)), s,
            today = LocalDate.of(2026, 2, 2))
        assertEquals(5.0, again[0].pay, 0.0)
        assertEquals(false, again[0].autoFinalized)
    }

    @Test fun backNavigationHistoryAndAuth() {
        // nested: home → history → report, back আগের পেজে
        var stack = listOf("home")
        stack = NavHistory.push(stack, "history")
        stack = NavHistory.push(stack, "report")
        assertEquals(NavHistory.BackAction.POP,
            NavHistory.backAction(stack, loggedIn = true))
        assertEquals("history", NavHistory.pop(stack).last())
        // হোমে back: exit নিশ্চিতকরণ
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(listOf("home"), loggedIn = true))
        // login back: unauthenticated home নয়
        assertEquals(NavHistory.BackAction.EXIT_DIALOG,
            NavHistory.backAction(listOf("login"), loggedIn = false))
        assertEquals(NavHistory.BackAction.TO_LOGIN,
            NavHistory.backAction(listOf("home", "settings"),
                loggedIn = false))
        assertEquals(NavHistory.BackAction.TO_LOGIN,
            NavHistory.backAction(listOf("home"), loggedIn = false))
    }
}
