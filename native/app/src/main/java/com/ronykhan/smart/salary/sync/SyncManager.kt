package com.ronykhan.smart.salary.sync

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.net.ApiClient
import com.ronykhan.smart.salary.salary.SalaryCalculator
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
 * PR #112: প্রতিটি সারিতে _ssUpdatedAt timestamp; পুরোনো ডিভাইসের
 * দেরিতে আসা লেখা/মোছা নতুন সম্পাদনা overwritten করে না
 * (planDayUpload/mergeDownloadedDays — বিশুদ্ধ, unit test হয়)।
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

    /** দৈনিক রেকর্ড + সিঙ্ক timestamp (_ssUpdatedAt, epoch ms) */
    data class SyncedDay(val record: DailyRecord, val updatedAt: Long = 0L)

    fun syncedDayPayload(days: List<SyncedDay>): JSONArray {
        val arr = JSONArray()
        days.forEach { d ->
            val r = d.record
            arr.put(JSONObject()
                .put("d", r.date).put("st", r.status).put("sh", r.shift)
                .put("oh", r.overtimeHours).put("ti", r.tiffin).put("ni", r.night)
                .put("_ssUpdatedAt", d.updatedAt)
                .apply { if (r.leaveType != null) put("leaveType", r.leaveType) })
        }
        return arr
    }

    fun parseSyncedDayPayload(arr: JSONArray): List<SyncedDay> {
        val out = mutableListOf<SyncedDay>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = o.optString("d"); if (d.length != 10) continue
            out.add(SyncedDay(
                DailyRecord(
                    date = d, status = o.optString("st", "কাজ"),
                    shift = o.optString("sh", "General"),
                    overtimeHours = o.optDouble("oh", 0.0),
                    tiffin = o.optDouble("ti", 0.0), night = o.optDouble("ni", 0.0),
                    leaveType = if (o.has("leaveType") && !o.isNull("leaveType"))
                        o.optString("leaveType") else null),
                updatedAt = o.optLong("_ssUpdatedAt")))
        }
        return out
    }

    private fun sameDayContent(a: DailyRecord, b: DailyRecord): Boolean =
        a.date == b.date && a.status == b.status && a.shift == b.shift &&
            a.overtimeHours == b.overtimeHours && a.tiffin == b.tiffin &&
            a.night == b.night && a.leaveType == b.leaveType

    data class DayUploadPlan(
        val send: List<SyncedDay>, val deletedKeys: List<String>,
        val deletedAt: Long, val preservedRemote: List<SyncedDay>
    )

    /**
     * আপলোড পরিকল্পনা (PR #112 conflict preserve): সার্ভারে নতুন
     * timestamp-এর সম্পাদনা থাকলে স্থানীয় পুরোনো সারি পাঠানো হয় না;
     * মোছার চেয়ে নতুন সার্ভার সম্পাদনা থাকলে মোছা বাতিল হয়।
     * timestamp-হীন পুরোনো সারি আগের আচরণে এখনকার stamp নিয়ে যায়।
     */
    fun planDayUpload(local: List<SyncedDay>, remote: List<SyncedDay>,
                      pendingDeleted: Set<String>,
                      deletedAtByDate: Map<String, Long>,
                      now: Long): DayUploadPlan {
        val remoteByDate = remote.associateBy { it.record.date }
        val send = mutableListOf<SyncedDay>()
        val preserved = mutableListOf<SyncedDay>()
        local.forEach { l ->
            val r = remoteByDate[l.record.date]
            when {
                r == null ->
                    send.add(if (l.updatedAt > 0) l else l.copy(updatedAt = now))
                sameDayContent(l.record, r.record) -> Unit // একই: পাঠানোর দরকার নেই
                r.updatedAt > l.updatedAt -> preserved.add(r)
                else -> send.add(
                    if (l.updatedAt > 0) l else l.copy(updatedAt = now))
            }
        }
        val localDates = local.map { it.record.date }.toSet()
        val deletedKeys = mutableListOf<String>()
        var deletedAt = 0L
        deletedKeysToSend(pendingDeleted, localDates).forEach { date ->
            val at = deletedAtByDate[date] ?: now
            val r = remoteByDate[date]
            if (r != null && r.updatedAt > at) preserved.add(r)
            else { deletedKeys.add(date); if (at > deletedAt) deletedAt = at }
        }
        return DayUploadPlan(send, deletedKeys, deletedAt, preserved)
    }

    data class DayMergeResult(
        val upsert: List<SyncedDay>, val deleteDates: List<String>
    )

    /**
     * ডাউনলোড মেশানো (PR #112 preserveLocal): স্থানীয় নতুন সম্পাদনা
     * সার্ভারের পুরোনো সারিতে overwritten হয় না; সার্ভারে মোছা
     * অপরিবর্তিত স্থানীয় সারি মুছে যায়; সিঙ্ক হয়নি এমন স্থানীয়
     * নতুন/বদলানো সারি অক্ষত থাকে।
     * snapshot: শেষ সফল সিঙ্কে সার্ভারে থাকা তারিখ -> timestamp।
     */
    fun mergeDownloadedDays(local: List<SyncedDay>, remote: List<SyncedDay>,
                            pendingDeleted: Set<String>,
                            deletedAtByDate: Map<String, Long>,
                            snapshot: Map<String, Long>): DayMergeResult {
        val localByDate = local.associateBy { it.record.date }
        val remoteDates = remote.map { it.record.date }.toSet()
        val upsert = mutableListOf<SyncedDay>()
        val deleteDates = mutableListOf<String>()
        remote.forEach { r ->
            val date = r.record.date
            val deletedAt = deletedAtByDate[date] ?: 0L
            val l = localByDate[date]
            when {
                date in pendingDeleted && deletedAt >= r.updatedAt ->
                    deleteDates.add(date)
                l != null && l.updatedAt > r.updatedAt &&
                    !sameDayContent(l.record, r.record) -> upsert.add(l)
                else -> upsert.add(r)
            }
        }
        local.forEach { l ->
            val date = l.record.date
            if (date in remoteDates) return@forEach
            when {
                date in pendingDeleted -> deleteDates.add(date)
                // সিঙ্কের পর বদলানো/নতুন স্থানীয় সারি অক্ষত
                l.updatedAt > (snapshot[date] ?: 0L) -> upsert.add(l)
                // আগে সার্ভারে ছিল, এখন নেই: অন্য ডিভাইসে মোছা হয়েছে
                date in snapshot -> deleteDates.add(date)
                // কখনো সিঙ্ক হয়নি (legacy): অক্ষত
                else -> upsert.add(l)
            }
        }
        return DayMergeResult(upsert, deleteDates.distinct())
    }

    /** পাঠানোর deletedKeys: মোছা তারিখগুলোর মধ্যে যেগুলো আবার যোগ হয়নি */
    fun deletedKeysToSend(pendingDeleted: Set<String>,
                          currentDates: Set<String>): List<String> =
        (pendingDeleted - currentDates).sorted()

    /** আপলোড: 'day' entity, payload {items, deletedKeys, deletedAt} (PR #112) */
    fun uploadDayPlan(token: String, plan: DayUploadPlan): JSONObject {
        val payload = JSONObject()
            .put("items", syncedDayPayload(plan.send))
            .put("deletedKeys", JSONArray(plan.deletedKeys))
            .put("deletedAt", plan.deletedAt)
        val op = JSONObject()
            .put("operationId", UUID.randomUUID().toString())
            .put("entity", "day")
            .put("payload", payload)
        return ApiClient.syncOperations(token, JSONArray().put(op))
    }

    /** state থেকে 'day' রেকর্ড বের করা */
    fun daysFromState(stateResponse: JSONObject): List<DailyRecord> =
        syncedDaysFromState(stateResponse).map { it.record }

    /** state থেকে 'day' রেকর্ড timestampসহ বের করা */
    fun syncedDaysFromState(stateResponse: JSONObject): List<SyncedDay> {
        val state = stateResponse.optJSONArray("state") ?: return emptyList()
        for (i in 0 until state.length()) {
            val row = state.optJSONObject(i) ?: continue
            if (row.optString("storage_key") == "day") {
                val payload = row.opt("payload")
                if (payload is JSONArray) return parseSyncedDayPayload(payload)
            }
        }
        return emptyList()
    }

    // ===== নাইট/টিফিন সূত্র sync/backup (PR #112) =====
    fun nightTiffinRulesJson(
        rules: List<SalaryCalculator.NightTiffinRule>?): JSONArray? {
        if (rules == null) return null
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(JSONObject().put("shift", r.shift).put("bill", r.bill)
                .put("op", r.op).put("hours", r.hours)
                .put("maxHours", r.maxHours).put("amount", r.amount)
                .put("extra", r.extra))
        }
        return arr
    }

    /** profile/backup JSON থেকে বৈধ সূত্র; না থাকলে null (আগের সূত্র অক্ষত) */
    fun parseNightTiffinRules(
        arr: JSONArray?): List<SalaryCalculator.NightTiffinRule>? {
        if (arr == null) return null
        val rules = (0 until arr.length()).mapNotNull { i ->
            val r = arr.optJSONObject(i) ?: return@mapNotNull null
            SalaryCalculator.NightTiffinRule(
                shift = r.optString("shift"), bill = r.optString("bill"),
                op = r.optString("op"), hours = r.optDouble("hours"),
                maxHours = r.optDouble("maxHours", r.optDouble("hours")),
                amount = r.optDouble("amount"), extra = r.optString("extra"))
        }
        return if (rules.all { SalaryCalculator.isValidRule(it) }) rules else null
    }

    // ===== ব্যাকআপ ফাইল (মূল bkData/applyBk, v9) =====
    data class BackupData(
        val days: List<DailyRecord>, val profile: JSONObject?,
        val salaryRecordCount: Int, val leaveRecordCount: Int,
        val rawDayJson: String, val rawSalaryJson: String, val rawLeaveJson: String,
        val googleEmail: String,
        /** ব্যাকআপের নাইট/টিফিন সূত্র (profile বা sal থেকে); না থাকলে null */
        val nightTiffinRules: List<SalaryCalculator.NightTiffinRule>? = null
    )

    /** মূল bkData() আকার: {app:'salary',v:9,user,googleEmail,at,rec,day,leave,fund,calendarHolidays,namaz,profile,idCard,photo} */
    fun buildBackupJson(username: String, email: String, profile: JSONObject,
                        records: List<DailyRecord>,
                        serverPayload: JSONObject? = null,
                        localSalaryRecords: JSONArray? = null,
                        localLeaveRecords: JSONArray? = null): String {
        fun arr(key: String): JSONArray =
            serverPayload?.optJSONArray(key) ?: JSONArray()
        val salaryRecords = localSalaryRecords?.takeIf { it.length() > 0 } ?: arr("rec")
        val leaveRecords = localLeaveRecords?.takeIf { it.length() > 0 } ?: arr("leave")
        val day = if (records.isNotEmpty()) dayPayload(records) else arr("day")
        val obj = JSONObject()
            .put("app", "salary").put("v", 9).put("user", username)
            .put("googleEmail", email.ifEmpty { JSONObject.NULL })
            .put("at", java.time.Instant.now().toString())
            .put("rec", salaryRecords).put("day", day).put("leave", leaveRecords)
            .put("fund", serverPayload?.opt("fund") ?: JSONObject())
            .put("calendarHolidays", serverPayload?.optJSONObject("calendarHolidays") ?: JSONObject())
            .put("namaz", serverPayload?.optJSONObject("namaz")
                ?: JSONObject().put("days", JSONObject()).put("qada", JSONArray()))
            .put("profile", profile)
            // sal_ override (PR #112): নাইট/টিফিন সূত্র ব্যাকআপে যায়
            .put("sal", JSONObject().apply {
                profile.optJSONArray("nightTiffinRules")?.let {
                    put("nightTiffinRules", it) }
            })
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
        for (i in 0 until rec.length()) {
            val row = rec.optJSONObject(i)
                ?: throw IllegalArgumentException("ব্যাকআপের বেতন রেকর্ড সঠিক নয়")
            if (row.optInt("y") <= 0 || row.optInt("m") !in 1..12)
                throw IllegalArgumentException("ব্যাকআপের বেতন রেকর্ডের মাস/বছর সঠিক নয়")
        }
        val leaveRows = b.optJSONArray("leave") ?: JSONArray()
        if (leaveRows.length() > 20000)
            throw IllegalArgumentException("ব্যাকআপের ছুটির রেকর্ডের সংখ্যা সীমা অতিক্রম করেছে")
        for (i in 0 until leaveRows.length()) {
            val row = leaveRows.optJSONObject(i)
                ?: throw IllegalArgumentException("ব্যাকআপের ছুটির রেকর্ড সঠিক নয়")
            if (row.optJSONArray("dates") == null)
                throw IllegalArgumentException("ব্যাকআপের ছুটির তারিখের তালিকা সঠিক নয়")
        }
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
            rawSalaryJson = rec.toString(),
            rawLeaveJson = (b.optJSONArray("leave") ?: JSONArray()).toString(),
            googleEmail = b.optString("googleEmail", ""),
            nightTiffinRules = parseNightTiffinRules(
                profile?.optJSONArray("nightTiffinRules")
                    ?: b.optJSONObject("sal")?.optJSONArray("nightTiffinRules")))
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
