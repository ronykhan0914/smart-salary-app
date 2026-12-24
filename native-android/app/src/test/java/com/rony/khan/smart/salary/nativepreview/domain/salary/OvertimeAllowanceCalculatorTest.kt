package com.rony.khan.smart.salary.nativepreview.domain.salary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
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
    @Test fun aShiftFiveAndSevenHoursHaveNoAllowance() {
        listOf(5.0, 7.0).forEach { hours ->
            assertEquals(AllowanceCalculation.Known(OvertimeAllowance(0, 0)),
                OvertimeAllowanceCalculator.calculate(ShiftType.A, hours))
        }
    }
    @Test fun bShiftDocumentedHoursPayNightAllowance() {
        listOf(3.0, 5.0, 5.5).forEach { hours ->
            assertEquals(AllowanceCalculation.Known(OvertimeAllowance(0, 45)),
                OvertimeAllowanceCalculator.calculate(ShiftType.B, hours))
        }
    }
    @Test fun undocumentedHoursAreNotGuessed() {
        assertSame(AllowanceCalculation.RuleNotSpecified,
            OvertimeAllowanceCalculator.calculate(ShiftType.GENERAL, 6.0))
    }
}