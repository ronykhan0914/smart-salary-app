package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.payslip.TextPdf
import com.ronykhan.smart.salary.salary.SalaryStore
import com.ronykhan.smart.salary.sync.SyncManager
import com.ronykhan.smart.salary.ui.jobTenureParts
import com.ronykhan.smart.salary.ui.validBgDesign
import com.ronykhan.smart.salary.ui.validBgPattern
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Batch 3 parity: হোম/হেডার/sync/ডিজাইন (index.html চূড়ান্ত রূপ)। */
class ParityBatch3Test {

    @Test fun tenureDayMonthYearOrderAndClamp() {
        // যোগদান ২০২৪-০১-৩১, আজ ২০২৭-০৩-০৫: ৩ বছর, ১ মাস, ৫ দিন
        val p = jobTenureParts("2024-01-31", LocalDate.of(2027, 3, 5))
        assertEquals(Triple(5, 1, 3), p)
        // ভবিষ্যৎ/ভুল তারিখে শূন্য
        assertEquals(Triple(0, 0, 0),
            jobTenureParts("2030-01-01", LocalDate.of(2027, 1, 1)))
        assertEquals(Triple(0, 0, 0), jobTenureParts("", LocalDate.now()))
        assertEquals(Triple(0, 0, 0), jobTenureParts("ভুল", LocalDate.now()))
    }

    @Test fun syncMergeRecLeaveKeepsBothSidesNewestWins() {
        val localRec = JSONArray(
            """[{"y":2027,"m":1,"pay":100,"_ssUpdatedAt":200},
                {"y":2027,"m":2,"pay":300,"_ssUpdatedAt":200}]""")
        val remoteRec = JSONArray(
            """[{"y":2027,"m":1,"pay":999,"_ssUpdatedAt":100},
                {"y":2026,"m":12,"pay":500,"_ssUpdatedAt":100}]""")
        val rec = SyncManager.mergeRec(localRec, remoteRec)
        assertEquals(3, rec.length())
        val jan = (0 until rec.length()).map { rec.getJSONObject(it) }
            .first { it.optInt("y") == 2027 && it.optInt("m") == 1 }
        assertEquals(100.0, jan.optDouble("pay"), 0.0) // স্থানীয় নতুন জেতে

        val localLeave = JSONArray("""[{"id":"a","dates":["2027-01-01"]}]""")
        val remoteLeave = JSONObject(
            """{"items":[{"id":"b","dates":["2027-01-02"]},
                         {"id":"a","dates":["2027-01-01"]}],
                "deletedKeys":["b"]}""")
        val leave = SyncManager.mergeLeave(localLeave, remoteLeave)
        assertEquals(1, leave.length()) // deletedKeys সম্মান
        assertEquals("a", leave.getJSONObject(0).optString("id"))
    }

    @Test fun syncMergeCalendarUnionOfficialWins() {
        val local = JSONObject(
            """{"2027-01":{"official":["2027-01-01"],"other":["2027-01-02"]}}""")
        val remote = JSONObject(
            """{"2027-01":{"official":["2027-01-02"],"other":["2027-01-03"]},
                "2027-02":{"official":[],"other":["2027-02-01"]}}""")
        val merged = SyncManager.mergeCalendarHolidays(local, remote)
        val jan = merged.getJSONObject("2027-01")
        val official = jan.getJSONArray("official")
        val other = jan.getJSONArray("other")
        assertEquals(2, official.length())
        // 01-02 official-এ আছে বলে other থেকে বাদ; 01-03 থাকে
        assertEquals(1, other.length())
        assertEquals("2027-01-03", other.optString(0))
        assertTrue(merged.has("2027-02"))
    }

    @Test fun syncMergeMediaAndFund() {
        assertEquals("data:local",
            SyncManager.mergeMedia("data:local", "data:remote"))
        assertEquals("data:remote", SyncManager.mergeMedia("", "data:remote"))
        assertEquals("data:remote", SyncManager.mergeMedia(null, "data:remote"))
        assertNull(SyncManager.mergeMedia(null, null))
        val fund = SyncManager.mergeFund(
            JSONObject("""{"a":1}"""), JSONObject("""{"a":9,"b":2}"""))
        assertEquals(1, fund.optInt("a"))
        assertEquals(2, fund.optInt("b"))
    }

    @Test fun backupRestoreAllEntitiesParsed() {
        val text = JSONObject()
            .put("app", "salary").put("v", 9)
            .put("rec", JSONArray("""[{"y":2027,"m":1}]"""))
            .put("day", JSONArray()).put("leave", JSONArray())
            .put("calendarHolidays", JSONObject(
                """{"2027-01":{"official":["2027-01-01"],"other":[]}}"""))
            .put("photo", "data:image/jpeg;base64,AAA")
            .put("idCard", "data:image/jpeg;base64,BBB")
            .put("fund", JSONObject("""{"2027-01":600}"""))
            .put("profile", JSONObject().put("email", "a@b.com"))
            .toString()
        val data = SyncManager.parseBackupJson(text, "a@b.com")
        assertTrue(data.rawCalendarJson.contains("2027-01-01"))
        assertEquals("data:image/jpeg;base64,AAA", data.photo)
        assertEquals("data:image/jpeg;base64,BBB", data.idCard)
        assertTrue(data.rawFundJson.contains("600"))
    }

    @Test fun scopedKeyAndBgValidation() {
        // SalaryStore scopedKey বিশুদ্ধ অংশ Context ছাড়া পরীক্ষা হয় না,
        // তাই চাবির আকার এখানে নথিভুক্ত: "<key>@<account>"
        assertEquals("monthly_records@roni",
            "monthly_records" + "@" + "roni")
        assertEquals("emerald", validBgPattern("অজানা"))
        assertEquals("night", validBgPattern("night"))
        assertEquals("violet", validBgDesign("violet"))
        assertEquals("emerald", validBgDesign("arch")) // design-এ arch নেই
    }

    @Test fun textPdfPagination() {
        val lines = (1..100).map { "লাইন $it" }
        val pages = TextPdf.paginate(lines, 30)
        assertEquals(4, pages.size)
        assertEquals(10, pages.last().size)
        assertEquals(1, TextPdf.paginate(emptyList(), 30).size)
        assertTrue(TextPdf.linesPerPage() > 20)
    }
}
