package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.salary.MonthlyRecord
import com.ronykhan.smart.salary.salary.PayslipDetail
import com.ronykhan.smart.salary.salary.SalaryLogic
import com.ronykhan.smart.salary.salary.SalaryStructureData
import com.ronykhan.smart.salary.sync.SyncManager
import com.ronykhan.smart.salary.ui.ParityBatch4Logic
import com.ronykhan.smart.salary.util.ExcelDates
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/**
 * Parity2 বেতন হিসাব: মূল ওয়েব অ্যাপের চূড়ান্ত override অনুযায়ী
 * উদাহরণ সংখ্যা মিলিয়ে যাচাই (মোট ১৯,২০০, perDay ৬৪০,
 * OT হার ১০৭.৩৭/ঘণ্টা)।
 */
class Parity2SalaryTest {
    private fun st() = SalaryStructureData.fromTotal(19200.0)
        .copy(fundDed = 1000.0, busDed = 500.0)
    private fun rec(date: String, status: String = "কাজ",
                    shift: String = "General", oh: Double = 0.0,
                    leave: String? = null) =
        DailyRecord(date, status, shift, oh, 0.0, 0.0, leave)
    private val jan = YearMonth.of(2027, 1)

    @Test fun draftPayslipMatchesWebExample() {
        // জানুয়ারি ২০২৭: ১০ দিন কাজ, শুক্রবারে ইনপুট নেই (৫টি শুক্রবার)
        val days = listOf(2, 3, 4, 5, 6, 7, 9, 10, 11, 12).map {
            rec("2027-01-${it.toString().padStart(2, '0')}")
        }
        val draft = SalaryLogic.draftPayslip(days, st())!!
        // sal = (10+5)*640 = 9600; fund/bus অসম্পূর্ণ মাসে ০
        assertEquals(9600.0, draft.sal, 0.01)
        assertEquals(9600.0, draft.pay, 0.01)
        assertEquals(0.0, draft.fund, 0.0)
        assertEquals(0.0, draft.transport, 0.0)
        assertTrue(draft.draft)
        // উপাদান ratio ০.৫ অনুযায়ী স্কেল
        assertEquals(5583.33, draft.e["basic"]!!, 0.01)
    }

    @Test fun payslipTiffinNightZeroOnAbsentLeave() {
        val entries = listOf(
            rec("2027-01-02", "অনুপস্থিত", "General", 5.0),
            rec("2027-01-03", "ছুটি", "B", 1.0))
        val bonuses = SalaryLogic.autoBonuses(entries, jan, st())
        val calc = SalaryLogic.payslipCalc(entries, jan, st(),
            MonthlyRecord(2027, 1, sal = 19200.0, fund = 1000.0), bonuses)
        assertEquals(0.0, calc.tiffin, 0.0) // মূল ০, আগে Native ২২
        assertEquals(0.0, calc.night, 0.0)  // মূল ০, আগে Native ৪৫
    }

    @Test fun payslipManualOnlyAndAdjustment() {
        val bonuses = SalaryLogic.autoBonuses(emptyList(), jan, st())
        // pay-only: salaryBase = pay + fund, adjustment কর্তনে
        val calc = SalaryLogic.payslipCalc(emptyList(), jan, st(),
            MonthlyRecord(2027, 1, pay = 10000.0, fund = 1000.0,
                manualPayTrue = true, adjustment = -200.0), bonuses)
        assertTrue(calc.manualOnly)
        assertEquals(11000.0, calc.salaryTotal, 0.01)
        assertEquals(9800.0, calc.net, 0.01)
        // Excel manualFields রেকর্ড manualOnly নয় (মূল সংজ্ঞা)
        val excel = ParityBatch4Logic.toRecord(
            ParityBatch4Logic.ImportRow(2027, 1, 20000.0, 1000.0, 10.0))
        assertFalse(SalaryLogic.manualOnlyOf(excel))
        assertEquals("sheet-import", excel.src)
    }

