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

    /**
     * সার্ভার কনফিগ পুরোটা (মূল DEFAULT_SALARY_CALC / loadSalaryCalcConfig):
     * grades, allowances{medical,food,transport}, houseRentRate,
     * otMultiplier, otDivisor, note, effectiveDate, status।
     */
    data class GradeConfig(
        val grades: Map<Int, Double> = mapOf(
            1 to 21500.0, 2 to 20000.0, 3 to 19200.0, 4 to 17000.0, 5 to 9875.0),
        val medical: Double = MEDICAL, val food: Double = FOOD,
        val transport: Double = TRANSPORT,
        val houseRentRate: Double = HOUSE_RATE,
        val otMultiplier: Double = OT_MULTIPLIER,
        val otDivisor: Double = OT_DIVISOR,
        val note: String = "প্রাথমিক মডেল—সরকারি গেজেট প্রকাশিত হলে সংশোধনযোগ্য",
        val effectiveDate: String = "2026-12-01",
        val status: String = "provisional"
    ) {
        val fixedAllowances: Double get() = medical + food + transport
    }

    val DEFAULT_GRADE_CONFIG = GradeConfig()

    /** /api/public/salary-calculator-এর config JSON → GradeConfig (ঘাটতি ক্ষেত্রে ডিফল্ট) */
    fun parseGradeConfig(cfg: org.json.JSONObject?): GradeConfig {
        if (cfg == null) return DEFAULT_GRADE_CONFIG
        val d = DEFAULT_GRADE_CONFIG
        val g = cfg.optJSONObject("grades")
        val grades = if (g == null) d.grades else (1..5).associateWith {
            g.optDouble(it.toString(), d.grades[it] ?: 0.0) }
        val a = cfg.optJSONObject("allowances")
        fun num(o: org.json.JSONObject?, k: String, old: Double): Double {
            val v = o?.optDouble(k, old) ?: old
            return if (v.isFinite()) v else old
        }
        return GradeConfig(
            grades = grades,
            medical = num(a, "medical", d.medical),
            food = num(a, "food", d.food),
            transport = num(a, "transport", d.transport),
            houseRentRate = num(cfg, "houseRentRate", d.houseRentRate),
            otMultiplier = num(cfg, "otMultiplier", d.otMultiplier),
            otDivisor = num(cfg, "otDivisor", d.otDivisor)
                .takeIf { it != 0.0 } ?: d.otDivisor,
            note = cfg.optString("note").ifBlank { d.note },
            effectiveDate = cfg.optString("effectiveDate")
                .ifBlank { d.effectiveDate },
            status = cfg.optString("status").ifBlank { d.status })
    }

    /** সর্বমোট বেতন থেকে কাঠামো: basic=(total-2450)/1.5, house=basic*0.5 */
    fun structureFromTotal(total: Double): Structure =
        structureFromTotal(total, DEFAULT_GRADE_CONFIG)

    /** মূল calculateSalaryEstimate() হুবহু: সার্ভার কনফিগের সব মান দিয়ে */
    fun structureFromTotal(total: Double, c: GradeConfig): Structure {
        val fixed = c.fixedAllowances
        val den = 1 + c.houseRentRate
        if (!total.isFinite() || total <= fixed || den <= 0)
            return Structure(0.0, 0.0, c.medical, c.transport, c.food, 0.0)
        val basic = (total - fixed) / den
        val ot = if (c.otDivisor != 0.0)
            basic * c.otMultiplier / c.otDivisor else 0.0
        return Structure(basic, basic * c.houseRentRate, c.medical,
            c.transport, c.food, ot)
    }

    /** ratesOf(): rate = basic/208*2 */
    fun otRate(basic: Double) = basic / OT_DIVISOR * OT_MULTIPLIER

    /** ratesOf(): sal = সব উপাদানের যোগ + adj; perDay = sal/30 */
    fun monthlySalary(e: Structure, adj: Double = 0.0) = e.total + adj
    fun perDay(salary: Double) = salary / 30.0

    data class Allowances(val tiffin: Double, val night: Double)

    /**
     * নাইট/টিফিন বিলের নিয়ম — মূল nightTiffinRulesFor() হুবহু।
     * bill: "tiffin"|"night"; op: "eq" (ঠিক সমান) | "min" (কমপক্ষে) |
     * "gt" (এর বেশি) | "range" (hours..maxHours-এর মধ্যে)।
     * নিয়ম অ্যাকাউন্টভিত্তিক সংরক্ষিত হয় (মূল sal_<account>.nightTiffinRules);
     * Native-এ SalaryStructureData-র সঙ্গে SalaryStore-এ থাকে।
     */
    data class NightTiffinRule(
        val shift: String, val bill: String, val op: String,
        val hours: Double, val maxHours: Double = hours,
        val amount: Double, val extra: String = ""
    )

    /** nightTiffinRulesFor()-এর ডিফল্ট নিয়ম হুবহু */
    val DEFAULT_NIGHT_TIFFIN_RULES = listOf(
        NightTiffinRule("General", "tiffin", "eq", TIFFIN_OT_MIN, TIFFIN_OT_MIN,
            TIFFIN_AMT, "ঠিক ৫ ঘণ্টা ওভারটাইম"),
        NightTiffinRule("General", "night", "eq", GENERAL_NIGHT_OT, GENERAL_NIGHT_OT,
            GENERAL_NIGHT_AMT, "ঠিক ৭ ঘণ্টা ওভারটাইম"),
        NightTiffinRule(NIGHT_SHIFT, "night", "min", 1.0, 1.0,
            NIGHT_AMT, "১ ঘণ্টা বা বেশি ওভারটাইম")
    )

    /** saveNightTiffinRules()-এর যাচাই হুবহু */
    fun isValidRule(r: NightTiffinRule): Boolean =
        r.shift in listOf("A", "B", "General") &&
            r.bill in listOf("night", "tiffin") &&
            r.op in listOf("eq", "min", "gt", "range") &&
            r.hours.isFinite() && r.hours >= 0 &&
            r.amount.isFinite() && r.amount >= 0 &&
            (r.op != "range" || (r.maxHours.isFinite() && r.maxHours >= r.hours))

    /**
     * dailyAllowances() হুবহু (main 01d615e): নিয়মের তালিকা ক্রমে যাচাই হয়,
     * প্রতি বিলে (tiffin/night) প্রথম মেলা সূত্রটিই কার্যকর — পরের একই বিলের
     * সূত্র আর যোগ হয় না। A শিফটেও নিজস্ব নিয়ম থাকলে বিল পাওয়া যায়।
     */
    fun dailyAllowances(
        shift: String, overtimeHours: Double,
        rules: List<NightTiffinRule> = DEFAULT_NIGHT_TIFFIN_RULES
    ): Allowances {
        val hours = max(0.0, overtimeHours)
        var tiffin = 0.0; var night = 0.0
        var usedTiffin = false; var usedNight = false
        for (r in rules) {
            if (r.shift != shift) continue
            if (r.bill == "tiffin" && usedTiffin) continue
            if (r.bill == "night" && usedNight) continue
            if (r.bill != "tiffin" && r.bill != "night") continue
            val h = max(0.0, r.hours)
            val mx = max(h, r.maxHours)
            val ok = when (r.op) {
                "eq" -> hours == h
                "min" -> hours >= h
                "gt" -> hours > h
                "range" -> hours >= h && hours <= mx
                else -> false
            }
            if (ok) {
                if (r.bill == "tiffin") { tiffin += max(0.0, r.amount); usedTiffin = true }
                else { night += max(0.0, r.amount); usedNight = true }
            }
        }
        return Allowances(tiffin, night)
    }

    data class DayResult(val wage: Double, val ot: Double, val tiffin: Double, val night: Double) {
        val total get() = wage + ot + tiffin + night
    }

    /**
     * অনুপস্থিত/ছুটি/অন্যান্য ছুটিতে OT, টিফিন ও নাইট বিল শূন্য (PR #112)।
     * সরকারি/সাপ্তাহিক ছুটিতে কাজ করলে OT আগের মতোই থাকে।
     */
    val NO_OT_STATUSES = setOf("অনুপস্থিত", "অনুপস্থিতি", "ছুটি", "অন্যান্য ছুটি")
    fun isNoOtStatus(status: String): Boolean = status in NO_OT_STATUSES
    /** কার্যকর OT ঘণ্টা: no-OT অবস্থায় 0, নইলে ঋণাত্মক নয় */
    fun effectiveOtHours(status: String, overtimeHours: Double): Double =
        if (isNoOtStatus(status)) 0.0 else max(0.0, overtimeHours)
    /** অবস্থা অনুযায়ী টিফিন/নাইট: no-OT অবস্থায় দুটোই 0 */
    fun allowancesForStatus(status: String, shift: String, overtimeHours: Double,
                            rules: List<NightTiffinRule> = DEFAULT_NIGHT_TIFFIN_RULES): Allowances =
        if (isNoOtStatus(status)) Allowances(0.0, 0.0)
        else dailyAllowances(shift, overtimeHours, rules)

    /**
     * dayCalc() (PR #112): অনুপস্থিত হলে শুক্রবারেও মজুরি 0; ছুটিতে দৈনিক
     * বেতন আগের মতোই; অনুপস্থিত/ছুটি/অন্যান্য ছুটিতে OT/টিফিন/নাইট 0।
     */
    fun dayCalc(status: String, isFriday: Boolean, overtimeHours: Double, shift: String,
                perDay: Double, rate: Double,
                rules: List<NightTiffinRule> = DEFAULT_NIGHT_TIFFIN_RULES): DayResult {
        val absent = status == "অনুপস্থিত" || status == "অনুপস্থিতি"
        val wage = if (absent) 0.0 else perDay
        val a = allowancesForStatus(status, shift, overtimeHours, rules)
        return DayResult(wage, effectiveOtHours(status, overtimeHours) * rate,
            a.tiffin, a.night)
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
