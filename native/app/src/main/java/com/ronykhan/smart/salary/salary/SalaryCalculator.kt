package com.ronykhan.smart.salary.salary

import kotlin.math.max
import kotlin.math.round

/**
 * বর্তমান ওয়েব অ্যাপের (index.html) বেতন সূত্র হুবহু Kotlin-এ।
 * সূত্রের উৎস: ratesOf(), dailyAllowances(), dayCalc(),
 * updateRegisterSalaryTotal(), calculateSalaryEstimate(), পে-স্লিপ gross/net।
 */
object SalaryCalculator {
    // index.html ধ্রুবক (line 1331-1336)
    const val TIFFIN_OT_MIN = 5.0      // ঠিক ৫ ঘণ্টা ওভারটাইমে টিফিন
    const val TIFFIN_AMT = 22.0
    const val NIGHT_SHIFT = "B"
    const val NIGHT_AMT = 45.0
    const val GENERAL_NIGHT_OT = 7.0   // General + ঠিক ৭ ঘণ্টা OT => নাইট বিল
    const val GENERAL_NIGHT_AMT = 100.0

    // DEFAULT_SALARY_CALC (index.html)
    const val MEDICAL = 750.0
    const val FOOD = 1250.0
    const val TRANSPORT = 450.0
    const val HOUSE_RATE = 0.5
    const val OT_MULTIPLIER = 2.0
    const val OT_DIVISOR = 208.0

    data class Structure(
        val basic: Double, val house: Double, val medical: Double,
        val travel: Double, val food: Double, val otRate: Double
    ) { val total get() = basic + house + medical + travel + food }

    /** সর্বমোট বেতন থেকে কাঠামো: basic=(total-2450)/1.5, house=basic*0.5 */
    fun structureFromTotal(total: Double): Structure {
        val fixed = MEDICAL + FOOD + TRANSPORT // 2450
        if (total <= fixed) return Structure(0.0, 0.0, MEDICAL, TRANSPORT, FOOD, 0.0)
        val basic = (total - fixed) / (1 + HOUSE_RATE)
        return Structure(basic, basic * HOUSE_RATE, MEDICAL, TRANSPORT, FOOD, otRate(basic))
    }

    /** ratesOf(): rate = basic/208*2 */
    fun otRate(basic: Double) = basic / OT_DIVISOR * OT_MULTIPLIER

    /** ratesOf(): sal = সব উপাদানের যোগ + adj; perDay = sal/30 */
    fun monthlySalary(e: Structure, adj: Double = 0.0) = e.total + adj
    fun perDay(salary: Double) = salary / 30.0

    data class Allowances(val tiffin: Double, val night: Double)

    /** dailyAllowances() হুবহু */
    fun dailyAllowances(shift: String, overtimeHours: Double,
                        rules: List<NightTiffinRule>? = null): Allowances {
        if (rules == null) {
            val hours = overtimeHours
            if (shift == "A") return Allowances(0.0, 0.0)
            if (shift == NIGHT_SHIFT && hours >= 1) return Allowances(0.0, NIGHT_AMT)
            if (shift == "General" && hours == GENERAL_NIGHT_OT)
                return Allowances(0.0, GENERAL_NIGHT_AMT)
            if (shift == "General" && hours == TIFFIN_OT_MIN)
                return Allowances(TIFFIN_AMT, 0.0)
            return Allowances(0.0, 0.0)
        }
        var tiffin = 0.0
        var night = 0.0
        val used = mutableSetOf<String>()
        rules.forEach { rule ->
            if (rule.shift != shift || rule.bill !in setOf("tiffin", "night") ||
                rule.bill in used || overtimeHours <= 0.0) return@forEach
            val match = when (rule.condition) {
                "eq" -> overtimeHours == rule.hours
                "min" -> overtimeHours >= rule.hours
                "gt" -> overtimeHours > rule.hours
                "range" -> overtimeHours >= rule.hours && overtimeHours <= rule.maxHours
                else -> false
            }
            if (match) {
                if (rule.bill == "tiffin") tiffin = max(0.0, rule.amount)
                else night = max(0.0, rule.amount)
                used += rule.bill
            }
        }
        return Allowances(tiffin, night)
    }

    data class DayResult(val wage: Double, val ot: Double, val tiffin: Double, val night: Double) {
        val total get() = wage + ot + tiffin + night
    }

    /** dayCalc(): অনুপস্থিত হলে মজুরি 0, শুক্রবারে perDay; ot = ঘণ্টা * rate */
    fun dayCalc(status: String, isFriday: Boolean, overtimeHours: Double, shift: String,
                perDay: Double, rate: Double,
                rules: List<NightTiffinRule>? = null): DayResult {
        val absent = status == "অনুপস্থিত" || status == "অনুপস্থিতি"
        val wage = if (isFriday) perDay else if (absent) 0.0 else perDay
        val a = dailyAllowances(shift, overtimeHours, rules)
        return DayResult(wage, overtimeHours * rate, a.tiffin, a.night)
    }

    /** হাজিরা বোনাস: মাস সম্পূর্ণ + অনুপস্থিত 0 + ছুটি <= 1 হলেই (index.html line 2222) */
    fun attendanceBonus(isComplete: Boolean, rate: Double, absentDays: Int, leaveDays: Int): Double =
        if (isComplete && rate != 0.0 && absentDays == 0 && leaveDays <= 1) rate else 0.0

    data class Payslip(val gross: Double, val deductions: Double, val net: Double)

    /** পে-স্লিপ gross/net হুবহু (index.html line 668-671) */
    fun payslip(
        salaryTotal: Double, tiffinNightTotal: Double, arrears: Double, bonus: Double,
        shiftBonus: Double, festival: Double, ot: Double, adjustment: Double,
        fund: Double, bus: Double, relativeDed: Double, loan: Double, qsDed: Double,
        maternityAdjustment: Double, advance: Double, absenceDed: Double,
        tax: Double, stamp: Double, unpaidDed: Double
    ): Payslip {
        val gross = salaryTotal + tiffinNightTotal + arrears + bonus + shiftBonus + festival + ot + max(0.0, adjustment)
        val deductions = fund + bus + relativeDed + loan + qsDed + maternityAdjustment + advance +
            absenceDed + tax + stamp + unpaidDed + max(0.0, -adjustment)
        return Payslip(gross, deductions, gross - deductions)
    }

    fun round2(v: Double) = round(v * 100) / 100
}
