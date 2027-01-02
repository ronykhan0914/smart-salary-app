package com.ronykhan.smart.salary

import com.ronykhan.smart.salary.data.PrayerRecord
import com.ronykhan.smart.salary.data.QadaRecord
import com.ronykhan.smart.salary.sync.SyncManager
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Auth/server/sync parity: namaz entity, ছবি/profile download সিদ্ধান্ত। */
class ParityAuthSyncTest {

    @Test fun namazPayloadRoundTrip() {
        val payload = SyncManager.namazPayload(
            listOf(PrayerRecord("2027-01-01", "fajr",
                sunnah = true, fard = true, location = "mosque",
                method = "jamaat")),
            listOf(QadaRecord(prayerId = "isha", prayerName = "ইশা",
                originalDate = "2026-12-31", status = "pending")))
        val fajr = payload.getJSONObject("days")
            .getJSONObject("2027-01-01").getJSONObject("prayers")
            .getJSONObject("fajr")
        assertTrue(fajr.optBoolean("fard"))
        assertEquals("mosque", fajr.optString("location"))
        val (prayers, qada) = SyncManager.parseNamaz(payload)
        assertEquals(1, prayers.size)
        assertEquals("fajr", prayers[0].prayerId)
        assertEquals(1, qada.size)
        assertEquals("isha", qada[0].prayerId)
    }

    @Test fun namazMergeKeepsBothSidesAndRemoteExtras() {
        val local = SyncManager.namazPayload(
            listOf(PrayerRecord("2027-01-01", "fajr", fard = true)),
            listOf(QadaRecord(prayerId = "isha", prayerName = "ইশা",
                originalDate = "2026-12-31", status = "done",
                completed = "2027-01-01")))
        val remote = JSONObject()
            .put("days", JSONObject().put("2027-01-01", JSONObject()
                .put("prayers", JSONObject()
                    .put("fajr", JSONObject().put("sunnah", true))
                    .put("dhuhr", JSONObject().put("fard", true)))))
            .put("qada", JSONArray().put(JSONObject()
                .put("id", "x").put("prayerId", "isha")
                .put("prayerName", "ইশা")
                .put("originalDate", "2026-12-31")
                .put("status", "pending")))
            .put("goals", JSONObject().put("daily", JSONObject()))
        val merged = SyncManager.mergeNamaz(local, remote)
        val prayers = merged.getJSONObject("days")
            .getJSONObject("2027-01-01").getJSONObject("prayers")
        // বেশি সম্পূর্ণ স্থানীয় fajr জেতে, remote dhuhr থাকে
        assertTrue(prayers.getJSONObject("fajr").optBoolean("fard"))
        assertTrue(prayers.getJSONObject("dhuhr").optBoolean("fard"))
        // কাজা done জেতে, remote goals অক্ষত
        assertEquals("done",
            merged.getJSONArray("qada").getJSONObject(0).optString("status"))
        assertTrue(merged.has("goals"))
    }

    @Test fun mediaDownloadSnapshotRule() {
        // স্থানীয় অপরিবর্তিত: অন্য ডিভাইসের ছবি আসে
        assertEquals("data:remote", SyncManager.mediaDownload(
            "data:old", "data:remote", "data:old"))
        // স্থানীয় বদল: স্থানীয়টাই থাকে (upload হবে)
        assertEquals("data:new", SyncManager.mediaDownload(
            "data:new", "data:remote", "data:old"))
        // অন্য ডিভাইসে মোছা: স্থানীয় অপরিবর্তিত থাকলে মুছে যায়
        assertNull(SyncManager.mediaDownload("data:old", null, "data:old"))
        // প্রথম sync (snapshot খালি, স্থানীয় ছবি আছে): স্থানীয় থাকে
        assertEquals("data:local", SyncManager.mediaDownload(
            "data:local", "data:remote", ""))
        // স্থানীয় নেই: remote আসে
        assertEquals("data:remote", SyncManager.mediaDownload(
            null, "data:remote", ""))
    }

    @Test fun profileDownloadSnapshotRule() {
        val remote = JSONObject().put("name", "Remote")
        assertTrue(SyncManager.shouldApplyRemoteProfile(
            "{}", "{}", remote))
        assertTrue(SyncManager.shouldApplyRemoteProfile(
            "{}", "", remote))
        // অফলাইন সম্পাদনা থাকলে remote প্রয়োগ নয়
        assertFalse(SyncManager.shouldApplyRemoteProfile(
            "{\"name\":\"Local\"}", "{}", remote))
        assertFalse(SyncManager.shouldApplyRemoteProfile(
            "{}", "{}", null))
        assertFalse(SyncManager.shouldApplyRemoteProfile(
            "{}", "{}", JSONObject()))
    }

    @Test fun backupNamazParsedForRestore() {
        val text = JSONObject()
            .put("app", "salary").put("v", 9)
            .put("rec", JSONArray()).put("day", JSONArray())
            .put("namaz", JSONObject()
                .put("days", JSONObject().put("2027-01-01", JSONObject()
                    .put("prayers", JSONObject().put("fajr",
                        JSONObject().put("fard", true)))))
                .put("qada", JSONArray()))
            .put("profile", JSONObject().put("email", "a@b.com"))
            .toString()
        val data = SyncManager.parseBackupJson(text, "a@b.com")
        val (prayers, _) = SyncManager.parseNamaz(data.namaz)
        assertEquals(1, prayers.size)
        assertTrue(prayers[0].fard)
    }
}
