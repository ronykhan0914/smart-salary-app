package com.ronykhan.smart.salary.salary

import com.ronykhan.smart.salary.data.DailyRecord
import java.time.LocalDate

/**
 * মাসের সারসংক্ষেপ — বর্তমান অ্যাপের monthEntries/dayCalc যোগফলের হুবহু রূপ।
 * আনুমানিক বেতন = দিনের মজুরি যোগ + OT বিল + টিফিন/নাইট (দৈনিক ইনপুট ভিত্তিক)।
 */
object MonthSummary {
    data class Summary(
        val presentDays: Int, val absentDays: Int, val leaveDays: Int,
        val weeklyOffDays: Int, val overtimeHours: Double,
        val wageTotal: Double, val otTotal: Double,
        val tiffinTotal: Double, val nightTotal: Double
    ) {
        val allowanceTotal get() = tiffinTotal + nightTotal
        val estimatedPay get() = wageTotal + otTotal + allowanceTotal
    }

    fun summarize(
        records: List<DailyRecord>, monthlySalaryTotal: Double,
        rules: List<SalaryCalculator.NightTiffinRule> =
            SalaryCalculator.DEFAULT_NIGHT_TIFFIN_RULES
    ): Summary {
        val structure = SalaryCalculator.structureFromTotal(monthlySalaryTotal)
        val perDay = SalaryCalculator.perDay(SalaryCalculator.monthlySalary(structure))
        val rate = structure.otRate
        var wage = 0.0; var ot = 0.0; var ti = 0.0; var ni = 0.0; var hours = 0.0
        records.forEach { r ->
            val isFriday = runCatching {
                LocalDate.parse(r.date).dayOfWeek.value == 5
            }.getOrDefault(false)
            val d = SalaryCalculator.dayCalc(r.status, isFriday, r.overtimeHours, r.shift,
                perDay, rate, rules)
            wage += d.wage; ot += d.ot; ti += d.tiffin; ni += d.night
            hours += SalaryCalculator.effectiveOtHours(r.status, r.overtimeHours)
        }
        return Summary(
            presentDays = records.count { it.status == "কাজ" },
            absentDays = records.count { it.status == "অনুপস্থিত" || it.status == "অনুপস্থিতি" },
            leaveDays = records.count { it.status == "ছুটি" },
            weeklyOffDays = records.count { it.status == "সাপ্তাহিক ছুটি" },
            overtimeHours = hours, wageTotal = wage, otTotal = ot,
            tiffinTotal = ti, nightTotal = ni
        )
    }
}
