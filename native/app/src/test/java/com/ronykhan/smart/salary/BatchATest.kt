package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.salary.MonthlyRecord
import com.ronykhan.smart.salary.salary.SalaryCalculator
import com.ronykhan.smart.salary.salary.SalaryLogic
import com.ronykhan.smart.salary.salary.SalaryStructureData
import com.ronykhan.smart.salary.sync.SyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * ব্যাচ A (PR #112 হিসাব/নিরাপত্তা নিয়ম Native-এ):
 * adj একবারই, অনুপস্থিত দিনে বেতন নয়, অনুপস্থিত/ছুটিতে OT/টিফিন/নাইট
 * নয়, sync conflict preserve।
 */
class BatchATest {
    private val ym = YearMonth.of(2026, 1) // শুক্রবার ২,৯,১৬,২৩,৩০

    private fun structure() = SalaryStructureData.fromTotal(19200.0)
        .copy(adj = 200.0, attB = 500.0, shiftB = 300.0,
            festivalBonus = 1000.0, festivalMonths = "1",
            fundDed = 600.0, busDed = 210.0)

    private fun workingDays(absentDate: String? = null): List<DailyRecord> =
        (1..31).map { ym.atDay(it) }
            .filter { it.dayOfWeek.value != 5 }
            .map {
                DailyRecord(it.toString(),
                    if (it.toString() == absentDate) "অনুপস্থিত" else "কাজ",
                    "General", 0.0, 0.0, 0.0)
            }

    @Test fun homeWorkdayCountExcludesLeaveHolidaysAndWeeklyOff() {
        val rows = listOf(
            DailyRecord("2026-01-01", "কাজ", "General", 0.0, 0.0, 0.0),
            DailyRecord("2026-01-02", "ছুটি", "Off", 0.0, 0.0, 0.0),
            DailyRecord("2026-01-03", "সরকারি ছুটি", "Off", 0.0, 0.0, 0.0),
            DailyRecord("2026-01-04", "অনুপস্থিত", "Off", 0.0, 0.0, 0.0),
            DailyRecord("2026-01-05", "সাপ্তাহিক ছুটি", "Off", 0.0, 0.0, 0.0),
            DailyRecord("2026-01-06", "কাজ", "A", 0.0, 0.0, 0.0)
        )
        assertEquals(2, SalaryLogic.dutySummary(rows, structure()).workDays)
    }

    @Test fun absentFridayWageZeroAndNoOtBills() {
        // শুক্রবারে অনুপস্থিত: মজুরি 0, ৭ঘ OT থাকলেও OT/টিফিন/নাইট 0
        val d = SalaryCalculator.dayCalc("অনুপস্থিত", true, 7.0, "General",
            640.0, 100.0)
        assertEquals(0.0, d.wage, 0.0)
        assertEquals(0.0, d.ot, 0.0)
        assertEquals(0.0, d.tiffin, 0.0)
        assertEquals(0.0, d.night, 0.0)
    }

    @Test fun leaveWageKeptButNoOtBills() {
        for (status in listOf("ছুটি", "অন্যান্য ছুটি")) {
            val d = SalaryCalculator.dayCalc(status, false, 7.0, "General",
                640.0, 100.0)
            assertEquals(status, 640.0, d.wage, 0.0) // ছুটির দৈনিক বেতন আগের মতোই
            assertEquals(status, 0.0, d.ot, 0.0)
            assertEquals(status, 0.0, d.tiffin, 0.0)
            assertEquals(status, 0.0, d.night, 0.0)
        }
    }

    @Test fun holidayWorkOtKept() {
        for (status in listOf("সরকারি ছুটি", "সাপ্তাহিক ছুটি", "কাজ")) {
            val d = SalaryCalculator.dayCalc(status, false, 5.0, "General",
                640.0, 100.0)
            assertEquals(status, 640.0, d.wage, 0.0)
            assertEquals(status, 500.0, d.ot, 0.0)
            assertEquals(status, 22.0, d.tiffin, 0.0)
        }
    }

    @Test fun autoFinalizeCalcVersion2AdjOnceAbsenceDed() {
        val st = structure()
        val records = workingDays(absentDate = "2026-01-01")
        // পরের মাসের ১ তারিখের আগে তৈরি নয়
        assertEquals(0, SalaryLogic.autoFinalize(records, emptyList(), st,
            today = LocalDate.of(2026, 1, 31)).size)
        val once = SalaryLogic.autoFinalize(records, emptyList(), st,
            today = LocalDate.of(2026, 2, 1))
        assertEquals(1, once.size)
        assertEquals(2, once[0].calcVersion)
        assertEquals(0.0, once[0].adj ?: -1.0, 0.0)
        assertEquals(200.0, once[0].adjustment, 0.01)
        // ১ দিন অনুপস্থিত: (19200+200)/30 = 646.67
        assertEquals(646.67, once[0].absenceDed, 0.01)
        assertEquals(19231.79, once[0].pay, 0.01)
        // বারবার চালালেও adj আবার যোগ হয় না, pay একই থাকে
        var current = once
        repeat(10) {
            current = SalaryLogic.autoFinalize(records, current, st,
                today = LocalDate.of(2026, 2, 5))
        }
        assertEquals(19231.79, current[0].pay, 0.01)
        assertEquals(200.0, current[0].adjustment, 0.01)
        // monthMoney-তেও একই net (রেকর্ড ছাড়া সম্পূর্ণ মাসেও অনুপস্থিত কাটা)
        assertEquals(19231.79,
            SalaryLogic.monthMoney(records, ym, st, current[0]).net, 0.01)
        assertEquals(19231.79,
            SalaryLogic.monthMoney(records, ym, st).net, 0.01)
    }

    @Test fun oldAutoFinalizedRecordUntouched() {
        val st = structure()
        val old = MonthlyRecord(2026, 1, autoFinalized = true, pay = 15000.0,
            adjustment = 500.0, adj = 500.0) // calcVersion ছাড়া পুরোনো
        val out = SalaryLogic.autoFinalize(workingDays(), listOf(old), st,
            today = LocalDate.of(2026, 2, 1))
        assertEquals(15000.0, out[0].pay, 0.0)
        assertEquals(500.0, out[0].adjustment, 0.0)
        assertEquals(0, out[0].calcVersion)
    }

    @Test fun forecastAutoFinalizedAdjustmentNotDoubled() {
        val st = structure()
        val records = workingDays().take(13).map { it.copy(overtimeHours = 5.0) }
        val without = SalaryLogic.forecast(records, ym, st)
        val record = MonthlyRecord(2026, 1, autoFinalized = true,
            calcVersion = 2, adjustment = 200.0, adj = 0.0)
        val with = SalaryLogic.forecast(records, ym, st, record)
        assertEquals(without.total, with.total, 0.01)
        assertEquals(0.0, with.extraIncome, 0.01)
    }

    @Test fun monthOtHoursRawDailySumFinalOverride() {
        val records = listOf(
            DailyRecord("2026-01-01", "কাজ", "General", 5.0, 22.0, 0.0),
            DailyRecord("2026-01-03", "অনুপস্থিত", "General", 7.0, 0.0, 100.0),
            DailyRecord("2026-01-04", "ছুটি", "General", 7.0, 0.0, 100.0),
            DailyRecord("2026-01-05", "সরকারি ছুটি", "General", 2.0, 0.0, 0.0)
        )
        // চূড়ান্ত override: monthOtHours কাঁচা দৈনিক যোগ (৫+৭+৭+২);
        // totalsCard dutySummary কার্যকর ঘণ্টাই (৭) দেখায়।
        assertEquals(21.0, SalaryLogic.monthOtHours(records, ym), 0.0)
        val summary = SalaryLogic.dutySummary(records, structure(), ym,
            allRecords = records)
        assertEquals(7.0, summary.otHours, 0.0)
        assertEquals(0.0, summary.night, 0.0)
    }

    @Test fun nativeCurrencyFormattingMatchesBanglaLocale() {
        assertEquals("৳১৯,২০০", com.ronykhan.smart.salary.ui.BnFormat.tk(19200.0))
        assertEquals("৳১২,৩৪,৫৬৭.৮৯",
            com.ronykhan.smart.salary.ui.BnFormat.tk(1234567.89))
        assertEquals("৳০", com.ronykhan.smart.salary.ui.BnFormat.tk(0.0))
    }

    private fun day(date: String, status: String, at: Long) =
        SyncManager.SyncedDay(
            DailyRecord(date, status, "General", 0.0, 0.0, 0.0), at)

    @Test fun syncPlanPreservesNewerRemoteEditAndDelete() {
        val local = listOf(day("2026-01-01", "কাজ", 100L))
        val remote = listOf(
            day("2026-01-01", "ছুটি", 200L),   // সার্ভারে নতুন সম্পাদনা
            day("2026-01-02", "কাজ", 300L))    // মোছার চেয়ে নতুন
        val plan = SyncManager.planDayUpload(local, remote,
            pendingDeleted = setOf("2026-01-02"),
            deletedAtByDate = mapOf("2026-01-02" to 250L), now = 400L)
        assertTrue(plan.send.isEmpty())
        assertTrue(plan.deletedKeys.isEmpty())
        assertEquals(2, plan.preservedRemote.size)
    }

    @Test fun syncPlanSendsNewerLocalEditAndDelete() {
        val local = listOf(day("2026-01-01", "ছুটি", 500L))
        val remote = listOf(
            day("2026-01-01", "কাজ", 200L),
            day("2026-01-02", "কাজ", 300L))
        val plan = SyncManager.planDayUpload(local, remote,
            pendingDeleted = setOf("2026-01-02"),
            deletedAtByDate = mapOf("2026-01-02" to 600L), now = 700L)
        assertEquals(1, plan.send.size)
        assertEquals(500L, plan.send[0].updatedAt)
        assertEquals(listOf("2026-01-02"), plan.deletedKeys)
        assertEquals(600L, plan.deletedAt)
    }

    @Test fun syncMergePreservesLocalAndAppliesRemoteDelete() {
        val local = listOf(
            day("2026-01-01", "ছুটি", 500L),  // স্থানীয় নতুন সম্পাদনা
            day("2026-01-02", "কাজ", 100L),   // সার্ভারে মোছা, অপরিবর্তিত
            day("2026-01-03", "কাজ", 900L))   // সিঙ্ক হয়নি এমন নতুন
        val remote = listOf(day("2026-01-01", "কাজ", 200L))
        val merged = SyncManager.mergeDownloadedDays(local, remote,
            pendingDeleted = emptySet(), deletedAtByDate = emptyMap(),
            snapshot = mapOf("2026-01-01" to 200L, "2026-01-02" to 100L))
        assertEquals(listOf("2026-01-01", "2026-01-03"),
            merged.upsert.map { it.record.date })
        assertEquals("ছুটি", merged.upsert[0].record.status)
        assertEquals(listOf("2026-01-02"), merged.deleteDates)
    }
}
