package com.rony.khan.smart.salary.nativepreview.domain.salary

import org.junit.Assert.assertEquals
import org.junit.Test

class OvertimeAllowanceCalculatorTest {
    @Test fun generalFiveHoursPaysTiffinOnly() {
        assertEquals(AllowanceCalculation.Known(OvertimeAllowance(22, 0)),
            OvertimeAllowanceCalculator.calculate(ShiftType.GENERAL, 5.0))
    }

    @Test fun generalSevenHoursPaysNightOnly() {
        assertEquals(AllowanceCalculation.Known(OvertimeAllowance(0, 100)),
            OvertimeAllowanceCalculator.calculate(ShiftType.GENERAL, 7.0))
    }

    @Test fun generalOtherHoursPayNoAllowance() {
        listOf(0.0, 1.0, 4.5, 5.5, 6.0, 8.0).forEach { hours ->
            assertEquals(AllowanceCalculation.Known(OvertimeAllowance(0, 0)),
                OvertimeAllowanceCalculator.calculate(ShiftType.GENERAL, hours))
        }
    }

    @Test fun aShiftAlwaysHasNoAllowance() {
        listOf(0.0, 1.0, 5.0, 7.0, 12.0).forEach { hours ->
            assertEquals(AllowanceCalculation.Known(OvertimeAllowance(0, 0)),
                OvertimeAllowanceCalculator.calculate(ShiftType.A, hours))
        }
    }

    @Test fun bShiftPaysFixedNightAllowanceFromOneHour() {
        listOf(1.0, 2.0, 3.0, 5.0, 5.5, 7.0, 12.0).forEach { hours ->
            assertEquals(AllowanceCalculation.Known(OvertimeAllowance(0, 45)),
                OvertimeAllowanceCalculator.calculate(ShiftType.B, hours))
        }
    }

    @Test fun bShiftBelowOneHourHasNoAllowance() {
        listOf(0.0, 0.5, 0.99).forEach { hours ->
            assertEquals(AllowanceCalculation.Known(OvertimeAllowance(0, 0)),
                OvertimeAllowanceCalculator.calculate(ShiftType.B, hours))
        }
    }

    @Test fun negativeAndNonFiniteHoursAreSafe() {
        listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { hours ->
            assertEquals(AllowanceCalculation.Known(OvertimeAllowance(0, 0)),
                OvertimeAllowanceCalculator.calculate(ShiftType.B, hours))
        }
    }
}