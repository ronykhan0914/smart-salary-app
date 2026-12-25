package com.ronykhan.smart.salary.sync

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.net.ApiClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * অফলাইন-প্রথম সিঙ্ক: ফোনের Room ডাটাই মূল; ইন্টারনেট থাকলে সার্ভারে পাঠানো/আনা হয়।
 * সংঘাতের নিয়ম (সার্ভারের mergeOfflineSyncPayload হুবহু): 'day' রেকর্ড তারিখ
 * অনুযায়ী মিশে যায় — একই তারিখে সর্বশেষ পাঠানো রেকর্ড জেতে; অন্য তারিখের
 * রেকর্ড মুছে যায় না। ডাউনলোডে সার্ভারের রেকর্ড স্থানীয় Room-এ upsert হয়।
 * ধাপ ৬: মোছা রেকর্ডের তারিখ deletedKeys হিসেবে পাঠানো হয়
 * (payload {items, deletedKeys} — সার্ভারের mergeOfflineSyncPayload হুবহু),
 * তাই মোছা রেকর্ড সার্ভার/অন্য ডিভাইস থেকে ফিরে আসে না।
 */
object SyncManager {

    /** DailyRecord → বর্তমান অ্যাপের {d,st,sh,oh,ti,ni} আকার */
    fun dayPayload(records: List<DailyRecord>): JSONArray {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(JSONObject()
                .put("d", r.date).put("st", r.status).put("sh", r.shift)
                .put("oh", r.overtimeHours).put("ti", r.tiffin).put("ni", r.night)
                .apply { if (r.leaveType != null) put("leaveType", r.leaveType) })
        }
        return arr
    }

    fun parseDayPayload(arr: JSONArray): List<DailyRecord> {
        val out = mutableListOf<DailyRecord>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = o.optString("d"); if (d.length != 10) continue
            out.add(DailyRecord(
                date = d, status = o.optString("st", "কাজ"),
                shift = o.optString("sh", "General"),
                overtimeHours = o.optDouble("oh", 0.0),
                tiffin = o.optDouble("ti", 0.0), night = o.optDouble("ni", 0.0),
                leaveType = if (o.has("leaveType") && !o.isNull("leaveType"))
                    o.optString("leaveType") else null))
        }
        return out
    }

    /** পাঠানোর deletedKeys: মোছা তারিখগুলোর মধ্যে যেগুলো আবার যোগ হয়নি */
    fun deletedKeysToSend(pendingDeleted: Set<String>,
                          currentDates: Set<String>): List<String> =
        (pendingDeleted - currentDates).sorted()

    /** আপলোড: 'day' entity, payload {items, deletedKeys}; ফেরত সার্ভারের পূর্ণ state */
    fun uploadDays(token: String, records: List<DailyRecord>,
                   pendingDeleted: Set<String> = emptySet()): JSONObject {
        val payload = JSONObject()
            .put("items", dayPayload(records))
            .put("deletedKeys", JSONArray(
                deletedKeysToSend(pendingDeleted, records.map { it.date }.toSet())))
        val op = JSONObject()
            .put("operationId", UUID.randomUUID().toString())
            .put("entity", "day")
            .put("payload", payload)
        return ApiClient.syncOperations(token, JSONArray().put(op))
    }

    /** state থেকে 'day' রেকর্ড বের করা */
    fun daysFromState(stateResponse: JSONObject): List<DailyRecord> {
        val state = stateResponse.optJSONArray("state") ?: return emptyList()
        for (i in 0 until state.length()) {
            val row = state.optJSONObject(i) ?: continue
            if (row.optString("storage_key") == "day") {
                val payload = row.opt("payload")
                if (payload is JSONArray) return parseDayPayload(payload)
            }
        }
        return emptyList()
    }

    // ===== ব্যাকআপ ফাইল (মূল bkData/applyBk, v9) =====
    data class BackupData(
        val days: List<DailyRecord>, val profile: JSONObject?,
        val salaryRecordCount: Int, val leaveRecordCount: Int,
        val rawDayJson: String, val googleEmail: String
    )

    /** মূল bkData() আকার: {app:'salary',v:9,user,googleEmail,at,rec,day,leave,fund,calendarHolidays,namaz,profile,idCard,photo} */
    fun buildBackupJson(username: String, email: String, profile: JSONObject,
                        records: List<DailyRecord>,
                        serverPayload: JSONObject? = null): String {
        fun arr(key: String): JSONArray =
            serverPayload?.optJSONArray(key) ?: JSONArray()
        val day = if (records.isNotEmpty()) dayPayload(records) else arr("day")
        val obj = JSONObject()
            .put("app", "salary").put("v", 9).put("user", username)
            .put("googleEmail", email.ifEmpty { JSONObject.NULL })
            .put("at", java.time.Instant.now().toString())
            .put("rec", arr("rec")).put("day", day).put("leave", arr("leave"))
            .put("fund", serverPayload?.opt("fund") ?: JSONObject())
            .put("calendarHolidays", serverPayload?.optJSONObject("calendarHolidays") ?: JSONObject())
            .put("namaz", serverPayload?.optJSONObject("namaz")
                ?: JSONObject().put("days", JSONObject()).put("qada", JSONArray()))
            .put("profile", profile)
            .put("idCard", serverPayload?.opt("idCard") ?: JSONObject.NULL)
            .put("photo", serverPayload?.opt("photo") ?: JSONObject.NULL)
        return obj.toString(2)
    }

    /** মূল applyBk() যাচাই হুবহু বার্তায়; ইমেইল মিল না হলে Restore বন্ধ */
    fun parseBackupJson(text: String, expectedEmail: String): BackupData {
        val b = try { JSONObject(text) } catch (e: Exception) {
            throw IllegalArgumentException("ফাইলটি সঠিক Smart Salary ব্যাকআপ নয়")
        }
        if (b.optString("app") != "salary" || b.optJSONArray("rec") == null)
            throw IllegalArgumentException("ফাইলটি সঠিক Smart Salary ব্যাকআপ নয়")
        val rec = b.optJSONArray("rec")!!
        if (rec.length() > 20000)
            throw IllegalArgumentException("ব্যাকআপের বেতন-তথ্যের গঠন সঠিক নয়")
        if (b.has("day") && !b.isNull("day") && b.optJSONArray("day") == null)
            throw IllegalArgumentException("ব্যাকআপের দৈনিক তথ্য সঠিক নয়")
        if (b.has("leave") && !b.isNull("leave") && b.optJSONArray("leave") == null)
            throw IllegalArgumentException("ব্যাকআপের ছুটির তথ্য সঠিক নয়")
        val profile = b.optJSONObject("profile")
        val source = profile?.optString("email", "")?.lowercase() ?: ""
        val expected = expectedEmail.lowercase()
        if (expected.isNotEmpty() && source.isNotEmpty() && expected != source)
            throw IllegalArgumentException(
                "এই ব্যাকআপটি অন্য ইমেইল/ব্যবহারকারীর। নিরাপত্তার জন্য Restore বন্ধ করা হয়েছে।")
        val dayArr = b.optJSONArray("day") ?: JSONArray()
        return BackupData(
            days = parseDayPayload(dayArr), profile = profile,
            salaryRecordCount = rec.length(),
            leaveRecordCount = b.optJSONArray("leave")?.length() ?: 0,
            rawDayJson = dayArr.toString(),
            googleEmail = b.optString("googleEmail", ""))
    }

    /** প্রোফাইল entity সিঙ্ক (মূল cloudPayload-এর profile অংশ) */
    fun uploadProfile(token: String, profile: JSONObject): JSONObject {
        val op = JSONObject()
            .put("operationId", UUID.randomUUID().toString())
            .put("entity", "profile").put("payload", profile)
        return ApiClient.syncOperations(token, JSONArray().put(op))
    }

    /** সার্ভার payload থেকে সংখ্যা (ব্যাকআপ সেন্টারের বেতন/ছুটি রেকর্ড) */
    fun countsFromPayload(payload: JSONObject?): Pair<Int, Int> =
        (payload?.optJSONArray("rec")?.length() ?: 0) to
            (payload?.optJSONArray("leave")?.length() ?: 0)
}
