package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.push.PushMessageRules
import com.ronykhan.smart.salary.salary.OcrPayslipLayout
import com.ronykhan.smart.salary.util.OcrSalaryTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ব্যাচ B: OCR লাইন/ক্ষেত্র ও FCM TTL/channel নিয়ম */
class BatchBOcrFcmTest {

    @Test fun ocrCleanLinesNormalizesAndCaps() {
        val lines = OcrPayslipLayout.cleanLines(
            listOf("  Basic | 11,167 ", "", "• House   Rent 5,584"))
        assertEquals(listOf("Basic I 11,167", "House Rent 5,584"), lines)
        val many = OcrPayslipLayout.cleanLines(List(200) { "line $it" })
        assertEquals(120, many.size)
    }

    @Test fun ocrParserFillsEnglishPayslipFields() {
        val f = OcrSalaryTextParser.parse(
            "Basic 11,167\nHouse Rent 5,584\nMedical 750\n" +
                "Conveyance 450\nFood 1,250\nNet Payable 20,390")
        assertEquals(11167.0, f.basic!!, 0.0)
        assertEquals(5584.0, f.houseRent!!, 0.0)
        assertEquals(750.0, f.medical!!, 0.0)
        assertEquals(450.0, f.travel!!, 0.0)
        assertEquals(1250.0, f.food!!, 0.0)
        assertEquals(20390.0, f.netPayable!!, 0.0)
    }

    @Test fun ocrLayoutNeedsFourMatches() {
        val v = OcrPayslipLayout.Values(
            basic = "১১,১৬৭", house = "৫,৫৮৪", medical = "৭৫০",
            food = "১,২৫০", net = "২০,৩৯০")
        val rows = OcrPayslipLayout.matchedRows(
            listOf("Basic", "House Rent", "Medical", "Food Allowance"), v)
        assertEquals(4, rows.size)
        assertTrue(OcrPayslipLayout.matchedRows(
            listOf("Basic", "House Rent"), v).isEmpty())
    }


    @Test fun localSalaryAndLeaveRecordsSurviveBackupRoundTrip() {
        val rec = org.json.JSONArray().put(org.json.JSONObject()
            .put("y", 2027).put("m", 1).put("pay", 25000.0))
        val leave = org.json.JSONArray().put(org.json.JSONObject()
            .put("id", "leave-1").put("serial", 1).put("type", "নৈমিত্তিক")
            .put("dates", org.json.JSONArray().put("2027-01-05"))
            .put("reason", "ব্যক্তিগত"))
        val profile = org.json.JSONObject().put("email", "user@example.com")
        val json = com.ronykhan.smart.salary.sync.SyncManager.buildBackupJson(
            "user", "user@example.com", profile, emptyList(), null, rec, leave)
        val parsed = com.ronykhan.smart.salary.sync.SyncManager.parseBackupJson(
            json, "user@example.com")
        assertEquals(1, parsed.salaryRecordCount)
        assertEquals(1, parsed.leaveRecordCount)
        assertEquals(2027, org.json.JSONArray(parsed.rawSalaryJson)
            .getJSONObject(0).getInt("y"))
        assertEquals("leave-1", org.json.JSONArray(parsed.rawLeaveJson)
            .getJSONObject(0).getString("id"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsMalformedSalaryRowsBeforeRestore() {
        val invalid = org.json.JSONObject()
            // মূল applyBk: y/m অবৈধ সারি বৈধ; object না হলেই বাতিল
            .put("app", "salary").put("rec", org.json.JSONArray().put(13))
            .put("leave", org.json.JSONArray())
        com.ronykhan.smart.salary.sync.SyncManager.parseBackupJson(
            invalid.toString(), "")
    }

    @Test fun pushChannelMatchesServer() {
        assertEquals("daily-islamic", PushMessageRules.CHANNEL_ID)
    }

    @Test fun pushTtlExpiry() {
        val sent = 1_000_000L
        // দৈনিক বার্তা TTL ৮৬৪০০ সেকেন্ড (server.js হুবহু)
        assertFalse(PushMessageRules.isExpired(sent, 86400, sent + 3600_000L))
        assertTrue(PushMessageRules.isExpired(sent, 86400, sent + 86401_000L))
        // TTL না থাকলে ফেলা হবে না
        assertFalse(PushMessageRules.isExpired(sent, 0, sent + 999_999_999L))
        assertEquals(82800_000L,
            PushMessageRules.remainingMs(sent, 86400, sent + 3600_000L))
        assertEquals(0L, PushMessageRules.remainingMs(sent, 0, sent))
    }

    @Test fun pushNotificationIdStablePerTag() {
        val a = PushMessageRules.notificationId("daily-quran-2027-01-01", "quran", "2027-01-01")
        val b = PushMessageRules.notificationId("daily-quran-2027-01-01", "quran", "2027-01-01")
        val c = PushMessageRules.notificationId("daily-hadith-2027-01-01", "hadith", "2027-01-01")
        assertEquals(a, b)
        assertTrue(a != c)
        assertTrue(a >= 0)
    }
}
