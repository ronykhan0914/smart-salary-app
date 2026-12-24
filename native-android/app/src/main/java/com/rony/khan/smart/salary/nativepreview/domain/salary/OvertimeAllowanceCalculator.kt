package com.rony.khan.smart.salary.nativepreview.domain.salary

enum class ShiftType { GENERAL, A, B }

data class OvertimeAllowance(val tiffinAmount: Int, val nightAmount: Int)

sealed interface AllowanceCalculation {
    data class Known(val allowance: OvertimeAllowance) : AllowanceCalculation
    data object RuleNotSpecified : AllowanceCalculation
}

/** Only owner-documented golden cases are encoded. Other values remain unspecified. */
object OvertimeAllowanceCalculator {
    fun calculate(shift: ShiftType, overtimeHours: Double): AllowanceCalculation {
        val amount = when (shift) {
            ShiftType.GENERAL -> when (overtimeHours) {
                5.0 -> OvertimeAllowance(22, 0)
                7.0 -> OvertimeAllowance(0, 100)
                else -> null
            }
            ShiftType.A -> when (overtimeHours) {
                5.0, 7.0 -> OvertimeAllowance(0, 0)
                else -> null
            }
            ShiftType.B -> when (overtimeHours) {
                3.0, 5.0, 5.5 -> OvertimeAllowance(0, 45)
                else -> null
            }
        }
        return amount?.let { AllowanceCalculation.Known(it) } ?: AllowanceCalculation.RuleNotSpecified
    }
}