    @Test fun payslipBonusAutoAndFestivalZeroKept() {
        val s = st().copy(attB = 500.0, festivalBonus = 1000.0,
            festivalMonths = "1")
        // সব কার্যদিবসের ইনপুট: মাস সম্পূর্ণ
        val cal = SalaryLogic.workCalendar(emptyList(), jan)
        val entries = cal.workingDates.map { rec(it) }
        val bonuses = SalaryLogic.autoBonuses(entries, jan, s)
        assertTrue(bonuses.isComplete)
        val calc = SalaryLogic.payslipCalc(entries, jan, s,
            MonthlyRecord(2027, 1, sal = 19200.0, bonus = 999.0,
                festival = 0.0, hasFestival = true, fund = 1000.0), bonuses)
        assertEquals(500.0, calc.bonus, 0.01) // rec.bonus উপেক্ষা, অটো
        assertEquals(0.0, calc.festival, 0.0) // r.festival=0 থাকলেও ০
    }

    @Test fun payslipSnapshotComponentsAndMissing() {
        val bonuses = SalaryLogic.autoBonuses(emptyList(), jan, st())
        val calc = SalaryLogic.payslipCalc(emptyList(), jan, st(),
            MonthlyRecord(2027, 1, sal = 20000.0, fund = 0.0,
                e = mapOf("basic" to 15000.0)), bonuses)
        assertEquals(15000.0, calc.components["basic"]!!, 0.01)
        assertEquals(20000.0, calc.salaryTotal, 0.01)
        // missing month: খালি স্লিপ, অন্য মাসের বেতন নয়
        val missing = SalaryLogic.payslipCalc(emptyList(), jan, st(), null, bonuses)
        assertEquals(0.0, missing.salaryTotal, 0.0)
        assertEquals(0.0, missing.net, 0.0)
    }

    @Test fun monthOtHoursDailyWinsFinalOverride() {
        val entries = listOf(
            rec("2027-01-02", "কাজ", "General", 7.0),
            rec("2027-01-03", "অনুপস্থিত", "General", 5.0))
        // চূড়ান্ত override: কাঁচা দৈনিক যোগ ১২, rec.oh=১০ উপেক্ষা
        assertEquals(12.0, SalaryLogic.monthOtHours(entries, jan,
            MonthlyRecord(2027, 1, oh = 10.0)), 0.0)
        val auto = SalaryLogic.histAutoTotal(entries, jan, 10.0, 1000.0, st())
        assertEquals(12.0, auto.oh, 0.0)
        assertEquals(1288.46, auto.ot, 0.01)
    }

    @Test fun workCalendarFinalOverride() {
        // চূড়ান্ত override (index.html:4177): দৈনিক status সরকারি ছুটি
        // কার্যদিবস কমায় না; calendar_holidays কমায়।
        val daily = listOf(rec("2027-01-04", "সরকারি ছুটি"))
        assertEquals(26, SalaryLogic.workCalendar(daily, jan).workingDays)
        assertEquals(25, SalaryLogic.workCalendar(
            daily, jan, setOf("2027-01-04")).workingDays)
        assertEquals(1, SalaryLogic.workCalendar(
            daily, jan, setOf("2027-01-04")).officialHolidayCount)
    }

    @Test fun dutySummaryFinalTotalsCard() {
        val entries = listOf(
            rec("2027-01-02", "অনুপস্থিত", "General", 5.0),
            rec("2027-01-03", "ছুটি"), rec("2027-01-04", "অন্যান্য ছুটি"))
        val s = SalaryLogic.dutySummary(entries, st(), jan)
        assertEquals(0.0, s.otHours, 0.0)
        assertTrue(s.otCategories.isEmpty())
        assertEquals(2, s.leave) // ছুটি + অন্যান্য ছুটি
    }

