package com.ronykhan.smart.salary.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.ronykhan.smart.salary.net.ApiClient
import com.ronykhan.smart.salary.net.ApiException
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * প্রোফাইল/সেটিংস: SharedPreferences (নতুন dependency ছাড়া হালকা)।
 * ক্ষেত্রগুলো মূল অ্যাপের profileView (১৭টি) + বেতন কাঠামো (১০টি) হুবহু।
 * লগইন টোকেন: AndroidKeyStore AES-GCM দিয়ে এনক্রিপ্ট করে রাখা হয়।
 * অফলাইন লগইন: মূল অ্যাপের মতো PBKDF2-HMAC-SHA256 hash (পাসওয়ার্ড রাখা হয় না)।
 * পুনরুদ্ধার: মূল অ্যাপের rq_<key> {q,h,hc} SHA-256 hash + lock_<key> lockout।
 */
data class Profile(
    val name: String = "", val ename: String = "", val desig: String = "",
    val employeeCode: String = "", val email: String = "",
    val grade: Int = 3, val monthlyTotal: Double = GRADE_TOTALS[3] ?: 19200.0,
    val shift: String = "General", val username: String = "",
    val company: String = "", val dept: String = "", val doj: String = "",
    val days: String = "", val present: String = "", val div: String = "",
    val sec: String = "", val sub: String = "", val unit: String = "",
    val floor: String = "", val line: String = "",
    val basic: Double = 0.0, val house: Double = 0.0, val medical: Double = 0.0,
    val travel: Double = 0.0, val food: Double = 0.0, val adj: Double = 0.0,
    val attB: Double = 0.0, val shiftB: Double = 0.0,
    val busDed: Double = 0.0, val fundDed: Double = 0.0,
    val festivalBonus: Double = 0.0, val festivalMonths: String = "",
    // প্রোফাইলের বকেয়া/কর্তন (মূল u.arrears/u.relativeDed/…): auto-finalize-এ যায়
    val arrears: Double = 0.0, val relativeDed: Double = 0.0,
    val loan: Double = 0.0, val qs: Double = 0.0, val qsDed: Double = 0.0,
    val advance: Double = 0.0, val incomeTax: Double = 0.0,
    val stamp: Double = 0.0, val unpaidDed: Double = 0.0,
    val maternityAdjustment: Double = 0.0,
    // মূল u.e-এর বাড়তি উপাদান (৫টি নির্দিষ্টের বাইরে): নাম → টাকা
    val extraComponents: Map<String, Double> = emptyMap(),
    // মূল u.hist ([y,m,pay] সারি) ও u.detail — কাঁচা JSON, recs()-এ যায়
    val histJson: String = "", val detailJson: String = ""
) {
    /** বেতন কাঠামোর যোগফল (মূল ratesOf: basic+house+medical+travel+food+adj) */
    val structureTotal: Double get() = basic + house + medical + travel + food +
        extraComponents.values.sum() + adj

    companion object {
        val GRADE_TOTALS = mapOf(1 to 21500.0, 2 to 20000.0, 3 to 19200.0, 4 to 17000.0, 5 to 9875.0)
    }
}

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("smart_salary_profile", Context.MODE_PRIVATE)

    init {
        // যেকোনো ApiClient কলের 401-এ এই store-এর refresh token দিয়ে
        // নবায়ন হবে (sync/profile/push — সব পথে একই নিয়ম)।
        ApiClient.unauthorizedHandler = { old -> refreshAccessToken(old) }
    }

    fun load(): Profile = Profile(
        name = s("name"), ename = s("ename"), desig = s("desig"),
        employeeCode = s("employeeCode"), email = s("email"),
        grade = prefs.getInt("grade", 3),
        monthlyTotal = prefs.getFloat("monthlyTotal", 19200f).toDouble(),
        shift = prefs.getString("shift", "General") ?: "General",
        username = s("username"),
        company = s("company"), dept = s("dept"), doj = s("doj"),
        days = s("days"), present = s("present"), div = s("div"),
        sec = s("sec"), sub = s("sub"), unit = s("unit"),
        floor = s("floor"), line = s("line"),
        basic = d("basic"), house = d("house"), medical = d("medical"),
        travel = d("travel"), food = d("food"), adj = d("adj"),
        attB = d("attB"), shiftB = d("shiftB"), busDed = d("busDed"),
        fundDed = d("fundDed"), festivalBonus = d("festivalBonus"),
        festivalMonths = s("festivalMonths"),
        arrears = d("arrears"), relativeDed = d("relativeDed"),
        loan = d("loan"), qs = d("qs"), qsDed = d("qsDed"),
        advance = d("advance"), incomeTax = d("incomeTax"),
        stamp = d("stamp"), unpaidDed = d("unpaidDed"),
        maternityAdjustment = d("maternityAdjustment"),
        extraComponents = runCatching {
            val o = JSONObject(s("extraComponents"))
            o.keys().asSequence().associateWith { o.optDouble(it) }
        }.getOrDefault(emptyMap()),
        histJson = s("histJson"), detailJson = s("detailJson")
    )

    private fun s(k: String) = prefs.getString(k, "") ?: ""
    private fun d(k: String) = prefs.getFloat(k, 0f).toDouble()

    fun save(p: Profile) {
        saveProfileFields(p)
        // সক্রিয় account-এর snapshot হালনাগাদ (switch-এ হুবহু ফেরত আসবে)
        if (p.username.isNotBlank() && p.username == activeAccount)
            snapshotCurrent(p.username)
    }

    private fun saveProfileFields(p: Profile) = prefs.edit()
        .putString("name", p.name).putString("ename", p.ename).putString("desig", p.desig)
        .putString("employeeCode", p.employeeCode).putString("email", p.email)
        .putInt("grade", p.grade).putFloat("monthlyTotal", p.monthlyTotal.toFloat())
        .putString("shift", p.shift).putString("username", p.username)
        .putString("company", p.company).putString("dept", p.dept).putString("doj", p.doj)
        .putString("days", p.days).putString("present", p.present).putString("div", p.div)
        .putString("sec", p.sec).putString("sub", p.sub).putString("unit", p.unit)
        .putString("floor", p.floor).putString("line", p.line)
        .putFloat("basic", p.basic.toFloat()).putFloat("house", p.house.toFloat())
        .putFloat("medical", p.medical.toFloat()).putFloat("travel", p.travel.toFloat())
        .putFloat("food", p.food.toFloat()).putFloat("adj", p.adj.toFloat())
        .putFloat("attB", p.attB.toFloat()).putFloat("shiftB", p.shiftB.toFloat())
        .putFloat("busDed", p.busDed.toFloat()).putFloat("fundDed", p.fundDed.toFloat())
        .putFloat("festivalBonus", p.festivalBonus.toFloat())
        .putString("festivalMonths", p.festivalMonths)
        .putFloat("arrears", p.arrears.toFloat())
        .putFloat("relativeDed", p.relativeDed.toFloat())
        .putFloat("loan", p.loan.toFloat()).putFloat("qs", p.qs.toFloat())
        .putFloat("qsDed", p.qsDed.toFloat())
        .putFloat("advance", p.advance.toFloat())
        .putFloat("incomeTax", p.incomeTax.toFloat())
        .putFloat("stamp", p.stamp.toFloat())
        .putFloat("unpaidDed", p.unpaidDed.toFloat())
        .putFloat("maternityAdjustment", p.maternityAdjustment.toFloat())
        .putString("extraComponents",
            JSONObject(p.extraComponents).toString())
        .putString("histJson", p.histJson)
        .putString("detailJson", p.detailJson).apply()

    /** সার্ভার profile JSON (মূল accts profile আকার) → স্থানীয় Profile-এ মিশিয়ে সংরক্ষণ */
    fun saveFromServerJson(prof: JSONObject, username: String, employeeCode: String,
                           rememberSession: Boolean = true,
                           startSession: Boolean = true): Profile {
        val cur = load()
        val e = prof.optJSONObject("e") ?: JSONObject()
        fun str(k: String, old: String) = prof.optString(k, "").ifEmpty { old }
        fun num(o: JSONObject, k: String, old: Double) =
            if (o.has(k) && !o.isNull(k)) o.optDouble(k, old) else old
        fun intStr(k: String, old: String) =
            prof.opt(k)?.toString()?.takeIf { it != "0" && it != "null" && it.isNotEmpty() } ?: old
        val merged = cur.copy(
            name = str("name", cur.name), ename = str("ename", cur.ename),
            email = str("email", cur.email),
            employeeCode = employeeCode.ifEmpty { str("id", cur.employeeCode) },
            desig = str("desig", cur.desig), company = str("company", cur.company),
            dept = str("dept", cur.dept),
            grade = prof.optString("grade", "").toIntOrNull() ?: cur.grade,
            doj = str("doj", cur.doj), days = intStr("days", cur.days),
            present = intStr("present", cur.present),
            div = str("div", cur.div), sec = str("sec", cur.sec), sub = str("sub", cur.sub),
            unit = str("unit", cur.unit), floor = str("floor", cur.floor),
            line = str("line", cur.line), username = username.ifEmpty { cur.username },
            basic = num(e, "basic", cur.basic), house = num(e, "house", cur.house),
            medical = num(e, "medical", cur.medical), travel = num(e, "travel", cur.travel),
            food = num(e, "food", cur.food), adj = num(prof, "adj", cur.adj),
            attB = num(prof, "attB", cur.attB), shiftB = num(prof, "shiftB", cur.shiftB),
            busDed = num(prof, "busDed", cur.busDed),
            // পুরোনো alias: pfDed/futureFundDeduction/fundDeposit একই কর্তন
            fundDed = when {
                prof.has("fundDed") && !prof.isNull("fundDed") ->
                    prof.optDouble("fundDed", cur.fundDed)
                prof.has("pfDed") -> prof.optDouble("pfDed", cur.fundDed)
                prof.has("futureFundDeduction") ->
                    prof.optDouble("futureFundDeduction", cur.fundDed)
                prof.has("fundDeposit") ->
                    prof.optDouble("fundDeposit", cur.fundDed)
                else -> cur.fundDed
            },
            arrears = num(prof, "arrears", cur.arrears),
            relativeDed = num(prof, "relativeDed", cur.relativeDed),
            loan = num(prof, "loan", cur.loan), qs = num(prof, "qs", cur.qs),
            qsDed = num(prof, "qsDed", cur.qsDed),
            advance = num(prof, "advance", cur.advance),
            incomeTax = num(prof, "incomeTax", cur.incomeTax),
            stamp = num(prof, "stamp", cur.stamp),
            unpaidDed = num(prof, "unpaidDed", cur.unpaidDed),
            maternityAdjustment = num(prof, "maternityAdjustment",
                cur.maternityAdjustment),
            // u.e-এর বাড়তি উপাদান অক্ষত (মূল Object.values(u.e) যোগ)
            extraComponents = e.keys().asSequence()
                .filter { it !in setOf("basic", "house", "medical",
                    "travel", "food") }
                .associateWith { e.optDouble(it) }
                .ifEmpty { cur.extraComponents },
            festivalBonus = num(prof, "festivalBonus", cur.festivalBonus),
            festivalMonths = prof.optJSONArray("festivalMonths")?.let { arr ->
                (0 until arr.length()).joinToString(",") { arr.optInt(it).toString() }
            } ?: if (prof.has("festivalMonths") &&
                !prof.isNull("festivalMonths"))
                prof.optString("festivalMonths") else cur.festivalMonths,
            // u.hist/u.detail অক্ষত (sync-এ হারাবে না)
            histJson = prof.optJSONArray("hist")?.toString() ?: cur.histJson,
            detailJson = prof.optJSONObject("detail")?.toString()
                ?: cur.detailJson
        )
        val total = merged.structureTotal
        val out = if (total > 0) merged.copy(monthlyTotal = total) else merged
        // লগইন করা account-ই সক্রিয়; মূল sessSave হুবহু ৩০ দিনের session।
        // নিবন্ধনের পর startSession=false: মূল অ্যাপের মতো লগইন পেজে
        // ফিরে পাসওয়ার্ড দিয়ে লগইন বাধ্যতামূলক, session চালু হয় না।
        if (out.username.isNotBlank()) {
            prefs.edit().putString("active_account", out.username).apply()
            when {
                !startSession -> prefs.edit().remove("sess_exp").apply()
                rememberSession -> saveSession(out.username)
                else -> {
                    // মনে রাখুন নয়: session শুধু এই প্রসেসের মেমরিতে;
                    // অ্যাপ বন্ধ হলেই আবার লগইন (token ততক্ষণ sync-এ চলে)
                    prefs.edit().remove("sess_exp").apply()
                    memorySessionAccount = out.username
                }
            }
        }
        save(out)
        rememberAccount(out)
        return out
    }

    /**
     * মূল অ্যাপের profile JSON আকার (পাসওয়ার্ড ছাড়া) — ব্যাকআপ/সিঙ্কের জন্য।
     * nightTiffinRules দিলে profile-এর সঙ্গে যায় (PR #112), যাতে প্রোফাইল
     * সেভ/sync-এ সূত্র মুছে না যায়।
     */
    fun profileJson(p: Profile = load(),
                    nightTiffinRules: JSONArray? = null,
                    structure: com.ronykhan.smart.salary.salary
                        .SalaryStructureData? = null): JSONObject {
        // কাঠামো দিলে profile-এর বেতন-ক্ষেত্র কাঠামো থেকেই যাবে
        // (মূল getU: sal_ override মেশানো profile) — পুরোনো basic/
        // ভাতা/বোনাস/কর্তন sync/backup-এ যাবে না।
        val basic = structure?.basic ?: p.basic
        val house = structure?.house ?: p.house
        val medical = structure?.medical ?: p.medical
        val travel = structure?.travel ?: p.travel
        val food = structure?.food ?: p.food
        val extra = structure?.extraComponents ?: p.extraComponents
        val fundDed = structure?.fundDed ?: p.fundDed
        return JSONObject()
        .put("name", p.name).put("ename", p.ename).put("email", p.email)
        .put("id", p.employeeCode).put("desig", p.desig).put("company", p.company)
        .put("dept", p.dept).put("grade", p.grade).put("doj", p.doj)
        .put("days", p.days.toIntOrNull() ?: 0).put("present", p.present.toIntOrNull() ?: 0)
        .put("div", p.div).put("sec", p.sec).put("sub", p.sub).put("unit", p.unit)
        .put("floor", p.floor).put("line", p.line)
        .put("salaryTotal", structure?.total ?: p.monthlyTotal)
        .put("pfRate", 7).put("pfDed", fundDed)
        .put("otRate", if (basic > 0) basic / 208 * 2 else 0.0)
        .put("e", JSONObject().put("basic", basic).put("house", house)
            .put("medical", medical).put("travel", travel).put("food", food)
            .apply { extra.forEach { (k, v) -> put(k, v) } })
        .put("adj", structure?.adj ?: p.adj)
        .put("attB", structure?.attB ?: p.attB)
        .put("shiftB", structure?.shiftB ?: p.shiftB)
        .put("festivalBonus", structure?.festivalBonus ?: p.festivalBonus)
        .put("festivalMonths", JSONArray(
            (structure?.festivalMonths ?: p.festivalMonths).split(",")
                .mapNotNull { it.trim().toIntOrNull() }))
        .put("busDed", structure?.busDed ?: p.busDed).put("fundDed", fundDed)
        .put("arrears", structure?.arrears ?: p.arrears)
        .put("relativeDed", structure?.relativeDed ?: p.relativeDed)
        .put("loan", structure?.loan ?: p.loan).put("qs", p.qs)
        .put("qsDed", structure?.qsDed ?: p.qsDed)
        .put("advance", structure?.advance ?: p.advance)
        .put("incomeTax", structure?.incomeTax ?: p.incomeTax)
        .put("stamp", structure?.stamp ?: p.stamp)
        .put("unpaidDed", structure?.unpaidDed ?: p.unpaidDed)
        .put("maternityAdjustment",
            structure?.maternityAdjustment ?: p.maternityAdjustment)
        .put("hist", runCatching { JSONArray(p.histJson) }
            .getOrDefault(JSONArray()))
        .apply {
            if (nightTiffinRules != null)
                put("nightTiffinRules", nightTiffinRules)
            runCatching { JSONObject(p.detailJson) }.getOrNull()
                ?.let { put("detail", it) }
        }
    }

    // ===== সেটিংস =====
    var theme: String
        get() = prefs.getString("theme", "emerald") ?: "emerald"
        set(v) = prefs.edit().putString("theme", v).apply()
    var quranNotif: Boolean
        get() = prefs.getBoolean("quranNotif", true)
        set(v) = prefs.edit().putBoolean("quranNotif", v).apply()
    var hadithNotif: Boolean
        get() = prefs.getBoolean("hadithNotif", true)
        set(v) = prefs.edit().putBoolean("hadithNotif", v).apply()
    /** release notice ack (মূল smart_salary_update_ack_<version>) */
    fun releaseAck(version: String): String? =
        prefs.getString("smart_salary_update_ack_$version", null)
    fun acknowledgeRelease(version: String) = prefs.edit()
        .putString("smart_salary_update_ack_$version", "yes").apply()

    var lastSyncAt: String
        get() = prefs.getString("lastSyncAt", "") ?: ""
        set(v) = prefs.edit().putString("lastSyncAt", v).apply()
    /** অফলাইন/ব্যর্থ sync জমা আছে (মূল cloud_sync_pending_<k>) */
    var syncPending: Boolean
        get() = prefs.getBoolean("cloud_sync_pending", false)
        set(v) = prefs.edit().putBoolean("cloud_sync_pending", v).apply()
    var syncAttempts: Int
        get() = prefs.getInt("cloud_sync_attempts", 0)
        set(v) = prefs.edit().putInt("cloud_sync_attempts", v).apply()
    /** শেষ জানা সার্ভার revision (মূল cloud_sync_revision_<k>; poll তুলনা) */
    var syncRevision: Long
        get() = prefs.getLong("cloud_sync_revision", 0L)
        set(v) = prefs.edit().putLong("cloud_sync_revision", v).apply()
    /** শেষ সফল sync-এর profile/media snapshot: স্থানীয় বদল না হলে
     *  অন্য ডিভাইসের download প্রয়োগ হয় (মূল preserveLocal নিয়ম) */
    var syncedProfileJson: String
        get() = prefs.getString("sync_snapshot_profile", "") ?: ""
        set(v) = prefs.edit().putString("sync_snapshot_profile", v).apply()
    var syncedPhoto: String
        get() = prefs.getString("sync_snapshot_photo", "") ?: ""
        set(v) = prefs.edit().putString("sync_snapshot_photo", v).apply()
    var syncedIdCard: String
        get() = prefs.getString("sync_snapshot_idcard", "") ?: ""
        set(v) = prefs.edit().putString("sync_snapshot_idcard", v).apply()
    var lastBackupAt: String
        get() = prefs.getString("bk_at", "") ?: ""
        set(v) = prefs.edit().putString("bk_at", v).apply()
    var backgroundPattern: String
        // মূল ss_background_pattern_<account>; পুরোনো global চাবি fallback
        get() {
            val acct = activeAccount
            if (acct.isNotBlank())
                prefs.getString("ss_background_pattern_$acct", null)?.let { return it }
            return prefs.getString("ss_background_pattern", "emerald") ?: "emerald"
        }
        set(v) {
            val acct = activeAccount
            val e = prefs.edit().putString("ss_background_pattern", v)
            if (acct.isNotBlank()) e.putString("ss_background_pattern_$acct", v)
            e.apply()
        }
    var backgroundDesign: String
        get() = prefs.getString("ss-bg-design", "emerald") ?: "emerald"
        set(v) = prefs.edit().putString("ss-bg-design", v).apply()
    var photoUri: String
        get() = prefs.getString("photo_uri", "") ?: ""
        set(v) = prefs.edit().putString("photo_uri", v).apply()
    var idCardUri: String
        get() = prefs.getString("idcard_uri", "") ?: ""
        set(v) = prefs.edit().putString("idcard_uri", v).apply()
    var pendingRestoreDaysJson: String
        get() = prefs.getString("pending_restore_days", "") ?: ""
        set(v) = prefs.edit().putString("pending_restore_days", v).apply()

    // ===== একাধিক হিসাব (PR #112: বদলাতে পাসওয়ার্ড লাগবে) =====
    // মূল আচরণ এখন: অন্য account-এ চাপ দিলে session মুছে goLogin(k) —
    // ওই account-এর পাসওয়ার্ড দিয়ে লগইন করতে হয়; একই account-এ চাপ
    // দিলে শুধু sheet বন্ধ হয়। switchToAccount শুধু পাসওয়ার্ড যাচাইয়ের
    // পর (অফলাইন লগইন) snapshot বসাতে ব্যবহৃত হয়।
    // Native রূপ: প্রতিটি account-এর profile/token/offline credential/
    // recovery/settings/deleted-days snapshot আলাদা করে রাখা হয়; switch-এ
    // বর্তমান snapshot সংরক্ষণ করে লক্ষ্য account-এর snapshot ফেরত বসে।
    // Taqwa তথ্য TaqwaStore-এ account অনুযায়ী আলাদা ফাইলে থাকে।
    // সীমা: Room-এর দৈনিক রেকর্ড এখনো account অনুযায়ী আলাদা নয়
    // (AppDatabase/MainActivity এই কাজের অনুমোদিত ফাইলের বাইরে)।

    val activeAccount: String
        get() = prefs.getString("active_account", "") ?: ""

    /** মূল sessSave(k): ৩০ দিনের স্থানীয় session (password ছাড়া প্রবেশ) */
    fun saveSession(username: String, days: Int = 30) {
        prefs.edit().putString("active_account", username)
            .putLong("sess_exp",
                System.currentTimeMillis() + days * 24L * 3600_000).apply()
    }

    val hasSession: Boolean
        get() = activeAccount.isNotBlank() &&
            prefs.getLong("sess_exp", 0L) > System.currentTimeMillis()

    /**
     * মূল confirmAppExit(): বের হওয়ার সময় sessSave(account, 10*60*1000) —
     * অন্তত ১০ মিনিটের মধ্যে ফিরলে লগইন ছাড়াই প্রবেশ।
     * PR #171 সমন্বয়: লম্বা মনে-রাখা session ছোট করা হয় না।
     */
    fun saveExitGraceSession(minutes: Long = 10) {
        if (activeAccount.isBlank()) return
        val graceExpiry = System.currentTimeMillis() + minutes * 60_000L
        if (prefs.getLong("sess_exp", 0L) < graceExpiry)
            prefs.edit().putLong("sess_exp", graceExpiry).apply()
    }

    /** grace session এখনো বৈধ কি না (পরীক্ষা/ভবিষ্যৎ UI-র জন্য) */
    fun exitGraceRemainingMs(now: Long = System.currentTimeMillis()): Long =
        if (activeAccount.isBlank()) 0L
        else maxOf(0L, prefs.getLong("sess_exp", 0L) - now)

    /** মূল logout(): শুধু session মোছে; সংরক্ষিত account/snapshot থাকে */
    fun clearSession() {
        memorySessionAccount = ""
        prefs.edit().remove("active_account").remove("sess_exp").apply()
    }

    fun knownAccounts(): List<JSONObject> = try {
        val arr = JSONArray(prefs.getString("known_accounts", "[]"))
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    } catch (e: Exception) { emptyList() }

    fun rememberAccount(p: Profile) {
        if (p.username.isBlank()) return
        val list = knownAccounts().filter { it.optString("username") != p.username } +
            JSONObject().put("username", p.username).put("name", p.name)
                .put("desig", p.desig).put("employeeCode", p.employeeCode)
                .put("email", p.email)
        prefs.edit().putString("known_accounts", JSONArray(list).toString()).apply()
        if (p.username == activeAccount) snapshotCurrent(p.username)
    }

    /** বর্তমান account-এর সব account-নির্দিষ্ট pref snapshot-এ রাখা */
    fun snapshotCurrent(username: String = activeAccount) {
        if (username.isBlank()) return
        val snap = JSONObject()
        for ((key, value) in prefs.all) {
            if (!isAccountScopedKey(key)) continue
            val entry = JSONObject()
            when (value) {
                is String -> entry.put("t", "s").put("v", value)
                is Int -> entry.put("t", "i").put("v", value)
                is Long -> entry.put("t", "l").put("v", value)
                is Float -> entry.put("t", "f").put("v", value.toDouble())
                is Boolean -> entry.put("t", "b").put("v", value)
                is Set<*> -> entry.put("t", "ss").put("v",
                    JSONArray(value.filterIsInstance<String>()))
                else -> continue
            }
            snap.put(key, entry)
        }
        prefs.edit().putString(snapshotKey(username), snap.toString()).apply()
    }

    private fun restoreSnapshot(username: String): Boolean {
        val raw = prefs.getString(snapshotKey(username), null) ?: return false
        val snap = try { JSONObject(raw) } catch (e: Exception) { return false }
        val editor = prefs.edit()
        // আগের account-এর মান যাতে মিশে না যায়: scoped key আগে মোছা
        for (key in prefs.all.keys) if (isAccountScopedKey(key)) editor.remove(key)
        val keys = snap.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (!isAccountScopedKey(key)) continue
            val entry = snap.optJSONObject(key) ?: continue
            when (entry.optString("t")) {
                "s" -> editor.putString(key, entry.optString("v"))
                "i" -> editor.putInt(key, entry.optInt("v"))
                "l" -> editor.putLong(key, entry.optLong("v"))
                "f" -> editor.putFloat(key, entry.optDouble("v").toFloat())
                "b" -> editor.putBoolean(key, entry.optBoolean("v"))
                "ss" -> {
                    val arr = entry.optJSONArray("v") ?: JSONArray()
                    editor.putStringSet(key,
                        (0 until arr.length()).map { arr.optString(it) }.toSet())
                }
            }
        }
        editor.apply()
        return true
    }

    /**
     * পাসওয়ার্ড যাচাইয়ের পর লক্ষ্য account-এর snapshot বসিয়ে session
     * চালু করা। UI থেকে সরাসরি (পাসওয়ার্ড ছাড়া) ডাকা যাবে না —
     * account বদলাতে আগে লগইন পেজে পাসওয়ার্ড লাগবে (PR #112)।
     */
    /** ইমেইল বা পুরোনো ইউজারনেম — দুটো থেকেই সংরক্ষিত হিসাবের
     *  canonical username (নতুন হিসাবে ইমেইলই) বের করা। */
    fun resolveAccount(identifier: String): String {
        val id = identifier.trim().lowercase()
        if (id.isEmpty()) return ""
        val current = load()
        if (current.username.lowercase() == id ||
            current.email.lowercase() == id) return current.username
        return knownAccounts().firstOrNull {
            it.optString("username").lowercase() == id ||
                it.optString("email").lowercase() == id
        }?.optString("username") ?: identifier.trim()
    }

    fun switchToAccount(username: String): Boolean {
        val target = resolveAccount(username)
        if (target.isBlank()) return false
        val known = knownAccounts().firstOrNull {
            it.optString("username") == target }
        if (known == null &&
            prefs.getString(snapshotKey(target), null) == null) return false
        val current = activeAccount.ifBlank { load().username }
        if (current.isNotBlank()) snapshotCurrent(current)
        if (!restoreSnapshot(target)) {
            // snapshot নেই (আগের সংস্করণের known account): অন্য account-এর
            // তথ্য মেশানো যাবে না — scoped মান মুছে শুধু পরিচিতি বসানো
            val editor = prefs.edit()
            for (key in prefs.all.keys)
                if (isAccountScopedKey(key)) editor.remove(key)
            editor.apply()
            saveProfileFields(Profile(
                username = target,
                name = known?.optString("name") ?: "",
                desig = known?.optString("desig") ?: "",
                employeeCode = known?.optString("employeeCode") ?: ""))
        }
        saveSession(target)
        rememberAccount(load().copy(username = target))
        snapshotCurrent(target)
        return true
    }

    /**
     * নিবন্ধনে স্থানীয় duplicate যাচাই (মূল regForm: username/আইডি/ইমেইল
     * আগে এই ফোনে আছে কি না)। মিললে বার্তা, না মিললে null।
     * সার্ভারের 409 যাচাই এর পরেও থাকে (অন্য ফোনের হিসাবের জন্য)।
     */
    fun duplicateRegistration(username: String, employeeCode: String,
                              email: String): String? {
        val user = username.trim().lowercase()
        val code = employeeCode.trim()
        val mail = email.trim().lowercase()
        val cur = load()
        val known = knownAccounts()
        fun snapshotValue(acct: String, key: String): String = try {
            JSONObject(prefs.getString(snapshotKey(acct), "{}") ?: "{}")
                .optJSONObject(key)?.optString("v", "") ?: ""
        } catch (e: Exception) { "" }
        val usernames = known.map { it.optString("username").lowercase() } +
            listOf(cur.username.lowercase())
        if (user.isNotBlank() && user in usernames)
            return "এই User Name এই ফোনে আগেই আছে। লগইন করুন অথবা অন্য User Name দিন।"
        val codes = known.map { it.optString("employeeCode") } +
            listOf(cur.employeeCode) +
            known.map { snapshotValue(it.optString("username"), "employeeCode") }
        if (code.isNotBlank() && code in codes)
            return "এই আইডি কার্ড নাম্বার এই ফোনে আগেই আছে। লগইন করুন।"
        val emails = listOf(cur.email.lowercase()) +
            known.map {
                snapshotValue(it.optString("username"), "email").lowercase() }
        if (mail.isNotBlank() && mail in emails)
            return "এই ইমেইল এই ফোনে আগেই ব্যবহৃত হয়েছে। লগইন করুন।"
        return null
    }

    /** মূল deletePhoneAccount: শুধু এই ফোন থেকে; সার্ভারের তথ্য অক্ষত */
    fun forgetAccount(username: String) {
        val list = knownAccounts().filter { it.optString("username") != username }
        val editor = prefs.edit()
            .putString("known_accounts", JSONArray(list).toString())
            .remove(snapshotKey(username))
        if (activeAccount == username) {
            editor.remove("active_account").remove("sess_exp")
                .remove("token_iv").remove("token_enc")
                .remove("refresh_iv").remove("refresh_enc")
        }
        editor.apply()
    }

    private fun snapshotKey(username: String) = "account_snapshot_$username"

    // ===== সিঙ্কের মোছা দিন ও timestamp (PR #112) =====
    fun pendingDeletedDays(): Set<String> =
        prefs.getStringSet("deleted_days", emptySet()) ?: emptySet()

    private fun longMap(key: String): Map<String, Long> = try {
        val o = JSONObject(prefs.getString(key, "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optLong(it) }
    } catch (e: Exception) { emptyMap() }

    private fun putLongMap(key: String, map: Map<String, Long>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString(key, o.toString()).apply()
    }

    /** মোছার সময় (deletedAt): নতুন সার্ভার সম্পাদনা মোছায় overwritten নয় */
    fun deletedDayAt(): Map<String, Long> = longMap("deleted_days_at")
    fun addDeletedDay(date: String) {
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() + date).apply()
        putLongMap("deleted_days_at",
            deletedDayAt() + (date to System.currentTimeMillis()))
    }
    fun removeDeletedDay(date: String) {
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() - date).apply()
        putLongMap("deleted_days_at", deletedDayAt() - date)
    }
    fun clearDeletedDays(sent: Set<String>) {
        prefs.edit().putStringSet("deleted_days", pendingDeletedDays() - sent).apply()
        putLongMap("deleted_days_at", deletedDayAt() - sent)
    }

    /** দৈনিক সারির স্থানীয় সম্পাদনার সময় (_ssUpdatedAt) */
    fun dayUpdatedAt(): Map<String, Long> = longMap("day_updated_at")
    fun stampDayUpdated(date: String) =
        putLongMap("day_updated_at",
            dayUpdatedAt() + (date to System.currentTimeMillis()))
    fun replaceDayUpdatedAt(map: Map<String, Long>) =
        putLongMap("day_updated_at", map)

    /** শেষ সফল সিঙ্কে সার্ভারে থাকা দিন -> timestamp (snapshot) */
    fun syncSnapshotDayAt(): Map<String, Long> = longMap("sync_snapshot_days")
    fun saveSyncSnapshotDayAt(map: Map<String, Long>) =
        putLongMap("sync_snapshot_days", map)

    // ===== টোকেন ও সেশন (মূল sess: মনে রাখুন = ৩০ দিন) =====
    private fun encryptTo(ivKey: String, encKey: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val enc = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(ivKey, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(encKey, Base64.encodeToString(enc, Base64.NO_WRAP))
            .apply()
    }

    private fun decryptFrom(ivKey: String, encKey: String): String? = try {
        val iv = Base64.decode(prefs.getString(ivKey, null), Base64.NO_WRAP)
        val enc = Base64.decode(prefs.getString(encKey, null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(enc), Charsets.UTF_8)
    } catch (e: Exception) { null }

    fun saveToken(token: String, rememberDays: Int = 30,
                  refreshToken: String? = null) {
        encryptTo("token_iv", "token_enc", token)
        if (!refreshToken.isNullOrBlank())
            encryptTo("refresh_iv", "refresh_enc", refreshToken)
        prefs.edit()
            .putLong("sess_exp", System.currentTimeMillis() + rememberDays * 24L * 3600_000)
            .apply()
    }

    fun token(): String? {
        // session না থাকলে (logout/মেয়াদ শেষ) token ব্যবহার নয়;
        // snapshot-এ token থাকলেও switch-এ session নবায়নের পরই চলবে।
        // মনে-রাখুন-ছাড়া লগইনে মেমরি session থাকলেই token চলবে।
        if (!hasSession && memorySessionAccount.isBlank()) return null
        if (memorySessionAccount.isNotBlank() &&
            memorySessionAccount != activeAccount) return null
        return decryptFrom("token_iv", "token_enc")
    }

    private fun refreshToken(): String? =
        decryptFrom("refresh_iv", "refresh_enc")

    /**
     * 401-এ নবায়ন: refresh token দিয়ে নতুন জোড়া এনে সংরক্ষণ।
     * সফল হলে নতুন access token; refresh-ও মেয়াদোত্তীর্ণ/বাতিল হলে
     * session মুছে null (UI তখন আবার লগইন চাইবে)। নেটওয়ার্ক ব্যর্থতায়
     * session মোছা হয় না — অফলাইন কাজ অক্ষত থাকে।
     */
    @Synchronized
    fun refreshAccessToken(oldToken: String): String? {
        val current = token()
        if (current != null && current != oldToken) return current
        val refresh = refreshToken() ?: return null
        return try {
            val res = ApiClient.refresh(refresh)
            val fresh = res.optString("token")
            if (fresh.isBlank()) return null
            encryptTo("token_iv", "token_enc", fresh)
            res.optString("refreshToken").takeIf { it.isNotBlank() }
                ?.let { encryptTo("refresh_iv", "refresh_enc", it) }
            // ৩০ দিনের মনে-রাখুন session নবায়নের সঙ্গে এগিয়ে যায়
            if (hasSession) prefs.edit().putLong("sess_exp",
                System.currentTimeMillis() + 30L * 24 * 3600_000).apply()
            if (activeAccount.isNotBlank()) snapshotCurrent(activeAccount)
            fresh
        } catch (e: ApiException) {
            if (e.code == 401 || e.code == 403) {
                prefs.edit().remove("refresh_iv").remove("refresh_enc")
                    .remove("token_iv").remove("token_enc").apply()
                clearSession()
            }
            null
        } catch (e: Exception) { null }
    }

    /** Logout: সার্ভারে refresh বাতিল + session মোছা; snapshot থাকে,
     *  তবে ফিরতে পাসওয়ার্ড লাগবে। সার্ভার বাতিল ব্যর্থ হলেও স্থানীয়
     *  লগআউট আটকায় না (refresh token ৩০ দিনে নিজে মেয়াদোত্তীর্ণ)। */
    fun clearToken() {
        val refresh = refreshToken()
        if (activeAccount.isNotBlank()) snapshotCurrent(activeAccount)
        prefs.edit().remove("refresh_iv").remove("refresh_enc").apply()
        clearSession()
        if (!refresh.isNullOrBlank()) {
            Thread { runCatching { ApiClient.logout(refresh) } }.start()
        }
    }
    /** মূল sessGet: বৈধ session থাকলেই প্রবেশ (token সিঙ্কের জন্য আলাদা) */
    val isLoggedIn: Boolean
        get() = hasSession ||
            (memorySessionAccount.isNotBlank() &&
                memorySessionAccount == activeAccount)

    // ===== অফলাইন লগইন credential (মূল offline_credential_<key>) =====
    fun saveOfflineCredential(username: String, password: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(password, salt, OFFLINE_ITERATIONS)
        prefs.edit()
            .putString("offline_user", username.lowercase())
            .putString("offline_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("offline_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt("offline_iter", OFFLINE_ITERATIONS).apply()
        if (activeAccount.isNotBlank()) snapshotCurrent(activeAccount)
    }

    /**
     * অন্য সংরক্ষিত account-এর অফলাইন পাসওয়ার্ড যাচাই (account বদলাতে
     * পাসওয়ার্ড, PR #112): লক্ষ্য account-এর snapshot থেকে credential
     * পড়ে যাচাই হয়, session বসে না। সফল হলে switchToAccount ডাকতে হয়।
     */
    fun verifyOfflineLoginFor(identifier: String, password: String): Boolean {
        val username = resolveAccount(identifier)
        if (username.lowercase() == activeAccount.lowercase() ||
            prefs.getString("offline_user", "") == username.lowercase())
            return verifyOfflineLogin(username, password)
        return try {
            val raw = prefs.getString(snapshotKey(username), null) ?: return false
            val snap = JSONObject(raw)
            fun str(key: String): String =
                snap.optJSONObject(key)?.optString("v", "") ?: ""
            if (str("offline_user") != username.lowercase()) return false
            val salt = Base64.decode(str("offline_salt"), Base64.NO_WRAP)
            val expected = Base64.decode(str("offline_hash"), Base64.NO_WRAP)
            val iter = snap.optJSONObject("offline_iter")?.optInt("v", OFFLINE_ITERATIONS)
                ?: OFFLINE_ITERATIONS
            MessageDigest.isEqual(expected, pbkdf2(password, salt, iter))
        } catch (e: Exception) { false }
    }

    fun verifyOfflineLogin(username: String, password: String): Boolean = try {
        if (prefs.getString("offline_user", "") != username.lowercase()) false
        else {
            val salt = Base64.decode(prefs.getString("offline_salt", null), Base64.NO_WRAP)
            val expected = Base64.decode(prefs.getString("offline_hash", null), Base64.NO_WRAP)
            val actual = pbkdf2(password, salt, prefs.getInt("offline_iter", OFFLINE_ITERATIONS))
            MessageDigest.isEqual(expected, actual)
        }
    } catch (e: Exception) { false }

    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, iterations, 256)).encoded

    // ===== পাসওয়ার্ড পুনরুদ্ধার (মূল rq_<key> ও lock_<key>) =====
    fun saveRecovery(question: String, answer: String, code: String) {
        prefs.edit().putString("rq_q", question)
            .putString("rq_h", sha256(
                answer.trim().lowercase().replace(Regex("\\s+"), " ")))
            .putString("rq_hc", sha256(normCode(code))).apply()
        if (activeAccount.isNotBlank()) snapshotCurrent(activeAccount)
    }

    val recoveryQuestion: String? get() = prefs.getString("rq_q", null)

    fun verifyRecovery(input: String): Boolean {
        val h = prefs.getString("rq_h", null); val hc = prefs.getString("rq_hc", null)
        return (h != null && sha256(
                input.trim().lowercase().replace(Regex("\\s+"), " ")) == h) ||
            (hc != null && sha256(normCode(input)) == hc)
    }

    fun recoveryLockMinutesLeft(): Int {
        val until = prefs.getLong("lock_until", 0L)
        val left = until - System.currentTimeMillis()
        return if (left > 0) kotlin.math.ceil(left / 60000.0).toInt() else 0
    }

    fun recoveryFailedAttempt(): Boolean {
        val n = prefs.getInt("lock_n", 0) + 1
        return if (n >= 5) {
            prefs.edit().putInt("lock_n", 0)
                .putLong("lock_until", System.currentTimeMillis() + 10 * 60000).apply()
            true
        } else {
            prefs.edit().putInt("lock_n", n).putLong("lock_until", 0).apply()
            false
        }
    }

    fun recoveryResetLock() = prefs.edit().putInt("lock_n", 0).putLong("lock_until", 0).apply()

    companion object {
        const val OFFLINE_ITERATIONS = 210000

        /** মনে-রাখুন-ছাড়া লগইনের মেমরি session (প্রসেস মরলেই শেষ) */
        @Volatile var memorySessionAccount: String = ""

        /**
         * কোন pref key account-নির্দিষ্ট (snapshot/switch-এ আলাদা থাকবে)।
         * known_accounts, active_account, snapshot নিজে ও taqwa legacy
         * claim বৈশ্বিক — এগুলো snapshot-এ যাবে না। বিশুদ্ধ — test হয়।
         */
        fun isAccountScopedKey(key: String): Boolean =
            key !in setOf("known_accounts", "active_account",
                "taqwa_legacy_claimed_by") &&
                !key.startsWith("account_snapshot_")
        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        fun normCode(t: String) = t.uppercase().replace(Regex("[^A-Z0-9]"), "")
        fun genRecoveryCode(): String {
            val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
            val rnd = SecureRandom()
            val raw = (1..12).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
            return raw.chunked(4).joinToString("-")
        }
    }

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry("ss_token_key", null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder("ss_token_key",
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }
}
