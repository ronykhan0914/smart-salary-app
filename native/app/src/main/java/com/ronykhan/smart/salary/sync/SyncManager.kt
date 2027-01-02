package com.ronykhan.smart.salary.sync

import com.ronykhan.smart.salary.data.DailyRecord
import com.ronykhan.smart.salary.data.PrayerRecord
import com.ronykhan.smart.salary.data.QadaRecord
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
        val nightTiffinRules: List<SalaryCalculator.NightTiffinRule>? = null,
        /** restore-এ সব entity: calendarHolidays/photo/idCard/fund raw */
        val rawCalendarJson: String = "{}",
        val photo: String? = null,
        val idCard: String? = null,
        val rawFundJson: String = "{}",
        /** মূল applyBk: leave/fund/calendar থাকলেই প্রতিস্থাপন */
        val hasLeave: Boolean = true, val hasFund: Boolean = true,
        val hasCalendar: Boolean = true,
        /** ব্যাকআপের namaz entity (days/qada) — restore-এ Room-এ মেশে */
        val namaz: JSONObject? = null
    )

    /** মূল bkData() আকার: {app:'salary',v:9,user,googleEmail,at,rec,day,leave,fund,calendarHolidays,namaz,profile,idCard,photo} */
    fun buildBackupJson(username: String, email: String, profile: JSONObject,
                        records: List<DailyRecord>,
                        serverPayload: JSONObject? = null,
                        localSalaryRecords: JSONArray? = null,
                        localLeaveRecords: JSONArray? = null,
                        localCalendarHolidays: JSONObject? = null,
                        localPhoto: String? = null,
                        localIdCard: String? = null,
                        localFund: JSONObject? = null,
                        localNamaz: JSONObject? = null): String {
        fun arr(key: String): JSONArray =
            serverPayload?.optJSONArray(key) ?: JSONArray()
        // মূল bkData: সবসময় স্থানীয় ডেটা — খালি হলেও সার্ভারের
        // পুরোনো/মুছে-ফেলা রেকর্ড ব্যাকআপে ফিরে আসবে না।
        val salaryRecords = localSalaryRecords ?: arr("rec")
        val leaveRecords = localLeaveRecords ?: arr("leave")
        val day = dayPayload(records)
        val obj = JSONObject()
            .put("app", "salary").put("v", 9).put("user", username)
            .put("googleEmail", email.ifEmpty { JSONObject.NULL })
            .put("at", java.time.Instant.now().toString())
            .put("rec", salaryRecords).put("day", day).put("leave", leaveRecords)
            .put("fund", localFund ?: serverPayload?.opt("fund") ?: JSONObject())
            .put("calendarHolidays", localCalendarHolidays
                ?: serverPayload?.optJSONObject("calendarHolidays") ?: JSONObject())
            .put("namaz", localNamaz ?: serverPayload?.optJSONObject("namaz")
                ?: JSONObject().put("days", JSONObject()).put("qada", JSONArray()))
            .put("profile", profile)
            // sal_ override (PR #112): নাইট/টিফিন সূত্র ব্যাকআপে যায়
            .put("sal", JSONObject().apply {
                profile.optJSONArray("nightTiffinRules")?.let {
                    put("nightTiffinRules", it) }
            })
            .put("idCard", localIdCard ?: serverPayload?.opt("idCard") ?: JSONObject.NULL)
            .put("photo", localPhoto ?: serverPayload?.opt("photo") ?: JSONObject.NULL)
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
        // মূল applyBk যাচাই হুবহু: rec সারি object হলেই চলবে
        // (y/m অবৈধ সারি পরে recs()-এ বাদ যায়)।
        if (rec.length() > 20000 ||
            (0 until rec.length()).any { rec.optJSONObject(it) == null })
            throw IllegalArgumentException("ব্যাকআপের বেতন-তথ্যের গঠন সঠিক নয়")
        if (b.has("day") && b.optJSONArray("day") == null)
            throw IllegalArgumentException("ব্যাকআপের দৈনিক তথ্য সঠিক নয়")
        if (b.has("namaz") && b.optJSONObject("namaz") == null)
            throw IllegalArgumentException("ব্যাকআপের নামাজের তথ্য সঠিক নয়")
        if (b.has("leave") && b.optJSONArray("leave") == null)
            throw IllegalArgumentException("ব্যাকআপের ছুটির তথ্য সঠিক নয়")
        if (b.has("fund") && !b.isNull("fund") &&
            b.optJSONArray("fund") == null && b.optJSONObject("fund") == null)
            throw IllegalArgumentException("ব্যাকআপের তহবিল তথ্য সঠিক নয়")
        if (b.has("profile") && !b.isNull("profile") &&
            b.optJSONObject("profile") == null)
            throw IllegalArgumentException("ব্যাকআপের প্রোফাইল তথ্য সঠিক নয়")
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
                    ?: b.optJSONObject("sal")?.optJSONArray("nightTiffinRules")),
            rawCalendarJson = (b.optJSONObject("calendarHolidays")
                ?: JSONObject()).toString(),
            photo = if (b.has("photo") && !b.isNull("photo"))
                b.optString("photo").ifEmpty { null } else null,
            idCard = if (b.has("idCard") && !b.isNull("idCard"))
                b.optString("idCard").ifEmpty { null } else null,
            rawFundJson = (b.opt("fund")?.takeIf { it != JSONObject.NULL }
                ?: JSONObject()).toString(),
            hasLeave = b.has("leave") && b.optJSONArray("leave") != null,
            hasFund = b.has("fund") && !b.isNull("fund"),
            hasCalendar = b.has("calendarHolidays") &&
                !b.isNull("calendarHolidays"),
            namaz = b.optJSONObject("namaz"))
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

    // ===== সব entity sync: rec/leave/calendarHolidays/photo/idCard/namaz =====
    // মূল cloudPayload/applyOfflineSyncState হুবহু entity নাম:
    // rec, day, leave, fund, calendarHolidays, namaz, profile, idCard, photo।

    /** state response থেকে entity payload (storage_key অনুযায়ী) */
    fun entityFromState(stateResponse: JSONObject, entity: String): Any? {
        val state = stateResponse.optJSONArray("state") ?: return null
        for (i in 0 until state.length()) {
            val row = state.optJSONObject(i) ?: continue
            if (row.optString("storage_key") == entity) {
                val payload = row.opt("payload")
                return if (payload == JSONObject.NULL) null else payload
            }
        }
        return null
    }

    fun operation(entity: String, payload: Any): JSONObject = JSONObject()
        .put("operationId", UUID.randomUUID().toString())
        .put("entity", entity).put("payload", payload)

    /**
     * সারি-ভিত্তিক merge (rec: y-m, leave: id): দুই পক্ষের সব সারি থাকে,
     * একই চাবিতে নতুন _ssUpdatedAt জেতে; timestamp সমান/না থাকলে
     * স্থানীয় (local) সারি জেতে যাতে অফলাইন সম্পাদনা হারিয়ে না যায়।
     * deletedKeys (সার্ভার payload {items,deletedKeys} আকার) সম্মান করা হয়।
     */
    fun mergeRows(local: JSONArray, remote: JSONArray,
                  keyOf: (JSONObject) -> String): JSONArray {
        val byKey = linkedMapOf<String, JSONObject>()
        fun putAll(arr: JSONArray, localSide: Boolean) {
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val k = keyOf(row); if (k.isBlank()) continue
                val old = byKey[k]
                if (old == null) { byKey[k] = row; continue }
                val newAt = row.optLong("_ssUpdatedAt")
                val oldAt = old.optLong("_ssUpdatedAt")
                if (newAt > oldAt || (localSide && newAt >= oldAt)) byKey[k] = row
            }
        }
        putAll(remote, false); putAll(local, true)
        val out = JSONArray(); byKey.values.forEach { out.put(it) }; return out
    }

    /** remote payload array বা {items,deletedKeys} — দুই আকারই পড়ে */
    fun rowsFromPayload(payload: Any?): Pair<JSONArray, Set<String>> = when (payload) {
        is JSONArray -> payload to emptySet()
        is JSONObject -> {
            val items = payload.optJSONArray("items") ?: JSONArray()
            val del = payload.optJSONArray("deletedKeys") ?: JSONArray()
            items to (0 until del.length()).map { del.optString(it) }.toSet()
        }
        else -> JSONArray() to emptySet()
    }

    fun mergeRec(local: JSONArray, remotePayload: Any?): JSONArray {
        val (remote, deleted) = rowsFromPayload(remotePayload)
        val merged = mergeRows(local, remote) {
            "${it.optInt("y")}-${it.optInt("m")}" }
        if (deleted.isEmpty()) return merged
        val out = JSONArray()
        for (i in 0 until merged.length()) {
            val r = merged.optJSONObject(i) ?: continue
            if ("${r.optInt("y")}-${r.optInt("m")}" !in deleted) out.put(r)
        }
        return out
    }

    fun mergeLeave(local: JSONArray, remotePayload: Any?): JSONArray {
        val (remote, deleted) = rowsFromPayload(remotePayload)
        val merged = mergeRows(local, remote) { it.optString("id") }
        if (deleted.isEmpty()) return merged
        val out = JSONArray()
        for (i in 0 until merged.length()) {
            val r = merged.optJSONObject(i) ?: continue
            if (r.optString("id") !in deleted) out.put(r)
        }
        return out
    }

    /** calendarHolidays merge: মাস অনুযায়ী official/other তারিখের union,
     *  একই তারিখ দুই তালিকায় থাকলে official জেতে (মূল নিয়ম)। */
    fun mergeCalendarHolidays(local: JSONObject, remote: JSONObject?): JSONObject {
        val out = JSONObject()
        fun add(src: JSONObject?) {
            if (src == null) return
            val months = src.keys()
            while (months.hasNext()) {
                val month = months.next()
                val row = src.optJSONObject(month) ?: continue
                val target = out.optJSONObject(month) ?: JSONObject()
                    .put("official", JSONArray()).put("other", JSONArray())
                listOf("official", "other").forEach { type ->
                    val arr = row.optJSONArray(type) ?: return@forEach
                    val existing = target.optJSONArray(type) ?: JSONArray()
                    val seen = (0 until existing.length())
                        .map { existing.optString(it) }.toMutableSet()
                    for (i in 0 until arr.length()) {
                        val d = arr.optString(i)
                        if (d.isNotBlank() && seen.add(d)) existing.put(d)
                    }
                    target.put(type, existing)
                }
                out.put(month, target)
            }
        }
        add(remote); add(local)
        // official অগ্রাধিকার: other থেকে official তারিখ বাদ
        val months = out.keys()
        while (months.hasNext()) {
            val row = out.optJSONObject(months.next()) ?: continue
            val official = row.optJSONArray("official") ?: JSONArray()
            val officialSet = (0 until official.length())
                .map { official.optString(it) }.toSet()
            val other = row.optJSONArray("other") ?: JSONArray()
            val kept = JSONArray()
            for (i in 0 until other.length()) {
                val d = other.optString(i)
                if (d !in officialSet) kept.put(d)
            }
            row.put("other", kept)
        }
        return out
    }

    // ===== namaz entity (মূল store('namaz_'+k): {days, qada, ...}) =====

    /** Room নামাজ/কাজা → মূল namaz আকার {days:{তারিখ:{prayers:{id:{...}}}}, qada:[...]} */
    fun namazPayload(prayers: List<PrayerRecord>,
                     qada: List<QadaRecord>): JSONObject {
        val days = JSONObject()
        prayers.forEach { r ->
            val day = days.optJSONObject(r.date) ?: JSONObject()
                .put("prayers", JSONObject())
            day.getJSONObject("prayers").put(r.prayerId, JSONObject()
                .put("sunnah", r.sunnah).put("fard", r.fard)
                .put("nafl", r.nafl).put("location", r.location)
                .put("method", r.method))
            days.put(r.date, day)
        }
        val qadaArr = JSONArray()
        qada.forEach { q ->
            qadaArr.put(JSONObject()
                .put("id", "qada-" + q.prayerId + "-" + q.originalDate)
                .put("prayerId", q.prayerId)
                .put("prayerName", q.prayerName)
                .put("originalDate", q.originalDate)
                .put("status", q.status)
                .put("completed", q.completed ?: JSONObject.NULL))
        }
        return JSONObject().put("days", days).put("qada", qadaArr)
    }

    private fun prayerScore(o: JSONObject?): Int {
        if (o == null) return -1
        var score = 0
        if (o.optBoolean("sunnah")) score += 2
        if (o.optBoolean("fard")) score += 4
        if (o.optBoolean("nafl")) score += 1
        if (o.optString("location").isNotBlank()) score += 1
        if (o.optString("method").isNotBlank()) score += 1
        return score
    }

    /**
     * namaz merge: দুই পক্ষের সব দিন/ওয়াক্ত থাকে; একই ওয়াক্তে বেশি
     * সম্পূর্ণ হিসাব জেতে (timestamp নেই বলে), সমান হলে স্থানীয়।
     * কাজা prayerId+originalDate অনুযায়ী union, done জেতে।
     * remote-এর অন্য top-level ক্ষেত্র (goals/ramadanPlan ইত্যাদি)
     * অক্ষত থাকে — Native সেগুলো মুছে ফেলে না।
     */
    fun mergeNamaz(local: JSONObject, remote: JSONObject?): JSONObject {
        val out = JSONObject()
        if (remote != null) {
            val keys = remote.keys()
            while (keys.hasNext()) { val k = keys.next(); out.put(k, remote.opt(k)) }
        }
        val localDays = local.optJSONObject("days") ?: JSONObject()
        val remoteDays = remote?.optJSONObject("days") ?: JSONObject()
        val days = JSONObject()
        val dates = (localDays.keys().asSequence() +
            remoteDays.keys().asSequence()).toSet()
        dates.forEach { date ->
            val lp = localDays.optJSONObject(date)
                ?.optJSONObject("prayers") ?: JSONObject()
            val rp = remoteDays.optJSONObject(date)
                ?.optJSONObject("prayers") ?: JSONObject()
            val prayers = JSONObject()
            (lp.keys().asSequence() + rp.keys().asSequence()).toSet()
                .forEach { id ->
                    val l = lp.optJSONObject(id); val r = rp.optJSONObject(id)
                    prayers.put(id,
                        if (prayerScore(l) >= prayerScore(r)) l ?: r else r)
                }
            // দিনের অন্য ক্ষেত্র (remote আগে, local পরে) অক্ষত
            val day = JSONObject()
            remoteDays.optJSONObject(date)?.let { src ->
                val ks = src.keys()
                while (ks.hasNext()) { val k = ks.next(); day.put(k, src.opt(k)) }
            }
            localDays.optJSONObject(date)?.let { src ->
                val ks = src.keys()
                while (ks.hasNext()) { val k = ks.next()
                    if (k != "prayers") day.put(k, src.opt(k)) }
            }
            day.put("prayers", prayers)
            days.put(date, day)
        }
        val qadaByKey = linkedMapOf<String, JSONObject>()
        fun addQada(arr: JSONArray?, localSide: Boolean) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val key = row.optString("prayerId") + "|" +
                    row.optString("originalDate")
                if (key == "|") continue
                val old = qadaByKey[key]
                val newDone = row.optString("status") == "done"
                val oldDone = old?.optString("status") == "done"
                if (old == null || (newDone && !oldDone) ||
                    (localSide && newDone == oldDone)) qadaByKey[key] = row
            }
        }
        addQada(remote?.optJSONArray("qada"), false)
        addQada(local.optJSONArray("qada"), true)
        val qada = JSONArray(); qadaByKey.values.forEach { qada.put(it) }
        out.put("days", days).put("qada", qada)
        return out
    }

    /** namaz payload → Room সারি (accountKey caller বসায়) */
    fun parseNamaz(namaz: JSONObject?):
            Pair<List<PrayerRecord>, List<QadaRecord>> {
        if (namaz == null) return emptyList<PrayerRecord>() to
            emptyList<QadaRecord>()
        val prayers = mutableListOf<PrayerRecord>()
        val days = namaz.optJSONObject("days") ?: JSONObject()
        val dates = days.keys()
        while (dates.hasNext()) {
            val date = dates.next()
            if (date.length != 10) continue
            val ps = days.optJSONObject(date)
                ?.optJSONObject("prayers") ?: continue
            val ids = ps.keys()
            while (ids.hasNext()) {
                val id = ids.next()
                val o = ps.optJSONObject(id) ?: continue
                prayers.add(PrayerRecord(
                    date = date, prayerId = id,
                    sunnah = o.optBoolean("sunnah"),
                    fard = o.optBoolean("fard"),
                    nafl = o.optBoolean("nafl"),
                    location = o.optString("location"),
                    method = o.optString("method")))
            }
        }
        val qada = mutableListOf<QadaRecord>()
        val arr = namaz.optJSONArray("qada") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val prayerId = o.optString("prayerId")
            val originalDate = o.optString("originalDate")
            if (prayerId.isBlank() || originalDate.isBlank()) continue
            qada.add(QadaRecord(
                prayerId = prayerId,
                prayerName = o.optString("prayerName", prayerId),
                originalDate = originalDate,
                status = if (o.optString("status") == "done") "done"
                    else "pending",
                completed = if (o.has("completed") && !o.isNull("completed"))
                    o.optString("completed").ifBlank { null } else null))
        }
        return prayers to qada
    }

    /**
     * photo/idCard download সিদ্ধান্ত (মূল preserveLocal): শেষ sync-এর
     * snapshot থেকে স্থানীয় ছবি না বদলালে সার্ভারেরটা প্রয়োগ হয়
     * (অন্য ডিভাইসের বদল/মোছা আসে); স্থানীয় বদল থাকলে তা-ই upload হয়।
     * ফেরত: প্রয়োগযোগ্য মান (null = ছবি নেই/মুছে গেছে)।
     */
    fun mediaDownload(local: String?, remote: Any?,
                      snapshot: String): String? {
        val localValue = local?.takeIf { it.isNotBlank() }
        val remoteValue = (remote as? String)?.takeIf { it.isNotBlank() }
        val localChanged = (localValue ?: "") != snapshot
        return if (localChanged) localValue else remoteValue
    }

    /**
     * profile download সিদ্ধান্ত: স্থানীয় profile শেষ sync-এর snapshot
     * থেকে না বদলালে সার্ভারের profile প্রয়োগ হয়; বদল থাকলে
     * স্থানীয়টাই upload হয়ে জেতে (অফলাইন সম্পাদনা হারায় না)।
     */
    fun shouldApplyRemoteProfile(localJson: String, snapshotJson: String,
                                 remote: JSONObject?): Boolean =
        remote != null && remote.length() > 0 &&
            (snapshotJson.isBlank() || localJson == snapshotJson)

    /**
     * photo/idCard merge: স্থানীয় ছবি থাকলে তা-ই থাকে (অফলাইন বদল
     * হারায় না), না থাকলে সার্ভারেরটা আসে। দুটোই না থাকলে null।
     */
    fun mergeMedia(local: String?, remote: Any?): String? {
        if (!local.isNullOrBlank()) return local
        val r = (remote as? String)?.takeIf { it.isNotBlank() }
        return r
    }

    /** fund merge: চাবি অনুযায়ী union, স্থানীয় মান জেতে */
    fun mergeFund(local: JSONObject, remote: JSONObject?): JSONObject {
        val out = JSONObject()
        fun add(src: JSONObject?) {
            if (src == null) return
            val keys = src.keys()
            while (keys.hasNext()) { val k = keys.next(); out.put(k, src.opt(k)) }
        }
        add(remote); add(local); return out
    }
}
