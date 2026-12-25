package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.salary.LeaveSummary
import com.ronykhan.smart.salary.salary.PayslipDetail
import org.junit.Assert.assertEquals
import org.junit.Test

class Stage3Test {
    private fun rec(date: String, st: String, sh: String = "General",
                    oh: Double = 0.0, leave: String? = null) =
        DailyRecord(date, st, sh, oh, 0.0, 0.0, leave)

    @Test fun leaveCountsByType() {
        val s = LeaveSummary.summarize(listOf(
            rec("2026-12-01", "ছুটি", leave = "leave"),
            rec("2026-12-02", "ছুটি", leave = "illness"),
            rec("2026-12-03", "ছুটি", leave = "leave"),
            rec("2026-12-04", "অনুপস্থিত"),
            rec("2026-12-05", "সরকারি ছুটি")
        ))
        assertEquals(3, s.totalLeave)
        assertEquals(2, s.rows.first { it.type == "leave" }.days)
        assertEquals(1, s.rows.first { it.type == "illness" }.days)
        assertEquals(1, s.absentDays)
        assertEquals(1, s.govtHoliday)
    }

    @Test fun payslipGrossNet() {
        // মোট বেতন 19200, General 5ঘ OT (টিফিন 22), বোনাস 500, কর্তন fund 600 + bus 210
        val d = PayslipDetail.build(
            listOf(rec("2026-12-01", "কাজ", "General", 5.0)), 19200.0,
            PayslipDetail.Inputs(bonus = 500.0, fund = 600.0, bus = 210.0))
        // OT হার 11166.67/208*2 = 107.3718; OT = 536.86
        assertEquals(20258.86, d.gross, 0.01)
        assertEquals(810.0, d.deductions, 0.01)
        assertEquals(19448.86, d.net, 0.01)
    }
}
