package com.rony.khan.smart.salary.nativepreview.domain.salary

import java.time.LocalDate

/**
 * Kotlin port of the production ratesOf() and dayCalc() rules in main/index.html.
 * Keep these rules aligned with the legacy implementation until parity is proven.
 */
data class SalaryRates(
    val monthlySalary: Double,
    val perDay: Double,
    val overtimeHourlyRate: Double
)

data class DailyEntry(
    val date: String,
    val status: String,
    val overtimeHours: Double,
    val shift: String
)

data class DailySalary(
    val wage: Double,
    val overtime: Double,
    val tiffinAllowance: Double,
    val nightAllowance: Double
) {
    val total: Double
        get() = wage + overtime + tiffinAllowance + nightAllowance
}

object DailySalaryCalculator {
    fun rates(
        earnings: Map<String, Double>,
        adjustment: Double,
        basic: Double
    ): SalaryRates {
        val monthly = earnings.values.sum() + adjustment
        return SalaryRates(
            monthlySalary = monthly,
            perDay = monthly / 30.0,
            overtimeHourlyRate = basic / 208.0 * 2.0
        )
    }

    fun calculate(entry: DailyEntry, rates: SalaryRates): DailySalary {
        val isFriday = runCatching { LocalDate.parse(entry.date).dayOfWeek.value == 5 }
            .getOrDefault(false)
        val isAbsent = entry.status == "অনুপস্থিত" || entry.status == "অনুপস্থিতি"

        // Production rule: Friday receives per-day wage even when marked absent.
        val wage = if (isFriday || !isAbsent) rates.perDay else 0.0
        val overtime = (entry.overtimeHours.takeIf { it.isFinite() } ?: 0.0) * rates.overtimeHourlyRate
        val amounts = when (entry.shift) {
            "A" -> OvertimeAllowance(0, 0)
            "B" -> OvertimeAllowanceCalculator.calculate(ShiftType.B, entry.overtimeHours)
                .let { (it as AllowanceCalculation.Known).allowance }
            "General" -> OvertimeAllowanceCalculator.calculate(ShiftType.GENERAL, entry.overtimeHours)
                .let { (it as AllowanceCalculation.Known).allowance }
            else -> OvertimeAllowance(0, 0)
        }

        return DailySalary(
            wage = wage,
            overtime = overtime,
            tiffinAllowance = amounts.tiffinAmount.toDouble(),
            nightAllowance = amounts.nightAmount.toDouble()
        )
    }
}
