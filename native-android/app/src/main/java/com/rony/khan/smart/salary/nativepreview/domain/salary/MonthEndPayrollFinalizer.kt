package com.rony.khan.smart.salary.nativepreview.domain.salary

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.floor

data class AutoFinalizedPayroll(
    val year: Int,
    val month: Int,
    val finalizedAt: String,
    val baseSalary: Double,
    val overtimeHours: Double,
    val overtimeRate: Double,
    val overtimePay: Double,
    val attendanceBonus: Double,
    val shiftBonus: Double,
    val festivalBonus: Double,
    val tiffin: Double,
    val night: Double,
    val dailyBills: Double,
    val fundDeduction: Double,
    val transportDeduction: Double,
    val additions: Double,
    val deductions: Double,
    val netPay: Double
)

/**
 * Pure domain port of autoFinalizeCompletedMonths().
 * Persistence/upsert is intentionally left to the repository layer.
 */
object MonthEndPayrollFinalizer {
    fun calculate(
        year: Int,
        month: Int,
        now: LocalDate,
        entries: List<DailyEntry>,
        earnings: Map<String, Double>,
        adjustment: Double,
        basic: Double,
        fundDeduction: Double,
        transportDeduction: Double,
        bonusSettings: MonthlyBonusSettings,
        existingRecordIsAutoFinalized: Boolean? = null
    ): AutoFinalizedPayroll? {
        require(month in 1..12) { "month must be 1..12" }
        val nextMonthStart = YearMonth.of(year, month).plusMonths(1).atDay(1)
        if (now.isBefore(nextMonthStart)) return null
        val bonus = MonthlyBonusCalculator.calculate(year, month, entries, bonusSettings)
        if (!bonus.isComplete) return null
        if (existingRecordIsAutoFinalized == false) return null

        val rate = basic / 208.0 * 2.0
        val monthEntries = entries.filter {
            runCatching { LocalDate.parse(it.date) }.getOrNull()
                ?.let { date -> date.year == year && date.monthValue == month } == true
        }
        val hours = monthEntries.sumOf { (it.overtimeHours.takeIf { h -> h.isFinite() } ?: 0.0).coerceAtLeast(0.0) }
        val overtime = hours * rate
        val fund = (fundDeduction.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0)
        val transport = (transportDeduction.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0)
        val base = earnings.values.sum() + adjustment
        val dailyBills = monthEntries.sumOf { entry ->
            val shift = when (entry.shift) {
                "A" -> ShiftType.A
                "B" -> ShiftType.B
                "General" -> ShiftType.GENERAL
                else -> null
            }
            val allowance = when (shift) {
                ShiftType.A -> OvertimeAllowance(0, 0)
                ShiftType.B -> (OvertimeAllowanceCalculator.calculate(ShiftType.B, entry.overtimeHours) as AllowanceCalculation.Known).allowance
                ShiftType.GENERAL -> (OvertimeAllowanceCalculator.calculate(ShiftType.GENERAL, entry.overtimeHours) as AllowanceCalculation.Known).allowance
                null -> OvertimeAllowance(0, 0)
            }
            allowance.tiffinAmount.toDouble() + allowance.nightAmount.toDouble()
        }
        val attendance = bonus.attendanceBonus
        val shift = bonus.shiftBonus
        // Production auto-finalization writes festival=0 and excludes festival bonus from additions.
        val additions = attendance + shift + overtime + dailyBills
        val deductions = fund + transport
        val pay = floor((base + additions - deductions) * 100.0 + 0.5) / 100.0

        return AutoFinalizedPayroll(
            year = year,
            month = month,
            finalizedAt = now.toString(),
            baseSalary = base,
            overtimeHours = hours,
            overtimeRate = rate,
            overtimePay = overtime,
            attendanceBonus = attendance,
            shiftBonus = shift,
            festivalBonus = 0.0,
            tiffin = monthEntries.sumOf { entry ->
                if (entry.shift == "General" && entry.overtimeHours == 5.0) 22.0 else 0.0
            },
            night = monthEntries.sumOf { entry ->
                when {
                    entry.shift == "B" && entry.overtimeHours >= 1.0 -> 45.0
                    entry.shift == "General" && entry.overtimeHours == 7.0 -> 100.0
                    else -> 0.0
                }
            },
            dailyBills = dailyBills,
            fundDeduction = fund,
            transportDeduction = transport,
            additions = additions,
            deductions = deductions,
            netPay = pay
        )
    }
}
