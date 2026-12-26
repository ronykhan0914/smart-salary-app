package com.rony.khan.smart.salary.nativepreview.data.migration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyAttendanceMapperTest {
    @Test fun mapsProductionDayFieldsAndPreservesUnknownFields() {
        val rows = DailyAttendanceMapper.map(
            listOf(LegacyStorageValue(
                "day_employee01",
                """[{"d":"2026-12-25","st":"কাজ","sh":"B","ot":"2h","oh":2,"ti":0,"ni":45,"customFlag":"keep"}]"""
            ))
        )
        val row = rows.single()
        assertEquals("employee01", row.accountKey)
        assertEquals("2026-12-25", row.date)
        assertEquals("কাজ", row.status)
        assertEquals("B", row.shift)
        assertEquals(2.0, row.overtimeHours, 0.0)
        assertEquals(45.0, row.nightAmount, 0.0)
        assertTrue(row.rawJson.contains("customFlag"))
    }

    @Test fun duplicateDatesKeepTheirOriginalArrayOrdinals() {
        val rows = DailyAttendanceMapper.map(
            listOf(LegacyStorageValue(
                "day_employee01",
                """[{"d":"2026-12-25","st":"কাজ"},{"d":"2026-12-25","st":"ছুটি"}]"""
            ))
        )
        assertEquals(listOf(0, 1), rows.map { it.rowOrdinal })
    }

    @Test fun ignoresNonAttendanceLegacyKeys() {
        assertTrue(DailyAttendanceMapper.map(
            listOf(LegacyStorageValue("rec_employee01", "[]"))
        ).isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun malformedAttendanceArrayIsRejectedWithoutDroppingRawSnapshot() {
        DailyAttendanceMapper.map(listOf(LegacyStorageValue("day_employee01", "{}")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun missingOrInvalidDateIsRejected() {
        DailyAttendanceMapper.map(listOf(LegacyStorageValue("day_employee01", """[{"st":"কাজ"}]""")))
    }
}
