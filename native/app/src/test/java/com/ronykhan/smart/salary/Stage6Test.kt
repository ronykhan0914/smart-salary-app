package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.sync.SyncManager
import com.ronykhan.smart.salary.ui.paletteFor
import com.ronykhan.smart.salary.util.MonthEndFinalizer
import com.ronykhan.smart.salary.util.OcrSalaryTextParser
import com.ronykhan.smart.salary.util.XlsxParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.YearMonth
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Stage6Test {
    @Test fun deletedKeysExcludeReadded() {
        // মোছা ২ দিনের একটি আবার যোগ হলে শুধু অন্যটি deletedKeys-এ যাবে
        val send = SyncManager.deletedKeysToSend(
            setOf("2026-12-01", "2026-12-02"), setOf("2026-12-02", "2026-12-03"))
        assertEquals(listOf("2026-12-01"), send)
    }

    @Test fun deletedKeysEmptyWhenNothingDeleted() {
        assertEquals(emptyList<String>(),
            SyncManager.deletedKeysToSend(emptySet(), setOf("2026-12-01")))
    }

    @Test fun palettesDifferAndDefaultIsEmerald() {
        assertNotEquals(paletteFor("light").bg, paletteFor("emerald").bg)
        assertNotEquals(paletteFor("dark").card, paletteFor("emerald").card)
        assertEquals(paletteFor("emerald"), paletteFor("unknown"))
    }

    @Test fun paletteForCachesSameTheme() {
        // performance: একই থিমে বারবার ডাকলে একই object (নতুন তৈরি নয়)
        assertSame(paletteFor("ocean"), paletteFor("ocean"))
    }

    private fun sampleXlsx(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, xml: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            entry("xl/workbook.xml",
                """<?xml version="1.0"?><workbook xmlns:r="urn:r"><sheets>""" +
                    """<sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            entry("xl/_rels/workbook.xml.rels",
                """<?xml version="1.0"?><Relationships>""" +
                    """<Relationship Id="rId1" Target="worksheets/sheet1.xml"/>""" +
                    """</Relationships>""")
            entry("xl/sharedStrings.xml",
                """<?xml version="1.0"?><sst count="3" uniqueCount="3">""" +
                    """<si><t>year</t></si><si><t>January</t></si>""" +
                    """<si><t>ফেব্রুয়ারি</t></si></sst>""")
            entry("xl/worksheets/sheet1.xml",
                """<?xml version="1.0"?><worksheet><sheetData>""" +
                    """<row r="1"><c r="A1" t="s"><v>0</v></c>""" +
                    """<c r="B1" t="inlineStr"><is><t>month</t></is></c></row>""" +
                    """<row r="2"><c r="A2"><v>2024</v></c>""" +
                    """<c r="B2" t="s"><v>1</v></c><c r="C2"><v>25000</v></c>""" +
                    """<c r="D2"><v>1500</v></c><c r="E2"><v>12</v></c></row>""" +
                    """<row r="3"><c r="A3"><v>2024</v></c>""" +
                    """<c r="B3" t="s"><v>2</v></c><c r="C3"><v>26000.5</v></c></row>""" +
                    """</sheetData></worksheet>""")
        }
        return out.toByteArray()
    }

    @Test fun xlsxParsesSharedInlineAndNumbers() {
        val bytes = sampleXlsx()
        assertTrue(XlsxParser.isXlsx(bytes))
        val rows = XlsxParser.parse(ByteArrayInputStream(bytes))
        assertEquals(listOf("year", "month"), rows[0])
        assertEquals(listOf("2024", "January", "25000", "1500", "12"), rows[1])
        val salary = XlsxParser.salaryRows(rows)
        assertEquals(2, salary.size)
        assertEquals(XlsxParser.SalaryRow(2024, 1, 25000.0, 1500.0, 12.0), salary[0])
        assertEquals(2, salary[1].month) // বাংলা মাসের নাম
        assertEquals(26000.5, salary[1].takeHomePay, 0.001)
    }

    @Test fun ocrParserReadsBanglaAndEnglishLabels() {
        val f = OcrSalaryTextParser.parse(
            "Basic Salary: 12,500\nবাড়ি ভাড়া ভাতা ৬,২৫০\n" +
                "Medical Allowance 750\nNet Payable 19,500")
        assertEquals(12500.0, f.basic!!, 0.001)
        assertEquals(6250.0, f.houseRent!!, 0.001)
        assertEquals(750.0, f.medical!!, 0.001)
        assertEquals(19500.0, f.netPayable!!, 0.001)
        assertEquals(null, f.food)
    }

    @Test fun monthEndPendingExcludesCurrentAndFinalized() {
        val pending = MonthEndFinalizer.pendingMonths(
            today = YearMonth.of(2027, 1),
            monthsWithDailyRecords = setOf(
                YearMonth.of(2026, 11), YearMonth.of(2026, 12),
                YearMonth.of(2027, 1)),
            finalizedMonths = setOf(YearMonth.of(2026, 11)))
        assertEquals(listOf(YearMonth.of(2026, 12)), pending)
    }
}
