package com.ronykhan.smart.salary.salary

import com.ronykhan.smart.salary.data.DailyRecord

/**
 * ছুটির হিসাব — বর্তমান অ্যাপে ছুটির নির্দিষ্ট ব্যালান্স/কোটা নেই;
 * slip() ও ছুটির পেজে ধরন অনুযায়ী দিন গণনা হয় (LEAVE_TYPES, leaveAllDates)।
 * সরকারি ছুটি ও অন্যান্য ছুটি আলাদা ধরনে গণনা হয় (main 01d615e)।
 */
object LeaveSummary {
    data class Row(val type: String, val label: String, val days: Int)
    data class Summary(val rows: List<Row>, val totalLeave: Int,
                       val absentDays: Int, val govtHoliday: Int, val weeklyOff: Int,
                       val otherLeave: Int = 0)

    fun summarize(records: List<DailyRecord>): Summary {
        val leave = records.filter { it.status == "ছুটি" }
        val govt = records.count { it.status == "সরকারি ছুটি" }
        val other = records.count { it.status == "অন্যান্য ছুটি" }
        val rows = SalaryLogic.LEAVE_TYPES.map { (type, label) ->
            val days = when (type) {
                "government" -> govt
                "other" -> other + leave.count { it.leaveType == "other" }
                else -> leave.count { it.leaveType == type }
            }
            Row(type, label, days)
        }
        // ধরন ছাড়া পুরোনো রেকর্ড (leaveLabel: 'পূর্বের রেকর্ড')
        val legacy = leave.count { r ->
            SalaryLogic.LEAVE_TYPES.none { it.first == r.leaveType }
        }
        val all = if (legacy > 0) rows + Row("legacy", "পূর্বের রেকর্ড", legacy) else rows
        return Summary(
            rows = all, totalLeave = leave.size,
            absentDays = records.count { it.status == "অনুপস্থিত" || it.status == "অনুপস্থিতি" },
            govtHoliday = govt,
            weeklyOff = records.count { it.status == "সাপ্তাহিক ছুটি" },
            otherLeave = other
        )
    }
}
