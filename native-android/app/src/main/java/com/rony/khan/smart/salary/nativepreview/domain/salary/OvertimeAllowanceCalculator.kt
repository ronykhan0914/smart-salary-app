package com.rony.khan.smart.salary.nativepreview.domain.salary

enum class ShiftType { GENERAL, A, B }

data class OvertimeAllowance(val tiffinAmount: Int, val nightAmount: Int)

sealed interface AllowanceCalculation {
    data class Known(val allowance: OvertimeAllowance) : AllowanceCalculation
    data object RuleNotSpecified : AllowanceCalculation
}

/**
 * Direct Kotlin port of the production main-branch dailyAllowances() rules.
 * General: exactly 5h = ৳22 tiffin; exactly 7h = ৳100 night.
 * A: no allowance. B: 1h or more = fixed ৳45 night.
 */
object OvertimeAllowanceCalculator {
    fun calculate(shift: ShiftType, overtimeHours: Double): AllowanceCalculation {
        val hours = overtimeHours.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val amount = when (shift) {
            ShiftType.A -> OvertimeAllowance(0, 0)
            ShiftType.B -> if (hours >= 1.0) OvertimeAllowance(0, 45) else OvertimeAllowance(0, 0)
            ShiftType.GENERAL -> when (hours) {
                5.0 -> OvertimeAllowance(22, 0)
                7.0 -> OvertimeAllowance(0, 100)
                else -> OvertimeAllowance(0, 0)
            }
        }
        return AllowanceCalculation.Known(amount)
    }
}