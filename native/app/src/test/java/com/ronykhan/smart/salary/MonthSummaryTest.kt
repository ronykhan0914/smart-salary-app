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
