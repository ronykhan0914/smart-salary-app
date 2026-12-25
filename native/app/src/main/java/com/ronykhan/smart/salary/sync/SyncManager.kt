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
}