    @Test fun recsMergeCalcRAndLegacyFund() {
        val saved = listOf(MonthlyRecord(2027, 1, sal = 19200.0,
            oh = 10.0, fund = 1000.0, transport = 500.0,
            manualFields = true, pay = 0.0, hasPay = false))
        val hist = listOf(listOf(2027.0, 1.0, 11111.0),
            listOf(2026.0, 12.0, 18000.0))
        val detail = MonthlyRecord(2026, 11, sal = 19200.0, oh = 0.0,
            fund = 1000.0, transport = 500.0, manualFields = true,
            hasPay = false)
        val recs = SalaryLogic.recsMerge(saved, st(), hist, detail)
        assertEquals(3, recs.size)
        // manualFields pay পুনঃহিসাব: 19200 + 10*107.3718 - 1500
        assertEquals(18773.72, recs.first { it.m == 1 }.pay, 0.01)
        assertEquals(18000.0, recs.first { it.m == 12 }.pay, 0.01)
        assertEquals("excel", recs.first { it.m == 12 }.src)
        assertEquals("slip", recs.first { it.m == 11 }.src)
        val fundHist = mapOf(2026 to listOf(100.0) + List(11) { 0.0 })
        assertEquals(100.0, SalaryLogic.legacyFundFor(
            MonthlyRecord(2026, 1, hasFund = false), 2026, 1, fundHist), 0.0)
        assertEquals(50.0, SalaryLogic.legacyFundFor(
            MonthlyRecord(2026, 1, fund = 50.0), 2026, 1, fundHist), 0.0)
    }

    @Test fun leaveAllDatesDailyLeaveAlwaysLeaveType() {
        val all = SalaryLogic.leaveAllDates(emptyList(), listOf(
            rec("2027-01-02", "ছুটি", leave = "illness"),
            rec("2027-01-03", "সরকারি ছুটি")))
        assertEquals(listOf("leave", "government"), all.map { it.type })
    }

    @Test fun excelDateSerialAndFormat() {
        assertEquals("2026-01-01", ExcelDates.serialToIso(46023.0))
        assertTrue(ExcelDates.isDateFormat(14, null))
        assertTrue(ExcelDates.isDateFormat(164, "yyyy-mm-dd"))
        assertFalse(ExcelDates.isDateFormat(164, "#,##0"))
        assertEquals(1, ParityBatch4Logic.sheetMonth("46023"))
        assertEquals(1, ParityBatch4Logic.sheetMonth("2026-01-15"))
    }

    @Test fun backupLocalDataAndRelaxedValidation() {
        val server = JSONObject().put("rec",
            JSONArray().put(JSONObject().put("y", 2026).put("m", 1)))
        val json = SyncManager.buildBackupJson(
            "user", "a@b.c", JSONObject(), emptyList(), server,
            JSONArray(), JSONArray(), JSONObject(),
            localFund = JSONObject())
        val root = JSONObject(json)
        assertEquals(0, root.getJSONArray("rec").length()) // স্থানীয় খালিই
        // y/m অবৈধ সারিসহ ব্যাকআপ মূল applyBk-তে বৈধ
        val data = SyncManager.parseBackupJson(
            """{"app":"salary","rec":[{"y":0,"m":99}]}""", "")
        assertEquals(1, data.salaryRecordCount)
        assertFalse(data.hasLeave)
        assertFalse(data.hasFund)
    }

    @Test fun pdfDetailUsesScreenCalc() {
        val s = SalaryStructureData.fromTotal(19200.0)
            .copy(basic = 15000.0, fundDed = 1000.0, busDed = 500.0)
        val entries = (1..10).map {
            rec("2027-01-${it.toString().padStart(2, '0')}", oh = 1.0) }
        val bonuses = SalaryLogic.autoBonuses(entries, jan, s)
        val calc = SalaryLogic.payslipCalc(entries, jan, s,
            MonthlyRecord(2027, 1, sal = s.componentSum, fund = 1000.0),
            bonuses)
        val detail = PayslipDetail.buildFromCalc(calc,
            PayslipDetail.Inputs(fund = calc.fund, bus = calc.bus))
        assertEquals(15000.0, detail.structure.basic, 0.01)
        assertEquals(calc.ot, detail.ot, 0.001)
        assertEquals(calc.net, detail.net, 0.001)
        // OT হার আসল basic থেকে: 15000/208*2 = 144.23
        assertEquals(144.23, detail.otRate, 0.01)
    }
}
