package com.ronykhan.smart.salary.salary

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.DayOptions

/**
 * ছুটির হিসাব — বর্তমান অ্যাপে ছুটির নির্দিষ্ট ব্যালান্স/কোটা নেই;
 * slip() ও ছুটির পেজে ধরন অনুযায়ী দিন গণনা হয় (LEAVE_TYPES, leaveAllDates)।
 * এখানেও হুবহু সেই গণনা: মাস ও বছর অনুযায়ী ধরনভিত্তিক মোট।
 */
object LeaveSummary {
    data class Row(val type: String, val label: String, val days: Int)
    data class Summary(val rows: List<Row>, val totalLeave: Int,
                       val absentDays: Int, val govtHoliday: Int, val weeklyOff: Int)

    fun summarize(records: List<DailyRecord>): Summary {
        val leave = records.filter { it.status == "ছুটি" }
        val rows = DayOptions.LEAVE_TYPES.map { (type, label) ->
            Row(type, label, leave.count { it.leaveType == type })
        }
        // ধরন ছাড়া পুরোনো রেকর্ড (leaveLabel: 'পূর্বের রেকর্ড')
        val legacy = leave.count { r -> DayOptions.LEAVE_TYPES.none { it.first == r.leaveType } }
        val all = if (legacy > 0) rows + Row("legacy", "পূর্বের রেকর্ড", legacy) else rows
        return Summary(
            rows = all, totalLeave = leave.size,
            absentDays = records.count { it.status == "অনুপস্থিত" || it.status == "অনুপস্থিতি" },
            govtHoliday = records.count { it.status == "সরকারি ছুটি" },
            weeklyOff = records.count { it.status == "সাপ্তাহিক ছুটি" }
        )
    }
}
