package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.salary.SalaryStore
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class MigrationParityTest {
    @Test fun legacyHolidayCalendarMapsToNativeDateSets() {
        val source = JSONObject(
            """{"2027-01":{"official":["2027-01-01","2027-01-26"],"other":["2027-01-15"]},"2027-02":{"official":["2027-02-21"],"other":["2027-02-21","2027-02-28"]}}"""
        )
        val (official, other) = SalaryStore.parseLegacyCalendarHolidays(source)
        assertEquals(setOf("2027-01-01", "2027-01-26", "2027-02-21"), official)
        assertEquals(setOf("2027-01-15", "2027-02-28"), other)
    }

    @Test fun malformedAndWrongMonthHolidayDatesAreIgnored() {
        val source = JSONObject(
            """{"2027-01":{"official":["2027-01-05","2027-02-05","bad"],"other":["2027-01-09","2027-01-9"]}}"""
        )
        val (official, other) = SalaryStore.parseLegacyCalendarHolidays(source)
        assertEquals(setOf("2027-01-05"), official)
        assertEquals(setOf("2027-01-09"), other)
    }
}
