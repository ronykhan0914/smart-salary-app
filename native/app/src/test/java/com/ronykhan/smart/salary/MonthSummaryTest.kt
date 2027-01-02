package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.salary.MonthSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthSummaryTest {
    @Test fun monthSummaryMatchesWebFormula() {
        // মোট বেতন 19200: perDay=640, OT হার=107.371... (ধাপ ১ যাচাই)
        val records = listOf(
            DailyRecord("2026-12-01", "কাজ", "General", 5.0, 22.0, 0.0),   // টিফিন
            DailyRecord("2026-12-02", "কাজ", "B", 2.0, 0.0, 45.0),          // নাইট
            DailyRecord("2026-12-03", "অনুপস্থিত", "General", 0.0, 0.0, 0.0),
            DailyRecord("2026-12-04", "ছুটি", "Off", 0.0, 0.0, 0.0, "leave")
        )
        val s = MonthSummary.summarize(records, 19200.0)
        assertEquals(2, s.presentDays); assertEquals(1, s.absentDays); assertEquals(1, s.leaveDays)
        assertEquals(7.0, s.overtimeHours, 0.001)
        assertEquals(1920.0, s.wageTotal, 0.01)              // 640*3 (অনুপস্থিত 0)
        assertEquals(751.60, s.otTotal, 0.01)                // 7 * 107.371...
        assertEquals(67.0, s.allowanceTotal, 0.01)           // 22+45
        assertEquals(2738.60, s.estimatedPay, 0.01)
    }
}

class ReconciliationForecastTest {
    private val ym = java.time.YearMonth.of(2026, 1) // শুক্রবার ২,৯,১৬,২৩,৩০

    private fun structure() =
        com.ronykhan.smart.salary.salary.SalaryStructureData.fromTotal(19200.0)
            .copy(adj = 200.0, attB = 500.0, shiftB = 300.0,
                festivalBonus = 1000.0, festivalMonths = "1",
                fundDed = 600.0, busDed = 210.0)

    private fun workingDays(): List<DailyRecord> =
        (1..31).map { ym.atDay(it) }
            .filter { it.dayOfWeek.value != 5 }
            .map { DailyRecord(it.toString(), "কাজ", "General", 0.0, 0.0, 0.0) }

    @Test fun completeMonthReconciledNet() {
        val st = structure()
        val money = com.ronykhan.smart.salary.salary.SalaryLogic
            .monthMoney(workingDays(), ym, st)
        // base 19400 (adjসহ) + হাজিরা 500 + শিফট 300 + উৎসব 1000 − 600 − 210
        assertEquals(20390.0, money.net, 0.01)
        assertEquals(true, money.bonuses.isComplete)
        assertEquals(0, money.bonuses.remainingWorkdays)
    }

    @Test fun autoFinalizeIdempotentNoDoubleAdjustment() {
        val st = structure()
        val logic = com.ronykhan.smart.salary.salary.SalaryLogic
        assertEquals(0, logic.autoFinalize(workingDays(), emptyList(), st,
            today = java.time.LocalDate.of(2026, 1, 31)).size)
        val once = logic.autoFinalize(workingDays(), emptyList(), st,
            today = java.time.LocalDate.of(2026, 2, 1))
        assertEquals(1, once.size)
        assertEquals(true, once[0].autoFinalized)
        assertEquals(20390.0, once[0].pay, 0.01)
        assertEquals(200.0, once[0].adjustment, 0.01)
        assertEquals(2, once[0].calcVersion) // PR #112: adj একবারই, adj=0
        assertEquals(0.0, once[0].adj ?: -1.0, 0.0)
        // আবার চালালে প্রোফাইল adj দ্বিগুণ হবে না
        val twice = logic.autoFinalize(workingDays(), once, st,
            today = java.time.LocalDate.of(2026, 2, 5))
        assertEquals(20390.0, twice[0].pay, 0.01)
        assertEquals(200.0, twice[0].adjustment, 0.01)
        // finalized net monthMoney-তেও একই, adjustment আবার যোগ নয়
        val money = logic.monthMoney(workingDays(), ym, st, twice[0])
        assertEquals(20390.0, money.net, 0.01)
    }

    @Test fun autoFinalizePreservesManualArrearsAndDeductions() {
        val logic = com.ronykhan.smart.salary.salary.SalaryLogic
        // বকেয়া/কর্তন প্রোফাইল থেকে নতুন রেকর্ডে যায়
        val st = structure().copy(arrears = 100.0, loan = 50.0)
        val created = logic.autoFinalize(workingDays(), emptyList(), st,
            today = java.time.LocalDate.of(2026, 2, 1))
        assertEquals(20440.0, created[0].pay, 0.01) // 20390 + বকেয়া 100 − ঋণ 50
        // যেকোনো রেকর্ড থাকলে তৈরি/বদল নয়
        val previous = com.ronykhan.smart.salary.salary.MonthlyRecord(
            2026, 1, autoFinalized = true, calcVersion = 2, pay = 12345.0,
            arrears = 100.0, loan = 50.0, adjustment = 200.0, adj = 0.0)
        val out = logic.autoFinalize(workingDays(), listOf(previous), st,
            today = java.time.LocalDate.of(2026, 2, 1))
        assertEquals(12345.0, out[0].pay, 0.01)
        // হাতে তৈরি রেকর্ড কখনো বদলায় না
        val manual = com.ronykhan.smart.salary.salary.MonthlyRecord(
            2026, 1, pay = 18000.0, tAuto = false)
        val kept = logic.autoFinalize(workingDays(), listOf(manual), st,
            today = java.time.LocalDate.of(2026, 2, 1))
        assertEquals(18000.0, kept[0].pay, 0.01)
        assertEquals(false, kept[0].autoFinalized)
    }

    @Test fun forecastFromAverageAndRemainingWorkdays() {
        val st = structure().copy(adj = 0.0)
        val records = workingDays().take(13).map { it.copy(overtimeHours = 5.0) }
        val f = com.ronykhan.smart.salary.salary.SalaryLogic
            .forecast(records, ym, st)
        assertEquals(13, f.recorded)
        assertEquals(13, f.remaining)
        assertEquals(65.0, f.projectedOtHours, 0.01)
        // 19200 + OT 6979.17 + সম্ভাব্য OT 6979.17 + বিল 286+286
        // + বোনাস 500+300+1000 − কর্তন 810
        assertEquals(34720.33, f.total, 0.01)
    }

    @Test fun dynamicOvertimeCategoriesOnlyPresentHours() {
        val st = structure()
        val records = listOf(
            DailyRecord("2026-01-01", "কাজ", "General", 2.0, 0.0, 0.0),
            DailyRecord("2026-01-03", "কাজ", "General", 2.0, 0.0, 0.0),
            DailyRecord("2026-01-04", "কাজ", "B", 4.5, 0.0, 45.0)
        )
        val s = com.ronykhan.smart.salary.salary.SalaryLogic
            .dutySummary(records, st, ym, allRecords = records)
        assertEquals(listOf(2.0, 4.5), s.otCategories.map { it.hours })
        assertEquals(2, s.otCategories[0].days)
        assertEquals(1, s.otCategories[1].days)
        assertEquals(26, s.workingDays)
        assertEquals(23, s.remainingWorkdays)
    }
}
