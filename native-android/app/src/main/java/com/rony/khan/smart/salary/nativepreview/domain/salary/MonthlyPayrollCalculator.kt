package com.rony.khan.smart.salary.nativepreview.domain.salary

data class MonthlyBonusBreakdown(
    val attendanceBonus: Double = 0.0,
    val shiftBonus: Double = 0.0,
    val festivalBonus: Double = 0.0,
    val leaveDays: Int = 0,
    val absentDays: Int = 0,
    val dutyDays: Int = 0,
    val workingDays: Int = 0,
    val recordedWorkdays: Int = 0,
    val isComplete: Boolean = false
)

data class MonthlyPayrollResult(
    val baseSalary: Double,
    val overtimeRate: Double,
    val overtimePay: Double,
    val tiffinAndNight: Double,
    val gross: Double,
    val fundDeduction: Double,
    val transportDeduction: Double,
    val attendanceBonus: Double,
    val shiftBonus: Double,
    val festivalBonus: Double,
    val leaveDays: Int,
    val absentDays: Int,
    val dutyDays: Int,
    val workingDays: Int,
    val recordedWorkdays: Int,
    val isComplete: Boolean,
    val netPay: Double
)

/**
 * Port of production histAutoTotal() arithmetic.
 * Calendar eligibility/bonus qualification is supplied by MonthlyBonusBreakdown;
 * this calculator deliberately does not invent missing attendance-calendar rules.
 */
object MonthlyPayrollCalculator {
    fun calculate(
        earnings: Map<String, Double>,
        adjustment: Double,
        basic: Double,
        overtimeHours: Double,
        recordedTiffinAndNight: Double,
        fundDeduction: Double,
        transportDeduction: Double,
        bonuses: MonthlyBonusBreakdown,
        overtimeRateOverride: Double? = null
    ): MonthlyPayrollResult {
        val base = earnings.values.sum() + adjustment
        val defaultRate = basic / 208.0 * 2.0
        val rate = overtimeRateOverride?.takeIf { it.isFinite() && it != 0.0 } ?: defaultRate
        val hours = (overtimeHours.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0)
        val overtime = hours * rate
        val tn = recordedTiffinAndNight.takeIf { it.isFinite() } ?: 0.0
        val fund = fundDeduction.takeIf { it.isFinite() } ?: 0.0
        val transport = transportDeduction.takeIf { it.isFinite() } ?: 0.0
        val attendance = bonuses.attendanceBonus.takeIf { it.isFinite() } ?: 0.0
        val shift = bonuses.shiftBonus.takeIf { it.isFinite() } ?: 0.0
        val festival = bonuses.festivalBonus.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        val gross = base + attendance + shift + festival + tn + overtime
        val net = floorToTwoDecimals(gross - fund - transport)

        return MonthlyPayrollResult(
            baseSalary = base,
            overtimeRate = rate,
            overtimePay = overtime,
            tiffinAndNight = tn,
            gross = gross,
            fundDeduction = fund,
            transportDeduction = transport,
            attendanceBonus = attendance,
            shiftBonus = shift,
            festivalBonus = festival,
            leaveDays = bonuses.leaveDays,
            absentDays = bonuses.absentDays,
            dutyDays = bonuses.dutyDays,
            workingDays = bonuses.workingDays,
            recordedWorkdays = bonuses.recordedWorkdays,
            isComplete = bonuses.isComplete,
            netPay = net
        )
    }

    fun calculateForMonth(
        year: Int,
        month: Int,
        entries: List<DailyEntry>,
        bonusSettings: MonthlyBonusSettings,
        earnings: Map<String, Double>,
        adjustment: Double,
        basic: Double,
        overtimeHours: Double,
        recordedTiffinAndNight: Double,
        fundDeduction: Double,
        transportDeduction: Double,
        overtimeRateOverride: Double? = null
    ): MonthlyPayrollResult {
        val bonus = MonthlyBonusCalculator.calculate(year, month, entries, bonusSettings)
        return calculate(
            earnings = earnings,
            adjustment = adjustment,
            basic = basic,
            overtimeHours = overtimeHours,
            recordedTiffinAndNight = recordedTiffinAndNight,
            fundDeduction = fundDeduction,
            transportDeduction = transportDeduction,
            bonuses = MonthlyBonusBreakdown(
                attendanceBonus = bonus.attendanceBonus,
                shiftBonus = bonus.shiftBonus,
                festivalBonus = bonus.festivalBonus,
                leaveDays = bonus.leaveDays,
                absentDays = bonus.absentDays,
                dutyDays = bonus.dutyDays,
                workingDays = bonus.workingDays,
                recordedWorkdays = bonus.recordedWorkdays,
                isComplete = bonus.isComplete
            ),
            overtimeRateOverride = overtimeRateOverride
        )
    }

    // Match JavaScript Math.round(value * 100) / 100 for ordinary payroll amounts.
    private fun floorToTwoDecimals(value: Double): Double = kotlin.math.floor(value * 100.0 + 0.5) / 100.0
}
