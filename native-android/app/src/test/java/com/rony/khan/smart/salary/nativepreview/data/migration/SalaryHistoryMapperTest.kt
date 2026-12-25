package com.rony.khan.smart.salary.nativepreview.data.migration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SalaryHistoryMapperTest {
    @Test fun mapsSavedSalaryHistoryWithManualAndAutoFieldsPreserved() {
        val rows = SalaryHistoryMapper.map(
            listOf(LegacyStorageValue(
                "rec_employee01",
                """[{"y":2026,"m":12,"v":3,"autoFinalized":true,"pay":15900,"fund":500},{"y":2026,"m":11,"manualFields":true,"manualPay":12000}]"""
            ))
        )
        assertEquals(2, rows.size)
        assertEquals("saved", rows[0].recordType)
        assertEquals(15900.0, rows[0].payAmount!!, 0.0)
        assertTrue(rows[0].rawJson.contains("autoFinalized"))
        assertTrue(rows[1].rawJson.contains("manualFields"))
    }

    @Test fun mapsLegacyExcelHistoryAndPayslipDetail() {
        val rows = SalaryHistoryMapper.map(
            listOf(LegacyStorageValue(
                "accts",
                """{"employee01":{"hist":[[2024,1,25000],[2024,2,26000]],"detail":{"y":2025,"m":3,"pay":31000,"custom":"keep"}}}"""
            ))
        )
        assertEquals(3, rows.size)
        assertEquals("excel", rows[0].recordType)
        assertEquals(25000.0, rows[0].payAmount!!, 0.0)
        assertEquals("slip", rows[2].recordType)
        assertTrue(rows[2].rawJson.contains("custom"))
    }

    @Test fun invalidHistoryRowsAreIgnoredLikeLegacyRecsResolver() {
        val rows = SalaryHistoryMapper.map(
            listOf(LegacyStorageValue("rec_employee01", """[{"y":0,"m":13},{"y":2026,"m":12,"pay":100}]"""))
        )
        assertEquals(1, rows.size)
        assertEquals(2026, rows.single().year)
    }

    @Test fun unrelatedKeysDoNotCreateSalaryHistory() {
        assertTrue(SalaryHistoryMapper.map(listOf(LegacyStorageValue("day_employee01", "[]"))).isEmpty())
    }
}
