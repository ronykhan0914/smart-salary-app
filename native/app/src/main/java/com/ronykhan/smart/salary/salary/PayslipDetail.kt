package com.ronykhan.smart.salary.salary

import com.ronykhan.smart.salary.data.DailyRecord
import kotlin.math.max

/**
 * পে-স্লিপের পূর্ণ বিবরণ — index.html slip() হুবহু।
 * অর্জিত আয়: মূল মজুরী/বাড়ি ভাড়া/চিকিৎসা/যাতায়াত/খাদ্য/মোট বেতন,
 * টিফিন বিল, নাইট বিল, বকেয়া, উপস্থিতি বোনাস, শিফট ভাতা, উৎসব বোনাস,
 * মোট ওভারটাইম প্রদেয়, মোট প্রদেয় (gross)।
 * কর্তন: বাস ভাড়া, স্বজন, অগ্রিম ঋণ, কিউ এস, মাতৃত্বকালীন সমন্বয়, অগ্রিম,
 * সমন্বয়, অনুপস্থিত, ভবিষ্যৎ তহবিল, আয়কর, রেভেনিউ স্ট্যাম্প, বিনা বেতনে কর্তন,
 * মোট কর্তন, নেট প্রদেয় (net = gross - deductions)।
 * শেয়ার/PDF প্রিন্ট ধাপ ৫-এ (বর্তমান অ্যাপের savePayslipPng/printPayslip-এর Native রূপ)।
 */
object PayslipDetail {
    data class Inputs(
        val arrears: Double = 0.0, val bonus: Double = 0.0, val shiftBonus: Double = 0.0,
        val festival: Double = 0.0, val adjustment: Double = 0.0,
        val fund: Double = 0.0, val bus: Double = 0.0, val relativeDed: Double = 0.0,
        val loan: Double = 0.0, val qsDed: Double = 0.0, val maternityAdjustment: Double = 0.0,
        val advance: Double = 0.0, val absenceDed: Double = 0.0, val tax: Double = 0.0,
        val stamp: Double = 0.0, val unpaidDed: Double = 0.0
    )

    data class Detail(
        val structure: SalaryCalculator.Structure, val salaryTotal: Double,
        val tiffin: Double, val night: Double, val otHours: Double, val otRate: Double,
        val ot: Double, val gross: Double, val deductions: Double, val net: Double,
        val inputs: Inputs
    )

    fun build(
        records: List<DailyRecord>, monthlyTotal: Double, inputs: Inputs,
        rules: List<SalaryCalculator.NightTiffinRule> =
            SalaryCalculator.DEFAULT_NIGHT_TIFFIN_RULES
    ): Detail {
        val s = MonthSummary.summarize(records, monthlyTotal, rules)
        val structure = SalaryCalculator.structureFromTotal(monthlyTotal)
        val p = SalaryCalculator.payslip(
            salaryTotal = monthlyTotal,
            tiffinNightTotal = s.allowanceTotal,
            arrears = inputs.arrears, bonus = inputs.bonus, shiftBonus = inputs.shiftBonus,
            festival = inputs.festival, ot = s.otTotal, adjustment = inputs.adjustment,
            fund = max(0.0, inputs.fund), bus = inputs.bus, relativeDed = inputs.relativeDed,
            loan = inputs.loan, qsDed = inputs.qsDed,
            maternityAdjustment = max(0.0, inputs.maternityAdjustment),
            advance = inputs.advance, absenceDed = inputs.absenceDed,
            tax = inputs.tax, stamp = inputs.stamp, unpaidDed = inputs.unpaidDed
        )
        return Detail(structure, monthlyTotal, s.tiffinTotal, s.nightTotal,
            s.overtimeHours, structure.otRate, s.otTotal, p.gross, p.deductions, p.net, inputs)
    }

    /**
     * স্ক্রিনের slip() হিসাব থেকেই PDF বিবরণ (মূল printPayslip একই
     * slip() HTML ছাপে — স্ক্রিন = PDF)। গ্রেড-সূত্রে নতুন basic নয়;
     * উপাদান/OT হার/ti/ni/gross/net সব স্ক্রিনের মান।
     */
    fun buildFromCalc(calc: SalaryLogic.PayslipCalc, inputs: Inputs): Detail {
        val c = calc.components
        val structure = SalaryCalculator.Structure(
            basic = c["basic"] ?: 0.0, house = c["house"] ?: 0.0,
            medical = c["medical"] ?: 0.0, travel = c["travel"] ?: 0.0,
            food = c["food"] ?: 0.0, otRate = calc.otRate)
        return Detail(
            structure, calc.salaryTotal, calc.tiffin, calc.night,
            calc.hours, calc.otRate, calc.ot, calc.gross,
            calc.deductions, calc.net, inputs)
    }
}
